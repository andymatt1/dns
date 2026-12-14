package com.andymatt1.escudoweb.license

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import com.andymatt1.escudoweb.LicenseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private lateinit var prefs: SharedPreferences

    private val _activated = MutableStateFlow(false)
    val activated: StateFlow<Boolean> = _activated.asStateFlow()

    private val _code = MutableStateFlow("")
    val code: StateFlow<String> = _code.asStateFlow()

    private val _devices = MutableStateFlow(0)
    val devices: StateFlow<Int> = _devices.asStateFlow()

    private val _maxDevices = MutableStateFlow(2)
    val maxDevices: StateFlow<Int> = _maxDevices.asStateFlow()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _activated.value = prefs.getBoolean("activated", false)
        _code.value = prefs.getString("code", "") ?: ""
        _devices.value = prefs.getInt("devices", 0)
        _maxDevices.value = prefs.getInt("max", 2)
    }

    fun isActivated(): Boolean {
        if (!::prefs.isInitialized) return false
        return _activated.value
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
    }
}
