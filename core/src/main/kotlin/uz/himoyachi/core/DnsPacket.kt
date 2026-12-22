package uz.himoyachi.core

/**
 * Lokal VPN orqali kelgan IPv4/UDP DNS paketlarini oʻqish va javob yasash.
 *
 * Himoyachi VPN’i faqat soxta DNS manziliga yoʻnaltirilgan trafikni oladi,
 * shuning uchun bu yerda faqat bitta savolli oddiy DNS soʻrovlari bilan ishlanadi.
 */
class DnsQuery(
    val srcIp: ByteArray,
    val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val dns: ByteArray,
    val domain: String,
)

object DnsPacket {
    private const val PROTO_UDP = 17

    fun parse(packet: ByteArray, length: Int = packet.size): DnsQuery? {
        if (length < 20) return null
        val version = (packet[0].toInt() ushr 4) and 0xF
        if (version != 4) return null
        val ihl = (packet[0].toInt() and 0xF) * 4
        if (ihl < 20 || length < ihl + 8) return null
        if ((packet[9].toInt() and 0xFF) != PROTO_UDP) return null
        val totalLen = u16(packet, 2).coerceAtMost(length)

        val srcPort = u16(packet, ihl)
        val dstPort = u16(packet, ihl + 2)
        if (dstPort != 53) return null
        val udpLen = u16(packet, ihl + 4)
        val dnsStart = ihl + 8
        val dnsEnd = minOf(totalLen, ihl + udpLen)
        if (dnsEnd - dnsStart < 12) return null
        val dns = packet.copyOfRange(dnsStart, dnsEnd)
        val domain = parseQName(dns) ?: return null

        return DnsQuery(
            srcIp = packet.copyOfRange(12, 16),
            dstIp = packet.copyOfRange(16, 20),
            srcPort = srcPort,
            dstPort = dstPort,
            dns = dns,
            domain = domain,
        )
    }

    /** DNS soʻrovidagi birinchi savol nomini qaytaradi ("example.com"). */
    fun parseQName(dns: ByteArray): String? {
        if (dns.size < 12 || u16(dns, 4) < 1) return null
        val sb = StringBuilder()
        var i = 12
        while (i < dns.size) {
            val len = dns[i].toInt() and 0xFF
            if (len == 0) return sb.toString().lowercase()
            if (len and 0xC0 != 0 || len > 63) return null // soʻrovda siqilgan nom boʻlmaydi
            if (i + 1 + len > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 1..len) sb.append((dns[i + k].toInt() and 0xFF).toChar())
            i += 1 + len
            if (sb.length > 253) return null
        }
        return null
    }

    /** Savol qismining oxirigacha boʻlgan uzunlik (sarlavha + QNAME + QTYPE + QCLASS). */
    private fun questionEnd(dns: ByteArray): Int? {
        var i = 12
        while (i < dns.size) {
            val len = dns[i].toInt() and 0xFF
            if (len == 0) return (i + 1 + 4).takeIf { it <= dns.size }
            i += 1 + len
        }
        return null
    }

    /** Bloklangan domen uchun NXDOMAIN ("bunday domen yoʻq") javobi. */
    fun blockedDnsResponse(query: ByteArray): ByteArray {
        val end = questionEnd(query) ?: query.size
        val r = query.copyOfRange(0, end)
        val rd = r[2].toInt() and 0x01
        r[2] = (0x80 or rd).toByte()          // QR=1, OPCODE=0, RD saqlanadi
        r[3] = (0x80 or 0x03).toByte()        // RA=1, RCODE=3 (NXDOMAIN)
        r[4] = 0; r[5] = 1                     // QDCOUNT=1
        for (k in 6..11) r[k] = 0              // AN/NS/AR = 0
        return r
    }

    /** DNS javobini soʻrov yuborgan ilovaga qaytariladigan IPv4/UDP paketga oʻraydi. */
    fun wrapResponse(q: DnsQuery, dnsResponse: ByteArray): ByteArray {
        val total = 20 + 8 + dnsResponse.size
        val p = ByteArray(total)
        p[0] = 0x45
        put16(p, 2, total)
        p[6] = 0x40 // Don’t Fragment
        p[8] = 64   // TTL
        p[9] = PROTO_UDP.toByte()
        q.dstIp.copyInto(p, 12)
        q.srcIp.copyInto(p, 16)
        put16(p, 10, checksum(p, 0, 20))

        put16(p, 20, q.dstPort)
        put16(p, 22, q.srcPort)
        put16(p, 24, 8 + dnsResponse.size)
        // UDP checksum = 0: IPv4'da ruxsat etilgan (hisoblanmagan)
        dnsResponse.copyInto(p, 28)
        return p
    }

    fun checksum(buf: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i < off + len - 1) {
            sum += u16(buf, i)
            i += 2
        }
        if (len % 2 == 1) sum += (buf[off + len - 1].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    private fun put16(b: ByteArray, i: Int, v: Int) {
        b[i] = (v ushr 8).toByte()
        b[i + 1] = v.toByte()
    }
}
