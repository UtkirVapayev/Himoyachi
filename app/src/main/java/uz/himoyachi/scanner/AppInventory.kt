package uz.himoyachi.scanner

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import uz.himoyachi.core.AppProfile
import uz.himoyachi.core.AppRisk
import uz.himoyachi.core.AppRiskEngine
import java.io.File
import java.security.MessageDigest

/**
 * O'rnatilgan ilovalar haqida ma'lumot yig'adi va ularni xavf dvigateliga beradi.
 * Hamma ishlar fon oqimida bajarilishi kerak (APK xeshini hisoblash sekin).
 */
class AppInventory(private val context: Context, private val engine: AppRiskEngine) {

    private val pm: PackageManager = context.packageManager

    private val flags = PackageManager.GET_PERMISSIONS or
        PackageManager.GET_SERVICES or
        PackageManager.GET_RECEIVERS

    fun scanAll(computeHashes: Boolean = true): List<AppRisk> =
        installedPackages()
            .filter { it.packageName != context.packageName }
            .map { engine.evaluate(profile(it, computeHashes)) }
            .sortedByDescending { it.score }

    fun scanPackage(packageName: String): AppRisk? = runCatching {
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
        )
    }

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
        /** Juda katta APK'lar (o'yinlar) xeshlanmaydi: batareyani tejash uchun. */
        const val MAX_HASH_BYTES = 300L * 1024 * 1024
    }
}
