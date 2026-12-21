package uz.himoyachi.scanner

import android.Manifest
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import uz.himoyachi.core.AppProfile
import uz.himoyachi.core.AppRisk
import uz.himoyachi.core.AppRiskEngine
import java.io.File
import java.security.MessageDigest

/**
 * Oʻrnatilgan ilovalar haqida ma’lumot yigʻadi va ularni xavf dvigateliga beradi.
 * Hamma ishlar fon oqimida bajarilishi kerak (APK xeshini hisoblash sekin).
 */
class AppInventory(private val context: Context, private val engine: AppRiskEngine) {

    private val pm: PackageManager = context.packageManager

    private val flags = PackageManager.GET_PERMISSIONS or
        PackageManager.GET_SERVICES or
        PackageManager.GET_RECEIVERS or
        SigningCerts.flag

    /** Hozir yoqilgan Accessibility, bildirishnoma oʻquvchi va admin paketlari. */
    private class SystemGrants(val accessibility: Set<String>, val listeners: Set<String>, val admins: Set<String>)

    private fun systemGrants(): SystemGrants {
        fun pkgsOf(key: String): Set<String> =
            (Settings.Secure.getString(context.contentResolver, key) ?: "")
                .split(':').mapNotNull { it.substringBefore('/', "").ifEmpty { null } }.toSet()
        val admins = context.getSystemService(DevicePolicyManager::class.java)
            ?.activeAdmins.orEmpty().map { it.packageName }.toSet()
        return SystemGrants(
            pkgsOf(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
            pkgsOf("enabled_notification_listeners"),
            admins,
        )
    }

    private var grants: SystemGrants = systemGrants()

    fun scanAll(computeHashes: Boolean = true): List<AppRisk> {
        grants = systemGrants()
        return installedPackages()
            .filter { it.packageName != context.packageName }
            .map { engine.evaluate(profile(it, computeHashes)) }
            .sortedByDescending { it.score }
    }

    fun scanPackage(packageName: String): AppRisk? = runCatching {
        grants = systemGrants()
        engine.evaluate(profile(packageInfo(packageName), computeHash = true))
    }.getOrNull()

    private fun installedPackages(): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(flags)
        }

    private fun packageInfo(name: String): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(name, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(name, flags)
        }

    private fun profile(info: PackageInfo, computeHash: Boolean): AppProfile {
        val ai: ApplicationInfo = info.applicationInfo!!
        val isSystem = ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        val services = info.services.orEmpty()
        val receivers = info.receivers.orEmpty()

        return AppProfile(
            packageName = info.packageName,
            label = ai.loadLabel(pm).toString(),
            installerPackage = installerOf(info.packageName),
            requestedPermissions = info.requestedPermissions?.toSet().orEmpty(),
            hasAccessibilityService = services.any { it.permission == Manifest.permission.BIND_ACCESSIBILITY_SERVICE },
            hasNotificationListener = services.any { it.permission == Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE },
            hasDeviceAdmin = receivers.any { it.permission == Manifest.permission.BIND_DEVICE_ADMIN },
            hasLauncherIcon = hasLauncher(info.packageName),
            isSystemApp = isSystem,
            targetSdk = ai.targetSdkVersion,
            sha256 = if (computeHash) sha256(ai.sourceDir) else null,
            grantedPermissions = granted(info),
            accessibilityEnabled = info.packageName in grants.accessibility,
            notificationAccessGranted = info.packageName in grants.listeners,
            deviceAdminActive = info.packageName in grants.admins,
            signerSha1 = SigningCerts.digests(info, "SHA-1"),
        )
    }

    private fun granted(info: PackageInfo): Set<String> {
        val perms = info.requestedPermissions ?: return emptySet()
        val flags = info.requestedPermissionsFlags ?: return emptySet()
        val out = perms.filterIndexed { i, _ ->
            (flags.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
        }.toMutableSet()
        // "Ekran ustida oyna" oddiy ruxsat emas, AppOps orqali beriladi.
        if (Manifest.permission.SYSTEM_ALERT_WINDOW in perms && overlayAllowed(info)) {
            out += Manifest.permission.SYSTEM_ALERT_WINDOW
        }
        return out
    }

    private fun overlayAllowed(info: PackageInfo): Boolean = runCatching {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val uid = info.applicationInfo!!.uid
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, uid, info.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, uid, info.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    private fun installerOf(pkg: String): String? = runCatching {
        if (Build.VERSION.SDK_INT >= 30) {
            pm.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(pkg)
        }
    }.getOrNull()

    private fun hasLauncher(pkg: String): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        val found = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return found.isNotEmpty()
    }

    private fun sha256(path: String?): String? = runCatching {
        val file = File(path ?: return null)
        if (file.length() > MAX_HASH_BYTES) return null
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private companion object {
        /** Juda katta APK’lar (oʻyinlar) xeshlanmaydi: batareyani tejash uchun. */
        const val MAX_HASH_BYTES = 300L * 1024 * 1024
    }
}
