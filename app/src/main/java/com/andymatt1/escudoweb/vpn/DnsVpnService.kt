package com.andymatt1.escudoweb.vpn

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.andymatt1.escudoweb.data.BlocklistManager
import com.andymatt1.escudoweb.data.StatsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/**
 * VPN local que solo intercepta las consultas DNS del dispositivo.
 *
 * Cómo funciona (sin servidores externos ni captura de tráfico):
 *  1. Se crea una interfaz TUN con una única ruta hacia 10.0.0.3 (una IP
 *     ficticia que usamos como "servidor DNS" del dispositivo).
 *  2. Toda consulta DNS llega a este proceso; si el dominio está en la lista
 *     se responde 0.0.0.0 (bloqueado), si no se reenvía a 1.1.1.1 / 8.8.8.8.
 *  3. El resto del tráfico NO pasa por la VPN (viaja directo), así que no
 *     hay pérdida de velocidad ni se ve el contenido de nada.
 */
class DnsVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.andymatt1.escudoweb.action.START"
        const val ACTION_STOP = "com.andymatt1.escudoweb.action.STOP"

        private const val LOCAL_ADDRESS = "10.0.0.2"
        private const val FAKE_DNS = "10.0.0.3"
        private val UPSTREAMS = arrayOf("1.1.1.1", "8.8.8.8")

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            context.startService(
                Intent(context, DnsVpnService::class.java).setAction(ACTION_START)
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, DnsVpnService::class.java).setAction(ACTION_STOP)
            )
        }
    }

    private var tun: ParcelFileDescriptor? = null
    private var readerThread: Thread? = null

    @Volatile
    private var running = false

    private val workers = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "dns-worker").apply { isDaemon = true }
    }

    /** Refresca el contador de la notificación persistente. */
    private val notifier = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "shield-notifier").apply { isDaemon = true }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startVpn()
            ACTION_STOP -> {
                stopVpn()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startVpn() {
        if (running) return

        // Premium o prueba gratis: sin acceso no se levanta la protección.
        com.andymatt1.escudoweb.license.LicenseManager.init(this)
        if (!com.andymatt1.escudoweb.license.LicenseManager.hasAccess()) {
            stopSelf()
            return
        }

        StatsStore.init(this)
        BlocklistManager.ensureLoaded(this)

        val descriptor = try {
            Builder()
                .setSession("EscudoWeb")
                .setMtu(1500)
                .addAddress(LOCAL_ADDRESS, 32)
                .addDnsServer(FAKE_DNS)
                .addRoute(FAKE_DNS, 32)
                .setBlocking(true)
                .establish()
        } catch (e: Exception) {
            _isRunning.value = false
            stopSelf()
            return
        }

        if (descriptor == null) {
            // Otro VPN está activo o el usuario revocó el permiso.
            _isRunning.value = false
            stopSelf()
            return
        }

        tun = descriptor
        running = true
        _isRunning.value = true

        // Al encender el escudo: refresca las listas de bloqueo si tienen
        // más de 15 minutos (mínimo corto para no saturar al conmutar).
        runCatching { BlocklistManager.refreshIfStale(this, 15L * 60 * 1000) }

        // Notificación persistente (contador + botón) y arranque automático
        // tras reiniciar el teléfono.
        BootReceiver.setDesired(this, true)
        runCatching { promoteToForeground() }
        runCatching {
            notifier.scheduleWithFixedDelay({
                if (running) {
                    ShieldNotification.show(
                        this@DnsVpnService, StatsStore.blockedTotal.value
                    )
                }
            }, 5L, 15L, TimeUnit.SECONDS)
        }

        readerThread = Thread({
            val input = FileInputStream(descriptor.fileDescriptor)
            val output = FileOutputStream(descriptor.fileDescriptor)
            val buffer = ByteArray(2048)
            try {
                while (running) {
                    val length = input.read(buffer)
                    if (length <= 0) break
                    handlePacket(buffer, length, output)
                }
            } catch (_: Exception) {
                // VPN cerrada (revocada, apagada o error de E/S): salir limpio.
            } finally {
                cleanup()
            }
        }, "dns-reader").apply {
            isDaemon = true
            start()
        }
    }

    /** Procesa un paquete entrante del TUN: solo UDP DNS nos interesa. */
    private fun handlePacket(buffer: ByteArray, length: Int, output: FileOutputStream) {
        if (length < 28) return
        if ((buffer[0].toInt() shr 4) != 4) return // solo IPv4
        val ihl = (buffer[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return
        if ((buffer[9].toInt() and 0xFF) != 17) return // solo UDP

        // Destino debe ser nuestro DNS falso (10.0.0.3)
        if (buffer[16].toInt() != 10 || buffer[17].toInt() != 0 ||
            buffer[18].toInt() != 0 || buffer[19].toInt() != 3
        ) return

        val srcPort = DnsPacket.readU16(buffer, ihl)
        val dstPort = DnsPacket.readU16(buffer, ihl + 2)
        if (dstPort != 53) return

        val udpLength = DnsPacket.readU16(buffer, ihl + 4)
        val payloadLength = (udpLength - 8).coerceAtMost(length - ihl - 8)
        if (payloadLength < 12) return

        val payload = buffer.copyOfRange(ihl + 8, ihl + 8 + payloadLength)
        val srcIp = buffer.copyOfRange(12, 16)

        try {
            workers.execute {
                respond(payload, srcIp, srcPort, output)
            }
        } catch (_: RejectedExecutionException) {
            // Servicio cerrándose.
        }
    }

    /** Decide bloquear o reenviar y escribe la respuesta en el TUN. */
    private fun respond(
        payload: ByteArray,
        srcIp: ByteArray,
        srcPort: Int,
        output: FileOutputStream
    ) {
        val question = DnsPacket.parseQuestion(payload)
        val response = if (question != null && BlocklistManager.isBlocked(question.domain)) {
            StatsStore.recordBlocked(question.domain)
            DnsPacket.buildBlockedResponse(payload, question)
        } else {
            forwardDns(payload) ?: return
        }

        val packet = DnsPacket.buildUdpPacket(
            srcIp = InetAddress.getByName(FAKE_DNS).address,
            dstIp = srcIp,
            srcPort = 53,
            dstPort = srcPort,
            payload = response
        )
        synchronized(output) {
            try {
                output.write(packet)
                output.flush()
            } catch (_: Exception) {
                // TUN cerrado.
            }
        }
    }

    /** Reenvía la consulta a un DNS público y espera su respuesta. */
    private fun forwardDns(query: ByteArray): ByteArray? {
        for (server in UPSTREAMS) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket()
                socket.soTimeout = 3000
                socket.connect(InetAddress.getByName(server), 53)
                socket.send(DatagramPacket(query, query.size))

                val buffer = ByteArray(4096)
                val incoming = DatagramPacket(buffer, buffer.size)
                socket.receive(incoming)

                if (incoming.length >= 4 &&
                    buffer[0] == query[0] && buffer[1] == query[1]
                ) {
                    return buffer.copyOf(incoming.length)
                }
            } catch (_: Exception) {
                // Probar con el siguiente servidor.
            } finally {
                socket?.close()
            }
        }
        return null
    }

    /** Sube el servicio a primer plano con la notificación del escudo. */
    private fun promoteToForeground() {
        val notification = ShieldNotification.build(this, StatsStore.blockedTotal.value)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    ShieldNotification.NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(ShieldNotification.NOTIF_ID, notification)
            }
        } catch (_: Exception) {
            // Último recurso sin tipo (no debe pasar en un dispositivo sano).
            runCatching { startForeground(ShieldNotification.NOTIF_ID, notification) }
        }
    }

    /** El usuario revocó la VPN desde Ajustes u otra app la tomó. */
    override fun onRevoke() {
        stopVpn()
        stopSelf()
    }

    private fun stopVpn() {
        running = false
        cleanup()
        _isRunning.value = false
    }

    private fun cleanup() {
        if (!running && tun == null) return
        running = false
        try {
            tun?.close()
        } catch (_: Exception) {
        }
        tun = null
        _isRunning.value = false

        // El escudo quedó apagado: no debe re-encenderse al reiniciar.
        runCatching { BootReceiver.setDesired(this, false) }
        runCatching { ShieldNotification.cancel(this) }
        runCatching { stopForeground(true) }
    }

    override fun onDestroy() {
        running = false
        cleanup()
        notifier.shutdownNow()
        workers.shutdownNow()
        super.onDestroy()
    }
}
