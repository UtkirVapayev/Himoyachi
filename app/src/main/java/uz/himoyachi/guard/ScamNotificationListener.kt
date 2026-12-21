package uz.himoyachi.guard

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import uz.himoyachi.core.TextVerdict
import uz.himoyachi.intel

/**
 * SMS va messenjerlardan kelgan xabarlarni telefon ichida tahlil qiladi.
 * Xabar matni saqlanmaydi va hech qayerga yuborilmaydi.
 */
class ScamNotificationListener : NotificationListenerService() {

    /** Bir xil xabar uchun qayta ogohlantirmaslik. */
    private val seen = object : LinkedHashMap<Int, Unit>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Unit>?) = size > 200
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.isOngoing) return
        val n = sbn.notification ?: return
        if (!isMessaging(sbn.packageName, n)) return

        val text = extractText(n) ?: return
        val key = (sbn.packageName + text).hashCode()
        synchronized(seen) {
            if (seen.containsKey(key)) return
            seen[key] = Unit
        }

        val analysis = intel.scamText.analyze(text, CallContext.messageContext(this))
        if (analysis.verdict != TextVerdict.CLEAN) {
            Alerts.scamMessage(this, analysis, appLabel(sbn.packageName), key)
        }
    }

    private fun isMessaging(pkg: String, n: Notification): Boolean =
        pkg in MESSENGERS ||
            pkg == Telephony.Sms.getDefaultSmsPackage(this) ||
            n.category == Notification.CATEGORY_MESSAGE

    private fun extractText(n: Notification): String? {
        val e = n.extras ?: return null
        val parts = buildList {
            e.getCharSequence(Notification.EXTRA_TITLE)?.let { add(it) }
            (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.let { add(it) }
            e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.let { addAll(it) }
        }
        return parts.joinToString("\n").takeIf { it.isNotBlank() }
    }

    private fun appLabel(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    companion object {
        private val MESSENGERS = setOf(
            "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
            "com.whatsapp", "com.whatsapp.w4b", "com.viber.voip", "com.imo.android.imoim",
            "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms",
            "ru.oneme.app", "com.instagram.android", "com.facebook.orca",
        )

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, ScamNotificationListener::class.java).flattenToString()
            return flat.split(':').any { it == me }
        }
    }
}
