package com.andymatt1.escudoweb.license

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import com.andymatt1.escudoweb.LicenseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Activación de licencias contra Supabase.
 *
 * - Un código admite como máximo N dispositivos (controlado en el servidor).
 * - Una vez activado, el teléfono queda registrado y la app funciona
 *   sin internet a partir de ese momento.
 * - La validación ocurre en la función `activate_license` de PostgreSQL:
 *   el cliente solo envía código + ID de dispositivo.
 */
object LicenseManager {

    sealed class ActivationResult {
        data class Success(val devices: Int, val max: Int, val already: Boolean) :
            ActivationResult()

        data class Error(val message: String) : ActivationResult()
    }

    private const val PREFS = "escudoweb_license"

    /** Duración de la prueba gratuita para usuarios nuevos: 1 hora. */
    const val TRIAL_MS = 60L * 60L * 1000L

    private lateinit var prefs: SharedPreferences
    private var appContext: Context? = null

    private val _activated = MutableStateFlow(false)
    val activated: StateFlow<Boolean> = _activated.asStateFlow()

    private val _code = MutableStateFlow("")
    val code: StateFlow<String> = _code.asStateFlow()

    private val _devices = MutableStateFlow(0)
    val devices: StateFlow<Int> = _devices.asStateFlow()

    private val _maxDevices = MutableStateFlow(2)
    val maxDevices: StateFlow<Int> = _maxDevices.asStateFlow()

    // ---- Prueba gratis de 1 hora ----
    private val _trialEndsAt = MutableStateFlow(0L)
    /** Momento exacto (epoch ms) en que termina la prueba. */
    val trialEndsAt: StateFlow<Long> = _trialEndsAt.asStateFlow()

    private val _trialRemaining = MutableStateFlow(0L)
    /** Milisegundos restantes de prueba (0 = agotada o ya licenciado). */
    val trialRemaining: StateFlow<Long> = _trialRemaining.asStateFlow()

    private val _trialActive = MutableStateFlow(false)
    val trialActive: StateFlow<Boolean> = _trialActive.asStateFlow()

    private val _trialExpired = MutableStateFlow(false)
    val trialExpired: StateFlow<Boolean> = _trialExpired.asStateFlow()

    private val tickerScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var official = true

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        val app = context.applicationContext
        appContext = app
        // APK modificada o re-firmada por otro: no se da acceso.
        official = runCatching {
            com.andymatt1.escudoweb.security.SecurityCheck.isOfficial(app)
        }.getOrDefault(true)
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _activated.value = prefs.getBoolean("activated", false)
        _code.value = prefs.getString("code", "") ?: ""
        _devices.value = prefs.getInt("devices", 0)
        _maxDevices.value = prefs.getInt("max", 2)

        // La prueba empieza en el primer arranque de la app, y solo una vez
        // por dispositivo: el registro sobrevive a "borrar datos" y a
        // reinstalar (ver TrialRegistry).
        var start = prefs.getLong("trial_start", 0L)
        if (start == 0L) {
            if (TrialRegistry.usedLocally(app)) {
                // Este dispositivo ya consumió su prueba gratis: sin otra.
                prefs.edit().putBoolean("trial_registered", true).apply()
                start = 0L
            } else {
                start = System.currentTimeMillis()
                prefs.edit()
                    .putLong("trial_start", start)
                    .putBoolean("trial_registered", true)
                    .apply()
                TrialRegistry.markUsed(app)
                confirmTrialWithServer(app)
            }
        }
        _trialEndsAt.value = if (start > 0L) start + TRIAL_MS else 0L
        refreshTrial()
        startTicker()
    }

    /**
     * Confirma el registro de la prueba en Supabase (best effort).
     *
     * Si el servidor ya tenía este dispositivo (otra instalación previa),
     * se corta la prueba que acaba de arrancar.
     */
    private fun confirmTrialWithServer(context: Context) {
        tickerScope.launch {
            val alreadyUsed = runCatching {
                TrialRegistry.confirm(context)
            }.getOrNull()

            if (alreadyUsed == true) {
                prefs.edit().remove("trial_start").apply()
                _trialEndsAt.value = 0L
                refreshTrial()
            }
        }
    }

    /** Recalcula el estado de la prueba a partir del reloj del sistema. */
    private fun refreshTrial() {
        if (_activated.value) {
            _trialRemaining.value = 0L
            _trialActive.value = false
            _trialExpired.value = false
            return
        }
        val remaining = (_trialEndsAt.value - System.currentTimeMillis()).coerceAtLeast(0L)
        val wasActive = _trialActive.value
        _trialRemaining.value = remaining
        _trialActive.value = remaining > 0L
        _trialExpired.value = remaining <= 0L

        // Aviso de que la prueba está por terminar (una sola vez, a los
        // últimos 5 minutos) para que dé tiempo a escribir por Telegram.
        if (remaining in 1L..(5 * 60 * 1000L) &&
            !prefs.getBoolean("trial_warned5", false)
        ) {
            prefs.edit().putBoolean("trial_warned5", true).apply()
            appContext?.let { ctx ->
                runCatching {
                    com.andymatt1.escudoweb.vpn.ShieldNotification
                        .notifyTrialEnding(ctx, remaining)
                }
            }
        }

        // Si la prueba termina mientras el escudo está encendido, se apaga.
        if (wasActive && remaining <= 0L) {
            appContext?.let { ctx ->
                runCatching {
                    com.andymatt1.escudoweb.vpn.DnsVpnService.stop(ctx)
                }
            }
        }
    }

    private fun startTicker() {
        tickerScope.launch {
            while (true) {
                kotlinx.coroutines.delay(1000L)
                if (!::prefs.isInitialized) continue
                refreshTrial()
            }
        }
    }

    /** Licencia premium real (código activado). */
    fun isActivated(): Boolean {
        if (!::prefs.isInitialized) return false
        return _activated.value
    }

    /** Acceso total: licencia premium O prueba gratis vigente. */
    fun hasAccess(): Boolean {
        if (!::prefs.isInitialized) return false
        if (!official) return false // APK manipulada: sin acceso
        return _activated.value || _trialRemaining.value > 0L
    }

    /** false = la APK fue modificada o re-firmada con otra clave. */
    fun isOfficialBuild(): Boolean = official

    /** Forma el contador visible, p. ej. "59:42" o "1:00:00". */
    fun formatRemaining(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0) "%d:%02d:%02d".format(h, m, s)
        else "%02d:%02d".format(m, s)
    }

    /** ID estable del dispositivo (con la firma de la app: no sirve copiarlo entre apps). */
    fun deviceId(context: Context): String =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: "unknown-device"

    /** Intenta activar el código en este dispositivo. */
    suspend fun activate(context: Context, rawCode: String): ActivationResult =
        withContext(Dispatchers.IO) {
            init(context)
            val normalized = rawCode.trim().uppercase().replace(Regex("\\s+"), "")
            if (normalized.length < 6) {
                return@withContext ActivationResult.Error("Escribe el código completo.")
            }

            val body = JSONObject()
                .put("p_code", normalized)
                .put("p_device_id", deviceId(context))
                .toString()

            val request = Request.Builder()
                .url("${LicenseConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/rpc/activate_license")
                .header("apikey", LicenseConfig.SUPABASE_ANON_KEY)
                .header("Content-Type", "application/json")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()

                    if (!response.isSuccessful) {
                        return@withContext if (text.contains("activate_license")) {
                            ActivationResult.Error(
                                "Servicio de activación no configurado. Contacta al vendedor."
                            )
                        } else {
                            ActivationResult.Error("Error del servidor (${response.code}).")
                        }
                    }

                    val json = runCatching { JSONObject(text) }.getOrNull()
                        ?: return@withContext ActivationResult.Error("Respuesta inválida.")

                    if (json.optBoolean("ok", false)) {
                        val devices = json.optInt("devices", 1)
                        val max = json.optInt("max", 2)
                        persist(normalized, devices, max)
                        ActivationResult.Success(devices, max, json.optBoolean("already", false))
                    } else {
                        ActivationResult.Error(
                            json.optString("error", "No se pudo activar el código.")
                        )
                    }
                }
            } catch (_: IOException) {
                ActivationResult.Error("Sin conexión a internet. Intenta de nuevo.")
            } catch (_: Exception) {
                ActivationResult.Error("Error inesperado. Intenta de nuevo.")
            }
        }

    /**
     * Re-valida la licencia contra Supabase en cada arranque de la app.
     *
     * - Sin internet → se conserva la licencia local (no se penaliza).
     * - El servidor dice que el código no existe o fue revocado →
     *   se quita el premium de este teléfono al instante.
     */
    suspend fun revalidate(context: Context) = withContext(Dispatchers.IO) {
        init(context)
        if (!official || !_activated.value) return@withContext
        val code = _code.value
        if (code.isBlank()) return@withContext

        val body = JSONObject()
            .put("p_code", code)
            .put("p_device_id", deviceId(context))
            .toString()

        val request = Request.Builder()
            .url("${LicenseConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/rpc/activate_license")
            .header("apikey", LicenseConfig.SUPABASE_ANON_KEY)
            .header("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                // Error del servidor (500, mantenimiento…): no tocar nada.
                if (!response.isSuccessful) return@withContext
                val json = runCatching {
                    JSONObject(response.body?.string().orEmpty())
                }.getOrNull() ?: return@withContext

                if (json.optBoolean("ok", false)) {
                    val devices = json.optInt("devices", _devices.value)
                    val max = json.optInt("max", _maxDevices.value)
                    _devices.value = devices
                    _maxDevices.value = max
                    prefs.edit().putInt("devices", devices).putInt("max", max).apply()
                } else {
                    // Revocada, inexistente o agotada: quitar el acceso aquí.
                    deactivate()
                }
            }
        } catch (_: IOException) {
            // Sin internet: la licencia local sigue siendo válida.
        } catch (_: Exception) {
            // Nunca castigar por un error inesperado.
        }
    }

    private fun deactivate() {
        _activated.value = false
        _code.value = ""
        _devices.value = 0
        _maxDevices.value = 2
        prefs.edit()
            .putBoolean("activated", false)
            .remove("code")
            .remove("devices")
            .remove("max")
            .apply()
        refreshTrial()
    }

    private fun persist(code: String, devices: Int, max: Int) {
        _activated.value = true
        _code.value = code
        _devices.value = devices
        _maxDevices.value = max
        prefs.edit()
            .putBoolean("activated", true)
            .putString("code", code)
            .putInt("devices", devices)
            .putInt("max", max)
            .apply()
        // Con licencia la prueba deja de contar.
        refreshTrial()
    }
}
