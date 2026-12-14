package com.andymatt1.escudoweb.report

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.andymatt1.escudoweb.MainActivity
import com.andymatt1.escudoweb.R
import com.andymatt1.escudoweb.data.StatsStore
import com.andymatt1.escudoweb.vpn.ShieldNotification
import java.util.concurrent.TimeUnit

/**
 * Informe semanal de protección: cada 7 días notifica cuántos anuncios y
 * rastreadores se bloquearon. Solo avisa si hubo bloqueos (para no molestar).
 */
object WeeklyReport {

    private const val REQUEST = 8801
    private val INTERVAL = TimeUnit.DAYS.toMillis(7)

    /** Programa el primer informe en 7 días y luego cada 7. Idempotente. */
    fun schedule(context: Context) {
        val alarm = runCatching {
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        }.getOrNull() ?: return

        val firstAt = System.currentTimeMillis() + INTERVAL
        runCatching {
            alarm.setInexactRepeating(
                AlarmManager.RTC,
                firstAt,
                INTERVAL,
                pendingIntent(context)
            )
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WeeklyReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, REQUEST, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class WeeklyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            StatsStore.init(context)

            val total = StatsStore.blockedTotal.value
            val baseline = StatsStore.weeklyBaseline()
            val week = (total - baseline).coerceAtLeast(0)
            StatsStore.setWeeklyBaseline(total)

            // Sin novedad: no se molesta al usuario.
            if (week <= 0) return

            ShieldNotification.ensureChannels(context)

            val open = PendingIntent.getActivity(
                context, 21,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(
                context, ShieldNotification.CHANNEL_ID
            )
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Informe semanal de EscudoWeb")
                .setContentText("$week anuncios bloqueados esta semana")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "Esta semana EscudoWeb bloqueó $week anuncios y rastreadores " +
                            "en tu teléfono.\n\nTotal histórico: $total.\n\n" +
                            "Tu escudo sigue activo y protegido."
                    )
                )
                .setContentIntent(open)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()

            runCatching {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as android.app.NotificationManager
                manager.notify(7201, notification)
            }
        }
    }
}
