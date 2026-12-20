package uz.himoyachi.core

/**
 * SMS va messenjer xabarlarida firibgarlik belgilarini aniqlaydi.
 * O'zbek (lotin va kirill) hamda rus tillaridagi iboralarni tushunadi.
 * Matn faqat telefon ichida tahlil qilinadi va hech qayerga yuborilmaydi.
 */
enum class TextVerdict(val labelUz: String) {
    CLEAN("Xavfsiz"),
    SUSPICIOUS("Shubhali"),
    SCAM("Firibgarlik"),
}

data class TextAnalysis(val verdict: TextVerdict, val score: Int, val reasons: List<String>, val urls: List<String>)

class ScamTextDetector(private val phishing: PhishingDetector = PhishingDetector()) {

    private data class Rule(val points: Int, val reasonUz: String, val phrases: List<String>)

    private val rules = listOf(
        Rule(
            35, "Tasdiqlash kodini so'rayapti (bank xodimi buni hech qachon so'ramaydi)",
            listOf(
                "kodni ayting", "kodni yuboring", "kodni bering", "smsdagi kod", "sms kod", "tasdiqlash kodi",
                "kodni ayt", "кодни айтинг", "кодни юборинг", "смс код", "код из смс", "назовите код",
                "сообщите код", "продиктуйте код",
            ),
        ),
        Rule(
            30, "Karta ma'lumotlarini so'rayapti",
            listOf(
                "karta raqami", "karta raqamingiz", "kartangiz raqami", "amal qilish muddati", "cvv", "cvc",
                "карта рақами", "номер карты", "срок действия карты", "данные карты",
            ),
        ),
        Rule(
            25, "Ilova yoki fayl o'rnatishga undayapti",
            listOf(
                ".apk", " apk", "ilovani yuklab", "ilovani o'rnating", "dasturni o'rnating", "faylni oching",
                "иловани юклаб", "скачайте приложение", "установите приложение", "откройте файл",
            ),
        ),
        Rule(
            20, "Bank yoki xavfsizlik xizmati nomidan gapiryapti",
            listOf(
                "bank xodimi", "xavfsizlik xizmati", "bankdan qo'ng'iroq", "банк ходими", "хавфсизлик хизмати",
                "служба безопасности", "сотрудник банка", "ваш банк",
            ),
        ),
        Rule(
            15, "Shoshiltiryapti yoki qo'rqityapti",
            listOf(
                "zudlik bilan", "shoshiling", "bloklandi", "bloklanadi", "muzlatildi", "oxirgi imkoniyat",
                "24 soat ichida", "шошилинг", "блокланди", "срочно", "заблокирован", "будет заблокирована",
                "последний шанс",
            ),
        ),
        Rule(
            15, "Yutuq yoki sovg'a va'da qilyapti",
            listOf(
                "yutuq", "yutdingiz", "sovg'a", "bonus", "aksiya", "pul mukofoti", "ютуқ", "ютдингиз", "совға",
                "выиграли", "выигрыш", "приз", "подарок", "бонус",
            ),
        ),
        Rule(
            15, "Pul o'tkazishni so'rayapti",
            listOf(
                "pul o'tkazing", "pul tashlang", "kartaga o'tkazing", "пул ўтказинг", "переведите", "скиньте",
                "отправьте деньги",
            ),
        ),
    )

    fun analyze(text: String): TextAnalysis {
        val norm = normalize(text)
        var score = 0
        val reasons = mutableListOf<String>()

        for (rule in rules) {
            if (rule.phrases.any { norm.contains(it) }) {
                score += rule.points
                reasons += rule.reasonUz
            }
        }

        val urls = URL_REGEX.findAll(text).map { it.value.trimEnd('.', ',', ')', '!') }.toList()
        var worstUrl = 0
        for (url in urls) {
            val host = PhishingDetector.hostOf(url).lowercase()
            if (SHORTENERS.any { host == it || host.endsWith(".$it") }) {
                worstUrl = maxOf(worstUrl, 15)
                reasons += "Qisqartirilgan havola: asl manzil yashirilgan ($host)"
                continue
            }
            val v = phishing.check(host)
            if (v.action != UrlAction.ALLOW) {
                worstUrl = maxOf(worstUrl, v.score)
                reasons += "Xavfli havola: ${v.domain} — ${v.reasons.firstOrNull() ?: ""}".trimEnd(' ', '—')
            }
        }
        score += worstUrl
        // Havola + har qanday aldov belgisi birga kelsa — kuchli dalil.
        if (urls.isNotEmpty() && reasons.size >= 2) score += 10

        score = score.coerceAtMost(100)
        val verdict = when {
            score >= 50 -> TextVerdict.SCAM
            score >= 25 -> TextVerdict.SUSPICIOUS
            else -> TextVerdict.CLEAN
        }
        return TextAnalysis(verdict, score, reasons.distinct(), urls)
    }

    companion object {
        private val URL_REGEX = Regex(
            """(?i)\b(?:https?://|www\.)[^\s<>"']+|\b[a-z0-9][a-z0-9-]{1,62}(?:\.[a-z0-9-]{1,62})*\.(?:uz|ru|com|net|org|top|xyz|icu|click|online|site|live|shop|info|me|io|link|pw|tk)(?:/[^\s<>"']*)?""",
        )

        val SHORTENERS = setOf("bit.ly", "tinyurl.com", "cutt.ly", "goo.su", "clck.ru", "is.gd", "t.ly", "rb.gy", "u.to")

        fun normalize(text: String): String = text.lowercase()
            .replace('ʻ', '\'').replace('’', '\'').replace('‘', '\'').replace('`', '\'').replace('ʼ', '\'')
            .replace(Regex("\\s+"), " ")
    }
}
