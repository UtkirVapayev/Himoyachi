package uz.himoyachi.data

import android.content.Context
import uz.himoyachi.core.AppRiskEngine
import uz.himoyachi.core.PhishingDetector
import uz.himoyachi.core.ScamTextDetector
import uz.himoyachi.core.ThreatFeed

/**
 * Tahdidlar bazasi va ular asosida qurilgan dvigatellar.
 *
 * Ikki manba birlashtiriladi: ilova ichidagi boshlang'ich ro'yxatlar (assets)
 * va serverdan kelgan, imzosi tekshirilgan oxirgi yangilanish ([FeedStore]).
 * Yangilanish kelganda butun obyekt yangisiga almashtiriladi.
 */
class ThreatIntel(
    val riskEngine: AppRiskEngine,
    val phishing: PhishingDetector,
    val scamText: ScamTextDetector,
    val feed: ThreatFeed?,
    val domainCount: Int,
    val hashCount: Int,
    val knownHashes: Set<String>,
) {
    companion object {
        fun load(context: Context): ThreatIntel {
            val feed = FeedStore(context).load()
            val hashes = readList(context, "malware_sha256.txt").map { it.lowercase() }.toSet() + feed?.sha256.orEmpty()
            val domains = readList(context, "phishing_domains.txt").toSet() + feed?.domains.orEmpty()
            val phishing = PhishingDetector(blockedDomains = domains)
            return ThreatIntel(
                riskEngine = AppRiskEngine(knownMalwareHashes = hashes),
                phishing = phishing,
                scamText = ScamTextDetector(phishing),
                feed = feed,
                domainCount = domains.size,
                hashCount = hashes.size,
                knownHashes = hashes,
            )
        }

        private fun readList(context: Context, asset: String): List<String> =
            runCatching {
                context.assets.open(asset).bufferedReader().useLines { lines ->
                    lines.map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.toList()
                }
            }.getOrDefault(emptyList())
    }
}
