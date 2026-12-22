package uz.himoyachi.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import uz.himoyachi.vpn.DnsFilterVpnService

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) DnsFilterVpnService.start(this)
    }

    private val pickApk = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            startActivity(
                Intent(this, ApkCheckActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        }
    }

    private val callRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.refreshPermissions()
    }

    private fun requestCallGuard() {
        if (Build.VERSION.SDK_INT < 29) return
        val rm = getSystemService(RoleManager::class.java) ?: return
        if (rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && !rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
            callRole.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
        }
    }

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshPermissions()
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
    }

    private val prefs by lazy { getSharedPreferences("app", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            HimoyachiTheme {
                var booted by rememberSaveable { mutableStateOf(bootShown) }
                if (!booted) {
                    HudBootSequence { bootShown = true; booted = true }
                    return@HimoyachiTheme
                }
                var onboarded by remember { mutableStateOf(prefs.getBoolean(KEY_ONBOARDED, false)) }
                if (!onboarded) {
                    val state by vm.state.collectAsState()
                    val vpnOn by DnsFilterVpnService.running.collectAsState()
                    OnboardingScreen(
                        state = state,
                        vpnOn = vpnOn,
                        onNotifications = ::requestNotifications,
                        onStartVpn = ::startVpn,
                        onMessages = { runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } },
                        onCalls = ::requestCallGuard,
                        onFinish = {
                            prefs.edit().putBoolean(KEY_ONBOARDED, true).apply()
                            onboarded = true
                            vm.refreshPermissions()
                        },
                    )
                    return@HimoyachiTheme
                }
                HimoyachiScreen(
                    vm = vm,
                    onStartVpn = ::startVpn,
                    onStopVpn = { DnsFilterVpnService.stop(this) },
                    onOpen = { intent -> runCatching { startActivity(intent) } },
                    onEnableCallGuard = ::requestCallGuard,
                    onPickApk = { pickApk.launch(arrayOf("application/vnd.android.package-archive")) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshPermissions()
    }

    private companion object {
        const val KEY_ONBOARDED = "onboarded"
        /** Jarayon davomida bir marta: ekranni burganda yoki qaytib kelganda qayta koʻrsatilmaydi. */
        @Volatile var bootShown = false
    }

    private fun startVpn() {
        val consent: Intent? = VpnService.prepare(this)
        if (consent != null) vpnConsent.launch(consent) else DnsFilterVpnService.start(this)
    }
}
