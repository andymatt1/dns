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

    /**
     * Fuentes públicas. Se combinan formatos:
     *  - hosts (dominio a dominio)
     *  - AdGuard DNS / EasyList / EasyPrivacy (reglas ||dominio^ que el
     *    parser convierte en dominios: cubren banners, pop-ups, iframes,
     *    videobanners y rastreo moderno que las listas simples no traen).
     */
    private val SOURCES = listOf(
        // ---- base: dominios de anuncios ----
        "https://adaway.org/hosts.txt",
        "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
        "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt",
        // ---- agresivo: anuncios modernos (banners, popups, iframes) ----
        "https://easylist.to/easylist/easylist.txt",
        // ---- rastreo, analíticas y telemetría ----
        "https://easylist.to/easylist/easyprivacy.txt",
        // ---- servidores de publicidad (Peter Lowe) ----
        "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=1&mimetype=plaintext",
        // ---- otro bloque de servidores de anuncios ----
        "https://someonewhocares.org/hosts/zero/hosts",
        // ---- malware y estafas ----
        "https://urlhaus.abuse.ch/downloads/hostfile/",
        "https://raw.githubusercontent.com/mitchellkrogza/Phishing.Database/master/phishing-domains-ACTIVE.txt"
    )

    /** Las listas se refrescan cada 6 horas (y al encender el escudo). */
    private const val UPDATE_INTERVAL_MS = 6L * 60 * 60 * 1000

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile
    private var domains: Set<String> = emptySet()

    @Volatile
    private var loaded = false

    private val lock = Any()

    /**
     * Versión del formato de la lista guardada. Si cambia (parser corregido),
     * la lista descargada por una versión anterior se re-descarga sola.
     */
    private const val LIST_SCHEMA = 2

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

        // El formato del parser cambió (1.6.2): la lista guardada por una
        // versión vieja puede traer dominios de más (p. ej. youtube.com
        // extraído de una regla con ruta) → se re-descarga de inmediato.
        val schemaOutdated = StatsStore.listSchema() != LIST_SCHEMA
        if (schemaOutdated) StatsStore.setListSchema(LIST_SCHEMA)

        // Si tiene más de 6 h o el formato cambió, actualizar en segundo
        // plano (si está permitido).
        if (schemaOutdated || (StatsStore.autoUpdateLists() &&
                System.currentTimeMillis() - StatsStore.lastListUpdate() > UPDATE_INTERVAL_MS)
        ) {
            val appContext = context.applicationContext
            scope.launch {
                runCatching { updateNow(appContext) }
            }
        }
    }

    /**
     * Actualiza las listas en segundo plano si tienen más de [minAgeMs].
     * Se llama cada vez que el usuario enciende el escudo (con una edad
     * mínima corta para no saturar la red si se conmuta mucho).
     */
    fun refreshIfStale(context: Context, minAgeMs: Long = UPDATE_INTERVAL_MS) {
        if (!StatsStore.autoUpdateLists()) return
        val age = System.currentTimeMillis() - StatsStore.lastListUpdate()
        if (age <= minAgeMs) return

        val app = context.applicationContext
        scope.launch {
            runCatching { updateNow(app) }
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
     *
     * Bloqueo agresivo: además de las listas, se bloquean por patrones los
     * subdominios típicos de anuncios modernos (banners, pop-ups, píxeles,
     * redes de publicidad y telemetría), aunque las listas aún no los traigan.
     */
    fun isBlocked(domain: String): Boolean {
        val d = domain.lowercase().trim('.')
        if (d.isEmpty()) return false

        // 0) Servicios de streaming/pago: jamás se tocan. Sus dominios son
        //    necesarios para abrir la app (API, DRM, inicio de sesión) y su
        //    publicidad va dentro del vídeo, así que no se pierde nada.
        var probe = d
        while (true) {
            if (PROTECTED_SERVICES.contains(probe)) return false
            val dot = probe.indexOf('.')
            if (dot < 0) break
            probe = probe.substring(dot + 1)
        }

        var candidate = d

        // 0b) YouTube: endpoints de publicidad/estadísticas de la app
        //     (máximo esfuerzo DNS: lo que SÍ se puede cortar sin romper
        //     el vídeo, porque el resto viene de youtube.com directo).
        if (YOUTUBE_AD_HOSTS.contains(d)) return true
        while (true) {
            if (StatsStore.isWhitelisted(candidate)) return false
            val dot = candidate.indexOf('.')
            if (dot < 0) break
            candidate = candidate.substring(dot + 1)
        }

        // 1) Listas descargadas (con emparejamiento por sufijo: sub.ads.x.com
        //    se bloquea si "x.com" o "ads.x.com" está en la lista).
        //    Red de seguridad: un dominio esencial nunca se bloquea entero,
        //    aunque alguna lista lo traiga por error.
        val set = domains
        candidate = d
        while (true) {
            if (set.contains(candidate) && !ESSENTIAL_DOMAINS.contains(candidate)) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) break
            candidate = candidate.substring(dot + 1)
        }

        // 2) Heurística agresiva: etiquetas propias de publicidad y rastreo.
        for (label in d.split('.')) {
            if (AGGRESSIVE_LABELS.contains(label)) return true
        }
        return false
    }

    /**
     * Servicios de streaming y música de pago que NUNCA se bloquean, ni
     * por listas ni por etiquetas agresivas. Si sus APIs, DRM o inicio de
     * sesión fallan, la app dice "sin conexión" (p. ej. HBO/Max). Su
     * publicidad va dentro del vídeo: por DNS no se podía quitar de todas
     * formas, así que no se pierde bloqueo alguno.
     */
    private val PROTECTED_SERVICES = setOf(
        // HBO / Max (telegraph.prd.api, matrix.hbo.com, events…)
        "hbo.com", "hbomax.com", "hbonow.com", "hbogo.com", "max.com",
        "discomax.com", "warnermedia.com",
        // Otros streaming y música de pago
        "netflix.com", "disney.com", "disneyplus.com", "hulu.com",
        "paramountplus.com", "cbs.com", "primevideo.com", "appletv.com",
        "spotify.com", "twitch.tv", "crunchyroll.com", "dazn.com",
        "peacocktv.com", "plex.tv"
    )

    /**
     * Hosts de publicidad/estadísticas de la app de YouTube: son dominios
     * propios de anuncios (no sirven para ver vídeos), así que se cortan
     * sin romper el reproductor. Lo demás (anuncios en el feed o dentro
     * del vídeo) viene de youtube.com/googlevideo.com directo: por DNS no
     * se puede distinguir de un vídeo normal.
     */
    private val YOUTUBE_AD_HOSTS = setOf(
        "s.youtube.com", "s2.youtube.com", "pagead.youtube.com",
        "ad.youtube.com", "ads.youtube.com", "adserver.youtube.com",
        "adservice.youtube.com", "metrics.youtube.com", "analytics.youtube.com"
    )

    /**
     * Dominios esenciales que jamás se bloquean enteros (servicios,
     * actualizaciones y licencias de la app). Sus subdominios de anuncios
     * (ads.youtube.com, analytics.facebook.com…) sí se siguen bloqueando.
     */
    private val ESSENTIAL_DOMAINS = setOf(
        // Infraestructura de la app (actualizaciones + licencias)
        "github.com", "githubusercontent.com", "github.io", "supabase.co",
        // Google / YouTube
        "google.com", "googleapis.com", "gstatic.com", "googleusercontent.com",
        "youtube.com", "googlevideo.com", "ytimg.com", "ggpht.com",
        "scholar.google.com",
        // Redes sociales principales
        "facebook.com", "instagram.com", "whatsapp.com", "twitter.com", "x.com",
        "tiktok.com", "telegram.org",
        // Compras, sistemas y navegadores
        "amazon.com", "microsoft.com", "apple.com", "icloud.com",
        "cloudflare.com", "wikipedia.org", "mozilla.org", "netflix.com",
        "adobe.com"
    )

    /**
     * Etiquetas de subdominio que siempre indican anuncio/rastreo moderno
     * (banners, pop-ups, píxeles, redes de anuncios y telemetría).
     */
    private val AGGRESSIVE_LABELS = setOf(
        // publicidad genérica
        "ads", "ad", "adserver", "adservers", "adtech", "adservice", "adservices",
        "advert", "adverts", "advertising", "adclick", "adexchange",
        // banners y ventanas emergentes
        "banner", "banners", "bannerads", "popup", "popups", "popunder", "popunders",
        // anuncios patrocinados y afiliados (contenido patrocinado, enlaces
        // de afiliado y secciones de "sponsor" dentro de páginas y apps)
        "sponsor", "sponsors", "sponsored", "sponsorize", "patrocinado",
        "affiliate", "affiliates", "affiliation", "adpartner", "partnerads",
        "paid", "promo", "promos", "promoted",
        // rastreo y medición
        "track", "tracker", "tracking", "trackers", "analytics", "telemetry",
        "metrics", "pixel", "pixels", "beacon", "remarketing", "conversion",
        // redes de publicidad conocidas (cubren subdominios que no están en hosts)
        "doubleclick", "googlesyndication", "googleadservices", "googlesyndicationssyndication",
        "adnxs", "pubmatic", "rubicon", "criteo", "taboola", "outbrain",
        "openx", "casalemedia", "zedo", "moatads", "serving-sys", "adform",
        "pagead", "adservice", "amazon-adsystem", "smartadserver"
    )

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
        // Basura de listas: rutas, comodines, reglas cosméticas (##), etc.
        if (d.isEmpty() || !d.contains('.') || d.contains('/') || d.contains('*') ||
            d.contains(':') || d.contains('#') || d.contains('^') || d.contains('$') ||
            d.contains('|') || d.contains(' ') || d.length > 253
        ) return
        // Excluir dominios locales y basura de comentarios pegados.
        if (d == "localhost" || d.endsWith(".localhost") || d.endsWith(".local")) return
        out.add(d)
    }
}
