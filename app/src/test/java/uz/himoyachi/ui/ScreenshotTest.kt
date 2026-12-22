package uz.himoyachi.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uz.himoyachi.core.AppProfile
import uz.himoyachi.core.AppRiskEngine
import uz.himoyachi.core.DeviceCheck
import uz.himoyachi.core.Hardening
import uz.himoyachi.core.NetworkSnapshot
import uz.himoyachi.core.Permissions
import uz.himoyachi.core.PrivacyAdvisor
import uz.himoyachi.core.ScamTextDetector
import uz.himoyachi.core.SecurityScore
import uz.himoyachi.core.StalkerwareIndex
import uz.himoyachi.core.WifiAssessor
import uz.himoyachi.core.WifiSecurity
import uz.himoyachi.scanner.ApkInspector

/**
 * Har bir ekranni emulyatorsiz (Robolectric) chizib, PNG suratga oladi.
 * Natija: app/build/outputs/roborazzi papkasidagi PNG fayllar — CI'da "ekran-suratlari" artefakti.
 * Ishga tushirish: ./gradlew :app:recordRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = PHONE)
class ScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private fun shot(name: String, cyrillic: Boolean = false, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { HimoyachiTheme(cyrillic = cyrillic) { content() } }
        // Cheksiz radar animatsiyasi bor: soatni qoʻlda suramiz, bal halqasi toʻlsin
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(2000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun holat() = shot("01_holat") { HimoyachiContent(Demo.state, vpnOn = true, ScreenActions(), initialTab = 0) }

    @Config(qualifiers = PHONE_NIGHT)
    @Test fun holatTungi() = shot("02_holat_tungi") { HimoyachiContent(Demo.state, vpnOn = true, ScreenActions(), initialTab = 0) }

    @Config(qualifiers = SMALL_PHONE)
    @Test fun holatKichikEkran() = shot("03_holat_kichik_ekran") { HimoyachiContent(Demo.state, vpnOn = false, ScreenActions(), initialTab = 0) }

    @Test fun ilovalar() = shot("04_ilovalar") { HimoyachiContent(Demo.state, vpnOn = true, ScreenActions(), initialTab = 1) }

    @Test fun maxfiylik() = shot("05_maxfiylik") { HimoyachiContent(Demo.state, vpnOn = true, ScreenActions(), initialTab = 2) }

    @Config(qualifiers = TALL_PHONE)
    @Test fun himoya() = shot("06_himoya") { HimoyachiContent(Demo.state, vpnOn = false, ScreenActions(), initialTab = 3) }

    @Config(qualifiers = TALL_PHONE_NIGHT)
    @Test fun himoyaTungi() = shot("07_himoya_tungi") { HimoyachiContent(Demo.state, vpnOn = true, ScreenActions(), initialTab = 3) }

    @Test fun onboarding() = shot("08_onboarding_boshlanish") {
        OnboardingScreen(Demo.state, vpnOn = false, {}, {}, {}, {}, {})
    }

    @Test fun apkXavfli() = shot("09_apk_xavfli") { ApkCheckScreen(Demo.dangerousApk, onClose = {}) }

    @Test fun holatKirill() = shot("11_holat_kirill", cyrillic = true) {
        HimoyachiContent(Demo.state, vpnOn = true, ScreenActions(), initialTab = 0)
    }

    @Config(qualifiers = TALL_PHONE)
    @Test fun himoyaKirill() = shot("12_himoya_kirill", cyrillic = true) {
        HimoyachiContent(Demo.state, vpnOn = false, ScreenActions(), initialTab = 3)
    }

    @Test fun apkXavfliKirill() = shot("13_apk_xavfli_kirill", cyrillic = true) { ApkCheckScreen(Demo.dangerousApk, onClose = {}) }

    @Test fun ishgaTushish() = shot("14_ishga_tushish") { HudBootSequence(onDone = {}) }

    @Test fun apkXavfsiz() = shot("10_apk_xavfsiz") { ApkCheckScreen(Demo.safeApk, onClose = {}) }
}

private const val PHONE = "w411dp-h891dp-xxhdpi"
private const val TALL_PHONE = "w411dp-h1800dp-xxhdpi"
private const val SMALL_PHONE = "w320dp-h640dp-xhdpi"
// Android qoidasi: "night" ekran zichligidan (xxhdpi) OLDIN yoziladi
private const val PHONE_NIGHT = "w411dp-h891dp-night-xxhdpi"
private const val TALL_PHONE_NIGHT = "w411dp-h1800dp-night-xxhdpi"

/** Haqiqiy holatga o'xshash namunaviy ma'lumotlar. */
private object Demo {
    private val engine = AppRiskEngine(stalkerware = StalkerwareIndex(packages = mapOf("com.systemservice" to "TheTruthSpy")))

    private fun app(
        pkg: String, label: String, installer: String? = "com.android.vending", perms: Set<String> = emptySet(),
        a11y: Boolean = false, a11yOn: Boolean = false, launcher: Boolean = true, granted: Set<String> = perms,
    ) = AppProfile(
        pkg, label, installer, perms, a11y, false, false, launcher, false, 34,
        grantedPermissions = granted, accessibilityEnabled = a11yOn,
    )

    private val apps = listOf(
        app("com.soliq.check", "Soliq", null, setOf(Permissions.READ_SMS, Permissions.SYSTEM_ALERT_WINDOW), a11y = true, a11yOn = true),
        app("com.systemservice", "System Service", null, setOf(Permissions.RECORD_AUDIO, Permissions.ACCESS_FINE_LOCATION), launcher = false),
        app("com.photo.editor.pro", "Photo Editor Pro", null, setOf(Permissions.CAMERA)),
        app("org.telegram.messenger", "Telegram", perms = setOf(Permissions.CAMERA, Permissions.RECORD_AUDIO, Permissions.READ_CONTACTS)),
        app("uz.kapitalbank.mobile", "Kapitalbank", perms = setOf(Permissions.CAMERA, Permissions.ACCESS_FINE_LOCATION)),
        app("com.instagram.android", "Instagram", perms = setOf(Permissions.CAMERA, Permissions.RECORD_AUDIO)),
    ).map(engine::evaluate).sortedByDescending { it.score }

    private val checks = listOf(
        DeviceCheck("screen_lock", "Ekran qulfi", true, 20, ""),
        DeviceCheck("security_patch", "Xavfsizlik yangilanishi (2026-07-01)", false, 20,
            "Oxirgi yangilanish 90 kundan eski. Sozlamalar → Tizim → Yangilanishlar bo'limini tekshiring."),
        DeviceCheck("os_version", "Android 14", true, 10, ""),
        DeviceCheck("usb_debugging", "USB orqali tuzatish o'chirilgan", false, 15,
            "USB debugging yoqilgan: kompyuterga ulanganda telefonni boshqarish mumkin. O'chiring."),
        DeviceCheck("root", "Tizim buzilmagan (root yo'q)", true, 25, ""),
        DeviceCheck("encryption", "Xotira shifrlangan", true, 10, ""),
    )

    val state = UiState(
        scanning = false,
        summary = SecurityScore.summarize(checks, apps),
        checks = checks,
        apps = apps,
        privacy = PrivacyAdvisor.overview(apps.map { it.profile }),
        listenerEnabled = true,
        manualCheck = ScamTextDetector().analyze("Kartangiz bloklandi! SMSdagi kodni ayting: uzcard-bonus.top"),
        feed = FeedInfo(version = 202612211205, domains = 387_953, hashes = 3_328, lastCheck = 1_797_820_000_000, lastResult = "Yangilandi"),
        wifi = WifiAssessor.assess(NetworkSnapshot(onWifi = true, security = WifiSecurity.OPEN)),
        callGuard = false,
        hardening = Hardening.plan(listOf("Telegram", "Chrome"), true, true, false, true, true, 3),
        unknownSourceApps = emptyList(),
        notificationsAllowed = true,
    )

    val dangerousApk = ApkInspector.Report("Soliq_tekshiruv.apk", 4_812_331, apps.first { it.profile.packageName == "com.soliq.check" }, null)
    val safeApk = ApkInspector.Report(
        "calculator.apk", 1_204_000,
        AppRiskEngine().evaluate(app("com.simple.calc", "Kalkulyator", "com.android.vending")), null,
    )
}
