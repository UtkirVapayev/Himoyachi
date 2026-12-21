package uz.himoyachi.core

import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.zip.GZIPInputStream

/**
 * Tahdidlar bazasi yangilanishi ("feed").
 *
 * Fayl formati — oddiy matn (gzip bilan siqilgan):
 * ```
 * HIMOYACHI-FEED 1
 * version: 202612210600
 * created: 2026-12-21T06:00:00Z
 * [domains]
 * uzcard-bonus.top
 * [sha256]
 * 3f9a…(64 belgi)
 * ```
 * Siqilgan fayl ECDSA P-256 (SHA-256) bilan imzolanadi. Telefon imzoni ilova
 * ichiga yozilgan ochiq kalit bilan tekshiradi: imzosiz yoki o'zgartirilgan
 * baza hech qachon qabul qilinmaydi, hatto server buzilgan bo'lsa ham.
 */
data class ThreatFeed(
    val version: Long,
    val created: String,
    val domains: Set<String>,
    val sha256: Set<String>,
    /** Hech qachon to'silmaydigan domenlar (serverdagi oq ro'yxat). */
    val allow: Set<String> = emptySet(),
    /** Faqat o'zi himoyalangan domenlar (xostinglar): subdomenlari to'silishi mumkin. */
    val allowExact: Set<String> = emptySet(),
    /** Bloom filtri fayli (phish.bloom) SHA-256 xeshi: fayl imzolangan baza orqali tasdiqlanadi. */
    val bloomSha256: String? = null,
    val bloomCount: Int = 0,
    /** Tasdiqlangan firibgar telefon raqamlari (E.164). */
    val phones: Set<String> = emptySet(),
    /** Kuzatuv dasturlari: paket nomi → dastur nomi. */
    val stalkerPackages: Map<String, String> = emptyMap(),
    /** Kuzatuv dasturlari: imzo sertifikati SHA-1 → dastur nomi. */
    val stalkerCerts: Map<String, String> = emptyMap(),
)

object ThreatFeedFormat {
    const val MAGIC = "HIMOYACHI-FEED 1"
    const val MAX_UNCOMPRESSED_BYTES = 64L * 1024 * 1024

    private val DOMAIN = Regex("^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z][a-z0-9-]{0,61}[a-z0-9]$")
    private val SHA256 = Regex("^[0-9a-f]{64}$")
    private val PHONE = Regex("^\\+\\d{8,15}$")
    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val CERT_SHA1 = Regex("^[0-9A-F]{40}$")

    /** "kalit<TAB>qiymat" qatori; qiymat bo'lmasa — kalitning o'zi. */
    private fun pair(line: String): Pair<String, String>? {
        val k = line.substringBefore('\t').trim()
        if (k.isEmpty()) return null
        val v = line.substringAfter('\t', k).trim().take(60)
        return k to v
    }

    fun parse(text: String): ThreatFeed {
        val lines = text.lineSequence().map { it.trim() }.iterator()
        require(lines.hasNext() && lines.next() == MAGIC) { "Noma'lum format" }

        var version = -1L
        var created = ""
        val domains = HashSet<String>()
        val hashes = HashSet<String>()
        val allow = HashSet<String>()
        val allowExact = HashSet<String>()
        val phones = HashSet<String>()
        val stalkerPackages = HashMap<String, String>()
        val stalkerCerts = HashMap<String, String>()
        var bloomSha: String? = null
        var bloomCount = 0
        var section = ""

        for (line in lines) {
            when {
                line.isEmpty() || line.startsWith("#") -> Unit
                line.startsWith("[") && line.endsWith("]") -> section = line
                section.isEmpty() && line.startsWith("version:") ->
                    version = line.substringAfter(':').trim().toLongOrNull() ?: -1
                section.isEmpty() && line.startsWith("created:") ->
                    created = line.substringAfter(':').trim()
                section.isEmpty() && line.startsWith("bloom-sha256:") ->
                    bloomSha = line.substringAfter(':').trim().lowercase().takeIf { SHA256.matches(it) }
                section.isEmpty() && line.startsWith("bloom-count:") ->
                    bloomCount = line.substringAfter(':').trim().toIntOrNull() ?: 0
                section == "[allow]" -> line.lowercase().trimEnd('.').let { if (DOMAIN.matches(it)) allow += it }
                section == "[allow-exact]" -> line.lowercase().trimEnd('.').let { if (DOMAIN.matches(it)) allowExact += it }
                section == "[phones]" -> CallRules.normalize(line)?.let { if (PHONE.matches(it)) phones += it }
                section == "[stalkerware-packages]" -> pair(line)?.let { (k, v) -> if (PACKAGE.matches(k)) stalkerPackages[k] = v }
                section == "[stalkerware-certs]" -> pair(line)?.let { (k, v) -> if (CERT_SHA1.matches(k.uppercase())) stalkerCerts[k.uppercase()] = v }
                section == "[domains]" -> line.lowercase().trimEnd('.').let { if (DOMAIN.matches(it)) domains += it }
                section == "[sha256]" -> line.lowercase().let { if (SHA256.matches(it)) hashes += it }
                // Noma'lum bo'limlar e'tiborsiz qoldiriladi: kelajakdagi versiyalar bilan moslik.
            }
        }
        require(version > 0) { "Versiya ko'rsatilmagan" }
        return ThreatFeed(version, created, domains, hashes, allow, allowExact, bloomSha, bloomCount, phones, stalkerPackages, stalkerCerts)
    }

    fun serialize(feed: ThreatFeed): String = buildString {
        appendLine(MAGIC)
        appendLine("version: ${feed.version}")
        appendLine("created: ${feed.created}")
        feed.bloomSha256?.let { appendLine("bloom-sha256: $it"); appendLine("bloom-count: ${feed.bloomCount}") }
        appendLine("[domains]")
        feed.domains.sorted().forEach { appendLine(it) }
        appendLine("[sha256]")
        feed.sha256.sorted().forEach { appendLine(it) }
        appendLine("[allow]")
        feed.allow.sorted().forEach { appendLine(it) }
        appendLine("[allow-exact]")
        feed.allowExact.sorted().forEach { appendLine(it) }
        appendLine("[phones]")
        feed.phones.sorted().forEach { appendLine(it) }
        appendLine("[stalkerware-packages]")
        feed.stalkerPackages.toSortedMap().forEach { (k, v) -> appendLine("$k\t$v") }
        appendLine("[stalkerware-certs]")
        feed.stalkerCerts.toSortedMap().forEach { (k, v) -> appendLine("$k\t$v") }
    }

    /** Gzip'ni hajm chegarasi bilan ochadi ("siqilgan bomba"dan himoya). */
    fun gunzip(data: ByteArray, limit: Long = MAX_UNCOMPRESSED_BYTES): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPInputStream(data.inputStream()).use { input ->
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                require(total <= limit) { "Baza juda katta" }
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }
}

sealed class FeedResult {
    data class Accepted(val feed: ThreatFeed) : FeedResult()
    data object BadSignature : FeedResult()
    data class NotNewer(val version: Long) : FeedResult()
    data class Malformed(val reason: String) : FeedResult()
}

class FeedVerifier(publicKeyBase64: String) {

    private val key: PublicKey = KeyFactory.getInstance("EC")
        .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64.trim())))

    fun signatureValid(data: ByteArray, signature: ByteArray): Boolean = runCatching {
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(key)
            update(data)
            verify(signature)
        }
    }.getOrDefault(false)

    /**
     * Avval imzo, keyin ochish va o'qish, oxirida versiya tekshiriladi.
     * [currentVersion] dan eski yoki teng baza rad etiladi — hujumchi eski
     * (zararli dasturlarni hali bilmaydigan) bazani qayta yubora olmasligi uchun.
     */
    fun open(gzData: ByteArray, signature: ByteArray, currentVersion: Long = 0): FeedResult {
        if (!signatureValid(gzData, signature)) return FeedResult.BadSignature
        val feed = try {
            ThreatFeedFormat.parse(ThreatFeedFormat.gunzip(gzData).toString(Charsets.UTF_8))
        } catch (e: Exception) {
            return FeedResult.Malformed(e.message ?: e.javaClass.simpleName)
        }
        if (feed.version <= currentVersion) return FeedResult.NotNewer(feed.version)
        return FeedResult.Accepted(feed)
    }
}
