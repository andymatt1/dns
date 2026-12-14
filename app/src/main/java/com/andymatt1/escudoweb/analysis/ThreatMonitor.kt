package com.andymatt1.escudoweb.analysis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.andymatt1.escudoweb.MainActivity
import com.andymatt1.escudoweb.R

/**
 * Vigilante en tiempo real: se dispara en el momento exacto en que el
 * usuario instala una app y corre la misma heurística que el análisis
 * manual. Si es de riesgo, avisa con una notificación.
 *
 * Esto es lo que hacen ESET/Avast como "monitoreo": no pueden borrar nada
 * en silencio (Android lo prohíbe), pero detectan y notifican al instante.
 */
class ThreatMonitor : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_PACKAGE_ADDED &&
            action != Intent.ACTION_PACKAGE_REPLACED
        ) return

        val pkg = intent.data?.schemeSpecificPart ?: return
        if (pkg == context.packageName) return

        // El receiver corre en el hilo principal: el análisis va aparte.
        val pending = goAsync()
        Thread {
            try {
                val finding = Analyzer.evaluateApp(context, pkg) ?: return@Thread
                if (finding.severity != Analyzer.Severity.HIGH &&
                    finding.severity != Analyzer.Severity.MED
                ) return@Thread
                notifyThreat(context, finding)
            } catch (_: Exception) {
                // Nunca debe crashear por un paquete raro.
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun notifyThreat(context: Context, finding: Analyzer.Finding) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Alertas de seguridad",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }

        // En Android 13+ se necesita el permiso de notificaciones.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Atajo directo al desinstalador de esa app concreta.
        val uninstall = PendingIntent.getActivity(
            context, 1,
            Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:${finding.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("EscudoWeb detectó una app de riesgo")
            .setContentText(finding.title)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${finding.title}\n\n${finding.detail}")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp)
            .addAction(0, "Desinstalar", uninstall)
            .setAutoCancel(true)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(THREAT_ID, notification) }
    }

    companion object {
        private const val CHANNEL_ID = "threats"
        private const val THREAT_ID = 7001
    }
}
