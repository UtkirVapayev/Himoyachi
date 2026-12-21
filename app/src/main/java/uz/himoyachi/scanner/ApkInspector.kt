package uz.himoyachi.scanner

import android.Manifest
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.graphics.drawable.toBitmap
import uz.himoyachi.core.AppProfile
import uz.himoyachi.core.AppRisk
import uz.himoyachi.core.AppRiskEngine
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * O'rnatilmagan APK faylni tekshiradi (masalan, Telegram'da kelgan fayl).
 *
 * Fayl vaqtincha ilovaning shaxsiy keshiga nusxalanadi, tahlil qilinadi va darhol o'chiriladi.
 * Fayl hech qachon ishga tushirilmaydi va o'rnatilmaydi.
 */
class ApkInspector(private val context: Context, private val engine: AppRiskEngine) {

    data class Report(
        val fileName: String,
        val sizeBytes: Long,
        val risk: AppRisk?,
        val icon: Bitmap?,
        /** Faylni o'qib bo'lmagan bo'lsa — sababi. */
        val error: String? = null,
    )

    private val pm: PackageManager = context.packageManager

    fun inspect(uri: Uri): Report {
        val name = displayName(uri)
        if (uri.scheme != "content") return Report(name, 0, null, null, "Bu fayl turini ochib bo'lmaydi")

        val dir = File(context.cacheDir, "apk-check").apply { mkdirs() }
        val tmp = File(dir, UUID.randomUUID().toString() + ".apk")
        try {
            val (size, sha) = copyWithHash(uri, tmp)
                ?: return Report(name, 0, null, null, "Fayl juda katta yoki uni o'qib bo'lmadi")

            val info = archiveInfo(tmp.path)
                ?: return Report(name, size, null, null, "Bu Android ilovasi emas yoki fayl buzilgan. Uni ochmang.")
            val ai = info.applicationInfo!!.apply {
                sourceDir = tmp.path
                publicSourceDir = tmp.path
            }
            val icon = runCatching { ai.loadIcon(pm).toBitmap(128, 128) }.getOrNull()
            val profile = AppProfile(
                packageName = info.packageName,
                label = ai.loadLabel(pm).toString(),
                installerPackage = null, // telefonga rasmiy do'kondan kelmagan
                requestedPermissions = info.requestedPermissions?.toSet().orEmpty(),
                hasAccessibilityService = info.services.orEmpty().any { it.permission == Manifest.permission.BIND_ACCESSIBILITY_SERVICE },
                hasNotificationListener = info.services.orEmpty().any { it.permission == Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE },
                hasDeviceAdmin = info.receivers.orEmpty().any { it.permission == Manifest.permission.BIND_DEVICE_ADMIN },
                // Arxivdan ilova belgisi bor-yo'qligini ishonchli bilib bo'lmaydi — xato signal bermaslik uchun "bor" deymiz.
                hasLauncherIcon = true,
                isSystemApp = false,
                targetSdk = ai.targetSdkVersion,
                sha256 = sha,
                impersonates = impersonatedApp(info),
            )
            return Report(name, size, engine.evaluate(profile), icon)
        } finally {
            tmp.delete()
        }
    }

    private fun copyWithHash(uri: Uri, target: File): Pair<Long, String>? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        context.contentResolver.openInputStream(uri)!!.use { raw ->
            DigestInputStream(raw, md).use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return null
                        out.write(buf, 0, n)
                    }
                }
            }
        }
        total to md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun archiveInfo(path: String): PackageInfo? {
        val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or signingFlag()
        return if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, flags)
        }
    }

    /**
     * Shu paket nomi bilan o'rnatilgan ilova bor, lekin imzolari umuman mos kelmasa —
     * fayl o'sha ilovaning soxta nusxasi. Imzo mos kelsa, bu oddiy yangilanish.
     */
    private fun impersonatedApp(archive: PackageInfo): String? = runCatching {
        val installed = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(archive.packageName, PackageManager.PackageInfoFlags.of(signingFlag().toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(archive.packageName, signingFlag())
        }
        val a = signers(archive)
        val b = signers(installed)
        if (a.isEmpty() || b.isEmpty() || a.intersect(b).isNotEmpty()) return null
        installed.applicationInfo!!.loadLabel(pm).toString()
    }.getOrNull() // o'rnatilmagan — taqqoslaydigan narsa yo'q

    private fun signingFlag(): Int =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

    private fun signers(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val si = info.signingInfo ?: return emptySet()
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        return sigs.orEmpty().map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun displayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "fayl.apk"

    private companion object {
        const val MAX_BYTES = 400L * 1024 * 1024
    }
}
