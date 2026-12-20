package uz.himoyachi.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.himoyachi.core.AppRisk
import uz.himoyachi.core.DeviceCheck
import uz.himoyachi.core.OverallStatus
import uz.himoyachi.core.RiskLevel
import uz.himoyachi.core.TextVerdict
import uz.himoyachi.vpn.DnsFilterVpnService

private val Green = Color(0xFF1E8E3E)
private val Amber = Color(0xFFE37400)
private val Red = Color(0xFFD93025)

@Composable
fun HimoyachiTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(primary = Color(0xFF0B5FFF)),
    content = content,
)

@Composable
fun HimoyachiScreen(
    vm: MainViewModel,
    onStartVpn: () -> Unit,
    onStopVpn: () -> Unit,
    onOpen: (Intent) -> Unit,
) {
    val state by vm.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Filled.Shield, null) }, label = { Text("Holat") })
                NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Filled.Apps, null) }, label = { Text("Ilovalar") })
                NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Filled.VpnLock, null) }, label = { Text("Himoya") })
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> StatusTab(state, onScan = vm::scan, onFix = { id -> vm.auditor.fixIntent(id)?.let(onOpen) })
                1 -> AppsTab(state.apps, onOpen)
                else -> ProtectionTab(state, onStartVpn, onStopVpn, onOpen, vm::checkText)
            }
        }
    }
}

@Composable
private fun StatusTab(state: UiState, onScan: () -> Unit, onFix: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            val summary = state.summary
            val color = when (summary?.status) {
                OverallStatus.PROTECTED -> Green
                OverallStatus.ATTENTION -> Amber
                OverallStatus.DANGER -> Red
                null -> MaterialTheme.colorScheme.primary
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(160.dp).background(color.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
                    if (state.scanning || summary == null) {
                        CircularProgressIndicator(color = color)
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${summary.score}", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = color)
                            Text(summary.status.labelUz, color = color)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(summary?.headlineUz ?: "Telefon tekshirilmoqda…", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onScan, enabled = !state.scanning) { Text("Qayta tekshirish") }
            }
        }
        item { Text("Qurilma sozlamalari", style = MaterialTheme.typography.titleMedium) }
        items(state.checks, key = { it.id }) { check -> CheckRow(check) { onFix(check.id) } }
    }
}

@Composable
private fun CheckRow(check: DeviceCheck, onFix: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(
                if (check.passed) Icons.Filled.CheckCircle else Icons.Filled.Warning, null,
                tint = if (check.passed) Green else Amber,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(check.titleUz, fontWeight = FontWeight.SemiBold)
                if (!check.passed) {
                    Text(check.adviceUz, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onFix, contentPadding = PaddingValues(0.dp)) { Text("Tuzatish") }
                }
            }
        }
    }
}

@Composable
private fun AppsTab(apps: List<AppRisk>, onOpen: (Intent) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val visible = if (showAll) apps.filterNot { it.profile.isSystemApp } else apps.filter { it.level >= RiskLevel.LOW }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (showAll) "Barcha ilovalar (${visible.size})" else "E'tibor talab qiladi (${visible.size})",
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Faqat xavflilar" else "Hammasi") }
            }
            if (visible.isEmpty()) Text("Shubhali ilova topilmadi.", color = Green)
        }
        items(visible, key = { it.profile.packageName }) { risk -> AppRow(risk, onOpen) }
    }
}

@Composable
private fun AppRow(risk: AppRisk, onOpen: (Intent) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val color = when (risk.level) {
        RiskLevel.SAFE -> Green
        RiskLevel.LOW, RiskLevel.MEDIUM -> Amber
        RiskLevel.HIGH, RiskLevel.CRITICAL -> Red
    }
    Card(Modifier.fillMaxWidth().clickable { expanded = !expanded }) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(risk.profile.label, fontWeight = FontWeight.SemiBold)
                    Text(risk.profile.packageName, style = MaterialTheme.typography.bodySmall)
                }
                Text(risk.level.labelUz, color = color, fontWeight = FontWeight.SemiBold)
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                risk.findings.forEach { Text("• ${it.messageUz}", style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!risk.profile.isSystemApp) {
                        TextButton(onClick = {
                            onOpen(Intent(Intent.ACTION_DELETE, Uri.parse("package:${risk.profile.packageName}")))
                        }) { Text("O'chirish", color = Red) }
                    }
                    TextButton(onClick = {
                        onOpen(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${risk.profile.packageName}")))
                    }) { Text("Ruxsatlar") }
                }
            }
        }
    }
}

@Composable
private fun ProtectionTab(
    state: UiState,
    onStartVpn: () -> Unit,
    onStopVpn: () -> Unit,
    onOpen: (Intent) -> Unit,
    onCheckText: (String) -> Unit,
) {
    val vpnOn by DnsFilterVpnService.running.collectAsState()
    val blocked by DnsFilterVpnService.blockedCount.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Veb himoya", style = MaterialTheme.typography.titleMedium)
                            Text("Fishing va soxta bank saytlarini barcha ilovalarda to'sadi", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = vpnOn, onCheckedChange = { if (it) onStartVpn() else onStopVpn() })
                    }
                    if (vpnOn) Text("Bu seansda to'silgan: $blocked", color = Green)
                    Text(
                        "Eslatma: Sozlamalardagi \"Shaxsiy DNS\" (Private DNS) qo'lda yozilgan server bilan yoqilgan bo'lsa, veb himoya ishlamaydi — uni \"Avtomatik\" holatiga qo'ying.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Xabarlar himoyasi", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "SMS, Telegram va WhatsApp xabarlaridagi firibgarlikni aniqlaydi. Matn faqat telefoningizda tahlil qilinadi.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (state.listenerEnabled) {
                        Text("Yoqilgan", color = Green, fontWeight = FontWeight.SemiBold)
                    } else {
                        OutlinedButton(onClick = {
                            onOpen(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }) { Text("Yoqish") }
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Xabar yoki havolani tekshirish", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = input, onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth(), minLines = 3,
                        placeholder = { Text("Shubhali xabar yoki havolani shu yerga qo'ying") },
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onCheckText(input) }) { Text("Tekshirish") }
                    state.manualCheck?.let { r ->
                        val color = when (r.verdict) {
                            TextVerdict.CLEAN -> Green
                            TextVerdict.SUSPICIOUS -> Amber
                            TextVerdict.SCAM -> Red
                        }
                        Spacer(Modifier.height(8.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f))) {
                            Column(Modifier.padding(12.dp)) {
                                Text(r.verdict.labelUz, color = color, fontWeight = FontWeight.Bold)
                                if (r.reasons.isEmpty()) Text("Xavf belgilari topilmadi.", style = MaterialTheme.typography.bodySmall)
                                r.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }
        }
    }
}
