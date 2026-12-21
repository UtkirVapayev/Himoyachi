package uz.himoyachi.data

import android.content.Context
import uz.himoyachi.BuildConfig
import uz.himoyachi.core.FeedResult
import uz.himoyachi.core.FeedVerifier
import uz.himoyachi.core.ThreatFeed
import java.io.File

/**
 * Tasdiqlangan oxirgi bazani ilovaning shaxsiy papkasida saqlaydi.
 * O'qishda imzo qayta tekshiriladi: diskdagi fayl o'zgartirilgan bo'lsa, u ishlatilmaydi.
 */
class FeedStore(context: Context) {
    private val dir = File(context.filesDir, "feed").apply { mkdirs() }
    private val gzFile = File(dir, "feed.txt.gz")
    private val sigFile = File(dir, "feed.sig")

    val verifier by lazy { FeedVerifier(BuildConfig.FEED_PUBLIC_KEY) }

    fun load(): ThreatFeed? {
        if (!gzFile.exists() || !sigFile.exists()) return null
        return when (val r = verifier.open(gzFile.readBytes(), sigFile.readBytes())) {
            is FeedResult.Accepted -> r.feed
            else -> null
        }
    }

    /** Faqat [FeedVerifier.open] qabul qilgan baytlarni saqlang. Avval vaqtinchalik faylga, keyin almashtirish. */
    fun save(gz: ByteArray, sig: ByteArray) {
        val tmpGz = File(dir, "feed.txt.gz.tmp").apply { writeBytes(gz) }
        val tmpSig = File(dir, "feed.sig.tmp").apply { writeBytes(sig) }
        tmpGz.renameTo(gzFile)
        tmpSig.renameTo(sigFile)
    }
}
