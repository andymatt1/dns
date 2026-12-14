package com.andymatt1.escudoweb.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Botón "Apagar" de la notificación persistente del escudo.
 */
class ToggleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ShieldNotification.ACTION_OFF) {
            DnsVpnService.stop(context)
            ShieldNotification.cancel(context)
        }
    }
}
