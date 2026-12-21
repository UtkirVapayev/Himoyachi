package uz.himoyachi.vpn

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import uz.himoyachi.audit.WifiMonitor
import uz.himoyachi.core.DnsPacket
import uz.himoyachi.core.DnsQuery
import uz.himoyachi.core.UrlAction
import uz.himoyachi.guard.Alerts
import uz.himoyachi.intel
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Fishing saytlarini DNS darajasida toʻsuvchi lokal VPN.
 *
 * Telefon trafigi tashqi serverga yuborilmaydi: VPN faqat soxta DNS manziliga
 * (10.111.0.53) yoʻnaltirilgan soʻrovlarni oladi. Har bir domen telefonning oʻzida
 * tekshiriladi; xavfli boʻlsa "bunday sayt yoʻq" deb javob qaytariladi, aks holda
 * soʻrov oddiy DNS serverga uzatiladi. Qolgan internet trafigi VPN’dan oʻtmaydi.
 */
class DnsFilterVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private var workers: ExecutorService? = null
    private val lastAlert = ConcurrentHashMap<String, Long>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        if (tun != null) return
        ServiceCompat.startForeground(
            this, Alerts.ID_VPN, Alerts.vpnNotification(this),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0,
        )
        val pfd = Builder()
            .setSession("Himoyachi veb himoya")
            .addAddress(VPN_ADDRESS, 32)
            .addDnsServer(FAKE_DNS)
            .addRoute(FAKE_DNS, 32)
            .setBlocking(true)
            .establish() ?: run { stopSelf(); return }

        tun = pfd
        workers = Executors.newFixedThreadPool(4)
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)

        reader = Thread({
            val buf = ByteArray(32 * 1024)
            try {
                while (!Thread.currentThread().isInterrupted) {
                    val n = input.read(buf)
                    if (n <= 0) continue
                    val query = DnsPacket.parse(buf, n) ?: continue
                    workers?.execute { handle(query, output) }
                }
            } catch (_: Exception) {
                // Tunnel yopildi.
            }
        }, "himoyachi-dns").also { it.start() }

        _running.value = true
        WifiMonitor.refresh(this)
    }

    private fun handle(q: DnsQuery, out: FileOutputStream) {
        val verdict = intel.phishing.check(q.domain)
        val response = if (verdict.action == UrlAction.BLOCK) {
            _blocked.update { it + 1 }
            notifyBlocked(q.domain)
            DnsPacket.blockedDnsResponse(q.dns)
        } else {
            forward(q.dns) ?: return
        }
        val packet = DnsPacket.wrapResponse(q, response)
        synchronized(out) { runCatching { out.write(packet) } }
    }

    /** Soʻrovni haqiqiy DNS serverga uzatadi. Soket VPN’dan tashqarida ishlaydi (protect). */
    private fun forward(dns: ByteArray): ByteArray? {
        for (server in UPSTREAM) {
            try {
                DatagramSocket().use { socket ->
                    protect(socket)
                    socket.soTimeout = 3000
                    val addr = InetAddress.getByName(server)
                    socket.send(DatagramPacket(dns, dns.size, addr, 53))
                    val resp = DatagramPacket(ByteArray(4096), 4096)
                    socket.receive(resp)
                    return resp.data.copyOf(resp.length)
                }
            } catch (_: Exception) {
                // Keyingi serverni sinaymiz.
            }
        }
        return null
    }

    private fun notifyBlocked(domain: String) {
        val now = System.currentTimeMillis()
        val prev = lastAlert[domain]
        if (prev == null || now - prev > 10 * 60_000) {
            lastAlert[domain] = now
            Alerts.phishingBlocked(this, domain)
        }
    }

    private fun stopVpn() {
        reader?.interrupt()
        workers?.shutdownNow()
        runCatching { tun?.close() }
        tun = null
        reader = null
        workers = null
        _running.value = false
        WifiMonitor.refresh(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() = stopVpn()

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "uz.himoyachi.vpn.STOP"
        private const val VPN_ADDRESS = "10.111.0.2"
        private const val FAKE_DNS = "10.111.0.53"
        private val UPSTREAM = listOf("1.1.1.1", "8.8.8.8")

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
        private val _blocked = MutableStateFlow(0)
        val blockedCount: StateFlow<Int> = _blocked

        /** Chaqirishdan oldin [VpnService.prepare] orqali foydalanuvchi ruxsati olingan boʻlishi kerak. */
        fun start(context: Context) {
            val i = Intent(context, DnsFilterVpnService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, DnsFilterVpnService::class.java).setAction(ACTION_STOP))
        }
    }
}
