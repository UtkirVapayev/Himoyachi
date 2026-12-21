package uz.himoyachi.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.himoyachi.audit.DeviceAuditor
import uz.himoyachi.audit.WifiMonitor
import uz.himoyachi.core.WifiAssessment
import uz.himoyachi.core.AppProfile
import uz.himoyachi.core.AppRisk
import uz.himoyachi.core.PrivacyAdvisor
import uz.himoyachi.core.PrivacyGroup
import uz.himoyachi.core.DeviceCheck
import uz.himoyachi.core.SecurityScore
import uz.himoyachi.core.SecuritySummary
import uz.himoyachi.core.TextAnalysis
import uz.himoyachi.guard.ScamNotificationListener
import uz.himoyachi.intel
import uz.himoyachi.scanner.AppInventory
import uz.himoyachi.scanner.UnknownSources
import uz.himoyachi.core.Hardening
import uz.himoyachi.core.HardeningPlan
import uz.himoyachi.vpn.DnsFilterVpnService
import androidx.core.app.NotificationManagerCompat
import java.time.Duration
import java.time.Instant
import uz.himoyachi.work.FeedUpdateWorker

data class UiState(
    val scanning: Boolean = false,
    val summary: SecuritySummary? = null,
    val checks: List<DeviceCheck> = emptyList(),
    val apps: List<AppRisk> = emptyList(),
    val privacy: Map<PrivacyGroup, List<AppProfile>> = emptyMap(),
    val listenerEnabled: Boolean = false,
    val manualCheck: TextAnalysis? = null,
    val feed: FeedInfo = FeedInfo(),
    val wifi: WifiAssessment = WifiMonitor.state.value,
    /** null — bu Android versiyasida qo'ng'iroq himoyasi yo'q (Android 10+ kerak). */
    val callGuard: Boolean? = null,
    val hardening: HardeningPlan? = null,
    val notificationsAllowed: Boolean = true,
    val unknownSourceApps: List<UnknownSources.App> = emptyList(),
)

data class FeedInfo(
    /** null — hali faqat ilova ichidagi boshlang'ich baza. */
    val version: Long? = null,
    val domains: Int = 0,
    val hashes: Int = 0,
    val lastCheck: Long = 0,
    val lastResult: String? = null,
    val updating: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx = app.applicationContext
    val auditor = DeviceAuditor(ctx)
    private val inventory get() = AppInventory(ctx, ctx.intel.riskEngine)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        scan()
        refreshFeedInfo()
        viewModelScope.launch {
            WifiMonitor.state.collect { w -> _state.update { it.copy(wifi = w) } }
        }
        viewModelScope.launch {
            DnsFilterVpnService.running.collect { refreshHardening() }
        }
        viewModelScope.launch {
            WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(FeedUpdateWorker.UNIQUE_NOW).collect { infos ->
                val running = infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
                val wasUpdating = _state.value.feed.updating
                _state.update { it.copy(feed = it.feed.copy(updating = running)) }
                if (wasUpdating && !running) {
                    refreshFeedInfo()
                    scan() // yangi baza bilan ilovalarni qayta baholash
                }
            }
        }
    }

    fun updateFeed() {
        _state.update { it.copy(feed = it.feed.copy(updating = true)) }
        FeedUpdateWorker.updateNow(ctx)
    }

    fun refreshFeedInfo() {
        val intel = ctx.intel
        val prefs = ctx.getSharedPreferences(FeedUpdateWorker.PREFS, android.content.Context.MODE_PRIVATE)
        _state.update {
            it.copy(
                feed = it.feed.copy(
                    version = intel.feed?.version,
                    domains = intel.domainCount,
                    hashes = intel.hashCount,
                    lastCheck = prefs.getLong(FeedUpdateWorker.KEY_LAST_CHECK, 0),
                    lastResult = prefs.getString(FeedUpdateWorker.KEY_LAST_RESULT, null),
                ),
            )
        }
    }

    fun scan() {
        if (_state.value.scanning) return
        _state.update { it.copy(scanning = true) }
        viewModelScope.launch {
            val (checks, apps) = withContext(Dispatchers.IO) { auditor.run() to inventory.scanAll() }
            _state.update {
                it.copy(
                    scanning = false,
                    checks = checks,
                    apps = apps,
                    privacy = PrivacyAdvisor.overview(apps.map { a -> a.profile }),
                    summary = SecurityScore.summarize(checks, apps),
                )
            }
        }
    }

    fun refreshPermissions() {
        _state.update {
            it.copy(
                listenerEnabled = ScamNotificationListener.isEnabled(ctx),
                callGuard = callGuardState(),
                notificationsAllowed = NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
            )
        }
        refreshFeedInfo()
        refreshHardening()
    }

    /** "Maksimal himoya" rejasini joriy holatdan qayta hisoblaydi (fon oqimida). */
    fun refreshHardening() {
        viewModelScope.launch {
            val unknown = withContext(Dispatchers.IO) { runCatching { UnknownSources.allowedApps(ctx) }.getOrDefault(emptyList()) }
            val s = _state.value
            val ageHours = ctx.intel.feed?.created?.let { created ->
                runCatching { Duration.between(Instant.parse(created), Instant.now()).toHours() }.getOrNull()
            }
            val plan = Hardening.plan(
                unknownSourceApps = unknown.map { it.label },
                webProtection = DnsFilterVpnService.running.value,
                messageProtection = ScamNotificationListener.isEnabled(ctx),
                callProtection = callGuardState(),
                screenLock = s.checks.firstOrNull { it.id == "screen_lock" }?.passed ?: true,
                notificationsAllowed = NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
                databaseAgeHours = ageHours,
            )
            _state.update { it.copy(hardening = plan, unknownSourceApps = unknown) }
        }
    }

    private fun callGuardState(): Boolean? {
        if (android.os.Build.VERSION.SDK_INT < 29) return null
        val rm = ctx.getSystemService(android.app.role.RoleManager::class.java) ?: return null
        if (!rm.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)) return null
        return rm.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)
    }

    /** Foydalanuvchi qo'lda kiritgan xabar yoki havolani tekshirish. */
    fun checkText(text: String) {
        _state.update { it.copy(manualCheck = if (text.isBlank()) null else ctx.intel.scamText.analyze(text)) }
    }
}
