package uz.himoyachi.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.himoyachi.audit.DeviceAuditor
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

data class UiState(
    val scanning: Boolean = false,
    val summary: SecuritySummary? = null,
    val checks: List<DeviceCheck> = emptyList(),
    val apps: List<AppRisk> = emptyList(),
    val privacy: Map<PrivacyGroup, List<AppProfile>> = emptyMap(),
    val listenerEnabled: Boolean = false,
    val manualCheck: TextAnalysis? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx = app.applicationContext
    val auditor = DeviceAuditor(ctx)
    private val inventory = AppInventory(ctx, ctx.intel.riskEngine)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        scan()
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
        _state.update { it.copy(listenerEnabled = ScamNotificationListener.isEnabled(ctx)) }
    }

    /** Foydalanuvchi qo'lda kiritgan xabar yoki havolani tekshirish. */
    fun checkText(text: String) {
        _state.update { it.copy(manualCheck = if (text.isBlank()) null else ctx.intel.scamText.analyze(text)) }
    }
}
