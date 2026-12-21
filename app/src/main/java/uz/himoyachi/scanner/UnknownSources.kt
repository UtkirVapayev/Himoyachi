package uz.himoyachi.scanner

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import uz.himoyachi.core.AppRiskEngine

/**
 * "Noma’lum manbalardan oʻrnatish" ruxsati berilgan ilovalar (Telegram, brauzer, fayl menejeri...).
 * Rasmiy doʻkonlar bu ruxsatga tabiiy ravishda ega — ular roʻyxatga kirmaydi.
 */
object UnknownSources {
    data class App(val packageName: String, val label: String)

    private val EXCLUDED = AppRiskEngine.DEFAULT_TRUSTED_INSTALLERS + setOf(
        "com.android.packageinstaller", "com.google.android.packageinstaller", "com.android.shell",
    )

    fun allowedApps(context: Context): List<App> {
        val pm = context.packageManager
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return emptyList()
        val op = AppOpsManager.permissionToOp(Manifest.permission.REQUEST_INSTALL_PACKAGES) ?: return emptyList()
        val pkgs = if (Build.VERSION.SDK_INT >= 33) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        }
        return pkgs.asSequence()
            .filter { it.packageName != context.packageName && it.packageName !in EXCLUDED }
            .filter { Manifest.permission.REQUEST_INSTALL_PACKAGES in it.requestedPermissions.orEmpty() }
            .filter { info ->
                val uid = info.applicationInfo?.uid ?: return@filter false
                val mode = if (Build.VERSION.SDK_INT >= 29) {
                    ops.unsafeCheckOpNoThrow(op, uid, info.packageName)
                } else {
                    @Suppress("DEPRECATION")
                    ops.checkOpNoThrow(op, uid, info.packageName)
                }
                mode == AppOpsManager.MODE_ALLOWED
            }
            .map { App(it.packageName, it.applicationInfo!!.loadLabel(pm).toString()) }
            .sortedBy { it.label.lowercase() }
            .toList()
    }
}
