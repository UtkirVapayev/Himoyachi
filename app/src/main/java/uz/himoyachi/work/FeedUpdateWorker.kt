package uz.himoyachi.work

import android.content.Context
import android.net.ConnectivityManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.himoyachi.BuildConfig
import uz.himoyachi.HimoyachiApp
import uz.himoyachi.core.DomainBloom
import uz.himoyachi.core.FeedResult
import uz.himoyachi.core.RiskLevel
import uz.himoyachi.data.FeedStore
import uz.himoyachi.guard.Alerts
import uz.himoyachi.intel
import uz.himoyachi.scanner.AppInventory
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Tahdidlar bazasini serverdan yangilaydi.
 *
 * Tartib: yuklab olish → imzoni tekshirish → versiya yangiroqmi → saqlash →
 * dvigatellarni qayta yuklash → yangi xeshlar bilan oʻrnatilgan ilovalarni qayta tekshirish.
 * Imzo notoʻgʻri boʻlsa baza butunlay rad etiladi va eski baza ishlashda davom etadi.
 */
class FeedUpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()

        val (gz, sig) = try {
            download(BuildConfig.FEED_URL + "feed.txt.gz", MAX_BYTES) to download(BuildConfig.FEED_URL + "feed.sig", 4096)
        } catch (e: Exception) {
            prefs.edit().putString(KEY_LAST_RESULT, "Internet yoki server xatosi").apply()
            return@withContext if (runAttemptCount < 3) Result.retry() else Result.failure()
        }

        val store = FeedStore(ctx)
        val current = ctx.intel.feed?.version ?: 0
        val message = when (val r = store.verifier.open(gz, sig, current)) {
            is FeedResult.Accepted -> {
                val bloom = when (val b = fetchBloomIfNeeded(ctx, store, r.feed.bloomSha256)) {
                    BloomFetch.Corrupt -> {
                        prefs.edit().putString(KEY_LAST_RESULT, "Fishing filtri imzoga mos emas — rad etildi").apply()
                        return@withContext Result.retry()
                    }
                    is BloomFetch.Got -> b.bytes
                    BloomFetch.NotNeeded, BloomFetch.Deferred -> null
                }
                val oldHashes = ctx.intel.knownHashes
                store.save(gz, sig, bloom)
                (ctx as HimoyachiApp).reloadIntel()
                rescanForNewHashes(ctx, r.feed.sha256 - oldHashes)
                "Yangilandi"
            }
            is FeedResult.NotNewer -> "Baza eng soʻnggi versiyada"
            FeedResult.BadSignature -> "Imzo notoʻgʻri — yangilanish rad etildi"
            is FeedResult.Malformed -> "Baza fayli buzilgan — rad etildi"
        }
        prefs.edit().putString(KEY_LAST_RESULT, message).apply()
        Result.success(workDataOf(KEY_LAST_RESULT to message))
    }

    private sealed class BloomFetch {
        data object NotNeeded : BloomFetch()
        /** Mobil internet: katta faylni Wi-Fi’gacha kutamiz, eski filtr ishlayveradi. */
        data object Deferred : BloomFetch()
        data object Corrupt : BloomFetch()
        class Got(val bytes: ByteArray) : BloomFetch()
    }

    private fun fetchBloomIfNeeded(ctx: Context, store: FeedStore, expectedSha: String?): BloomFetch {
        if (expectedSha == null || expectedSha == store.storedBloomSha()) return BloomFetch.NotNeeded
        val metered = ctx.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
        if (metered && store.hasBloom()) return BloomFetch.Deferred
        val bytes = download(BuildConfig.FEED_URL + "phish.bloom", MAX_BYTES)
        // Fayl imzolangan bazadagi xeshga mos boʻlishi va toʻgʻri oʻqilishi shart.
        if (FeedStore.sha256(bytes) != expectedSha || runCatching { DomainBloom.parse(bytes) }.isFailure) {
            return BloomFetch.Corrupt
        }
        return BloomFetch.Got(bytes)
    }

    /** Yangi qoʻshilgan xeshlar oʻrnatilgan ilovalarga mos kelsa — ogohlantirish. */
    private fun rescanForNewHashes(ctx: Context, newHashes: Set<String>) {
        if (newHashes.isEmpty()) return
        AppInventory(ctx, ctx.intel.riskEngine).scanAll()
            .filter { it.level == RiskLevel.CRITICAL && it.profile.sha256 in newHashes }
            .forEach { Alerts.appThreat(ctx, it) }
    }

    private fun download(url: String, limit: Int): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "Himoyachi/${BuildConfig.VERSION_NAME}")
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            val out = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    check(out.size() + n <= limit) { "Fayl juda katta" }
                    out.write(buf, 0, n)
                }
            }
            return out.toByteArray()
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val PREFS = "feed"
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_LAST_RESULT = "last_result"
        const val UNIQUE_NOW = "feed-update-now"
        private const val MAX_BYTES = 25 * 1024 * 1024

        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "feed-update", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<FeedUpdateWorker>(6, TimeUnit.HOURS).setConstraints(network).build(),
            )
        }

        fun updateNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_NOW, ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<FeedUpdateWorker>().setConstraints(network).build(),
            )
        }
    }
}
