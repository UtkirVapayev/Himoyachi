package uz.himoyachi.core

/**
 * Domen nomini fishing belgilariga tekshiradi.
 *
 * Tartib: rasmiy domenlar roʻyxati (ruxsat) → bloklash roʻyxati → evristika.
 * Evristika Oʻzbekistondagi bank va toʻlov brendlarini taqlid qiluvchi
 * domenlarga qaratilgan (masalan, `uzcard-bonus.top`).
 */
enum class UrlAction { ALLOW, WARN, BLOCK }

data class DomainVerdict(val domain: String, val action: UrlAction, val score: Int, val reasons: List<String>)

class PhishingDetector(
    blockedDomains: Collection<String> = emptyList(),
    officialDomains: Collection<String> = DEFAULT_OFFICIAL_DOMAINS,
    /** Yuz minglab fishing domenlari (Phishing.Database va b.) — aniq nom boʻyicha. */
    private val bloom: DomainBloom? = null,
    /** Faqat oʻzi himoyalangan xosting domenlari (masalan, pages.dev). */
    exactAllow: Collection<String> = emptyList(),
) {
    private val allowExact = exactAllow.map(::normalize).toHashSet()
    private val blocked = blockedDomains.map(::normalize).toHashSet()
    private val official = officialDomains.map(::normalize).toHashSet()

    fun check(rawDomain: String): DomainVerdict {
        val domain = normalize(rawDomain)
        if (domain.isEmpty()) return DomainVerdict(domain, UrlAction.ALLOW, 0, emptyList())

        if (domain in allowExact || matchesSuffix(domain, official)) {
            return DomainVerdict(domain, UrlAction.ALLOW, 0, listOf("Rasmiy domen"))
        }
        if (matchesSuffix(domain, blocked)) {
            return DomainVerdict(domain, UrlAction.BLOCK, 100, listOf("Fishing saytlar bazasida bor"))
        }
        if (bloom != null && bloom.mightContain(domain)) {
            return DomainVerdict(domain, UrlAction.BLOCK, 100, listOf("Xalqaro fishing saytlar bazasida bor"))
        }

        var score = 0
        val reasons = mutableListOf<String>()
        val labels = domain.split('.')
        val tld = labels.last()
        val tokens = labels.dropLast(1).flatMap { it.split('-') }.filter { it.isNotEmpty() }
        val body = labels.dropLast(1).joinToString(".")

        // Uzun, oʻziga xos brend nomlari qism sifatida ham qidiriladi
        // ("uzcardbonus"), qisqa va umumiy nomlar esa faqat alohida soʻz boʻlsa
        // ("google-verify"), aks holda googleapis.com kabi rasmiy xizmatlar ham ushlanadi.
        val brand = BRANDS_EXACT.firstOrNull { it in tokens }
            ?: BRANDS_CONTAINED.firstOrNull { body.contains(it) }
        if (brand != null) {
            score += 50
            reasons += "\"$brand\" brendini taqlid qiladi, lekin rasmiy domen emas"
        }
        if (domain.contains("xn--")) {
            score += 40
            reasons += "Boshqa alifbo harflari bilan niqoblangan (punycode)"
        }
        if (tld in SUSPICIOUS_TLDS) {
            score += 15
            reasons += "Firibgarlar koʻp ishlatadigan .$tld zonasi"
        }
        if (tokens.any { it in BAIT_WORDS }) {
            score += 15
            reasons += "Aldovchi soʻzlar (bonus, yutuq, tasdiqlash...)"
        }
        if (domain.count { it == '-' } >= 3) {
            score += 10
            reasons += "Juda koʻp chiziqcha"
        }
        if (domain.length > 40) {
            score += 10
            reasons += "Gʻayrioddiy uzun nom"
        }
        if (labels.size >= 5) {
            score += 10
            reasons += "Koʻp darajali subdomen"
        }

        val action = when {
            score >= 60 -> UrlAction.BLOCK
            score >= 35 -> UrlAction.WARN
            else -> UrlAction.ALLOW
        }
        return DomainVerdict(domain, action, score.coerceAtMost(100), reasons)
    }

    /** Toʻliq havoladan domenni ajratib tekshiradi. */
    fun checkUrl(url: String): DomainVerdict = check(hostOf(url))

    private fun matchesSuffix(domain: String, set: Set<String>): Boolean {
        var d = domain
        while (true) {
            if (d in set) return true
            val dot = d.indexOf('.')
            if (dot < 0) return false
            d = d.substring(dot + 1)
        }
    }

    companion object {
        fun normalize(domain: String): String = domain.trim().lowercase().trimEnd('.').removePrefix("www.")

        fun hostOf(url: String): String {
            val noScheme = url.trim().substringAfter("://", url.trim())
            return noScheme.substringBefore('/').substringBefore('?').substringBefore('#')
                .substringAfter('@').substringBefore(':')
        }

        val DEFAULT_OFFICIAL_DOMAINS = listOf(
            // Toʻlov tizimlari
            "uzcard.uz", "humocard.uz", "humo.uz", "payme.uz", "click.uz", "uzum.uz", "paynet.uz",
            // Banklar
            "nbu.uz", "kapitalbank.uz", "ipotekabank.uz", "agrobank.uz", "xb.uz", "sqb.uz",
            "aloqabank.uz", "hamkorbank.uz", "infinbank.com", "ofb.uz", "tbcbank.uz", "anorbank.uz",
            "davrbank.uz", "trastbank.uz", "asakabank.uz", "turonbank.uz", "kdb.uz", "aab.uz", "cbu.uz",
            // Davlat xizmatlari
            "gov.uz", "my.gov.uz", "id.egov.uz", "soliq.uz", "uzcert.uz",
            // Xalqaro
            "google.com", "telegram.org", "t.me", "whatsapp.com", "apple.com", "microsoft.com",
        )

        val BRANDS_EXACT = listOf(
            "humo", "payme", "click", "paynet", "uzum", "nbu", "sqb", "soliq", "mygov", "oneid", "egov",
            "telegram", "whatsapp", "google", "apple",
        )

        val BRANDS_CONTAINED = listOf(
            "uzcard", "humocard", "kapitalbank", "ipotekabank", "agrobank", "xalqbank", "hamkorbank",
            "anorbank", "asakabank", "aloqabank", "tbcbank", "davrbank", "trastbank", "turonbank",
        )

        val SUSPICIOUS_TLDS = setOf(
            "top", "xyz", "icu", "click", "online", "site", "live", "shop", "buzz", "monster",
            "cfd", "sbs", "rest", "lol", "cyou", "work", "fun", "pw", "tk", "ml", "ga", "cf", "gq",
        )

        val BAIT_WORDS = setOf(
            "bonus", "prize", "gift", "win", "yutuq", "sovga", "aksiya", "promo",
            "verify", "verification", "secure", "login", "signin", "update", "confirm",
            "tasdiqlash", "karta", "card", "pay", "wallet", "free", "bepul",
        )
    }
}
