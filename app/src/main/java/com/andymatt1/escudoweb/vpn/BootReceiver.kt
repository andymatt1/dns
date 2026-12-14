package com.andymatt1.escudoweb.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.andymatt1.escudoweb.license.LicenseManager

/**
 * Arranque automático: si el usuario tenía el escudo encendido y la app
 * tiene licencia (o prueba vigente), el escudo vuelve a levantarse solo
 * después de reiniciar el teléfono.
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val PREFS = "escudoweb_vpn"
        private const val KEY_DESIRED = "desired"

        /** Recuerda que el usuario quiere el escudo encendido. */
        fun setDesired(context: Context, desired: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_DESIRED, desired).apply()
        }

        fun desired(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_DESIRED, false)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) return

        if (!desired(context)) return

        // Sin licencia ni prueba vigente: no se levanta nada.
        runCatching {
            LicenseManager.init(context)
            if (!LicenseManager.hasAccess()) return
        }

        runCatching { DnsVpnService.start(context) }
    }
}
