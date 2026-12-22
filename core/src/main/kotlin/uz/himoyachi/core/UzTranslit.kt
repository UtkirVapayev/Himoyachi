package uz.himoyachi.core

/**
 * Oʻzbek lotin yozuvidan kirill yozuviga avtomatik oʻgirish.
 *
 * Ilova matnlari lotinda yoziladi; kirillda oʻqiydigan foydalanuvchilar uchun ular
 * koʻrsatish paytida oʻgiriladi. Texnik soʻzlar, brendlar, qisqartmalar, domenlar va
 * raqamlar oʻzgarmaydi (Telegram, SMS, APK, uzcard-bonus.top, 1146).
 */
object UzTranslit {

    private const val OKINA = '\u02BB'   // ʻ
    private val APOSTROPHES = setOf('\u02BB', '\u2018', '\'', '`')       // oʻ / gʻ uchun
    private val TUTUQ = setOf('\u2019', '\u02BC', '\'')                  // ’ → ъ

    /** Hech qachon oʻgirilmaydigan soʻzlar (kichik harflarda). */
    private val KEEP = setOf(
        "telegram", "whatsapp", "instagram", "google", "play", "protect", "android", "chrome", "youtube",
        "accessibility", "uzcard", "humo", "payme", "click", "paynet", "uzum", "uzcert", "malwarebazaar",
        "urlhaus", "abuse.ch", "phishing.database", "assoechap", "stalkerware", "indicators", "cc0", "mit",
        "wi-fi", "wifi", "himoyachi", "apk", "vpn", "sms", "cvv", "dns", "usb", "pin", "ok", "github",
        "thetruthspy", "kapitalbank", "files", "by", "zarchiver", "uzbek",
        // Qisqartmalar
        "otp", "ip", "id", "qr", "url", "nfc", "gps", "api", "pdf", "ios", "sim", "oneid", "egov", "mygov",
    )

    private val SIMPLE = mapOf(
        'a' to "а", 'b' to "б", 'd' to "д", 'f' to "ф", 'g' to "г", 'h' to "ҳ", 'i' to "и", 'j' to "ж",
        'k' to "к", 'l' to "л", 'm' to "м", 'n' to "н", 'o' to "о", 'p' to "п", 'q' to "қ", 'r' to "р",
        's' to "с", 't' to "т", 'u' to "у", 'v' to "в", 'x' to "х", 'y' to "й", 'z' to "з",
    )
    private const val VOWELS = "aeiouAEIOU"

    fun toCyrillic(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (!text[i].isLetter()) {
                out.append(text[i]); i++; continue
            }
            // Soʻz: harflar, apostroflar, nuqta/chiziqcha bilan bogʻlangan qismlar (domenlar uchun)
            var j = i
            while (j < text.length && (text[j].isLetterOrDigit() || text[j] in APOSTROPHES || text[j] in TUTUQ ||
                    ((text[j] == '.' || text[j] == '-' || text[j] == '_') && j + 1 < text.length && text[j + 1].isLetterOrDigit()))
            ) j++
            out.append(word(text.substring(i, j)))
            i = j
        }
        return out.toString()
    }

    private fun word(w: String): String {
        // Brend + qoʻshimcha: "Telegram’dan" → "Telegram’дан"
        val sep = w.indexOfFirst { it in TUTUQ || it == OKINA }
        if (sep > 0) {
            val head = w.substring(0, sep)
            if (keep(head)) return head + w[sep] + word(w.substring(sep + 1))
        }
        if (keep(w)) return w
        return convert(w)
    }

    private fun keep(w: String): Boolean {
        val lower = w.lowercase()
        if (lower in KEEP) return true
        if (w.any { it.isDigit() }) return true                                // A1, 0.3.32
        if (w.contains('.') || w.contains('_')) return true                    // domenlar, paketlar
        // Oʻzbek lotinida "c" faqat "ch" ichida, "w" umuman yoʻq — bunday soʻz chet tilniki
        if (lower.replace("ch", "").contains('c') || lower.contains('w')) return true
        return false
    }

    private fun convert(w: String): String {
        val sb = StringBuilder()
        val allCaps = w.length > 1 && w.filter { it.isLetter() }.all { it.isUpperCase() }
        var i = 0
        fun emit(cyr: String, upper: Boolean) {
            sb.append(
                when {
                    !upper -> cyr
                    allCaps -> cyr.uppercase()
                    else -> cyr.replaceFirstChar { it.uppercaseChar() }
                },
            )
        }
        while (i < w.length) {
            val c = w[i]
            val lc = c.lowercaseChar()
            val next = w.getOrNull(i + 1)
            val nextLc = next?.lowercaseChar()
            val upper = c.isUpperCase()
            when {
                (lc == 'o' || lc == 'g') && next != null && next in APOSTROPHES -> {
                    emit(if (lc == 'o') "ў" else "ғ", upper); i += 2
                }
                lc == 's' && nextLc == 'h' -> { emit("ш", upper); i += 2 }
                lc == 'c' && nextLc == 'h' -> { emit("ч", upper); i += 2 }
                lc == 'y' && nextLc == 'o' && w.getOrNull(i + 2)?.let { it in APOSTROPHES } != true -> { emit("ё", upper); i += 2 }
                lc == 'y' && nextLc == 'u' -> { emit("ю", upper); i += 2 }
                lc == 'y' && nextLc == 'a' -> { emit("я", upper); i += 2 }
                lc == 'y' && nextLc == 'e' -> { emit("е", upper); i += 2 }
                lc == 'e' -> {
                    val prev = w.getOrNull(i - 1)
                    // Soʻz boshida va unlidan keyin — "э", aks holda "е"
                    emit(if (prev == null || prev in VOWELS || prev in TUTUQ) "э" else "е", upper); i++
                }
                c in TUTUQ -> { sb.append("ъ"); i++ }
                lc in SIMPLE -> { emit(SIMPLE.getValue(lc), upper); i++ }
                else -> { sb.append(c); i++ }
            }
        }
        return sb.toString()
    }
}
