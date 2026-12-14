package com.andymatt1.escudoweb.vpn

import java.io.ByteArrayOutputStream

/**
 * Utilidades mínimas para armar y leer paquetes DNS y los encabezados
 * IPv4/UDP que se escriben en la interfaz TUN. No se usa una librería
 * externa para mantener la app ligera.
 */
internal object DnsPacket {

    data class Question(val domain: String, val qtype: Int, val qclass: Int, val endOffset: Int)

    fun readU16(buffer: ByteArray, offset: Int): Int =
        ((buffer[offset].toInt() and 0xFF) shl 8) or (buffer[offset + 1].toInt() and 0xFF)

    /** Lee la primera pregunta del mensaje DNS. Devuelve null si no se puede leer. */
    fun parseQuestion(payload: ByteArray): Question? {
        if (payload.size < 12) return null
        val qdcount = readU16(payload, 4)
        if (qdcount < 1) return null

        var pos = 12
        val sb = StringBuilder(64)
        while (pos < payload.size) {
            val len = payload[pos].toInt() and 0xFF
            pos++
            if (len == 0) break
            // Puntero de compresión en la pregunta: inusual, no lo soportamos.
            if (len >= 0xC0) return null
            if (len > 63 || pos + len > payload.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until len) {
                sb.append((payload[pos + i].toInt() and 0xFF).toChar())
            }
            pos += len
        }
        if (pos + 4 > payload.size) return null

        val qtype = readU16(payload, pos)
        val qclass = readU16(payload, pos + 2)
        return Question(sb.toString().lowercase(), qtype, qclass, pos + 4)
    }

    /**
     * Respuesta para un dominio bloqueado:
     * - A (1)      → 0.0.0.0
     * - AAAA (28)  → ::
     * - otros tipos → respuesta vacía sin error
     * Así las apps no reportan "sin conexión" y no reintantan en bucle.
     */
    fun buildBlockedResponse(request: ByteArray, question: Question): ByteArray {
        val rd = readU16(request, 2) and 0x0100 // conserva el bit de recursión deseada
        val flags = 0x8000 or 0x0080 or rd // QR | RA | RD
        val out = ByteArrayOutputStream(question.endOffset + 32)

        // Cabecera
        out.write(request[0].toInt() and 0xFF)
        out.write(request[1].toInt() and 0xFF)
        out.write((flags shr 8) and 0xFF)
        out.write(flags and 0xFF)
        out.write(0); out.write(1) // QDCOUNT = 1
        out.write(0); out.write(0) // ANCOUNT
        out.write(0); out.write(0) // NSCOUNT
        out.write(0); out.write(0) // ARCOUNT

        // Se copia la pregunta tal cual (nombre + tipo + clase)
        out.write(request, 12, question.endOffset - 12)

        // Respuesta apuntando al nombre de la pregunta (0xC00C)
        when (question.qtype) {
            1 -> { // A
                out.write(byteArrayOf(0xC0.toByte(), 0x0C))
                out.write(0); out.write(1)   // TYPE A
                out.write(0); out.write(1)   // CLASS IN
                writeU32(out, 60)           // TTL
                out.write(0); out.write(4)   // RDLENGTH
                out.write(0); out.write(0); out.write(0); out.write(0)
            }
            28 -> { // AAAA
                out.write(byteArrayOf(0xC0.toByte(), 0x0C))
                out.write(0); out.write(28)  // TYPE AAAA
                out.write(0); out.write(1)   // CLASS IN
                writeU32(out, 60)           // TTL
                out.write(0); out.write(16)  // RDLENGTH
                repeat(16) { out.write(0) }
            }
        }
        return out.toByteArray()
    }

    private fun writeU32(out: ByteArrayOutputStream, value: Int) {
        out.write((value shr 24) and 0xFF)
        out.write((value shr 16) and 0xFF)
        out.write((value shr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    /** Ensambla un paquete IPv4 + UDP con la respuesta DNS para el TUN. */
    fun buildUdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLength = 8 + payload.size
        val totalLength = 20 + udpLength
        val packet = ByteArray(totalLength)

        // Encabezado IPv4
        packet[0] = 0x45 // versión 4, IHL 5
        packet[1] = 0x00 // DSCP
        packet[2] = (totalLength shr 8).toByte()
        packet[3] = totalLength.toByte()
        packet[4] = 0x00; packet[5] = 0x00 // ID
        packet[6] = 0x40; packet[7] = 0x00 // don't fragment
        packet[8] = 64                     // TTL
        packet[9] = 17                     // protocolo UDP
        // checksum en 10..11 (se calcula abajo)
        System.arraycopy(srcIp, 0, packet, 12, 4)
        System.arraycopy(dstIp, 0, packet, 16, 4)
        val ipChecksum = checksum(packet, 0, 20)
        packet[10] = (ipChecksum shr 8).toByte()
        packet[11] = ipChecksum.toByte()

        // Encabezado UDP
        packet[20] = (srcPort shr 8).toByte()
        packet[21] = srcPort.toByte()
        packet[22] = (dstPort shr 8).toByte()
        packet[23] = dstPort.toByte()
        packet[24] = (udpLength shr 8).toByte()
        packet[25] = udpLength.toByte()
        // checksum UDP = 0 es válido en IPv4
        System.arraycopy(payload, 0, packet, 28, payload.size)

        return packet
    }

    /** Checksum de Internet (one's complement). */
    fun checksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            sum += ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            i += 2
        }
        if (i < end) sum += (data[i].toInt() and 0xFF) shl 8
        while (sum > 0xFFFF) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv().toInt() and 0xFFFF
    }
}
