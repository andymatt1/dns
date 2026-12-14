package com.andymatt1.escudoweb.license

import android.content.Context
import android.os.Environment
import android.provider.Settings
import com.andymatt1.escudoweb.LicenseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Registro del dispositivo para la prueba gratis (anti-duplicado).
 *
 * Tres capas, de más a menos fuerte:
 *
 *  1. **Servidor (Supabase `trial_devices`)**: el Android ID del teléfono
 *     queda guardado; si alguien borra datos o reinstala, al volver a
 *     arrancar el servidor responde "este dispositivo ya usó la prueba".
 *  2. **Archivo en Download (`.escudoweb_trial`)**: respaldo offline.
 *     "Borrar datos" no lo toca y la desinstalación tampoco.
 *  3. **Área externa de la app**: sin pedir permisos, cubre el caso
 *     de que el usuario no haya concedido acceso a archivos.
 *
 * El Android ID es por dispositivo + firma de la app: con la misma APK
 * no cambia al reinstalar. Sí cambia tras un restablecimiento de fábrica
 * (aceptable: nadie formatea el teléfono por 1 hora de prueba).
 */
object TrialRegistry {

    private const val PREFS = "escudoweb_license"
    private const val FLAG = "trial_registered"
    private const val FILE_NAME = ".escudoweb_trial"
    private const val FILE_CONTENT = "escudoweb-trial-used"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    /** ID estable del dispositivo. */
    fun deviceId(context: Context): String =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: "unknown-device"

    /** true = hay evidencia de que este dispositivo ya consumió la prueba. */
    fun usedLocally(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(FLAG, false)) return true

        val download = downloadFile(context)
        if (download != null && download.exists()) {
            prefs.edit().putBoolean(FLAG, true).apply()
            return true
        }
        val external = externalFile(context)
        if (external != null && external.exists()) {
            prefs.edit().putBoolean(FLAG, true).apply()
            return true
        }
        return false
    }

    /** Marca el dispositivo como "ya usó prueba" en todos los soportes. */
    fun markUsed(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(FLAG, true).apply()

        listOfNotNull(downloadFile(context), externalFile(context)).forEach { file ->
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(FILE_CONTENT)
            }
        }
    }

    /** Download/ (sobrevive a "borrar datos" y a desinstalar). */
    private fun downloadFile(context: Context): File? = runCatching {
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            FILE_NAME
        )
    }.getOrNull()

    /** Área externa privada de la app (no pide permisos). */
    private fun externalFile(context: Context): File? = runCatching {
        File(context.getExternalFilesDir(null), FILE_NAME)
    }.getOrNull()

    /**
     * Pregunta al servidor por este dispositivo.
     *
     *  - `true`  → ya usó la prueba antes
     *  - `false` → es nuevo y queda registrado
     *  - `null`  → sin respuesta (sin internet o SQL pendiente)
     */
    suspend fun confirm(context: Context): Boolean? = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("p_device_id", deviceId(context))
            .toString()

        val request = Request.Builder()
            .url("${LicenseConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/rpc/register_trial")
            .header("apikey", LicenseConfig.SUPABASE_ANON_KEY)
            .header("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                when (response.body?.string().orEmpty().trim()) {
                    "true" -> true
                    "false" -> false
                    else -> null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
