package uz.himoyachi.data

import android.content.Context
import uz.himoyachi.core.AppRiskEngine
import uz.himoyachi.core.MalwareModel
import uz.himoyachi.core.CallRules
import uz.himoyachi.core.PhishingDetector
import uz.himoyachi.core.ScamTextDetector
import uz.himoyachi.core.StalkerwareIndex
import uz.himoyachi.core.ThreatFeed

/**
 * Tahdidlar bazasi va ular asosida qurilgan dvigatellar.
 *
 * Ikki manba birlashtiriladi: ilova ichidagi boshlangʻich roʻyxatlar (assets)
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
    val callRules: CallRules,
) {
    companion object {
        fun load(context: Context): ThreatIntel {
            val store = FeedStore(context)
            val feed = store.load()
            val bloom = store.loadBloom()
            val hashes = readList(context, "malware_sha256.txt").map { it.lowercase() }.toSet() + feed?.sha256.orEmpty()
            val domains = readList(context, "phishing_domains.txt").toSet() + feed?.domains.orEmpty()
            val phishing = PhishingDetector(
                blockedDomains = domains,
                officialDomains = PhishingDetector.DEFAULT_OFFICIAL_DOMAINS + feed?.allow.orEmpty(),
                bloom = bloom,
                exactAllow = feed?.allowExact.orEmpty(),
            )
            return ThreatIntel(
                riskEngine = AppRiskEngine(
                    knownMalwareHashes = hashes,
                    stalkerware = StalkerwareIndex(feed?.stalkerPackages.orEmpty(), feed?.stalkerCerts.orEmpty()),
                    model = loadModel(context),
                ),
                phishing = phishing,
                scamText = ScamTextDetector(phishing),
                feed = feed,
                domainCount = domains.size + (bloom?.count ?: 0),
                hashCount = hashes.size,
                knownHashes = hashes,
                callRules = CallRules(feed?.phones.orEmpty()),
            )
        }

        /** AI modeli buzilgan yoki yo'q bo'lsa — ilova usiz, faqat qoidalar bilan ishlaydi. */
        private fun loadModel(context: Context): MalwareModel? = runCatching {
            MalwareModel.parse(context.assets.open("ml_model.txt").bufferedReader().readText())
        }.getOrNull()

        private fun readList(context: Context, asset: String): List<String> =
            runCatching {
                context.assets.open(asset).bufferedReader().useLines { lines ->
                    lines.map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.toList()
                }
            }.getOrDefault(emptyList())
    }
}
