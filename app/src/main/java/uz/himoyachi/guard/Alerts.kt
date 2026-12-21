package uz.himoyachi.guard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import uz.himoyachi.R
import uz.himoyachi.core.AppRisk
import uz.himoyachi.core.AppRiskEngine
import uz.himoyachi.core.CallAction
import uz.himoyachi.core.CallVerdict
import uz.himoyachi.core.TextAnalysis
import uz.himoyachi.core.TextVerdict
import uz.himoyachi.core.WifiAssessment
import uz.himoyachi.ui.MainActivity

/** Barcha ogohlantirishlar: har birida "nima boʻldi" va "nima qilish kerak". */
object Alerts {
    const val CH_THREATS = "threats"
    const val CH_PROTECTION = "protection"
    const val ID_VPN = 1
    const val ID_WIFI = 2
    const val ID_CALL = 3

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_THREATS, "Xavf ogohlantirishlari", NotificationManager.IMPORTANCE_HIGH),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_PROTECTION, "Himoya holati", NotificationManager.IMPORTANCE_LOW),
        )
    }

    fun vpnNotification(context: Context) = NotificationCompat.Builder(context, CH_PROTECTION)
        .setSmallIcon(R.drawable.ic_shield)
        .setContentTitle("Veb himoya yoqilgan")
        .setContentText("Fishing saytlar avtomatik toʻsib qoʻyiladi")
        .setContentIntent(openApp(context))
        .setOngoing(true)
        .build()

    fun appThreat(context: Context, risk: AppRisk) {
        if (risk.findings.any { it.code == AppRiskEngine.STALKERWARE }) return stalkerware(context, risk)
        val pkg = risk.profile.packageName
        val uninstall = PendingIntent.getActivity(
            context, pkg.hashCode(),
            Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val reason = risk.findings.firstOrNull()?.messageUz.orEmpty()
        post(
            context, pkg.hashCode(),
            NotificationCompat.Builder(context, CH_THREATS)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle("${risk.level.labelUz}: ${risk.profile.label}")
                .setContentText(reason)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$reason\n\nAgar bu ilovani oʻzingiz oʻrnatmagan boʻlsangiz, uni oʻchiring."))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openApp(context))
                .addAction(0, "Oʻchirish", uninstall)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun unsafeWifi(context: Context, a: WifiAssessment) = post(
        context, ID_WIFI,
        NotificationCompat.Builder(context, CH_THREATS)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("Xavfli Wi-Fi tarmogʻi")
            .setContentText(a.reasonsUz.firstOrNull())
            .setStyle(NotificationCompat.BigTextStyle().bigText((a.reasonsUz + a.adviceUz).joinToString("\n\n")))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build(),
    )

    /**
     * Kuzatuv dasturi topilganda. Telefonni boshqa odam koʻrishi mumkinligini hisobga olib,
     * qulflangan ekranda faqat umumiy matn koʻrinadi, ilova nomi va "Oʻchirish" tugmasi yoʻq:
     * dasturni oʻchirish uni oʻrnatgan odamga bildirilishi mumkin — avval xavfsizlik rejasi.
     */
    private fun stalkerware(context: Context, risk: AppRisk) {
        val generic = NotificationCompat.Builder(context, CH_THREATS)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("Himoyachi: muhim xavfsizlik ogohlantirishi")
            .setContentText("Batafsil koʻrish uchun ilovani oching")
            .build()
        post(
            context, risk.profile.packageName.hashCode(),
            NotificationCompat.Builder(context, CH_THREATS)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle("Kuzatuv dasturi topildi")
                .setContentText("Telefoningizda sizni kuzatishi mumkin boʻlgan dastur bor")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "Telefoningizda xabarlar, qoʻngʻiroqlar va joylashuvni boshqa odamga yuborishi mumkin boʻlgan dastur topildi.\n\n" +
                            "Uni oʻchirishdan oldin oʻylab koʻring: oʻrnatgan odam buni sezishi mumkin. " +
                            "Ilovani ochib, batafsil ma’lumot va yordam raqamlarini koʻring.",
                    ),
                )
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(generic)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun callWarning(context: Context, v: CallVerdict) {
        val title = if (v.action == CallAction.BLOCK) "Firibgar raqam bloklandi" else "Ehtiyot: shubhali qoʻngʻiroq"
        val body = (v.reasonsUz + "Hech kimga SMS kod, karta raqami yoki CVV aytmang — bank xodimi ularni hech qachon soʻramaydi. " +
            "Shubha boʻlsa, goʻshakni qoʻyib, bankning rasmiy raqamiga oʻzingiz qoʻngʻiroq qiling.").joinToString("\n\n")
        post(
            context, ID_CALL,
            NotificationCompat.Builder(context, CH_THREATS)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle(title + (v.number?.let { ": $it" } ?: ""))
                .setContentText(v.reasonsUz.firstOrNull())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun phishingBlocked(context: Context, domain: String) = post(
        context, domain.hashCode(),
        NotificationCompat.Builder(context, CH_THREATS)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("Xavfli sayt toʻsildi")
            .setContentText(domain)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$domain — fishing belgilari bor. Bu saytga karta ma’lumotlari yoki kodlarni kiritmang."))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build(),
    )

    fun scamMessage(context: Context, analysis: TextAnalysis, sourceApp: String, key: Int) {
        val title = if (analysis.verdict == TextVerdict.SCAM) "Firibgarlik xabari: $sourceApp" else "Shubhali xabar: $sourceApp"
        val body = analysis.reasons.joinToString("\n• ", prefix = "• ") +
            "\n\nHech kimga SMS kod, karta raqami yoki CVV aytmang. Havolalarni ochmang."
        post(
            context, key,
            NotificationCompat.Builder(context, CH_THREATS)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle(title)
                .setContentText(analysis.reasons.firstOrNull())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun openApp(context: Context) = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun post(context: Context, id: Int, n: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
            // Foydalanuvchi bildirishnomalarga ruxsat bermagan.
        }
    }
}
