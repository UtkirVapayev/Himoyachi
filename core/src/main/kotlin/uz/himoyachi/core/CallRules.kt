package uz.himoyachi.core

/**
 * Kiruvchi qo'ng'iroqni baholash qoidalari.
 *
 * Android saqlangan kontaktlardan kelgan qo'ng'iroqlarni bu tekshiruvga umuman bermaydi,
 * shuning uchun bu yerga faqat NOTANISH raqamlar keladi.
 */
enum class CallAction { ALLOW, WARN, BLOCK }

enum class NumberKind { UZ_MOBILE_OR_LANDLINE, UZ_SHORT, INTERNATIONAL, HIDDEN }

data class CallVerdict(val action: CallAction, val kind: NumberKind, val reasonsUz: List<String>, val number: String?)

class CallRules(blockedNumbers: Collection<String> = emptyList()) {

    private val blocked = blockedNumbers.mapNotNull(::normalize).toHashSet()

    /**
     * @param rawNumber tizim bergan raqam; yashirin raqamda null yoki bo'sh.
     * @param verificationFailed operator raqam haqiqiyligini tekshirib, soxta deb topgan (STIR/SHAKEN).
     */
    fun evaluate(rawNumber: String?, verificationFailed: Boolean = false): CallVerdict {
        val number = rawNumber?.let(::normalize)
        if (number == null) {
            return CallVerdict(
                CallAction.WARN, NumberKind.HIDDEN,
                listOf("Raqam yashirilgan. Banklar va davlat idoralari yashirin raqamdan qo'ng'iroq qilmaydi."), null,
            )
        }
        val kind = classify(number)
        if (number in blocked) {
            return CallVerdict(CallAction.BLOCK, kind, listOf("Bu raqam firibgarlar ro'yxatida bor."), number)
        }
        val reasons = mutableListOf<String>()
        if (verificationFailed) {
            reasons += "Operator bu raqamni tasdiqlay olmadi: u soxtalashtirilgan bo'lishi mumkin."
        }
        if (kind == NumberKind.INTERNATIONAL) {
            reasons += "Chet el raqami. O'zbekistondagi banklar chet el raqamidan qo'ng'iroq qilmaydi."
        }
        return CallVerdict(if (reasons.isEmpty()) CallAction.ALLOW else CallAction.WARN, kind, reasons, number)
    }

    companion object {
        /**
         * Raqamni E.164 ko'rinishiga keltiradi: "+998 90 123-45-67" → "+998901234567".
         * O'zbekiston ichidagi 9 xonali raqamlarga +998 qo'shiladi. Noto'g'ri raqam — null.
         */
        fun normalize(raw: String): String? {
            val t = raw.trim()
            if (t.isEmpty()) return null
            val digits = t.filter { it.isDigit() }
            if (digits.isEmpty()) return null
            return when {
                t.startsWith("+") -> "+$digits"
                t.startsWith("00") -> "+" + digits.drop(2)
                digits.startsWith("998") && digits.length == 12 -> "+$digits"
                digits.length == 9 -> "+998$digits"   // mahalliy format: 90 123 45 67
                digits.length <= 6 -> digits          // qisqa xizmat raqami (masalan, 1050)
                else -> "+$digits"
            }.takeIf { it.length in 3..16 }
        }

        fun classify(normalized: String): NumberKind = when {
            !normalized.startsWith("+") -> NumberKind.UZ_SHORT
            normalized.startsWith("+998") -> NumberKind.UZ_MOBILE_OR_LANDLINE
            else -> NumberKind.INTERNATIONAL
        }
    }
}

/**
 * Xabar tahliliga qo'shimcha kontekst: notanish raqamdan yaqinda qo'ng'iroq bo'lganmi.
 * "Qo'ng'iroq + darhol kelgan tasdiqlash kodi" — telefon firibgarligining klassik ssenariysi.
 */
data class MessageContext(val unknownCallMinutesAgo: Int? = null) {
    val recentUnknownCall: Boolean get() = unknownCallMinutesAgo != null && unknownCallMinutesAgo <= RECENT_MINUTES

    companion object {
        const val RECENT_MINUTES = 15
    }
}
