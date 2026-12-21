package uz.himoyachi.core

/**
 * Ulangan tarmoqning xavfsizligini baholaydi. Android'ga bog'liq emas:
 * ilova tarmoq holatini [NetworkSnapshot] ga aylantirib beradi.
 */
enum class WifiSecurity {
    /** Parolsiz: trafikni yonidagi har kim ko'ra oladi. */
    OPEN,
    /** Parolsiz, lekin shifrlangan (Enhanced Open / OWE). */
    OWE,
    /** Eskirgan shifrlash: bir necha daqiqada buziladi. */
    WEP,
    WPA_PERSONAL,
    WPA3_PERSONAL,
    ENTERPRISE,
    /** Android versiyasi yoki ruxsatlar sabab aniqlab bo'lmadi. */
    UNKNOWN,
}

data class NetworkSnapshot(
    val onWifi: Boolean,
    val security: WifiSecurity = WifiSecurity.UNKNOWN,
    /** Mehmonxona/kafe kabi "kirish sahifasi" talab qiladigan tarmoq. */
    val captivePortal: Boolean = false,
    /** "Shaxsiy DNS" qo'lda yozilgan server bilan (qat'iy rejim) yoqilgan. */
    val strictPrivateDns: Boolean = false,
    val webProtectionOn: Boolean = false,
)

enum class WifiVerdict(val labelUz: String) {
    NOT_WIFI("Wi-Fi'ga ulanmagan"),
    SAFE("Xavfsiz tarmoq"),
    CAUTION("Ehtiyot bo'ling"),
    UNSAFE("Xavfli tarmoq"),
}

data class WifiAssessment(
    val verdict: WifiVerdict,
    val reasonsUz: List<String>,
    val adviceUz: String,
    /** Foydalanuvchini bildirishnoma bilan ogohlantirish kerakmi. */
    val shouldAlert: Boolean,
)

object WifiAssessor {
    fun assess(n: NetworkSnapshot): WifiAssessment {
        if (!n.onWifi) return WifiAssessment(WifiVerdict.NOT_WIFI, emptyList(), "", false)

        val reasons = mutableListOf<String>()
        var verdict = WifiVerdict.SAFE
        fun raise(to: WifiVerdict) { if (to.ordinal > verdict.ordinal) verdict = to }

        when (n.security) {
            WifiSecurity.OPEN -> {
                reasons += "Tarmoq parolsiz va shifrlanmagan: yaqindagi har kim nima qilayotganingizni ko'rishi mumkin."
                raise(WifiVerdict.UNSAFE)
            }
            WifiSecurity.WEP -> {
                reasons += "Tarmoq eskirgan WEP shifrlashidan foydalanadi: u bir necha daqiqada buziladi."
                raise(WifiVerdict.UNSAFE)
            }
            WifiSecurity.OWE -> {
                reasons += "Parolsiz tarmoq, lekin trafik shifrlangan. Tarmoq egasini bilmasangiz, ehtiyot bo'ling."
                raise(WifiVerdict.CAUTION)
            }
            WifiSecurity.UNKNOWN, WifiSecurity.WPA_PERSONAL, WifiSecurity.WPA3_PERSONAL, WifiSecurity.ENTERPRISE -> Unit
        }
        if (n.captivePortal) {
            reasons += "Tarmoq kirish sahifasini talab qiladi (kafe, mehmonxona). Bu sahifaga karta ma'lumotlarini kiritmang."
            raise(WifiVerdict.CAUTION)
        }
        if (n.strictPrivateDns && n.webProtectionOn) {
            reasons += "\"Shaxsiy DNS\" qo'lda yozilgan server bilan yoqilgan: veb himoya saytlarni tekshira olmaydi."
            raise(WifiVerdict.CAUTION)
        }

        val advice = when {
            verdict == WifiVerdict.UNSAFE && !n.webProtectionOn ->
                "Bu tarmoqda bank va to'lov ilovalarini ochmang. Veb himoyani yoqing yoki mobil internetdan foydalaning."
            verdict == WifiVerdict.UNSAFE ->
                "Veb himoya yoqilgan, lekin bank va to'lov ilovalarini mobil internetda ochgan ma'qul."
            verdict == WifiVerdict.CAUTION -> "Shaxsiy ma'lumot va parollarni kiritishda ehtiyot bo'ling."
            else -> "Tarmoq parol bilan himoyalangan."
        }
        return WifiAssessment(verdict, reasons, advice, shouldAlert = verdict == WifiVerdict.UNSAFE)
    }
}
