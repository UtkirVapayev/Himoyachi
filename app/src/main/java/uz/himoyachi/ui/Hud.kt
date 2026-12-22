package uz.himoyachi.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uz.himoyachi.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * "Kiber-HUD" dizayn tizimi: kinolardagi boshqaruv pultlari ruhida.
 * Qorongʻi fon ustida toʻr, neon chiziqlar, qirqilgan burchakli panellar va aylanuvchi radar.
 * Hammasi Canvas'da chiziladi — rasm fayllari yoʻq, ilova hajmi oshmaydi.
 */
object Hud {
    val Void = Color(0xFF02060F)
    val Deep = Color(0xFF061226)
    val Panel = Color(0xE60A1A33)
    val Cyan = Color(0xFF00E5FF)
    val Ice = Color(0xFFB8F6FF)
    val Grid = Cyan.copy(alpha = 0.06f)
    val Mono = FontFamily.Monospace
}

/** Ekran orqasidagi "pult" foni: chuqur gradient, toʻr, sekin yuruvchi skaner chizigʻi. */
@Composable
fun HudBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "backdrop")
    val scan by t.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "scan")
    Box(
        modifier.fillMaxSize().drawBehind {
            drawRect(Brush.verticalGradient(listOf(Hud.Deep, Hud.Void, Color(0xFF01030A))))
            val step = 28.dp.toPx()
            var x = 0f
            while (x < size.width) { drawLine(Hud.Grid, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
            var y = 0f
            while (y < size.height) { drawLine(Hud.Grid, Offset(0f, y), Offset(size.width, y), 1f); y += step }
            // Toʻr kesishmalaridagi nuqtalar
            x = 0f
            while (x < size.width) {
                y = 0f
                while (y < size.height) { drawCircle(Hud.Cyan.copy(alpha = 0.10f), 1.2f, Offset(x, y)); y += step * 4 }
                x += step * 4
            }
            val sy = scan * size.height
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Hud.Cyan.copy(alpha = 0.05f), Color.Transparent), sy - 80f, sy + 80f),
                Offset(0f, sy - 80f), Size(size.width, 160f),
            )
            // Chetlarni qorongʻilatish (vinyetka)
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), center, size.maxDimension * 0.75f))
        },
        content = content,
    )
}

/** Qirqilgan burchakli kontur + burchak qavslari — barcha panellar uchun. */
fun Modifier.hudFrame(accent: Color = Hud.Cyan, cut: Dp = 12.dp, brackets: Boolean = true): Modifier = drawWithContent {
    drawContent()
    val c = cut.toPx()
    val w = size.width
    val h = size.height
    val outline = Path().apply {
        moveTo(c, 0f); lineTo(w, 0f); lineTo(w, h - c); lineTo(w - c, h); lineTo(0f, h); lineTo(0f, c); close()
    }
    drawPath(outline, accent.copy(alpha = 0.35f), style = Stroke(1.dp.toPx()))
    if (brackets) {
        val b = 14.dp.toPx()
        val s = Stroke(2.dp.toPx(), cap = StrokeCap.Square)
        // chap-yuqori qirqim ustidagi yorqin chiziq va oʻng-yuqori, chap-past qavslar
        drawLine(accent, Offset(0f, c), Offset(c, 0f), s.width)
        drawLine(accent, Offset(w - b, 0f), Offset(w, 0f), s.width)
        drawLine(accent, Offset(w, 0f), Offset(w, b), s.width)
        drawLine(accent, Offset(0f, h - b), Offset(0f, h), s.width)
        drawLine(accent, Offset(0f, h), Offset(b, h), s.width)
        drawLine(accent, Offset(w - c, h), Offset(w, h - c), s.width)
    }
}

/** Material Card oʻrniga: shaffof panel + HUD konturi. Imzosi Card bilan bir xil — almashtirish oson. */
@Composable
fun HudCard(
    modifier: Modifier = Modifier,
    colors: CardColors = CardDefaults.cardColors(),
    accent: Color = Hud.Cyan,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier.hudFrame(accent),
        shape = MaterialTheme.shapes.medium,
        colors = colors,
        content = content,
    )
}

/** Monoshriftli kichik sarlavha: "// TIZIM HOLATI". */
@Composable
fun HudLabel(text: String, modifier: Modifier = Modifier, color: Color = Hud.Cyan) {
    Text(
        "// ${text.uppercase()}", modifier = modifier, color = color, fontFamily = Hud.Mono,
        fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Medium,
    )
}

/**
 * Xavfsizlik bali — radar koʻrinishida: aylanuvchi nur, darajalar shkalasi,
 * qarama-qarshi yoʻnalishda aylanuvchi segmentli halqa va markazda yonib turuvchi raqam.
 */
@Composable
fun ScoreRing(score: Int?, color: Color, label: String, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(score) { progress.animateTo((score ?: 0) / 100f, tween(1200, easing = FastOutSlowInEasing)) }
    val busy = score == null
    val t = rememberInfiniteTransition(label = "radar")
    val sweep by t.animateFloat(0f, 360f, infiniteRepeatable(tween(if (busy) 1400 else 4200, easing = LinearEasing)), label = "sweep")
    val spin by t.animateFloat(360f, 0f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "spin")
    val pulse by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "pulse")

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val r = min(this.size.width, this.size.height) / 2f
            val c = center
            // Ichki halqalar va xoch chiziqlar
            listOf(0.38f, 0.56f).forEach {
                drawCircle(Hud.Cyan.copy(alpha = 0.14f), r * it, c, style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))))
            }
            drawLine(Hud.Cyan.copy(alpha = 0.10f), Offset(c.x - r * 0.7f, c.y), Offset(c.x + r * 0.7f, c.y), 1f)
            drawLine(Hud.Cyan.copy(alpha = 0.10f), Offset(c.x, c.y - r * 0.7f), Offset(c.x, c.y + r * 0.7f), 1f)

            // Radar nuri
            rotate(sweep, c) {
                drawCircle(
                    Brush.sweepGradient(listOf(Color.Transparent, Color.Transparent, color.copy(alpha = 0.05f), color.copy(alpha = 0.35f)), c),
                    r * 0.72f, c,
                )
                drawLine(color.copy(alpha = 0.8f), c, Offset(c.x + r * 0.72f, c.y), 2f)
            }

            // Darajalar shkalasi (60 ta chiziq, har 5-si uzun)
            for (i in 0 until 60) {
                val a = Math.toRadians(i * 6.0 - 90).toFloat()
                val long = i % 5 == 0
                val r1 = r * (if (long) 0.80f else 0.84f)
                val r2 = r * 0.88f
                val lit = i / 60f < progress.value
                drawLine(
                    if (lit) color else Hud.Cyan.copy(alpha = 0.18f),
                    Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), Offset(c.x + cos(a) * r2, c.y + sin(a) * r2),
                    if (long) 3f else 2f,
                )
            }

            // Bal yoyi (yorugʻlik bilan)
            val arcR = r * 0.76f
            val tl = Offset(c.x - arcR, c.y - arcR)
            val asz = Size(arcR * 2, arcR * 2)
            drawArc(color.copy(alpha = 0.18f * pulse), -90f, 360f * progress.value, false, tl, asz, style = Stroke(14.dp.toPx(), cap = StrokeCap.Round))
            drawArc(color, -90f, 360f * progress.value, false, tl, asz, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))

            // Tashqi segmentli halqa — teskari aylanadi
            rotate(spin, c) { segmentRing(c, r * 0.96f, Hud.Cyan.copy(alpha = 0.55f)) }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                score?.let { (progress.value * 100).toInt().toString().padStart(2, '0') } ?: "--",
                fontSize = 56.sp, fontWeight = FontWeight.Bold, color = Color.White, fontFamily = Hud.Mono,
            )
            Text(
                label.uppercase(), color = color.copy(alpha = if (busy) pulse else 1f), fontFamily = Hud.Mono,
                fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun DrawScope.segmentRing(c: Offset, r: Float, color: Color) {
    val tl = Offset(c.x - r, c.y - r)
    val sz = Size(r * 2, r * 2)
    val segments = listOf(0f to 52f, 70f to 20f, 100f to 64f, 180f to 8f, 196f to 70f, 280f to 14f, 304f to 40f)
    segments.forEach { (start, len) -> drawArc(color, start, len, false, tl, sz, style = Stroke(2f)) }
    // Kichik nishon uchburchaklari
    listOf(0f, 120f, 240f).forEach { deg ->
        val a = Math.toRadians(deg.toDouble()).toFloat()
        drawCircle(Hud.Ice, 3f, Offset(c.x + cos(a) * r, c.y + sin(a) * r))
    }
}

/**
 * Ishga tushish sahnasi (~1,6 s): logotip, "tizim ishga tushmoqda" yozuvlari harf-baharf chiqadi.
 * Faqat ilova jarayoni yangi boshlanganda bir marta koʻrsatiladi.
 */
@Composable
fun HudBootSequence(onDone: () -> Unit) {
    val lines = listOf(
        "Yadro moduli ...................... OK",
        "Tahdidlar bazasi .................. OK",
        "AI modeli ......................... OK",
        "Veb qalqon ........................ OK",
    )
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        repeat(lines.size) { delay(260); shown = it + 1 }
        delay(420)
        onDone()
    }
    HudBackdrop {
        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                ScoreRing(score = null, color = Hud.Cyan, label = "", size = 170.dp)
                Image(painterResource(R.drawable.ic_logo), null, Modifier.size(64.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text("HIMOYACHI", color = Color.White, fontFamily = Hud.Mono, fontSize = 26.sp, letterSpacing = 8.sp, fontWeight = FontWeight.Bold)
            HudLabel("Tizim ishga tushmoqda")
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                lines.take(shown).forEach {
                    Text(it, color = Hud.Ice.copy(alpha = 0.75f), fontFamily = Hud.Mono, fontSize = 11.sp)
                }
            }
        }
    }
}

/** Panel ichida rangli holat chizigʻi va matn: "● ONLINE". */
@Composable
fun HudStatusDot(on: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(if (on) Brand.Safe.copy(alpha = a) else Brand.Danger.copy(alpha = 0.8f)))
        Spacer(Modifier.width(6.dp))
        Text(if (on) "FAOL" else "OʻCHIQ", color = if (on) Brand.Safe else Brand.Danger, fontFamily = Hud.Mono, fontSize = 10.sp, letterSpacing = 2.sp)
    }
}
