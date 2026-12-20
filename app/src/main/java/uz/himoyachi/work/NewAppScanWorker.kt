package uz.himoyachi.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.himoyachi.core.RiskLevel
import uz.himoyachi.guard.Alerts
import uz.himoyachi.intel
import uz.himoyachi.scanner.AppInventory
import java.util.concurrent.TimeUnit

/**
 * Yangi o'rnatilgan va yangilangan ilovalarni tekshiradi.
 *
 * Ikki yo'l bilan ishga tushadi: ilova jarayoni tirik bo'lsa — o'rnatilish
 * hodisasi bilan darhol; aks holda — har 15 daqiqada PackageManager'dagi
 * o'zgarishlar ro'yxati bo'yicha (Android 8+ hodisalarni manifest orqali bermaydi).
 */
class NewAppScanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val prefs = ctx.getSharedPreferences("scan", Context.MODE_PRIVATE)
        val inventory = AppInventory(ctx, ctx.intel.riskEngine)

        val targets: List<String> = inputData.getString(KEY_PACKAGE)?.let { listOf(it) } ?: run {
            val seq = prefs.getInt("seq", 0)
            val changed = ctx.packageManager.getChangedPackages(seq)
            if (changed != null) prefs.edit().putInt("seq", changed.sequenceNumber).apply()
            changed?.packageNames.orEmpty()
        }

        val notified = prefs.getStringSet("notified", emptySet())!!.toMutableSet()
        for (pkg in targets) {
            val risk = inventory.scanPackage(pkg) ?: continue // o'chirilgan ilova
            val mark = "$pkg:${risk.profile.sha256 ?: risk.score}"
            if (risk.level >= RiskLevel.HIGH && mark !in notified) {
                Alerts.appThreat(ctx, risk)
                notified += mark
            }
        }
        prefs.edit().putStringSet("notified", notified).apply()
        Result.success()
    }

    companion object {
        private const val KEY_PACKAGE = "package"

        fun schedule(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.enqueueUniquePeriodicWork(
                "new-app-scan", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<NewAppScanWorker>(15, TimeUnit.MINUTES).build(),
            )
            // Ilova jarayoni ishlab turganda o'rnatilishni darhol ushlaymiz.
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(context.applicationContext, object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    val pkg = intent.data?.schemeSpecificPart ?: return
                    wm.enqueue(
                        OneTimeWorkRequestBuilder<NewAppScanWorker>()
                            .setInputData(workDataOf(KEY_PACKAGE to pkg))
                            .build(),
                    )
                }
            }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }
}
