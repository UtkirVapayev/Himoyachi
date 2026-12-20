package uz.himoyachi.audit

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import uz.himoyachi.core.DeviceCheck
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Telefon sozlamalarini xavfsizlik nuqtai nazaridan tekshiradi.
 * Har bir band uchun tuzatish sahifasini ochadigan [fixIntent] bor.
 */
class DeviceAuditor(private val context: Context) {

    fun run(): List<DeviceCheck> = listOf(
        screenLock(),
        securityPatch(),
        osVersion(),
        developerOptions(),
        usbDebugging(),
        rootIndicators(),
        encryption(),
    )

    fun fixIntent(checkId: String): Intent? = when (checkId) {
        "screen_lock" -> Intent(Settings.ACTION_SECURITY_SETTINGS)
        "security_patch", "os_version" -> Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
        "developer_options", "usb_debugging" -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        "encryption" -> Intent(Settings.ACTION_SECURITY_SETTINGS)
        else -> null
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun screenLock(): DeviceCheck {
        val km = context.getSystemService(KeyguardManager::class.java)
        return DeviceCheck(
            "screen_lock", "Ekran qulfi", km?.isDeviceSecure == true, 20,
            "PIN-kod, parol yoki barmoq izi bilan qulf o'rnating: telefon yo'qolsa ma'lumotlaringizni himoya qiladi.",
        )
    }

    private fun securityPatch(): DeviceCheck {
        val age = runCatching {
            ChronoUnit.DAYS.between(LocalDate.parse(Build.VERSION.SECURITY_PATCH), LocalDate.now())
        }.getOrDefault(Long.MAX_VALUE)
        return DeviceCheck(
            "security_patch", "Xavfsizlik yangilanishi (${Build.VERSION.SECURITY_PATCH})", age <= 90, 20,
            "Oxirgi yangilanish 90 kundan eski. Sozlamalar → Tizim → Yangilanishlar bo'limini tekshiring.",
        )
    }

    private fun osVersion(): DeviceCheck = DeviceCheck(
        "os_version", "Android ${Build.VERSION.RELEASE}", Build.VERSION.SDK_INT >= 30, 10,
        "Android 11 dan eski versiyalar zamonaviy himoya funksiyalariga ega emas. Iloji bo'lsa yangilang.",
    )

    private fun developerOptions(): DeviceCheck {
        val on = Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        return DeviceCheck(
            "developer_options", "Dasturchi rejimi o'chirilgan", !on, 5,
            "Dasturchi rejimi kerak bo'lmasa, uni o'chiring.",
        )
    }

    private fun usbDebugging(): DeviceCheck {
        val on = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        return DeviceCheck(
            "usb_debugging", "USB orqali tuzatish o'chirilgan", !on, 15,
            "USB debugging yoqilgan: kompyuterga ulanganda telefonni boshqarish mumkin. O'chiring.",
        )
    }

    private fun rootIndicators(): DeviceCheck {
        val suPaths = listOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/su", "/vendor/bin/su",
            "/data/local/bin/su", "/data/local/xbin/su", "/system/app/Superuser.apk",
        )
        val rooted = suPaths.any { File(it).exists() } || Build.TAGS?.contains("test-keys") == true
        return DeviceCheck(
            "root", "Tizim buzilmagan (root yo'q)", !rooted, 25,
            "Telefonda root belgilari bor: zararli dasturlar tizimni to'liq boshqarishi mumkin. Bank ilovalari ham ishlamasligi mumkin.",
        )
    }

    private fun encryption(): DeviceCheck {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val status = dpm?.storageEncryptionStatus ?: DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED
        val encrypted = status == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE ||
            status == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER
        return DeviceCheck(
            "encryption", "Xotira shifrlangan", encrypted, 10,
            "Xotira shifrlanmagan. Ekran qulfini o'rnating — zamonaviy telefonlarda shifrlash shu bilan yoqiladi.",
        )
    }
}
