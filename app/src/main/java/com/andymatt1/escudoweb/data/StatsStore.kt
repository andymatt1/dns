package com.andymatt1.escudoweb.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Estadísticas de bloqueo (total, dominios recientes) y lista blanca de
 * dominios permitidos. Se comparte entre el servicio VPN y la interfaz.
 */
object StatsStore {

    data class BlockedEntry(val domain: String, val timestamp: Long)

    private const val PREFS = "escudoweb_stats"
    private const val MAX_RECENT = 60

    private lateinit var prefs: SharedPreferences

    private val _blockedTotal = MutableStateFlow(0)
    val blockedTotal: StateFlow<Int> = _blockedTotal.asStateFlow()

    private val _recent = MutableStateFlow<List<BlockedEntry>>(emptyList())
    val recent: StateFlow<List<BlockedEntry>> = _recent.asStateFlow()

    private val _whitelist = MutableStateFlow<Set<String>>(emptySet())
    val whitelist: StateFlow<Set<String>> = _whitelist.asStateFlow()

    private val _autoUpdate = MutableStateFlow(true)
    val autoUpdate: StateFlow<Boolean> = _autoUpdate.asStateFlow()

    @Volatile
    private var whitelistSet: Set<String> = emptySet()

    @Volatile
    private var dirtyRecent = false

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        _blockedTotal.value = prefs.getInt("blocked_total", 0)

        val stored = prefs.getString("recent", null)
        if (!stored.isNullOrBlank()) {
            _recent.value = stored.split("\n").mapNotNull { line ->
                val parts = line.split("|", limit = 2)
                if (parts.size == 2) {
                    BlockedEntry(parts[0], parts[1].toLongOrNull() ?: 0L)
                } else null
            }
        }

        whitelistSet = prefs.getStringSet("whitelist", emptySet())?.toSet() ?: emptySet()
        _whitelist.value = whitelistSet
        _autoUpdate.value = prefs.getBoolean("auto_update_lists", true)
    }

    /** La VPN llama a esto desde su hilo de red por cada anuncio bloqueado. */
    fun recordBlocked(domain: String) {
        _blockedTotal.value += 1
        _recent.value = (listOf(BlockedEntry(domain, System.currentTimeMillis())) + _recent.value)
            .take(MAX_RECENT)

        // Persistir de forma barata: el total en cada bloqueo (apply es asíncrono)
        // y la lista reciente solo cuando hay novedades acumuladas.
        prefs.edit().putInt("blocked_total", _blockedTotal.value).apply()
        if (!dirtyRecent) {
            dirtyRecent = true
            // Se guardará en el siguiente bloqueo o al consultar la UI.
        }
    }

    /** Guarda la lista reciente pendiente (llamar desde la UI o al pausar). */
    fun flushRecent() {
        if (!dirtyRecent || !::prefs.isInitialized) return
        dirtyRecent = false
        val encoded = _recent.value.joinToString("\n") { "${it.domain}|${it.timestamp}" }
        prefs.edit().putString("recent", encoded).apply()
    }

    fun isWhitelisted(domain: String): Boolean = whitelistSet.contains(domain)

    fun addWhitelist(domain: String) {
        val normalized = domain.trim().lowercase().trim('.')
        if (normalized.isEmpty() || !normalized.contains('.')) return
        whitelistSet = whitelistSet + normalized
        _whitelist.value = whitelistSet
        prefs.edit().putStringSet("whitelist", whitelistSet).apply()
    }

    fun removeWhitelist(domain: String) {
        whitelistSet = whitelistSet - domain
        _whitelist.value = whitelistSet
        prefs.edit().putStringSet("whitelist", whitelistSet).apply()
    }

    fun resetCounter() {
        _blockedTotal.value = 0
        prefs.edit().putInt("blocked_total", 0).apply()
    }

    fun lastListUpdate(): Long = prefs.getLong("last_list_update", 0L)

    fun setLastListUpdate(time: Long) {
        prefs.edit().putLong("last_list_update", time).apply()
    }

    /** Total de bloqueos al último informe semanal (base para el delta). */
    fun weeklyBaseline(): Int = prefs.getInt("weekly_baseline", 0)

    fun setWeeklyBaseline(value: Int) {
        prefs.edit().putInt("weekly_baseline", value).apply()
    }

    /** Versión del formato de la lista guardada (ver BlocklistManager). */
    fun listSchema(): Int = prefs.getInt("list_schema", 1)

    fun setListSchema(value: Int) {
        prefs.edit().putInt("list_schema", value).apply()
    }

    fun autoUpdateLists(): Boolean = prefs.getBoolean("auto_update_lists", true)

    fun setAutoUpdateLists(enabled: Boolean) {
        _autoUpdate.value = enabled
        prefs.edit().putBoolean("auto_update_lists", enabled).apply()
    }
}
