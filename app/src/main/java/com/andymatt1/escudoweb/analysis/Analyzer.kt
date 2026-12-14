package com.andymatt1.escudoweb.analysis

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Motor de análisis local (sin servidores): malware por heurísticas de
 * permisos, archivos basura, duplicados y revisión de seguridad.
 */
object Analyzer {

    enum class Severity { HIGH, MED, LOW, INFO, OK }

    enum class Section { MALWARE, JUNK, DUPES, SECURITY }

    enum class Phase(val label: String) {
        IDLE("Listo para analizar"),
        APPS("Analizando apps instaladas…"),
        APKS("Buscando APKs sospechosos…"),
        JUNK("Buscando archivos basura…"),
        DUPES("Comparando archivos duplicados…"),
        SECURITY("Revisando permisos y accesibilidad…"),
        DONE("Análisis completado"),
        CANCELLED("Análisis detenido")
    }

    data class Finding(
        val section: Section,
        val severity: Severity,
        val title: String,
        val detail: String = "",
        /** Si es una app instalada, su paquete para poder desinstalarla. */
        val packageName: String? = null
    )

    data class JunkItem(val path: String, val bytes: Long, val label: String)

    data class DupGroup(val paths: List<String>, val size: Long)

    data class State(
        val running: Boolean = false,
        val phase: Phase = Phase.IDLE,
        val phaseProgress: Float = 0f,
        val currentFile: String = "",
        val findings: List<Finding> = emptyList(),
        val junkItems: List<JunkItem> = emptyList(),
        val dupeGroups: List<DupGroup> = emptyList(),
        val scannedApps: Int = 0,
        val scannedFiles: Int = 0
    ) {
        val junkBytes: Long get() = junkItems.sumOf { it.bytes }
        val dupeBytes: Long get() = dupeGroups.sumOf { it.size * (it.paths.size - 1) }
        fun count(severity: Severity) = findings.count { it.severity == severity }
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cancelled = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    // Combos clásicos de troyanos Android (smishing, droppers, spyware).
    private val SMS_PERMS = setOf(
        "android.permission.SEND_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.READ_SMS"
    )
    private val DANGEROUS = setOf(
        "android.permission.SEND_SMS", "android.permission.RECEIVE_SMS",
        "android.permission.READ_SMS", "android.permission.READ_CALL_LOG",
        "android.permission.CAMERA", "android.permission.RECORD_AUDIO",
        "android.permission.READ_CONTACTS", "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.SYSTEM_ALERT_WINDOW",
        "android.permission.REQUEST_INSTALL_PACKAGES"
    )

    fun start(context: Context) {
        if (_state.value.running) return
        cancelled.set(false)
        appContext = context.applicationContext
        _state.value = State(running = true, phase = Phase.APPS)
        val app = context.applicationContext

        scope.launch {
            try {
                // 1) Apps instaladas
                setPhase(Phase.APPS)
                val appFindings = scanInstalledApps(app)
                if (add(appFindings)) return@launch

                // 2) APKs sueltos en el almacenamiento
                setPhase(Phase.APKS, 0f)
                val apkFindings = scanApkFiles(app)
                if (add(apkFindings)) return@launch

                // 3) Basura
                setPhase(Phase.JUNK, 0f)
                val junk = scanJunk(app)
                if (addJunk(junk)) return@launch

                // 4) Duplicados (la parte más pesada)
                setPhase(Phase.DUPES, 0f)
                val dupes = scanDuplicates()
                if (addDupes(dupes)) return@launch

                // 5) Seguridad / permisos
                setPhase(Phase.SECURITY, 0f)
                val sec = scanSecurity(app)
                add(sec)

                _state.value = _state.value.copy(
                    running = false, phase = Phase.DONE, phaseProgress = 1f, currentFile = ""
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    running = false,
                    phase = Phase.CANCELLED,
                    currentFile = "",
                )
            }
        }
    }

    fun cancel() {
        cancelled.set(true)
    }

    fun reset() {
        if (_state.value.running) return
        _state.value = State()
    }

    // ------------------------------------------------------------- fases

    private fun setPhase(phase: Phase, progress: Float = 0f) {
        _state.value = _state.value.copy(phase = phase, phaseProgress = progress, currentFile = "")
    }

    /** Añade findings; devuelve true si hay que abortar (cancelado). */
    private fun add(items: List<Finding>): Boolean {
        _state.value = _state.value.copy(findings = _state.value.findings + items)
        return cancelled.get()
    }

    private fun addJunk(items: List<JunkItem>): Boolean {
        _state.value = _state.value.copy(junkItems = items)
        return cancelled.get()
    }

    private fun addDupes(items: List<DupGroup>): Boolean {
        _state.value = _state.value.copy(dupeGroups = items)
        return cancelled.get()
    }

    // ------------------------------------------------------- 1) malware

    private fun scanInstalledApps(context: Context): List<Finding> {
        val pm = context.packageManager
        val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        val findings = mutableListOf<Finding>()
        var scanned = 0

        for (pi in packages) {
            if (cancelled.get()) break
            if (pi.packageName == context.packageName) continue
            val info = pi.applicationInfo ?: continue
            if ((info.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue

            scanned++
            if (scanned % 5 == 0) {
                _state.value = _state.value.copy(
                    scannedApps = scanned,
                    phaseProgress = (scanned.toFloat() / packages.size).coerceIn(0f, 1f),
                    currentFile = pi.packageName
                )
            }

            evaluateApp(pi, pm)?.let { findings += it }
        }

        _state.value = _state.value.copy(scannedApps = scanned)
        if (findings.isEmpty()) {
            findings += Finding(
                Section.MALWARE, Severity.OK,
                "Todo en orden",
                "Se revisaron $scanned apps instaladas y ninguna pide permisos inusuales."
            )
        }
        return findings
    }

    /**
     * Heurística sobre una app instalada. La reutilizan el análisis manual
     * y el vigilante en tiempo real (ThreatMonitor).
     * Devuelve null cuando la app no presenta comportamiento de riesgo.
     */
    fun evaluateApp(context: Context, packageName: String): Finding? {
        val pm = context.packageManager
        val pi = runCatching {
            pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
        }.getOrNull() ?: return null
        return evaluateApp(pi, pm)
    }

    private fun evaluateApp(
        pi: android.content.pm.PackageInfo,
        pm: PackageManager
    ): Finding? {
        if (pi.packageName == appContext?.packageName) return null
        val info = pi.applicationInfo ?: return null
        if ((info.flags and ApplicationInfo.FLAG_SYSTEM) != 0) return null

        val perms = pi.requestedPermissions?.toSet() ?: return null
        val label = runCatching { info.loadLabel(pm).toString() }
            .getOrDefault(pi.packageName)
        val smsCount = perms.count { it in SMS_PERMS }

        return when {
            smsCount >= 2 && "android.permission.READ_CONTACTS" in perms -> Finding(
                Section.MALWARE, Severity.MED,
                label,
                "Tiene permisos de SMS y contactos a la vez. Si no lo usas para " +
                    "mensajes, conviene revisar por qué los pide.",
                pi.packageName
            )
            smsCount >= 2 -> Finding(
                Section.MALWARE, Severity.MED,
                label,
                "Pide permisos para enviar y leer SMS. Revisa si realmente " +
                    "necesita mensajes en esa app.",
                pi.packageName
            )
            "android.permission.SYSTEM_ALERT_WINDOW" in perms &&
                "android.permission.REQUEST_INSTALL_PACKAGES" in perms -> Finding(
                Section.MALWARE, Severity.MED,
                label,
                "Puede superponer ventanas e instalar otras apps. Úsala solo " +
                    "si confías en su origen.",
                pi.packageName
            )
            pi.activities.isNullOrEmpty() &&
                ("android.permission.RECORD_AUDIO" in perms ||
                    "android.permission.CAMERA" in perms) -> Finding(
                Section.MALWARE, Severity.LOW,
                label,
                "No tiene pantalla propia pero pide micrófono o cámara. " +
                    "Revisa si la instalaste tú.",
                pi.packageName
            )
            (info.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 -> Finding(
                Section.MALWARE, Severity.LOW,
                label,
                "Instalada en modo de depuración: normalmente solo pasa con " +
                    "apps que tú mismo compilaste.",
                pi.packageName
            )
            else -> null
        }
    }

    /**
     * Abre el desinstalador oficial de Android. Ninguna app puede borrar otra
     * en silencio (ni ESET ni Avast): el usuario confirma en el diálogo del
     * sistema, que aquí se abre con un solo toque.
     */
    fun uninstall(context: Context, packageName: String) {
        runCatching {
            val intent = android.content.Intent(
                android.content.Intent.ACTION_DELETE,
                android.net.Uri.parse("package:$packageName")
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    private fun scanApkFiles(context: Context): List<Finding> {
        val findings = mutableListOf<Finding>()
        val root = Environment.getExternalStorageDirectory()
        val apks = mutableListOf<File>()
        collectFiles(root, apks, 0, maxDepth = 5, onlyApk = true)

        val pm = context.packageManager
        var scanned = 0
        for (file in apks) {
            if (cancelled.get()) break
            scanned++
            _state.value = _state.value.copy(
                scannedFiles = scanned,
                phaseProgress = (scanned.toFloat() / apks.size).coerceIn(0f, 1f),
                currentFile = file.name
            )

            val pi = runCatching {
                pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_PERMISSIONS)
            }.getOrNull() ?: continue
            val perms = pi.requestedPermissions?.toSet() ?: continue
            val smsCount = perms.count { it in SMS_PERMS }

            if (smsCount >= 2) {
                findings += Finding(
                    Section.MALWARE, Severity.MED,
                    file.name,
                    "Este archivo, si se instala, pediría permisos para enviar y leer SMS. " +
                        "Revisa de dónde lo descargaste."
                )
            } else if ("android.permission.SYSTEM_ALERT_WINDOW" in perms &&
                "android.permission.REQUEST_INSTALL_PACKAGES" in perms
            ) {
                findings += Finding(
                    Section.MALWARE, Severity.LOW,
                    file.name,
                    "Este APK puede superponer ventanas e instalar otras apps. " +
                        "Revisa de dónde lo descargaste."
                )
            }
        }
        return findings
    }

    // --------------------------------------------------------- 2) basura

    private fun scanJunk(context: Context): List<JunkItem> {
        val items = mutableListOf<JunkItem>()
        var progress = 0f

        // Caché de la propia app (se puede borrar sin permisos).
        val cacheDirs = listOfNotNull(context.cacheDir, context.externalCacheDir)
        for (dir in cacheDirs) {
            if (cancelled.get()) break
            val bytes = dirSize(dir)
            if (bytes > 0) {
                items += JunkItem(dir.absolutePath, bytes, "Caché de EscudoWeb")
            }
            progress += 0.3f
            _state.value = _state.value.copy(phaseProgress = progress.coerceAtMost(1f))
        }

        if (cancelled.get()) return items

        // APKs viejos y temporales en el almacenamiento público.
        val root = Environment.getExternalStorageDirectory()
        if (!root.isDirectory) return items
        val files = mutableListOf<File>()
        collectFiles(root, files, 0, maxDepth = 4, onlyApk = false)

        val now = System.currentTimeMillis()
        val thirtyDays = 30L * 24 * 60 * 60 * 1000
        var scanned = 0
        for (file in files) {
            if (cancelled.get()) break
            scanned++
            if (scanned % 50 == 0) {
                _state.value = _state.value.copy(
                    phaseProgress = (0.3f + scanned.toFloat() / files.size * 0.7f)
                        .coerceAtMost(1f),
                    currentFile = file.name
                )
            }
            val name = file.name.lowercase()
            val isOldApk = name.endsWith(".apk") && now - file.lastModified() > thirtyDays
            val isTemp = name.endsWith(".tmp") || name.endsWith(".part") ||
                name.endsWith(".download") || name.endsWith(".crdownload") ||
                name.endsWith(".bak") || name.endsWith(".log")
            if ((isOldApk || isTemp) && file.length() > 0) {
                val label = if (isOldApk) "APK antiguo" else "Archivo temporal"
                items += JunkItem(file.absolutePath, file.length(), label)
            }
        }
        return items
    }

    // ----------------------------------------------------- 3) duplicados

    private fun scanDuplicates(): List<DupGroup> {
        val root = Environment.getExternalStorageDirectory()
        if (!root.isDirectory) return emptyList()

        // Agrupar por tamaño (rápido) sin leer todavía el contenido.
        val bySize = HashMap<Long, MutableList<File>>(4096)
        val files = mutableListOf<File>()
        collectFiles(root, files, 0, maxDepth = 8, onlyApk = false)

        var scanned = 0
        for (file in files) {
            if (cancelled.get()) return emptyList()
            scanned++
            if (scanned % 200 == 0) {
                _state.value = _state.value.copy(
                    scannedFiles = scanned,
                    phaseProgress = (scanned.toFloat() / files.size * 0.5f).coerceIn(0f, 0.5f),
                    currentFile = file.name
                )
            }
            val length = file.length()
            if (length < 10 * 1024) continue // ignorar <10 KB
            bySize.getOrPut(length) { mutableListOf() }.add(file)
        }

        // Solo los grupos con mismo tamaño pueden ser duplicados: leer hash.
        val candidates = bySize.filterValues { it.size > 1 }.values.flatten()
        val byHash = HashMap<String, MutableList<File>>(1024)
        var hashed = 0
        val totalToHash = candidates.size.coerceAtLeast(1)

        for (file in candidates) {
            if (cancelled.get()) return emptyList()
            hashed++
            if (hashed % 20 == 0) {
                _state.value = _state.value.copy(
                    phaseProgress = (0.5f + hashed.toFloat() / totalToHash * 0.5f)
                        .coerceIn(0f, 1f),
                    currentFile = file.name
                )
            }
            val hash = sha256Of(file) ?: continue
            byHash.getOrPut(hash) { mutableListOf() }.add(file)
        }

        return byHash.values
            .filter { it.size > 1 }
            .map { group ->
                DupGroup(
                    paths = group.map { it.absolutePath },
                    size = group.first().length()
                )
            }
            .sortedByDescending { it.size * (it.paths.size - 1) }
            .take(200)
    }

    // ----------------------------------------------------- 4) seguridad

    private fun scanSecurity(context: Context): List<Finding> {
        val findings = mutableListOf<Finding>()
        val resolver = context.contentResolver

        // Servicios de accesibilidad activos (vector clásico de spyware).
        runCatching {
            Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?.split(':')
                ?.filter { it.isNotBlank() }
                ?.forEach { component ->
                    findings += Finding(
                        Section.SECURITY, Severity.MED,
                        "Accesibilidad activo: ${component.substringBefore('/')}",
                        "Un servicio de accesibilidad puede leer lo que ocurre en pantalla. " +
                            "Actívalo solo si confías en esa app."
                    )
                }
        }

        // Notificaciones (pueden leer tus códigos de 2FA).
        runCatching {
            Settings.Secure.getString(resolver, "enabled_notification_listeners")
                ?.split(':')
                ?.filter { it.isNotBlank() }
                ?.forEach { component ->
                    findings += Finding(
                        Section.SECURITY, Severity.MED,
                        "Lector de notificaciones: ${component.substringBefore('/')}",
                        "Puede ver todas tus notificaciones, incluidos códigos de verificación."
                    )
                }
        }

        // Apps instaladas fuera de Play Store.
        val pm = context.packageManager
        val sideloaded = runCatching {
            pm.getInstalledPackages(0).filter { pi ->
                if ((pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0) {
                    return@filter false
                }
                val installer = if (android.os.Build.VERSION.SDK_INT >= 30) {
                    runCatching { pm.getInstallSourceInfo(pi.packageName).installingPackageName }
                        .getOrNull()
                } else {
                    @Suppress("DEPRECATION")
                    runCatching { pm.getInstallerPackageName(pi.packageName) }.getOrNull()
                }
                installer != "com.android.vending"
            }
        }.getOrDefault(emptyList())

        if (sideloaded.isNotEmpty()) {
            val names = sideloaded.take(8).joinToString(", ") {
                runCatching { it.applicationInfo?.loadLabel(pm)?.toString() ?: it.packageName }
                    .getOrDefault(it.packageName)
            }
            findings += Finding(
                Section.SECURITY, Severity.INFO,
                "${sideloaded.size} apps instaladas sin Play Store",
                names + if (sideloaded.size > 8) "…" else ""
            )
        }

        // Estado del escudo DNS.
        if (com.andymatt1.escudoweb.vpn.DnsVpnService.isRunning.value) {
            findings += Finding(
                Section.SECURITY, Severity.OK,
                "Protección DNS activa",
                "Dominios de phishing y malware bloqueados en tiempo real."
            )
        } else {
            findings += Finding(
                Section.SECURITY, Severity.INFO,
                "Escudo DNS apagado",
                "Actívalo en la pestaña Escudo para bloquear dominios maliciosos."
            )
        }

        if (findings.none { it.severity == Severity.MED || it.severity == Severity.HIGH }) {
            findings.add(
                0, Finding(
                    Section.SECURITY, Severity.OK,
                    "Sin permisos peligrosos activos",
                    "No hay lectores de notificaciones ni servicios de accesibilidad sospechosos."
                )
            )
        }
        return findings
    }

    // ------------------------------------------------------- limpieza

    fun cleanJunk(context: Context) {
        val items = _state.value.junkItems
        if (items.isEmpty()) return
        scope.launch {
            var freed = 0L
            for (item in items) {
                runCatching {
                    val file = File(item.path)
                    if (file.isDirectory) {
                        freed += dirSize(file)
                        file.deleteRecursively()
                    } else if (file.exists()) {
                        freed += file.length()
                        file.delete()
                    }
                }
            }
            // Refrescar el índice de medios para que desaparezcan de Galería/Archivos.
            runCatching {
                android.media.MediaScannerConnection.scanFile(
                    context, items.map { it.path }.toTypedArray(), null, null
                )
            }
            _state.value = _state.value.copy(
                junkItems = emptyList(),
                findings = _state.value.findings + Finding(
                    Section.JUNK, Severity.OK,
                    "Basura eliminada",
                    "Se liberaron ${freed / (1024 * 1024)} MB."
                )
            )
        }
    }

    fun deleteDupeCopies(group: DupGroup) {
        if (group.paths.size < 2) return
        val context = appContext ?: return
        scope.launch {
            // Se conserva el primer archivo; se borran el resto.
            for (path in group.paths.drop(1)) {
                runCatching {
                    val file = File(path)
                    if (file.exists()) file.delete()
                }
            }
            // Refrescar el índice para que desaparezcan de Galería/Archivos.
            runCatching {
                android.media.MediaScannerConnection.scanFile(
                    context, group.paths.drop(1).toTypedArray(), null, null
                )
            }
            _state.value = _state.value.copy(
                dupeGroups = _state.value.dupeGroups - group
            )
        }
    }

    /** Borra todas las copias duplicadas de una sola vez (un botón). */
    fun deleteAllDupes() {
        val groups = _state.value.dupeGroups
        if (groups.isEmpty()) return
        val context = appContext ?: return
        val total = groups.sumOf { it.size * (it.paths.size - 1) }
        scope.launch {
            val paths = mutableListOf<String>()
            for (group in groups) {
                if (cancelled.get()) break
                for (path in group.paths.drop(1)) {
                    runCatching {
                        val file = File(path)
                        if (file.exists()) {
                            paths += path
                            file.delete()
                        }
                    }
                }
            }
            runCatching {
                android.media.MediaScannerConnection.scanFile(
                    context, paths.toTypedArray(), null, null
                )
            }
            _state.value = _state.value.copy(
                dupeGroups = emptyList(),
                findings = _state.value.findings + Finding(
                    Section.DUPES, Severity.OK,
                    "Duplicados eliminados",
                    "Se liberaron ${total / (1024 * 1024)} MB en un solo paso."
                )
            )
        }
    }

    // --------------------------------------------------------- utilidades

    private fun collectFiles(
        dir: File,
        out: MutableList<File>,
        depth: Int,
        maxDepth: Int,
        onlyApk: Boolean
    ) {
        if (depth > maxDepth || cancelled.get()) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (cancelled.get()) return
            val name = child.name
            if (name.startsWith(".")) continue // ocultos: .thumbnails, .nomedia…
            if (child.isDirectory) {
                if (name.equals("Android", ignoreCase = true)) continue // datos de otras apps
                collectFiles(child, out, depth + 1, maxDepth, onlyApk)
            } else if (child.isFile) {
                if (onlyApk) {
                    if (name.lowercase().endsWith(".apk")) out.add(child)
                } else {
                    out.add(child)
                }
            }
        }
    }

    private fun dirSize(dir: File): Long {
        var total = 0L
        dir.walkBottomUp().forEach { file ->
            if (file.isFile) total += file.length()
        }
        return total
    }

    private fun sha256Of(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()
}
