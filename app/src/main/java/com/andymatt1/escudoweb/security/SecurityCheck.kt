package com.andymatt1.escudoweb.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * Blindaje anti-copia / anti-parcheo.
 *
 * Compara la firma real de la APK instalada con la huella del certificado
 * oficial. Si alguien descompila, modifica el bloqueo de licencias y vuelve
 * a firmar con otra clave, la huella no coincide y la app se niega a dar
 * acceso (ni premium ni prueba gratis).
 *
 * La huella es SHA-256 sobre el certificado DER del firmante.
 */
object SecurityCheck {

    /** Huella del certificado oficial de EscudoWeb (keystore del autor). */
    private const val EXPECTED_CERT_SHA256 =
        "CBEAA3F79732DAC1DB08F5C02FDE76F61F885031A10B31545DC3746DA9D99727"

    /** true = APK oficial sin tocar. false = APK modificada o re-firmada. */
    fun isOfficial(context: Context): Boolean = runCatching {
        val pm = context.packageManager

        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(
                context.packageName, PackageManager.GET_SIGNING_CERTIFICATES
            )
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }

        if (signatures.isNullOrEmpty()) return false

        val digest = MessageDigest.getInstance("SHA-256")
            .digest(signatures[0].toByteArray())
            .joinToString("") { "%02X".format(it) }

        digest == EXPECTED_CERT_SHA256
    }.getOrDefault(false)
}
