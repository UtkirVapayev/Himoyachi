package uz.himoyachi.scanner

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.security.MessageDigest

/** Ilova imzo sertifikatlari va ularning izlari. */
object SigningCerts {
    val flag: Int
        get() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

    fun of(info: PackageInfo): List<Signature> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val si = info.signingInfo ?: return emptyList()
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        return sigs.orEmpty().toList()
    }

    /** "SHA-1" yoki "SHA-256" izlari, katta harflarda (stalkerware koʻrsatkichlari shu formatda). */
    fun digests(info: PackageInfo, algorithm: String): Set<String> = of(info).map { sig ->
        MessageDigest.getInstance(algorithm).digest(sig.toByteArray()).joinToString("") { "%02X".format(it) }
    }.toSet()
}
