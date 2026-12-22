package uz.himoyachi.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.himoyachi.R
import uz.himoyachi.core.AppProfile
import uz.himoyachi.core.AppRisk
import uz.himoyachi.core.AppRiskEngine
import uz.himoyachi.core.OverallStatus
import uz.himoyachi.core.DeviceCheck
import uz.himoyachi.core.HardeningItem
import uz.himoyachi.core.HardeningPlan
import uz.himoyachi.core.HardeningStep
import uz.himoyachi.core.PrivacyGroup
import uz.himoyachi.core.RiskLevel
import uz.himoyachi.core.WifiVerdict
import uz.himoyachi.vpn.DnsFilterVpnService

private enum class Tab(val title: String, val icon: ImageVector) {
    STATUS("Holat", Icons.Filled.Shield),
    APPS("Ilovalar", Icons.Filled.Apps),
    PRIVACY("Maxfiylik", Icons.Filled.PrivacyTip),
    PROTECTION("Himoya", Icons.Filled.Language),
}

@Composable
fun HimoyachiScreen(
    vm: MainViewModel,
    onStartVpn: () -> Unit,
    onStopVpn: () -> Unit,
    onOpen: (Intent) -> Unit,
    onEnableCallGuard: () -> Unit,
    onPickApk: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val vpnOn by DnsFilterVpnService.running.collectAsState()
    HimoyachiContent(
        state, vpnOn,
        ScreenActions(
            onScan = vm::scan,
            onFix = { id -> vm.auditor.fixIntent(id)?.let(onOpen) },
            onStartVpn = onStartVpn,
            onStopVpn = onStopVpn,
            onOpen = onOpen,
            onCheckText = vm::checkText,
            onUpdateFeed = vm::updateFeed,
            onPickApk = onPickApk,
            onEnableCallGuard = onEnableCallGuard,
        ),
    )
}

/** Ekrandagi barcha harakatlar — ViewModel’siz chizish (masalan, ekran suratlari testlari) uchun. */
class ScreenActions(
    val onScan: () -> Unit = {},
    val onFix: (String) -> Unit = {},
    val onStartVpn: () -> Unit = {},
    val onStopVpn: () -> Unit = {},
    val onOpen: (Intent) -> Unit = {},
    val onCheckText: (String) -> Unit = {},
    val onUpdateFeed: () -> Unit = {},
    val onPickApk: () -> Unit = {},
    val onEnableCallGuard: () -> Unit = {},
)

/** Asosiy ekran: faqat holat va harakatlarga bogʻliq. [initialTab] — testlar uchun. */
@Composable
fun HimoyachiContent(state: UiState, vpnOn: Boolean, actions: ScreenActions, initialTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    val a = actions

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.hudFrame(cut = 0.dp, brackets = false)) {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(t.icon, null)
                                Spacer(Modifier.height(3.dp))
                                // Tanlangan boʻlim ostida neon chiziq
                                Box(Modifier.width(if (tab == i) 22.dp else 0.dp).height(2.dp).background(Hud.Cyan))
                            }
                        },
                        label = { Text(t.title.uppercase(), style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = Color.Transparent,
                            selectedIconColor = Hud.Cyan, selectedTextColor = Hud.Cyan,
                            unselectedIconColor = Hud.Ice.copy(alpha = 0.45f), unselectedTextColor = Hud.Ice.copy(alpha = 0.45f),
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (Tab.entries[tab]) {
                Tab.STATUS -> StatusTab(state, vpnOn, onScan = a.onScan, onFix = a.onFix, onGoTo = { tab = it.ordinal })
                Tab.APPS -> AppsTab(state.apps, a.onOpen)
                Tab.PRIVACY -> PrivacyTab(state.privacy, a.onOpen)
                Tab.PROTECTION -> ProtectionTab(
                    state, vpnOn, a.onStartVpn, a.onStopVpn, a.onOpen, a.onCheckText, a.onUpdateFeed, a.onPickApk, a.onEnableCallGuard,
                )
            }
        }
    }
}

/* ---------------------------------- Holat ---------------------------------- */

@Composable
private fun StatusTab(state: UiState, vpnOn: Boolean, onScan: () -> Unit, onFix: (String) -> Unit, onGoTo: (Tab) -> Unit) {
    val failing = state.checks.filterNot { it.passed }
    val passed = state.checks.filter { it.passed }
    val dangerous = state.apps.count { it.level >= RiskLevel.HIGH }
    var showPassed by rememberSaveable { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { StatusHeader(state, vpnOn, onScan, onGoTo) }
        item {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Ilovalar", state.apps.count { !it.profile.isSystemApp }.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f)) { onGoTo(Tab.APPS) }
                StatTile("Xavfli", dangerous.toString(), if (dangerous > 0) Brand.Danger else Brand.Safe, Modifier.weight(1f)) { onGoTo(Tab.APPS) }
                StatTile("Tavsiyalar", failing.size.toString(), if (failing.isNotEmpty()) Brand.Warning else Brand.Safe, Modifier.weight(1f)) {}
            }
        }
        if (failing.isNotEmpty()) {
            item { SectionTitle("Tuzatish kerak", Modifier.padding(horizontal = 16.dp)) }
            items(failing, key = { it.id }) { c ->
                FailingCheckCard(c, { onFix(c.id) }, Modifier.padding(horizontal = 16.dp, vertical = 5.dp))
            }
        }
        if (passed.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth().clickable { showPassed = !showPassed }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionTitle("Joyida (${passed.size})", Modifier.weight(1f))
                    Icon(if (showPassed) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                }
            }
            if (showPassed) items(passed, key = { it.id }) { c ->
                Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, null, tint = Brand.Safe, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(c.titleUz, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun StatusHeader(state: UiState, vpnOn: Boolean, onScan: () -> Unit, onGoTo: (Tab) -> Unit) {
    val summary = state.summary
    // Tor ekranda (yoki katta shriftda) yon maʼlumot oqimi yashiriladi, radar va sarlavha kichrayadi
    val wide = LocalConfiguration.current.screenWidthDp >= 400 && LocalDensity.current.fontScale <= 1.15f
    Column(
        Modifier.fillMaxWidth()
            .background(Brand.headerGradient)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_logo), null, Modifier.size(32.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                GlitchText("HIMOYACHI", style = MaterialTheme.typography.titleLarge.let { if (wide) it else it.copy(fontSize = 15.sp, letterSpacing = 0.5.sp) })
                HudStatusDot(on = vpnOn || state.listenerEnabled)
            }
            ScriptToggle()
        }
        Spacer(Modifier.height(12.dp))
        HudLabel("Tizim holati")
        Spacer(Modifier.height(4.dp))
        val busy = state.scanning || summary == null
        val alarm = !busy && summary?.status == OverallStatus.DANGER
        val ringColor = if (busy) Brand.Teal else summary?.status.color()
        val ring = if (wide) 220.dp else 184.dp
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (wide) DataRail(Modifier.weight(1f))
            Box(contentAlignment = Alignment.Center) {
                TargetLock(ring + 30.dp, if (alarm) Brand.Danger else Hud.Cyan, alarm)
                ScoreRing(
                    score = if (busy) null else summary?.score,
                    color = ringColor,
                    label = if (busy) "Tekshirilmoqda" else summary?.status?.labelUz.orEmpty(),
                    size = ring,
                )
            }
            if (wide) DataRail(Modifier.weight(1f), alignEnd = true)
        }
        if (alarm) {
            Spacer(Modifier.height(6.dp))
            AlarmBanner("Tahdid aniqlandi")
        }
        Spacer(Modifier.height(8.dp))
        TypewriterText(
            summary?.headlineUz ?: "Telefoningiz tekshirilmoqda…",
            color = Color.White, style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(14.dp))
        val chips: @Composable () -> Unit = {
            StatusChip("Veb himoya", vpnOn) { onGoTo(Tab.PROTECTION) }
            StatusChip("Xabarlar", state.listenerEnabled) { onGoTo(Tab.PROTECTION) }
        }
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) { chips() }
        }
        state.hardening?.let { p ->
            Spacer(Modifier.height(8.dp))
            StatusChip("Maksimal himoya: ${p.percent}%", p.percent >= 100, showState = false) { onGoTo(Tab.PROTECTION) }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onScan, enabled = !state.scanning,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.hudFrame(Hud.Cyan, 6.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Hud.Cyan.copy(alpha = 0.16f), contentColor = Hud.Cyan),
        ) { Text(if (state.scanning) "Skanerlanmoqda…" else "▶  Qayta skanerlash", fontWeight = FontWeight.Bold, fontFamily = Hud.Mono, letterSpacing = 1.sp) }
    }
}

/** "Lotin | Кирилл" — yozuvni bir bosishda almashtirish (katta yoshdagilar uchun muhim). */
@Composable
private fun ScriptToggle() {
    val context = LocalContext.current
    val cyr = LocalCyrillic.current
    Row(Modifier.clip(CutCornerShape(6.dp)).background(Hud.Cyan.copy(alpha = 0.10f)).hudFrame(Hud.Cyan, 6.dp, brackets = false).padding(3.dp)) {
        listOf(false to "Lotin", true to "Кирилл").forEach { (value, label) ->
            val selected = cyr == value
            Box(
                Modifier.clip(CutCornerShape(5.dp))
                    .background(if (selected) Hud.Cyan else Color.Transparent)
                    .clickable { ScriptPrefs.set(context, value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                // Nomlar har doim oʻz yozuvida koʻrinsin — oʻgirilmaydi
                androidx.compose.material3.Text(
                    label, color = if (selected) Hud.Void else Hud.Ice,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, on: Boolean, showState: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.clip(CutCornerShape(6.dp)).background((if (on) Hud.Cyan else Color.White).copy(alpha = 0.08f))
            .hudFrame(if (on) Hud.Cyan else Color.White.copy(alpha = 0.4f), 6.dp, brackets = false).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(if (on) Hud.Cyan else Color.White.copy(alpha = 0.4f)))
        Spacer(Modifier.width(8.dp))
        Text(if (showState) "$label: ${if (on) "yoqilgan" else "oʻchiq"}" else label, color = Color.White, style = MaterialTheme.typography.labelMedium, letterSpacing = 0.sp, maxLines = 1)
    }
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    HudCard(modifier.clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), accent = color) {
        Column(Modifier.padding(14.dp)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value.padStart(2, '0'), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun FailingCheckCard(check: DeviceCheck, onFix: () -> Unit, modifier: Modifier) {
    val tint = if (check.weight >= 20) Brand.Danger else Brand.Warning
    HudCard(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(14.dp)) {
            IconBadge(Icons.Filled.Warning, tint, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(check.titleUz, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(check.adviceUz, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onFix, contentPadding = PaddingValues(0.dp)) { Text("Tuzatish →") }
            }
        }
    }
}

/* --------------------------------- Ilovalar -------------------------------- */

@Composable
private fun AppsTab(apps: List<AppRisk>, onOpen: (Intent) -> Unit) {
    val userApps = apps.filterNot { it.profile.isSystemApp }
    val risky = apps.filter { it.level >= RiskLevel.LOW }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val visible = if (showAll) userApps else risky

    LazyColumn(Modifier.statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("ILOVALAR", style = MaterialTheme.typography.titleLarge, color = Hud.Cyan)
            Text(
                "Har bir ilova xavf belgilariga tekshirildi. Bosib, sababini koʻring.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showAll, onClick = { showAll = false }, label = { Text("E’tibor talab qiladi (${risky.size})") })
                FilterChip(selected = showAll, onClick = { showAll = true }, label = { Text("Hammasi (${userApps.size})") })
            }
        }
        if (visible.isEmpty()) item {
            HudCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Brand.Safe.copy(alpha = 0.1f))) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, null, tint = Brand.Safe)
                    Spacer(Modifier.width(12.dp))
                    Text("Shubhali ilova topilmadi", color = Brand.Safe, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        items(visible, key = { it.profile.packageName }) { AppRow(it, onOpen) }
    }
}

@Composable
private fun AppRow(risk: AppRisk, onOpen: (Intent) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val color = risk.level.color()
    HudCard(
        Modifier.fillMaxWidth().clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        accent = if (risk.level >= RiskLevel.MEDIUM) color else Hud.Cyan,
    ) {
        Row(Modifier.padding(12.dp)) {
            Box(Modifier.width(4.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(color))
            Spacer(Modifier.width(10.dp))
            AppIcon(risk.profile.packageName)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(risk.profile.label, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(
                    risk.profile.packageName, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            Pill(risk.level.labelUz, color)
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(8.dp))
                if (risk.findings.isEmpty()) {
                    Text("Xavf belgilari topilmadi.", style = MaterialTheme.typography.bodySmall)
                }
                risk.findings.forEach { f ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text("•", color = color, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(f.messageUz, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (risk.findings.any { it.code == AppRiskEngine.STALKERWARE }) {
                    Spacer(Modifier.height(8.dp))
                    StalkerwareSafetyCard(onOpen)
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!risk.profile.isSystemApp) {
                        OutlinedButton(onClick = {
                            onOpen(Intent(Intent.ACTION_DELETE, Uri.parse("package:${risk.profile.packageName}")))
                        }) { Text("Oʻchirish", color = Brand.Danger) }
                    }
                    TextButton(onClick = { onOpen(appSettings(risk.profile.packageName)) }) { Text("Ruxsatlar") }
                }
            }
        }
    }
}

/** Kuzatuv dasturi topilganda: oʻchirishdan oldin xavfsizlik, yordam raqamlari. */
@Composable
private fun StalkerwareSafetyCard(onOpen: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Brand.Warning.copy(alpha = 0.12f)).padding(12.dp)) {
        Text("Oʻchirishdan oldin oʻqing", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Bunday dasturlarni koʻpincha yaqin odam oʻrnatadi. Dastur oʻchirilsa, oʻrnatgan odam buni sezishi mumkin. " +
                "Agar oʻzingizni xavf ostida his qilsangiz, avval ishonchli odam yoki mutaxassis bilan maslahatlashing. " +
                "Muhim yozishmalarni boshqa xavfsiz qurilmadan qiling.",
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Ishonch telefoni 1146 (bepul, maxfiy) · Favqulodda holatda 112 yoki 102",
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onOpen(Intent(Intent.ACTION_DIAL, Uri.parse("tel:1146"))) }) { Text("1146") }
            TextButton(onClick = { onOpen(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) }) { Text("112") }
        }
    }
}

/* -------------------------------- Maxfiylik -------------------------------- */

private fun PrivacyGroup.icon(): ImageVector = when (this) {
    PrivacyGroup.ACCESSIBILITY -> Icons.Filled.AccessibilityNew
    PrivacyGroup.SMS -> Icons.Filled.Sms
    PrivacyGroup.OVERLAY -> Icons.Filled.Layers
    PrivacyGroup.NOTIFICATIONS -> Icons.Filled.Notifications
    PrivacyGroup.DEVICE_ADMIN -> Icons.Filled.AdminPanelSettings
    PrivacyGroup.MICROPHONE -> Icons.Filled.Mic
    PrivacyGroup.CAMERA -> Icons.Filled.PhotoCamera
    PrivacyGroup.LOCATION -> Icons.Filled.LocationOn
    PrivacyGroup.CONTACTS -> Icons.Filled.Contacts
    PrivacyGroup.CALL_LOG -> Icons.Filled.Call
}

private fun PrivacyGroup.settingsIntent(): Intent? = when (this) {
    PrivacyGroup.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    PrivacyGroup.NOTIFICATIONS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    PrivacyGroup.DEVICE_ADMIN -> Intent(Settings.ACTION_SECURITY_SETTINGS)
    else -> null
}

@Composable
private fun PrivacyTab(privacy: Map<PrivacyGroup, List<AppProfile>>, onOpen: (Intent) -> Unit) {
    LazyColumn(Modifier.statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("MAXFIYLIK", style = MaterialTheme.typography.titleLarge, color = Hud.Cyan)
            Text(
                "Qaysi ilova nimaga ruxsat olgan. Tanimagan ilovangiz boʻlsa, ruxsatini oling yoki oʻchiring.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
        }
        val sensitive = PrivacyGroup.entries.filter { it.sensitive }
        val regular = PrivacyGroup.entries.filterNot { it.sensitive }
        item { SectionTitle("Eng xavfli huquqlar") }
        items(sensitive) { g -> PrivacyGroupCard(g, privacy[g].orEmpty(), onOpen) }
        item { SectionTitle("Shaxsiy ma’lumotlar") }
        items(regular) { g -> PrivacyGroupCard(g, privacy[g].orEmpty(), onOpen) }
    }
}

@Composable
private fun PrivacyGroupCard(group: PrivacyGroup, apps: List<AppProfile>, onOpen: (Intent) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val tint = when {
        apps.isEmpty() -> Brand.Safe
        group.sensitive -> Brand.Warning
        else -> MaterialTheme.colorScheme.primary
    }
    HudCard(
        Modifier.fillMaxWidth().clickable(enabled = apps.isNotEmpty()) { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(group.icon(), tint, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(group.titleUz, fontWeight = FontWeight.SemiBold)
                Text(group.descriptionUz, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Pill(if (apps.isEmpty()) "Hech biri" else "${apps.size} ta", tint)
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                apps.forEach { app ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpen(group.settingsIntent() ?: appSettings(app.packageName)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app.packageName, 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(app.label, Modifier.weight(1f), maxLines = 1)
                        Text("Boshqarish", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/* ---------------------------------- Himoya --------------------------------- */

@Composable
private fun ProtectionTab(
    state: UiState,
    vpnOn: Boolean,
    onStartVpn: () -> Unit,
    onStopVpn: () -> Unit,
    onOpen: (Intent) -> Unit,
    onCheckText: (String) -> Unit,
    onUpdateFeed: () -> Unit,
    onPickApk: () -> Unit,
    onEnableCallGuard: () -> Unit,
) {
    val blocked by DnsFilterVpnService.blockedCount.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }

    LazyColumn(Modifier.statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("HIMOYA", style = MaterialTheme.typography.titleLarge, color = Hud.Cyan)
            Text(
                "Doimiy ishlaydigan himoya qatlamlari.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.hardening?.let { plan ->
            item {
                HardeningCard(plan) { step ->
                    when (step) {
                        HardeningStep.UNKNOWN_SOURCES -> onOpen(
                            state.unknownSourceApps.singleOrNull()
                                ?.let { Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${it.packageName}")) }
                                ?: Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
                        )
                        HardeningStep.WEB_PROTECTION -> onStartVpn()
                        HardeningStep.MESSAGE_PROTECTION -> onOpen(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        HardeningStep.CALL_PROTECTION -> onEnableCallGuard()
                        HardeningStep.SCREEN_LOCK -> onOpen(Intent(Settings.ACTION_SECURITY_SETTINGS))
                        HardeningStep.NOTIFICATIONS -> onOpen(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, "uz.himoyachi"),
                        )
                        HardeningStep.FRESH_DATABASE -> onUpdateFeed()
                    }
                }
            }
        }
        item {
            ProtectionCard(
                icon = Icons.Filled.Language, on = vpnOn,
                title = "Veb himoya",
                text = "Fishing va soxta bank saytlarini barcha ilovalarda toʻsadi. Trafigingiz hech qayerga yuborilmaydi.",
                footer = if (vpnOn) "Bu seansda toʻsilgan saytlar: $blocked" else
                    "Eslatma: \"Shaxsiy DNS\" qoʻlda yozilgan server bilan yoqilgan boʻlsa, veb himoya ishlamaydi.",
            ) { Switch(checked = vpnOn, onCheckedChange = { if (it) onStartVpn() else onStopVpn() }) }
        }
        item {
            ProtectionCard(
                icon = Icons.Filled.Forum, on = state.listenerEnabled,
                title = "Xabarlar himoyasi",
                text = "SMS, Telegram va WhatsApp’dagi firibgar xabarlarni aniqlaydi. Matn faqat telefoningizda tahlil qilinadi.",
                footer = null,
            ) {
                if (state.listenerEnabled) Pill("Yoqilgan", Brand.Safe)
                else OutlinedButton(onClick = { onOpen(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("Yoqish") }
            }
        }
        item {
            ProtectionCard(
                icon = Icons.Filled.Call, on = state.callGuard == true,
                title = "Qoʻngʻiroq himoyasi",
                text = "Yashirin, chet el va soxtalashtirilgan raqamlardan qoʻngʻiroqda ogohlantiradi, firibgar raqamlarni bloklaydi. " +
                    "Qoʻngʻiroqdan keyin SMS kod kelsa — darhol eslatadi. Kontaktlaringiz tekshirilmaydi.",
                footer = null,
            ) {
                when (state.callGuard) {
                    true -> Pill("Yoqilgan", Brand.Safe)
                    false -> OutlinedButton(onClick = onEnableCallGuard) { Text("Yoqish") }
                    null -> Pill("Android 10+", MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            ProtectionCard(
                icon = Icons.Filled.InstallMobile, on = true,
                title = "APK faylni tekshirish",
                text = "Telegram yoki boshqa joydan kelgan ilova faylini oʻrnatishdan OLDIN tekshiring. " +
                    "Faylni ochganda \"Himoyachi: tekshirish\" ni tanlasangiz ham boʻladi.",
                footer = null,
            ) { OutlinedButton(onClick = onPickApk) { Text("Tanlash") } }
        }
        item { WifiCard(state, onOpen) }
        item { FeedCard(state.feed, onUpdateFeed) }
        item {
            Text(
                "Tahdid ma’lumotlari manbalari: abuse.ch URLhaus va MalwareBazaar (CC0), " +
                    "Phishing.Database (MIT), AssoEchap Stalkerware Indicators (CC BY 4.0); " +
                    "AI modeli NATICUSdroid maʼlumotlarida oʻqitilgan (Mathur va b., UCI, CC BY 4.0), " +
                    "shuningdek mahalliy tekshirilgan roʻyxatlar.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        item {
            HudCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Filled.Search, MaterialTheme.colorScheme.primary, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Xabar yoki havolani tekshirish", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Shubhali xabarni nusxalab, shu yerga qoʻying",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = input, onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth(), minLines = 3, shape = MaterialTheme.shapes.medium,
                        placeholder = { Text("Masalan: \"Kartangiz bloklandi, kodni ayting…\"") },
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { onCheckText(input) }, Modifier.fillMaxWidth()) { Text("Tekshirish") }
                    state.manualCheck?.let { r ->
                        val c = r.verdict.color()
                        Spacer(Modifier.height(12.dp))
                        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(c.copy(alpha = 0.1f)).padding(12.dp)) {
                            Pill(r.verdict.labelUz, c)
                            Spacer(Modifier.height(6.dp))
                            if (r.reasons.isEmpty()) Text("Xavf belgilari topilmadi.", style = MaterialTheme.typography.bodySmall)
                            r.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtectionCard(
    icon: ImageVector,
    on: Boolean,
    title: String,
    text: String,
    footer: String?,
    action: @Composable () -> Unit,
) {
    HudCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, if (on) Brand.Safe else MaterialTheme.colorScheme.onSurfaceVariant, 40.dp)
                Spacer(Modifier.width(12.dp))
                Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                action()
            }
            Spacer(Modifier.height(8.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (footer != null) {
                Spacer(Modifier.height(6.dp))
                Text(footer, style = MaterialTheme.typography.bodySmall, color = if (on) Brand.Safe else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HardeningCard(plan: HardeningPlan, onDo: (HardeningStep) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(plan.percent < 100) }
    val color = when {
        plan.percent >= 100 -> Brand.Safe
        plan.percent >= 60 -> Brand.Warning
        else -> Brand.Danger
    }
    HudCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.Shield, color, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Maksimal himoya", fontWeight = FontWeight.SemiBold)
                    Text(
                        "${plan.doneCount} / ${plan.totalCount} qadam bajarildi",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("${plan.percent}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { plan.percent / 100f }, color = color, trackColor = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            )
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(top = 8.dp)) {
                    plan.ordered.forEach { HardeningRow(it, onDo) }
                }
            }
        }
    }
}

@Composable
private fun HardeningRow(item: HardeningItem, onDo: (HardeningStep) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Icon(
            if (item.done) Icons.Filled.CheckCircle else Icons.Filled.Warning, null,
            tint = when {
                item.unavailable -> MaterialTheme.colorScheme.outlineVariant
                item.done -> Brand.Safe
                else -> Brand.Warning
            },
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.step.titleUz, fontWeight = if (item.done) FontWeight.Normal else FontWeight.SemiBold,
                color = if (item.unavailable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (item.unavailable) {
                Text("Bu telefonda mavjud emas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (!item.done) {
                Text(item.step.whyUz, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                item.detailUz?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
            }
        }
        if (!item.done && !item.unavailable) {
            TextButton(onClick = { onDo(item.step) }) { Text("Bajarish") }
        }
    }
}

@Composable
private fun WifiCard(state: UiState, onOpen: (Intent) -> Unit) {
    val w = state.wifi
    val color = when (w.verdict) {
        WifiVerdict.NOT_WIFI -> MaterialTheme.colorScheme.onSurfaceVariant
        WifiVerdict.SAFE -> Brand.Safe
        WifiVerdict.CAUTION -> Brand.Warning
        WifiVerdict.UNSAFE -> Brand.Danger
    }
    HudCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.Wifi, color, 40.dp)
                Spacer(Modifier.width(12.dp))
                Text("Wi-Fi tarmogʻi", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Pill(w.verdict.labelUz, color)
            }
            Spacer(Modifier.height(8.dp))
            if (w.verdict == WifiVerdict.NOT_WIFI) {
                Text(
                    "Ochiq yoki eskirgan Wi-Fi tarmogʻiga ulansangiz, darhol ogohlantiramiz.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                w.reasonsUz.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                Text(w.adviceUz, style = MaterialTheme.typography.bodySmall, color = color)
                if (w.verdict == WifiVerdict.UNSAFE) {
                    TextButton(onClick = { onOpen(Intent(Settings.ACTION_WIFI_SETTINGS)) }, contentPadding = PaddingValues(0.dp)) {
                        Text("Wi-Fi sozlamalari →")
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedCard(feed: FeedInfo, onUpdate: () -> Unit) {
    val fresh = feed.version != null
    ProtectionCard(
        icon = Icons.Filled.Storage, on = fresh,
        title = "Tahdidlar bazasi",
        text = "${groupDigits(feed.domains)} ta xavfli sayt · ${groupDigits(feed.hashes)} ta zararli fayl. " +
            (feed.version?.let { "Versiya: ${formatVersion(it)}." } ?: "Hozircha ilova ichidagi boshlangʻich baza."),
        footer = buildString {
            if (feed.lastCheck > 0) append("Oxirgi tekshiruv: ${formatTime(feed.lastCheck)}")
            feed.lastResult?.let { append(" — $it") }
            if (isEmpty()) append("Baza har 6 soatda avtomatik yangilanadi. Har bir yangilanish raqamli imzo bilan tekshiriladi.")
        },
    ) {
        if (feed.updating) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        else OutlinedButton(onClick = onUpdate) { Text("Yangilash") }
    }
}

/** 387953 → "387 953" (oʻzbek yozuvida minglar boʻsh joy bilan ajratiladi). */
internal fun groupDigits(n: Int): String = n.toString().reversed().chunked(3).joinToString(" ").reversed()

/** 202612210600 → "21.12.2026 06:00 (UTC)" */
private fun formatVersion(v: Long): String {
    val s = v.toString()
    if (s.length != 12) return s
    return "${s.substring(6, 8)}.${s.substring(4, 6)}.${s.substring(0, 4)} ${s.substring(8, 10)}:${s.substring(10, 12)} (UTC)"
}

private fun formatTime(ms: Long): String =
    java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.ROOT).format(java.util.Date(ms))

private fun appSettings(pkg: String) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
