package uz.himoyachi.core

/**
 * Ilovaning xavf darajasini baholovchi dvigatel.
 *
 * Dvigatel Android’ga bogʻliq emas: unga [AppProfile] beriladi, u esa
 * topilgan belgilar ([Finding]) va 0–100 oraligʻidagi xavf balini qaytaradi.
 * Shu sababli uni oddiy JVM testlari bilan toʻliq sinash mumkin.
 */
data class AppProfile(
    val packageName: String,
    val label: String,
    val installerPackage: String?,
    val requestedPermissions: Set<String>,
    val hasAccessibilityService: Boolean,
    val hasNotificationListener: Boolean,
    val hasDeviceAdmin: Boolean,
    val hasLauncherIcon: Boolean,
    val isSystemApp: Boolean,
    val targetSdk: Int,
    val sha256: String? = null,
    /** Foydalanuvchi haqiqatda bergan ruxsatlar (soʻralganlarning bir qismi). */
    val grantedPermissions: Set<String> = emptySet(),
    /** Ilovaning Accessibility xizmati hozir yoqilganmi. */
    val accessibilityEnabled: Boolean = false,
    /** Bildirishnomalarni oʻqish huquqi foydalanuvchi tomonidan berilganmi. */
    val notificationAccessGranted: Boolean = false,
    /** Qurilma administratori sifatida faollashtirilganmi. */
    val deviceAdminActive: Boolean = false,
    /**
     * Shu paket nomi bilan telefonda boshqa imzoli ilova oʻrnatilgan boʻlsa — uning nomi.
     * Ya’ni bu fayl oʻrnatilgan haqiqiy ilovaning soxta nusxasi.
     */
    val impersonates: String? = null,
    /** Imzo sertifikatlarining SHA-1 izlari (katta harflarda, 40 belgi). */
    val signerSha1: Set<String> = emptySet(),
)

enum class RiskLevel(val labelUz: String) {
    SAFE("Xavfsiz"),
    LOW("Past xavf"),
    MEDIUM("Oʻrtacha xavf"),
    HIGH("Yuqori xavf"),
    CRITICAL("Oʻta xavfli");

    companion object {
        fun fromScore(score: Int): RiskLevel = when {
            score >= 75 -> CRITICAL
            score >= 50 -> HIGH
            score >= 30 -> MEDIUM
            score >= 15 -> LOW
            else -> SAFE
        }
    }
}

data class Finding(val code: String, val points: Int, val messageUz: String)

data class AppRisk(
    val profile: AppProfile,
    val score: Int,
    val level: RiskLevel,
    val findings: List<Finding>,
)

object Permissions {
    const val READ_SMS = "android.permission.READ_SMS"
    const val RECEIVE_SMS = "android.permission.RECEIVE_SMS"
    const val SEND_SMS = "android.permission.SEND_SMS"
    const val SYSTEM_ALERT_WINDOW = "android.permission.SYSTEM_ALERT_WINDOW"
    const val REQUEST_INSTALL_PACKAGES = "android.permission.REQUEST_INSTALL_PACKAGES"
    const val QUERY_ALL_PACKAGES = "android.permission.QUERY_ALL_PACKAGES"
    const val RECORD_AUDIO = "android.permission.RECORD_AUDIO"
    const val ACCESS_FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION"
    const val ACCESS_BACKGROUND_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"
    const val READ_CALL_LOG = "android.permission.READ_CALL_LOG"
    const val READ_CONTACTS = "android.permission.READ_CONTACTS"
    const val CAMERA = "android.permission.CAMERA"
}

/**
 * Ma’lum kuzatuv dasturlari (stalkerware) koʻrsatkichlari: paket nomi → nomi, sertifikat izi → nomi.
 * Manba: AssoEchap Stalkerware Indicators (CC-BY 4.0).
 */
class StalkerwareIndex(
    val packages: Map<String, String> = emptyMap(),
    val certificates: Map<String, String> = emptyMap(),
) {
    fun match(app: AppProfile): String? =
        packages[app.packageName] ?: app.signerSha1.firstNotNullOfOrNull { certificates[it.uppercase()] }
}

class AppRiskEngine(
    private val knownMalwareHashes: Set<String> = emptySet(),
    private val trustedInstallers: Set<String> = DEFAULT_TRUSTED_INSTALLERS,
    private val stalkerware: StalkerwareIndex = StalkerwareIndex(),
    private val model: MalwareModel? = null,
) {

    fun evaluate(app: AppProfile): AppRisk {
        val findings = mutableListOf<Finding>()

        app.sha256?.lowercase()?.let { hash ->
            if (hash in knownMalwareHashes) {
                findings += Finding(
                    "KNOWN_MALWARE", 100,
                    "Bu fayl ma’lum zararli dasturlar bazasida bor. Darhol oʻchiring.",
                )
            }
        }

        stalkerware.match(app)?.let { name ->
            findings += Finding(
                STALKERWARE, 100,
                "Kuzatuv dasturi (stalkerware): «$name». U xabarlar, qoʻngʻiroqlar, joylashuv va rasmlaringizni " +
                    "boshqa odamga yashirincha yuborishi mumkin.",
            )
        }

        // Tizim ilovalari ishlab chiqaruvchi tomonidan imzolangan; ularni
        // ruxsatlar boʻyicha baholash koʻp xato signal beradi.
        if (!app.isSystemApp) {
            findings += permissionFindings(app)
        }

        val score = findings.sumOf { it.points }.coerceIn(0, 100)
        return AppRisk(app, score, RiskLevel.fromScore(score), findings.sortedByDescending { it.points })
    }

    private fun permissionFindings(app: AppProfile): List<Finding> {
        val p = app.requestedPermissions
        val out = mutableListOf<Finding>()
        val sideloaded = app.installerPackage == null || app.installerPackage !in trustedInstallers
        val readsSms = Permissions.READ_SMS in p || Permissions.RECEIVE_SMS in p
        val overlay = Permissions.SYSTEM_ALERT_WINDOW in p

        if (app.hasAccessibilityService) out += Finding(
            "ACCESSIBILITY", 30,
            "Maxsus imkoniyatlar (Accessibility) xizmatiga ega: ekrandagi hamma narsani oʻqiy va bosishi mumkin.",
        )
        if (app.accessibilityEnabled && sideloaded) out += Finding(
            "ACCESSIBILITY_ON", 15,
            "Accessibility xizmati hozir YOQILGAN: ilova telefonni sizning nomingizdan boshqarishi mumkin.",
        )
        if (readsSms) out += Finding(
            "SMS", 20,
            "SMS xabarlarni oʻqiydi: bank tasdiqlash kodlarini koʻrishi mumkin.",
        )
        if (overlay) out += Finding(
            "OVERLAY", 15,
            "Boshqa ilovalar ustidan oyna chiqara oladi: soxta kirish oynasi koʻrsatishi mumkin.",
        )
        if (app.hasDeviceAdmin) out += Finding(
            "DEVICE_ADMIN", 20,
            "Qurilma administratori boʻla oladi: oʻchirilishiga toʻsqinlik qilishi mumkin.",
        )
        if (app.hasNotificationListener) out += Finding(
            "NOTIFICATIONS", 10,
            "Barcha bildirishnomalarni oʻqiydi.",
        )
        if (Permissions.REQUEST_INSTALL_PACKAGES in p) out += Finding(
            "INSTALLER", 10,
            "Boshqa ilovalarni oʻrnatishi mumkin.",
        )
        if (sideloaded) out += Finding(
            "SIDELOADED", 15,
            "Rasmiy doʻkondan oʻrnatilmagan (masalan, Telegram yoki brauzer orqali).",
        )
        if (!app.hasLauncherIcon) out += Finding(
            "HIDDEN", 15,
            "Ilovalar roʻyxatida belgisi yoʻq: oʻzini yashiradi.",
        )
        if (app.targetSdk in 1..27) out += Finding(
            "OLD_TARGET", 5,
            "Eski Android versiyasi uchun yozilgan: zamonaviy cheklovlarni chetlab oʻtadi.",
        )

        app.impersonates?.let { original ->
            out += Finding(
                "IMPERSONATION", 70,
                "Telefoningizdagi «$original» ilovasining SOXTA nusxasi: nomi bir xil, lekin boshqa kishi imzolagan.",
            )
        }
        if (sideloaded) {
            val label = app.label.lowercase()
            FAMOUS_NAMES.firstOrNull { label.contains(it) }?.let { name ->
                out += Finding(
                    "FAMOUS_NAME", 20,
                    "Mashhur ilova nomini (\"$name\") ishlatadi, lekin rasmiy doʻkondan emas — firibgarlar shunday niqoblanadi.",
                )
            }
        }

        // AI modeli faqat rasmiy do'kondan kelmagan ilovalar uchun: Google Play ilovalari allaqachon
        // tekshirilgan, ularda modelning ~1–5% xato signali behuda xavotir uyg'otardi.
        // Model faqat xavfni OSHIRISHI mumkin — hech qachon qoidalar topgan xavfni kamaytirmaydi.
        if (sideloaded && model != null) {
            val pr = model.predict(p)
            val pct = (pr.probability * 100).toInt()
            val why = pr.topReasons.joinToString(", ") { MalwareModel.describe(it) }
            when {
                pr.probability >= model.thresholdHigh -> out += Finding(
                    AI_MODEL, 25,
                    "AI tahlili: ruxsatlar toʻplami zararli ilovalarnikiga $pct% oʻxshash" +
                        (if (why.isNotEmpty()) " (asosan: $why)." else "."),
                )
                pr.probability >= model.thresholdMedium -> out += Finding(
                    AI_MODEL, 10,
                    "AI tahlili: ruxsatlar toʻplami zararli ilovalarnikiga biroz oʻxshash ($pct%)" +
                        (if (why.isNotEmpty()) ": $why." else "."),
                )
            }
        }

        // Belgilar birikmasi alohida belgilardan koʻra kuchliroq dalil.
        if (app.hasAccessibilityService && (readsSms || overlay) && sideloaded) out += Finding(
            "BANKER_PATTERN", 25,
            "Bank troyaniga xos birikma: Accessibility + SMS yoki ekran ustida oyna + norasmiy manba.",
        )
        val spyTraits = listOf(
            Permissions.RECORD_AUDIO in p,
            Permissions.ACCESS_FINE_LOCATION in p || Permissions.ACCESS_BACKGROUND_LOCATION in p,
            readsSms || Permissions.READ_CALL_LOG in p,
            Permissions.READ_CONTACTS in p,
        ).count { it }
        if (spyTraits >= 3 && !app.hasLauncherIcon) out += Finding(
            "SPYWARE_PATTERN", 25,
            "Josus dasturga xos birikma: mikrofon, joylashuv, xabarlar va yashirin belgi.",
        )
        return out
    }

    companion object {
        const val STALKERWARE = "STALKERWARE"
        const val AI_MODEL = "AI_MODEL"

        /** Firibgarlar koʻp taqlid qiladigan ilova va xizmat nomlari (kichik harflarda). */
        val FAMOUS_NAMES = listOf(
            "uzcard", "humo", "payme", "click", "paynet", "uzum", "kapitalbank", "ipoteka", "agrobank",
            "xalq bank", "hamkorbank", "anorbank", "asakabank", "tbc", "nbu", "soliq", "my.gov", "mygov",
            "oneid", "telegram", "whatsapp", "instagram", "google", "play market", "chrome", "youtube",
            "antivirus", "security", "xavfsizlik", "obnovlenie", "обновлени", "yangilanish", "update",
        )

        val DEFAULT_TRUSTED_INSTALLERS = setOf(
            "com.android.vending",            // Google Play
            "com.sec.android.app.samsungapps", // Galaxy Store
            "com.huawei.appmarket",           // AppGallery
            "com.xiaomi.market",              // Xiaomi GetApps
            "com.xiaomi.mipicks",
            "com.heytap.market",              // OPPO / realme
            "com.oppo.market",
            "com.bbk.appstore",               // vivo
        )
    }
}
