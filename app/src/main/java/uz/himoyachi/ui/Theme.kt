package uz.himoyachi.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.himoyachi.core.OverallStatus
import uz.himoyachi.core.RiskLevel
import uz.himoyachi.core.TextVerdict

/** Himoyachi brend ranglari: ikonkadagi toʻq koʻk, firuza va naqsh rangi. */
object Brand {
    val Navy = Color(0xFF02060F)
    val DeepTeal = Color(0xFF00838F)
    val Teal = Color(0xFF00E5FF)
    val Safe = Color(0xFF1DF2A4)
    val Warning = Color(0xFFFFB224)
    val Danger = Color(0xFFFF3D63)

    /** Sarlavha fonlari: deyarli shaffof, toʻr koʻrinib tursin. */
    val headerGradient = Brush.verticalGradient(listOf(Color(0x3300E5FF), Color(0x0800E5FF)))
}

/** Kinodagi pult kabi — ilova doim qorongʻi "HUD" rejimida (kunduzgi rejim yoʻq, bu dizayn qarori). */
private val HudColors = darkColorScheme(
    primary = Hud.Cyan,
    onPrimary = Hud.Void,
    primaryContainer = Color(0xFF003A44),
    onPrimaryContainer = Hud.Ice,
    secondary = Hud.Ice,
    onSecondary = Hud.Void,
    secondaryContainer = Color(0x3300E5FF),
    onSecondaryContainer = Hud.Ice,
    tertiary = Brand.Safe,
    background = Hud.Void,
    onBackground = Color(0xFFE6FBFF),
    surface = Hud.Panel,
    onSurface = Color(0xFFE6FBFF),
    surfaceVariant = Color(0xFF0D2240),
    onSurfaceVariant = Color(0xFF8FB3C4),
    surfaceContainer = Color(0xF2061226),
    surfaceContainerHigh = Color(0xFF0A1A33),
    surfaceContainerHighest = Color(0xFF0D2240),
    outline = Color(0x8800E5FF),
    outlineVariant = Color(0x3300E5FF),
    error = Brand.Danger,
)

private val HudType = Typography().let { t ->
    fun TextStyle.mono(spacing: Float = 1f) = copy(fontFamily = FontFamily.Monospace, letterSpacing = spacing.sp)
    t.copy(
        headlineSmall = t.headlineSmall.mono(0f),
        titleLarge = t.titleLarge.mono(3f).copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.mono(0.5f),
        labelLarge = t.labelLarge.mono(0f),
        labelMedium = t.labelMedium.mono(1f),
        labelSmall = t.labelSmall.mono(1.2f),
    )
}

@Composable
fun HimoyachiTheme(
    cyrillic: Boolean = ScriptPrefs.cyrillic.collectAsState().value,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalCyrillic provides cyrillic) {
    MaterialTheme(
        colorScheme = HudColors,
        typography = HudType,
        // Qirqilgan burchaklar — ilmiy-fantastik pult uslubi
        shapes = Shapes(
            extraSmall = CutCornerShape(4.dp),
            small = CutCornerShape(6.dp),
            medium = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
            large = CutCornerShape(topStart = 20.dp, bottomEnd = 20.dp),
        ),
    ) {
        // Shaffof fonli Scaffold oʻz matn rangini bermaydi — standart qora boʻlib qolmasin
        CompositionLocalProvider(LocalContentColor provides HudColors.onBackground) { HudBackdrop { content() } }
    }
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
