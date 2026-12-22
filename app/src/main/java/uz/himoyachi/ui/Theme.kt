package uz.himoyachi.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import uz.himoyachi.core.OverallStatus
import uz.himoyachi.core.RiskLevel
import uz.himoyachi.core.TextVerdict

/** Himoyachi brend ranglari: ikonkadagi toʻq koʻk, firuza va naqsh rangi. */
object Brand {
    val Navy = Color(0xFF0B2447)
    val DeepTeal = Color(0xFF0E6B73)
    val Teal = Color(0xFF14B8A6)
    val Safe = Color(0xFF12A150)
    val Warning = Color(0xFFE38B06)
    val Danger = Color(0xFFE5484D)

    val headerGradient = Brush.linearGradient(listOf(Navy, DeepTeal))
}

private val LightColors = lightColorScheme(
    primary = Brand.DeepTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCF2EC),
    onPrimaryContainer = Color(0xFF00201C),
    secondary = Brand.Navy,
    onSecondary = Color.White,
    // Menyu indikatori, tanlangan filtr va chiziqlar fonida ishlatiladi (aks holda standart binafsha)
    secondaryContainer = Color(0xFFCCF2EC),
    onSecondaryContainer = Color(0xFF00201C),
    background = Color(0xFFF4F7FA),
    surface = Color.White,
    surfaceVariant = Color(0xFFEAF0F4),
    onSurfaceVariant = Color(0xFF4A5868),
    surfaceContainer = Color(0xFFF0F4F7),
    outlineVariant = Color(0xFFD5DDE4),
)

private val DarkColors = darkColorScheme(
    primary = Brand.Teal,
    onPrimary = Color(0xFF00201C),
    primaryContainer = Color(0xFF0E4F55),
    onPrimaryContainer = Color(0xFFCCF2EC),
    secondary = Color(0xFF9FB8D9),
    secondaryContainer = Color(0xFF0E4F55),
    onSecondaryContainer = Color(0xFFCCF2EC),
    background = Color(0xFF08111F),
    surface = Color(0xFF0F1B2D),
    surfaceVariant = Color(0xFF1A2940),
    onSurfaceVariant = Color(0xFFA9B6C6),
    surfaceContainer = Color(0xFF13213A),
    outlineVariant = Color(0xFF2A3A52),
)

@Composable
fun HimoyachiTheme(
    cyrillic: Boolean = ScriptPrefs.cyrillic.collectAsState().value,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalCyrillic provides cyrillic) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}

fun OverallStatus?.color(): Color = when (this) {
    OverallStatus.PROTECTED -> Brand.Safe
    OverallStatus.ATTENTION -> Brand.Warning
    OverallStatus.DANGER -> Brand.Danger
    null -> Brand.Teal
}

fun RiskLevel.color(): Color = when (this) {
    RiskLevel.SAFE -> Brand.Safe
    RiskLevel.LOW, RiskLevel.MEDIUM -> Brand.Warning
    RiskLevel.HIGH, RiskLevel.CRITICAL -> Brand.Danger
}

fun TextVerdict.color(): Color = when (this) {
    TextVerdict.CLEAN -> Brand.Safe
    TextVerdict.SUSPICIOUS -> Brand.Warning
    TextVerdict.SCAM -> Brand.Danger
}
