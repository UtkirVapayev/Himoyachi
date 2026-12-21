package uz.himoyachi.core

/** Qurilma sozlamalari tekshiruvining bitta bandi. */
data class DeviceCheck(
    val id: String,
    val titleUz: String,
    val passed: Boolean,
    /** Bajarilmasa umumiy baldan ayiriladigan ball. */
    val weight: Int,
    val adviceUz: String,
)

enum class OverallStatus(val labelUz: String) {
    PROTECTED("Himoyalangan"),
    ATTENTION("E'tibor talab qiladi"),
    DANGER("Xavf ostida"),
}

data class SecuritySummary(val score: Int, val status: OverallStatus, val headlineUz: String)

/**
 * Qurilma tekshiruvi va ilovalar xavfini bitta 0–100 balga jamlaydi.
 * Bitta o'ta xavfli ilova bo'lsa ham holat "Xavf ostida" bo'ladi:
 * zararli dastur sozlamalardagi har qanday yaxshilikni bekor qiladi.
 */
object SecurityScore {
    fun summarize(checks: List<DeviceCheck>, apps: List<AppRisk>): SecuritySummary {
        var score = 100
        score -= checks.filterNot { it.passed }.sumOf { it.weight }
        val critical = apps.count { it.level == RiskLevel.CRITICAL }
        val high = apps.count { it.level == RiskLevel.HIGH }
        score -= critical * 40 + high * 15
        score = score.coerceIn(0, 100)

        val status = when {
            critical > 0 || score < 50 -> OverallStatus.DANGER
            high > 0 || score < 80 -> OverallStatus.ATTENTION
            else -> OverallStatus.PROTECTED
        }
        val stalker = apps.any { a -> a.findings.any { it.code == AppRiskEngine.STALKERWARE } }
        val headline = when {
            // Kuzatuv dasturini shoshib o'chirish uni o'rnatgan odamga bildirilishi mumkin — boshqa maslahat.
            stalker -> "Kuzatuv dasturi topildi — o'chirishdan oldin batafsil o'qing"
            critical > 0 -> "$critical ta o'ta xavfli ilova topildi — darhol o'chiring"
            high > 0 -> "$high ta shubhali ilovani ko'rib chiqing"
            checks.any { !it.passed } -> "${checks.count { !it.passed }} ta sozlamani tuzatish kerak"
            else -> "Telefoningiz himoyalangan"
        }
        return SecuritySummary(score, status, headline)
    }
}
