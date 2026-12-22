package uz.himoyachi.data

import android.content.Context
import uz.himoyachi.BuildConfig
import uz.himoyachi.core.DomainBloom
import uz.himoyachi.core.FeedResult
import uz.himoyachi.core.FeedVerifier
import uz.himoyachi.core.ThreatFeed
import java.io.File
import java.security.MessageDigest

/**
 * Tasdiqlangan oxirgi bazani ilovaning shaxsiy papkasida saqlaydi.
 * Oʻqishda imzo qayta tekshiriladi: diskdagi fayl oʻzgartirilgan boʻlsa, u ishlatilmaydi.
 *
 * Bloom filtri alohida saqlanadi: u qabul qilingan paytdagi (imzolangan bazadan olingan)
 * xeshi bilan birga yoziladi. Shu sababli mobil internetda filtrni yuklamasdan, yangi
 * bazani eski filtr bilan ishlatish mumkin.
 */
class FeedStore(context: Context) {
    private val dir = File(context.filesDir, "feed").apply { mkdirs() }
    private val gzFile = File(dir, "feed.txt.gz")
    private val sigFile = File(dir, "feed.sig")
    private val bloomFile = File(dir, "phish.bloom")
    private val bloomShaFile = File(dir, "phish.bloom.sha256")

    val verifier by lazy { FeedVerifier(BuildConfig.FEED_PUBLIC_KEY) }

    fun load(): ThreatFeed? {
        if (!gzFile.exists() || !sigFile.exists()) return null
        return when (val r = verifier.open(gzFile.readBytes(), sigFile.readBytes())) {
            is FeedResult.Accepted -> r.feed
            else -> null
        }
    }

    /** Saqlangan filtr — faqat diskdagi fayl yozilgan paytdagi xeshiga mos boʻlsa. */
    fun loadBloom(): DomainBloom? = runCatching {
        if (!bloomFile.exists() || !bloomShaFile.exists()) return null
        val data = bloomFile.readBytes()
        if (sha256(data) != bloomShaFile.readText().trim()) return null
        DomainBloom.parse(data)
    }.getOrNull()

    /** Saqlangan filtr xeshi (yangisini yuklash kerakmi — shuni bilish uchun). */
    fun storedBloomSha(): String? = bloomShaFile.takeIf { it.exists() }?.readText()?.trim()

    fun hasBloom(): Boolean = bloomFile.exists()

    /** Faqat [FeedVerifier.open] qabul qilgan baytlarni saqlang. Avval vaqtinchalik faylga, keyin almashtirish. */
    fun save(gz: ByteArray, sig: ByteArray, bloom: ByteArray? = null) {
        if (bloom != null) {
            replace(bloomFile, bloom)
            replace(bloomShaFile, sha256(bloom).toByteArray())
        }
        replace(gzFile, gz)
        replace(sigFile, sig)
    }

    private fun replace(target: File, bytes: ByteArray) {
        val tmp = File(dir, target.name + ".tmp")
        tmp.writeBytes(bytes)
        tmp.renameTo(target)
    }

    companion object {
        fun sha256(data: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
    }
}
