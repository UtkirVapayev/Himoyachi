package uz.himoyachi.audit

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import uz.himoyachi.core.NetworkSnapshot
import uz.himoyachi.core.WifiAssessment
import uz.himoyachi.core.WifiAssessor
import uz.himoyachi.core.WifiSecurity
import uz.himoyachi.core.WifiVerdict
import uz.himoyachi.guard.Alerts
import uz.himoyachi.vpn.DnsFilterVpnService

/**
 * Wi-Fi tarmogʻini kuzatadi va xavfli tarmoqqa ulanganda ogohlantiradi.
 *
 * Asosiy tarmoqni emas, aynan Wi-Fi’ni kuzatamiz: veb himoya yoqilganda tizim
 * asosiy tarmoq sifatida VPN’ni koʻrsatadi va Wi-Fi holati koʻrinmay qoladi.
 */
object WifiMonitor {
    private val _state = MutableStateFlow(WifiAssessor.assess(NetworkSnapshot(onWifi = false)))
    val state: StateFlow<WifiAssessment> = _state

    private val caps = HashMap<Network, NetworkCapabilities>()
    private val links = HashMap<Network, LinkProperties>()
    private var lastAlertKey: String? = null
    private var lastAlertAt = 0L
    @Volatile private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, nc: NetworkCapabilities) {
                synchronized(this@WifiMonitor) { caps[network] = nc }
                update(app, network)
            }

            override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
                synchronized(this@WifiMonitor) { links[network] = lp }
                update(app, network)
            }

            override fun onLost(network: Network) {
                synchronized(this@WifiMonitor) {
                    caps.remove(network)
                    links.remove(network)
                }
                _state.value = WifiAssessor.assess(NetworkSnapshot(onWifi = caps.isNotEmpty()))
            }
        })
    }

    /** Veb himoya yoqilganda yoki oʻchganda maslahatni yangilash uchun. */
    fun refresh(context: Context) {
        val network = synchronized(this) { caps.keys.firstOrNull() } ?: return
        update(context.applicationContext, network)
    }

    private fun update(context: Context, network: Network) {
        val (nc, lp) = synchronized(this) { caps[network] to links[network] }
        if (nc == null) return
        val snapshot = NetworkSnapshot(
            onWifi = true,
            security = securityOf(nc),
            captivePortal = nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
            strictPrivateDns = isStrictPrivateDns(lp),
            webProtectionOn = DnsFilterVpnService.running.value,
        )
        val assessment = WifiAssessor.assess(snapshot)
        _state.value = assessment

        // Bitta tarmoq uchun soatiga koʻpi bilan bir marta ogohlantiramiz.
        val key = network.toString()
        val now = System.currentTimeMillis()
        if (assessment.shouldAlert && (key != lastAlertKey || now - lastAlertAt > 60 * 60_000)) {
            lastAlertKey = key
            lastAlertAt = now
            Alerts.unsafeWifi(context, assessment)
        }
    }

    private fun securityOf(nc: NetworkCapabilities): WifiSecurity {
        if (Build.VERSION.SDK_INT < 31) return WifiSecurity.UNKNOWN
        val info = nc.transportInfo as? WifiInfo ?: return WifiSecurity.UNKNOWN
        return when (info.currentSecurityType) {
            WifiInfo.SECURITY_TYPE_OPEN -> WifiSecurity.OPEN
            WifiInfo.SECURITY_TYPE_WEP -> WifiSecurity.WEP
            WifiInfo.SECURITY_TYPE_OWE -> WifiSecurity.OWE
            WifiInfo.SECURITY_TYPE_PSK, WifiInfo.SECURITY_TYPE_WAPI_PSK -> WifiSecurity.WPA_PERSONAL
            WifiInfo.SECURITY_TYPE_SAE -> WifiSecurity.WPA3_PERSONAL
            WifiInfo.SECURITY_TYPE_EAP, WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE,
            WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT, WifiInfo.SECURITY_TYPE_WAPI_CERT,
            WifiInfo.SECURITY_TYPE_PASSPOINT_R1_R2, WifiInfo.SECURITY_TYPE_PASSPOINT_R3 -> WifiSecurity.ENTERPRISE
            else -> WifiSecurity.UNKNOWN
        }
    }

    fun isStrictPrivateDns(lp: LinkProperties?): Boolean =
        Build.VERSION.SDK_INT >= 28 && lp != null && lp.isPrivateDnsActive && lp.privateDnsServerName != null

    fun currentVerdict(): WifiVerdict = _state.value.verdict
}
