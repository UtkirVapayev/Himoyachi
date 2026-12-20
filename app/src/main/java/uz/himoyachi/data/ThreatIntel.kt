package uz.himoyachi.data

import android.content.Context
import uz.himoyachi.core.AppRiskEngine
import uz.himoyachi.core.PhishingDetector
import uz.himoyachi.core.ScamTextDetector

/**
 * Tahdidlar bazasi va ular asosida qurilgan dvigatellar.
 *
 * v0.1: ro'yxatlar ilova ichidagi assets fayllardan o'qiladi.
 * Keyingi bosqich: imzolangan yangilanishlarni serverdan yuklab olish.
 */
class ThreatIntel(
    val riskEngine: AppRiskEngine,
    val phishing: PhishingDetector,
    val scamText: ScamTextDetector,
) {
    companion object {
        fun load(context: Context): ThreatIntel {
            val hashes = readList(context, "malware_sha256.txt").map { it.lowercase() }.toSet()
            val domains = readList(context, "phishing_domains.txt")
            val phishing = PhishingDetector(blockedDomains = domains)
            return ThreatIntel(
                riskEngine = AppRiskEngine(knownMalwareHashes = hashes),
                phishing = phishing,
                scamText = ScamTextDetector(phishing),
            )
        }

        private fun readList(context: Context, asset: String): List<String> =
            runCatching {
                context.assets.open(asset).bufferedReader().useLines { lines ->
                    lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
                }
            }.getOrDefault(emptyList())
    }
}
