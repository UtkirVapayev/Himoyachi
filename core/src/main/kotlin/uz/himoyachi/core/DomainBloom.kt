package uz.himoyachi.core

import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Yuz minglab fishing domenlarini telefonda ixcham saqlash uchun Bloom filtri.
 *
 * Filtr "bu domen roʻyxatda YOʻQ" deganda har doim toʻgʻri aytadi. "Bor" deganda
 * juda kichik ehtimol bilan adashishi mumkin (bu yerda ~1/1 000 000). Shuning uchun
 * rasmiy va mashhur saytlar har doim filtrdan OLDIN oq roʻyxat orqali tekshiriladi.
 *
 * Xeshlash (Python builder bilan bayt-bayt bir xil boʻlishi shart):
 *   h = SHA-256(normalize(domen)); h1 = h[0..8], h2 = h[8..16] (big-endian, ishorasiz 64 bit)
 *   i-indeks = (h1 + i·h2) mod 2^64 mod m,  i = 0..k-1;  bit j → bayt j/8, bit j%8 (kichigidan).
 *
 * Fayl: "HBLM" | versiya(1 bayt)=1 | k(1 bayt) | soni(u32) | m(u64) | bitlar.
 */
class DomainBloom private constructor(
    private val bits: ByteArray,
    val m: Long,
    val k: Int,
    val count: Int,
) {
    fun mightContain(domain: String): Boolean {
        val (h1, h2) = hashes(PhishingDetector.normalize(domain))
        val mu = m.toULong()
        for (i in 0 until k) {
            val idx = ((h1 + i.toULong() * h2) % mu).toLong()
            if (bits[(idx ushr 3).toInt()].toInt() and (1 shl (idx and 7).toInt()) == 0) return false
        }
        return true
    }

    fun serialize(): ByteArray = ByteBuffer.allocate(HEADER + bits.size)
        .put(MAGIC).put(1).put(k.toByte()).putInt(count).putLong(m).put(bits).array()

    companion object {
        private val MAGIC = "HBLM".toByteArray()
        private const val HEADER = 4 + 1 + 1 + 4 + 8
        /** Telefon xotirasini himoya qilish uchun yuqori chegara (16 MB). */
        private const val MAX_BITS = 16L * 1024 * 1024 * 8

        fun parse(data: ByteArray): DomainBloom {
            require(data.size >= HEADER && data.copyOfRange(0, 4).contentEquals(MAGIC)) { "Bloom: noma’lum format" }
            val buf = ByteBuffer.wrap(data, 4, data.size - 4)
            require(buf.get().toInt() == 1) { "Bloom: noma’lum versiya" }
            val k = buf.get().toInt() and 0xFF
            val count = buf.int
            val m = buf.long
            require(k in 1..32 && m in 8..MAX_BITS) { "Bloom: notoʻgʻri parametrlar" }
            val size = ceil(m / 8.0).toInt()
            require(data.size == HEADER + size) { "Bloom: hajm mos emas" }
            return DomainBloom(data.copyOfRange(HEADER, data.size), m, k, count)
        }

        /** Testlar va mahalliy vositalar uchun. Serverda filtrni Python builder yasaydi. */
        fun build(domains: Collection<String>, falsePositiveRate: Double = 1e-6): DomainBloom {
            val n = maxOf(domains.size, 1)
            val m = maxOf(8L, ceil(-n * ln(falsePositiveRate) / (ln(2.0) * ln(2.0))).toLong())
            val k = (m.toDouble() / n * ln(2.0)).roundToInt().coerceIn(1, 32)
            val bits = ByteArray(ceil(m / 8.0).toInt())
            val mu = m.toULong()
            for (d in domains) {
                val (h1, h2) = hashes(PhishingDetector.normalize(d))
                for (i in 0 until k) {
                    val idx = ((h1 + i.toULong() * h2) % mu).toLong()
                    val b = (idx ushr 3).toInt()
                    bits[b] = (bits[b].toInt() or (1 shl (idx and 7).toInt())).toByte()
                }
            }
            return DomainBloom(bits, m, k, domains.size)
        }

        private fun hashes(domain: String): Pair<ULong, ULong> {
            val h = MessageDigest.getInstance("SHA-256").digest(domain.toByteArray(Charsets.UTF_8))
            val bb = ByteBuffer.wrap(h)
            return bb.long.toULong() to bb.long.toULong()
        }
    }
}
