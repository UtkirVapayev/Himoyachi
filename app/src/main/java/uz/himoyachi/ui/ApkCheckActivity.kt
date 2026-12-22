package uz.himoyachi.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.himoyachi.core.RiskLevel
import uz.himoyachi.intel
import uz.himoyachi.scanner.ApkInspector

/**
 * "Ochish → Himoyachi" yoki "Ulashish → Himoyachi" orqali kelgan APK faylni
 * oʻrnatishdan OLDIN tekshiradi va xulosani oddiy tilda koʻrsatadi.
 */
class ApkCheckActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val uri = incomingUri(intent)
        setContent {
            HimoyachiTheme {
                val report by produceState<ApkInspector.Report?>(null, uri) {
                    value = withContext(Dispatchers.IO) {
                        if (uri == null) ApkInspector.Report("—", 0, null, null, "Fayl topilmadi")
                        else ApkInspector(applicationContext, applicationContext.intel.riskEngine).inspect(uri)
                    }
                }
                ApkCheckScreen(report, onClose = ::finish)
            }
        }
    }

    private fun incomingUri(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_SEND ->
            if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
        else -> intent?.data
    }
}

@Composable
internal fun ApkCheckScreen(report: ApkInspector.Report?, onClose: () -> Unit) {
    if (report == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text("Fayl tekshirilmoqda…", style = MaterialTheme.typography.titleMedium)
            }
        }
    } else {
        ApkReport(report, onClose)
    }
}

@Composable
private fun ApkReport(report: ApkInspector.Report, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        val risk = report.risk
        val level = risk?.level
        val dangerous = level != null && level >= RiskLevel.HIGH
        val color = when {
            risk == null -> Brand.Warning
            else -> level!!.color()
        }
        val (icon, headline, advice) = when {
            risk == null -> Triple(Icons.Filled.Warning, "Tekshirib boʻlmadi", report.error ?: "")
            dangerous -> Triple(
                Icons.Filled.Dangerous, "OʻRNATMANG",
                "Bu fayl xavfli. Uni oʻrnatmang va yuborgan odamga ishonmang — tanishingiz nomidan ham yozishlari mumkin. " +
                    "Faylni Telegram’dan oʻchiring.",
            )
            level == RiskLevel.SAFE -> Triple(
                Icons.Filled.CheckCircle, "Xavf belgilari topilmadi",
                "Shunga qaramay, ilovalarni faqat Google Play yoki rasmiy saytdan oʻrnatish eng xavfsiz yoʻl.",
            )
            else -> Triple(
                Icons.Filled.Warning, "Ehtiyot boʻling",
                "Bu ilovada shubhali belgilar bor. Uni kim yuborganini va nima uchun kerakligini aniq bilmasangiz, oʻrnatmang.",
            )
        }

        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.05f)))).hudFrame(color, 0.dp).statusBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(8.dp))
            Text(headline, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(advice, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                HudCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        report.icon?.let {
                            Image(it.asImageBitmap(), null, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(risk?.profile?.label ?: report.fileName, fontWeight = FontWeight.SemiBold)
                            risk?.let { Text(it.profile.packageName, style = MaterialTheme.typography.bodySmall) }
                            Text(
                                "${report.fileName} · ${formatSize(report.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        level?.let { Pill(it.labelUz, color) }
                    }
                }
            }
            if (risk != null && risk.findings.isNotEmpty()) {
                item { SectionTitle("Nima topildi") }
                risk.findings.forEach { f ->
                    item {
                        Row(Modifier.padding(horizontal = 4.dp)) {
                            Text("•", color = color, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text(f.messageUz, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item {
                Text(
                    "Fayl faqat telefoningizda tekshirildi va ishga tushirilmadi.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Button(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (dangerous) Brand.Danger else MaterialTheme.colorScheme.primary),
        ) { Text(if (dangerous) "Tushundim, oʻrnatmayman" else "Yopish") }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes bayt"
}
