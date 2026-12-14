package com.andymatt1.escudoweb.vpn

import com.andymatt1.escudoweb.data.BlocklistManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.random.Random

/**
 * Comprobación real de que el escudo funciona: envía una consulta DNS de
 * prueba por el propio túnel (10.0.0.3) a un dominio de anuncios y
 * comprueba que el escudo devuelve 0.0.0.0.
 *
 * Es la prueba "tipo antivirus": no confía en la interfaz, le pregunta
 * al motor de bloqueo en vivo.
 */
object DnsTest {

    /** Dominio de anuncios usado como blanco de la prueba. */
    private const val PROBE_DOMAIN = "ad.doubleclick.net"

    sealed class Result {
        data class Ok(val domain: String) : Result()
        data class NotBlocked(val domain: String) : Result()
        data class Error(val message: String) : Result()
    }

    suspend fun run(): Result = withContext(Dispatchers.IO) {
        if (!DnsVpnService.isRunning.value) {
            return@withContext Result.Error("El escudo está apagado. Enciéndelo para comprobar.")
        }
        if (!BlocklistManager.isBlocked(PROBE_DOMAIN)) {
            return@withContext Result.Error(
                "Las listas de bloqueo aún se están cargando. Espera unos segundos."
            )
        }

        val query = buildQuery(PROBE_DOMAIN)

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 4000
                socket.connect(InetAddress.getByName("10.0.0.3"), 53)
                socket.send(DatagramPacket(query, query.size))

                val buffer = ByteArray(512)
                val incoming = DatagramPacket(buffer, buffer.size)
                socket.receive(incoming)

                val response = buffer.copyOf(incoming.length)
                return@withContext if (isBlockedAnswer(response)) {
                    Result.Ok(PROBE_DOMAIN)
                } else {
                    Result.NotBlocked(PROBE_DOMAIN)
                }
            }
        } catch (e: Exception) {
            return@withContext Result.Error(
                "Sin respuesta del escudo: ${e.message ?: "tiempo agotado"}"
            )
        }
    }

    /** Pregunta DNS estándar tipo A para un dominio. */
    private fun buildQuery(domain: String): ByteArray {
        val id = Random.nextInt(0, 0xFFFF)
        val out = java.io.ByteArrayOutputStream(64)

        out.write((id shr 8) and 0xFF)
        out.write(id and 0xFF)
        out.write(0x01); out.write(0x00) // flags: recursión deseada
        out.write(0x00); out.write(0x01) // QDCOUNT
        out.write(0x00); out.write(0x00) // ANCOUNT
        out.write(0x00); out.write(0x00) // NSCOUNT
        out.write(0x00); out.write(0x00) // ARCOUNT

        for (label in domain.split('.')) {
            out.write(label.length)
            for (byte in label.toByteArray(Charsets.US_ASCII)) out.write(byte.toInt())
        }
        out.write(0)
        out.write(0x00); out.write(0x01) // TYPE A
        out.write(0x00); out.write(0x01) // CLASS IN
        return out.toByteArray()
    }

    /** true si la respuesta trae 0.0.0.0 o NXDOMAIN (ambos = bloqueado). */
    private fun isBlockedAnswer(response: ByteArray): Boolean {
        if (response.size < 12) return false
        val flags = ((response[2].toInt() and 0xFF) shl 8) or (response[3].toInt() and 0xFF)
        val rcode = flags and 0x000F
        if (rcode == 3) return true // NXDOMAIN

        val anCount = ((response[6].toInt() and 0xFF) shl 8) or (response[7].toInt() and 0xFF)
        if (anCount < 1) return false

        // Busca una respuesta A con 0.0.0.0 (salta la pregunta).
        var pos = 12
        // Nombre de la pregunta
        while (pos < response.size) {
            val len = response[pos].toInt() and 0xFF
            pos++
            if (len == 0) break
            if (len >= 0xC0) break
            pos += len
        }
        pos += 4 // tipo + clase de la pregunta

        // Primera respuesta: puede usar puntero 0xC00C (2 bytes)
        if (pos + 12 > response.size) return false
        val nameLen = response[pos].toInt() and 0xFF
        pos += if (nameLen >= 0xC0) 2 else nameLen + 1
        if (pos + 10 > response.size) return false

        val type = ((response[pos].toInt() and 0xFF) shl 8) or (response[pos + 1].toInt() and 0xFF)
        val rdLength = ((response[pos + 8].toInt() and 0xFF) shl 8) or
            (response[pos + 9].toInt() and 0xFF)
        pos += 10

        if (type == 1 && rdLength == 4 && pos + 4 <= response.size) {
            return response[pos].toInt() == 0 && response[pos + 1].toInt() == 0 &&
                response[pos + 2].toInt() == 0 && response[pos + 3].toInt() == 0
        }
        return false
    }
}
