package com.andymatt1.escudoweb.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Listas de dominios bloqueados (formato hosts y formato AdGuard DNS).
 * Se descargan de fuentes públicas, se fusionan con una lista incluida en la
 * app y se guardan en disco. La VPN consultas [isBlocked] en cada consulta DNS.
 */
object BlocklistManager {

    data class State(
        val size: Int = 0,
        val lastUpdate: Long = 0L,
        val updating: Boolean = false,
        val error: String? = null
    )

    /** Fuentes públicas compatibles con filtrado DNS. */
    private val SOURCES = listOf(
        "https://adaway.org/hosts.txt",
        "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
        "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt",
        // Phishing y malware: dominios de estafas activas (protección extra).
        "https://raw.githubusercontent.com/mitchellkrogza/Phishing.Database/master/phishing-domains-ACTIVE.txt"
    )

    private const val UPDATE_INTERVAL_MS = 24L * 60 * 60 * 1000 // 24 horas

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile
    private var domains: Set<String> = emptySet()

    @Volatile
    private var loaded = false

    private val lock = Any()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    /** Carga la lista en memoria (una sola vez) y actualiza si está vieja. */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val app = context.applicationContext
            val file = File(app.filesDir, "blocklist.txt")
            val base = if (file.exists()) {
                runCatching { parse(file.readText()) }.getOrDefault(emptySet())
            } else {
                emptySet()
            }
            val builtin = runCatching {
                app.assets.open("builtin-blocklist.txt").bufferedReader().use { parse(it.readText()) }
            }.getOrDefault(emptySet())

            domains = base + builtin
            loaded = true
            _state.value = _state.value.copy(
                size = domains.size,
                lastUpdate = StatsStore.lastListUpdate()
            )
        }

        // Si tiene más de 24 h, actualizar en segundo plano (si está permitido).
        if (StatsStore.autoUpdateLists() &&
            System.currentTimeMillis() - StatsStore.lastListUpdate() > UPDATE_INTERVAL_MS
        ) {
            val appContext = context.applicationContext
            scope.launch {
                runCatching { updateNow(appContext) }
            }
        }
    }

    /** Descarga todas las fuentes, las fusiona y guarda el resultado. */
    suspend fun updateNow(context: Context): Unit = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (_state.value.updating) return@withContext
        }
        _state.value = _state.value.copy(updating = true, error = null)

        val merged = HashSet<String>(domains)
        var successes = 0

        for (url in SOURCES) {
            try {
                val request = Request.Builder().url(url).header("User-Agent", "EscudoWeb/1.0").build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string() ?: return@use
                    merged += parse(body)
                    successes++
                }
            } catch (_: Exception) {
                // Se intenta con la siguiente fuente.
            }
        }

        if (successes == 0) {
            _state.value = _state.value.copy(
                updating = false,
                error = "No se pudo descargar ninguna lista. Se mantiene la actual."
            )
            return@withContext
        }

        val app = context.applicationContext
        val file = File(app.filesDir, "blocklist.txt")
        runCatching { file.writeText(merged.joinToString("\n")) }

        domains = merged
        val now = System.currentTimeMillis()
        StatsStore.setLastListUpdate(now)
        _state.value = State(size = merged.size, lastUpdate = now, updating = false, error = null)
    }

    /**
     * ¿Debe bloquearse este dominio? Gana la lista blanca en cualquier nivel
     * del dominio (ej. "ejemplo.com" permite sub.ejemplo.com).
     */
    fun isBlocked(domain: String): Boolean {
        val d = domain.lowercase().trim('.')
        if (d.isEmpty()) return false

        var candidate = d
        while (true) {
            if (StatsStore.isWhitelisted(candidate)) return false
            val dot = candidate.indexOf('.')
            if (dot < 0) break
            candidate = candidate.substring(dot + 1)
        }

        val set = domains
        candidate = d
        while (true) {
            if (set.contains(candidate)) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) return false
            candidate = candidate.substring(dot + 1)
        }
    }

    /** Convierte texto de listas (hosts / AdGuard DNS) en dominios normalizados. */
    fun parse(text: String): Set<String> {
        val out = HashSet<String>(4096)
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line[0] == '#' || line[0] == '!' || line[0] == '[') continue

            when {
                // Formato AdGuard DNS: ||dominio^
                line.startsWith("||") -> {
                    val end = line.indexOfAny(charArrayOf('^', '$', '/', ' ', '\t'))
                    val domain = if (end > 2) line.substring(2, end) else line.substring(2)
                    addDomain(out, domain)
                }

                // Excepciones de AdGuard: se ignoran (la lista blanca cubre eso).
                line.startsWith("@@") -> Unit

                else -> {
                    val parts = line.split(' ', '\t').filter { it.isNotEmpty() }
                    when {
                        // Formato hosts: 0.0.0.0 dominio [dominio2 …]
                        parts.size >= 2 && parts[0].firstOrNull()?.isDigit() == true -> {
                            for (i in 1 until parts.size) addDomain(out, parts[i])
                        }
                        // Dominio suelto
                        parts.size == 1 -> addDomain(out, parts[0])
                    }
                }
            }
        }
        return out
    }

    private fun addDomain(out: MutableSet<String>, raw: String) {
        var d = raw.lowercase().trim().trimEnd('.')
        if (d.startsWith("*.")) d = d.substring(2)
        if (d.isEmpty() || !d.contains('.') || d.contains('/') || d.contains('*') ||
            d.contains(':') || d.length > 253
        ) return
        // Excluir dominios locales y basura de comentarios pegados.
        if (d == "localhost" || d.endsWith(".localhost") || d.endsWith(".local")) return
        out.add(d)
    }
}
