package com.andymatt1.escudoweb.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.andymatt1.escudoweb.MainActivity
import com.andymatt1.escudoweb.R

/**
 * Notificación persistente del escudo: contador de bloqueados en vivo y
 * botón de apagado, tipo las que usan los antivirus de escritorio.
 */
object ShieldNotification {

    const val CHANNEL_ID = "shield"
    const val NOTIF_ID = 7000
    const val ACTION_OFF = "com.andymatt1.escudoweb.action.NOTIF_OFF"

    private const val CHANNEL_TRIAL = "trial"
    const val NOTIF_TRIAL = 7003

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Escudo activo", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_TRIAL, "Prueba gratis", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    /** Construye la notificación persistente con el contador actual. */
    fun build(context: Context, blocked: Int): Notification {
        ensureChannels(context)

        val offPending = PendingIntent.getBroadcast(
            context,
            11,
            Intent(context, ToggleReceiver::class.java).setAction(ACTION_OFF),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openPending = PendingIntent.getActivity(
            context,
            12,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("EscudoWeb está protegiendo tu teléfono")
            .setContentText("$blocked anuncios y rastreadores bloqueados")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openPending)
            .addAction(R.mipmap.ic_launcher, "Apagar", offPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun show(context: Context, blocked: Int) {
        if (!canNotify(context)) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            manager.notify(NOTIF_ID, build(context, blocked))
        }
    }

    fun cancel(context: Context) {
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            manager.cancel(NOTIF_ID)
        }
    }

    /** Aviso de que la prueba gratis está por terminar. */
    fun notifyTrialEnding(context: Context, remainingMs: Long) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val minutes = (remainingMs / 60_000L).toInt()
        val seconds = ((remainingMs % 60_000L) / 1000L).toInt()

        val openPending = PendingIntent.getActivity(
            context,
            13,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_TRIAL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Tu prueba gratis está por terminar")
            .setContentText("Quedan $minutes min $seconds s. Escribe en Telegram para tu licencia.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Quedan $minutes minutos para tu prueba gratis. " +
                        "Escribe en Telegram @$TELEGRAM_USER y te doy tu código " +
                        "de activación al instante."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .build()

        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            manager.notify(NOTIF_TRIAL, notification)
        }
    }

    private const val TELEGRAM_USER = "NebulosaModpro"
}
