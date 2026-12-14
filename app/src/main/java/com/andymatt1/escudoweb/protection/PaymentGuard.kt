package com.andymatt1.escudoweb.protection

import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.andymatt1.escudoweb.MainActivity
import com.andymatt1.escudoweb.R
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Protección de pagos (tipo ESET "Safe Banking").
 *
 * Combina tres capas:
 *  1. Anti-phishing en DNS (ya activo con el escudo): bloquea dominios
 *     bancarios falsos y estafas de login antes de que carguen.
 *  2. Vigilancia de la pantalla: mientras pagas, avisa si otra app tiene
 *     permiso de "dibujar encima" (el vector clásico de los troyanos que
 *     roban datos de banca en línea).
 *  3. Detección de apps financieras en primer plano: al abrirlas emite una
 *     notificación de "pago seguro" para que sepas que la protección está
 *     corriendo.
 *
 * Nota honesta: Android no permite que una app vigile a otras en silencio
 * sin permiso especial. Los puntos 2 y 3 usan permisos de acceso que el
 * usuario concede desde Ajustes (y se pueden revocar cuando quiera).
 */
object PaymentGuard {

    private const val CHANNEL = "payments"
    private const val NOTIFY_PAYMENT = 7101
    private const val NOTIFY_OVERLAY = 7102

    /** Aplicaciones financieras conocidas (latinoamérica + internacionales). */
    private val BANKING = setOf(
        // Colombia
        "com.nequi.mobileapp", "com.davivienda.daviplata",
        "com.bancolombia.mobile", "com.bogota.bancodebogota",
        "com.bbva.bbvanext", "com.davivienda.app",
        "com.avvillas.movil", "com.bancopopular.app",
        "com.cajasocial.bancario", "com.santander.movil",
        // México / Latam
        "com.banorte.mbanking", "com.bancomer.mibanco",
        "com.santander.mexico", "com.bbva.bancomer",
        "com.bancodechile.mibanco", "com.bci.personas",
        // Internacionales / billeteras
        "com.paypal.android.p2pmobile", "com.mercadopago.wallet",
        "com.binance.dev", "com.uala.bank",
        "com.google.android.apps.walletnfcrel", "com.apple.android.wallet",
        "com.microsoft.skydrive", "org.dmca.transfer"
    )

    private const val PREFS = "escudoweb_payment"

    private var scheduler: ScheduledFuture<*>? = null
    private val exec = Executors.newSingleThreadScheduledExecutor()

    @Volatile
    private var lastNotified = 0L

    // ------------------------------------------------------- ajustes

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean("enabled", true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("enabled", enabled).apply()
        if (!enabled) stop() else start(context)
    }

    // ---------------------------------------------------- permisos

    /** Acceso a "uso de la app" (para saber qué app está en pantalla). */
    fun hasUsageAccess(context: Context): Boolean = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), context.packageName
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** Abre la pantalla de acceso de uso de apps. */
    fun openUsageSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /**
     * Otras apps con permiso de superposición (dibujar encima).
     * Es el vector clásico de fraude en pagos: una ventana falsa que
     * imita al banco y captura lo que escribes.
     */
    fun overlayApps(context: Context): List<String> = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        context.packageManager.getInstalledApplications(0).filter { app ->
            if (app.packageName == context.packageName) return@filter false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, app.uid, app.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, app.uid, app.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        }.map { it.packageName }
    }.getOrDefault(emptyList())

    /** Abre los ajustes de superposición de una app concreta. */
    fun openOverlaySettings(context: Context, packageName: String) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:$packageName")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    // ----------------------------------------------------- vigilancia

    /** Arranca la vigilancia (llamar al encender el escudo). */
    fun start(context: Context) {
        if (!isEnabled(context)) return
        if (scheduler?.isDone == false) return
        val app = context.applicationContext
        scheduler = exec.scheduleWithFixedDelay(
            { tick(app) }, 2L, 2L, TimeUnit.SECONDS
        )
    }

    fun stop() {
        scheduler?.cancel(false)
        scheduler = null
    }

    private fun tick(context: Context) {
        runCatching {
            if (!hasUsageAccess(context)) return

            val fg = foregroundPackage(context) ?: return
            if (fg !in BANKING) return

            val now = System.currentTimeMillis()
            if (now - lastNotified < 5 * 60 * 1000L) return
            lastNotified = now

            val label = labelOf(context, fg)
            notifyUser(
                context, NOTIFY_PAYMENT,
                "Protección de pagos activa",
                "$label · dominios de phishing bloqueados por el escudo DNS."
            )
        }
    }

    private fun foregroundPackage(context: Context): String? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE)
            as UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 4000L, now) ?: return null
        val event = UsageEvents.Event()
        var latest: String? = null
        var latestTime = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.timeStamp > latestTime &&
                (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND)
            ) {
                latestTime = event.timeStamp
                latest = event.packageName
            }
        }
        return latest
    }

    private fun labelOf(context: Context, packageName: String): String = runCatching {
        context.packageManager.getApplicationLabel(
            context.packageManager.getApplicationInfo(packageName, 0)
        ).toString()
    }.getOrDefault(packageName)

    // --------------------------------------------------- notificaciones

    fun notifyUser(context: Context, id: Int, title: String, text: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Protección de pagos",
                    NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    /**
     * Revisa las apps con superposición y avisa si hay alguna (es la
     * amenaza directa contra los pagos en línea).
     */
    fun warnOverlays(context: Context) {
        val apps = overlayApps(context)
        if (apps.isEmpty()) return
        val labels = apps.take(3).joinToString(", ") { labelOf(context, it) }
        notifyUser(
            context, NOTIFY_OVERLAY,
            "Ojo con la superposición en pagos",
            "${apps.size} app(s) puede(n) dibujar encima de otras: $labels. " +
                "Revísalas en Ajustes si no confías en ellas."
        )
    }

    /** Resumen para la UI. */
    data class Status(
        val enabled: Boolean,
        val usageAccess: Boolean,
        val overlayCount: Int
    )

    fun status(context: Context): Status = Status(
        enabled = isEnabled(context),
        usageAccess = hasUsageAccess(context),
        overlayCount = overlayApps(context).size
    )

    /** Etiqueta corta de una app para mostrarla en la UI. */
    fun labelOfPublic(context: Context, packageName: String): String =
        labelOf(context, packageName)
}
