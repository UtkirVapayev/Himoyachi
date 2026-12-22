package uz.himoyachi.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Fantastik film effektlari. Batareya uchun: statik naqshlar bir marta keshlanadi (drawWithCache),
 * har kadrda faqat bir nechta nuqta va chiziq qayta chiziladi.
 */

/** Asalari uyasi (olti burchak) toʻri — bir marta quriladi va keshlanadi. */
@Composable
fun HexGridLayer(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxSize().drawWithCache {
            val r = 22.dp.toPx()
            val w = sqrt(3f) * r
            val path = Path()
            var row = 0
            var y = 0f
            while (y < size.height + r) {
                var x = if (row % 2 == 0) 0f else w / 2
                while (x < size.width + w) {
                    for (i in 0..5) {
                        val a = Math.toRadians(60.0 * i - 30)
                        val px = x + r * kotlin.math.cos(a).toFloat()
                        val py = y + r * kotlin.math.sin(a).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    x += w
                }
                y += r * 1.5f; row++
            }
            onDrawBehind { drawPath(path, Hud.Cyan.copy(alpha = 0.045f), style = Stroke(1f)) }
        },
    )
}

/** Sekin suzib yuruvchi "chang" zarralari — holografik muhit hissi. */
@Composable
fun ParticleLayer(modifier: Modifier = Modifier, count: Int = 28) {
    val seeds = remember { List(count) { Triple(Random.nextFloat(), Random.nextFloat(), 0.4f + Random.nextFloat()) } }
    val t = rememberInfiniteTransition(label = "particles")
    val time by t.animateFloat(0f, 1f, infiniteRepeatable(tween(30000, easing = LinearEasing)), label = "time")
    Canvas(modifier.fillMaxSize()) {
        seeds.forEach { (sx, sy, speed) ->
            val y = ((sy - time * speed) % 1f + 1f) % 1f
            val x = sx + 0.01f * kotlin.math.sin((time * 20 + sx * 10) * speed)
            val twinkle = 0.25f + 0.5f * ((kotlin.math.sin((time * 60 + sy * 30)) + 1) / 2)
            drawCircle(Hud.Cyan.copy(alpha = 0.10f * twinkle), 5f * speed, Offset(x * size.width, y * size.height))
            drawCircle(Hud.Ice.copy(alpha = 0.55f * twinkle), 1.4f * speed, Offset(x * size.width, y * size.height))
        }
    }
}

/** Vaqti-vaqti bilan "glitch" boʻladigan sarlavha: qizil va moviy soyalar siljiydi. */
@Composable
fun GlitchText(text: String, style: TextStyle, color: Color = Color.White, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "glitch")
    val shift by t.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes {
            durationMillis = 4200
            0f at 3700; 4f at 3760; -3f at 3820; 2f at 3880; 0f at 3940
        }),
        label = "shift",
    )
    Box(modifier) {
        if (shift != 0f) {
            Text(text, style = style, color = Color(0xFFFF2E88).copy(alpha = 0.8f), modifier = Modifier.offset(x = shift.dp))
            Text(text, style = style, color = Hud.Cyan.copy(alpha = 0.8f), modifier = Modifier.offset(x = (-shift).dp))
        }
        Text(text, style = style, color = color, maxLines = 1)
    }
}

/** Matnni harf-baharf chiqaradi, oxirida miltillovchi kursor. */
@Composable
fun TypewriterText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    var n by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) { while (n < text.length) { delay(22); n++ } }
    val t = rememberInfiniteTransition(label = "cursor")
    val blink by t.animateFloat(0f, 1f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "blink")
    Text(text.take(n) + if (blink > 0.5f) "▌" else " ", style = style, color = color, modifier = modifier, textAlign = textAlign)
}

/** Ekran chetidagi "maʼlumot oqimi": oʻzgarib turuvchi oʻn oltilik kodlar. */
@Composable
fun DataRail(modifier: Modifier = Modifier, lines: Int = 6, alignEnd: Boolean = false) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(450); tick++ } }
    val rnd = remember(tick) { Random(tick * 31 + if (alignEnd) 7 else 0) }
    Column(modifier, horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(lines) { i ->
            val hex = "%04X".format(rnd.nextInt(0x10000))
            val bar = rnd.nextInt(3, 14)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (alignEnd) Box(Modifier.width((bar * 2).dp).height(2.dp).background(Hud.Cyan.copy(alpha = 0.35f)))
                if (alignEnd) Spacer(Modifier.width(4.dp))
                Text(
                    if (alignEnd) "$hex·${i}" else "${i}·$hex",
                    color = Hud.Cyan.copy(alpha = 0.45f), fontFamily = Hud.Mono, fontSize = 8.sp,
                )
                if (!alignEnd) Spacer(Modifier.width(4.dp))
                if (!alignEnd) Box(Modifier.width((bar * 2).dp).height(2.dp).background(Hud.Cyan.copy(alpha = 0.35f)))
            }
        }
    }
}

/** Nishonga olish qavslari: radar atrofida sekin "nafas oladi", xavfda qizil va tez. */
@Composable
fun TargetLock(size: Dp, color: Color, alarm: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "lock")
    val breathe by t.animateFloat(0f, 1f, infiniteRepeatable(tween(if (alarm) 500 else 1800), RepeatMode.Reverse), label = "b")
    Canvas(modifier.size(size)) {
        val inset = 6.dp.toPx() * breathe
        val len = 22.dp.toPx()
        val s = Stroke(2.5f.dp.toPx(), cap = StrokeCap.Square)
        val c = color.copy(alpha = 0.5f + 0.5f * breathe)
        val l = inset; val tp = inset; val r = this.size.width - inset; val b = this.size.height - inset
        listOf(
            Offset(l, tp) to Pair(1f, 1f), Offset(r, tp) to Pair(-1f, 1f),
            Offset(l, b) to Pair(1f, -1f), Offset(r, b) to Pair(-1f, -1f),
        ).forEach { (p, d) ->
            drawLine(c.copy(alpha = c.alpha * 0.25f), p, Offset(p.x + d.first * len, p.y), s.width * 3)
            drawLine(c, p, Offset(p.x + d.first * len, p.y), s.width)
            drawLine(c, p, Offset(p.x, p.y + d.second * len), s.width)
        }
    }
}

/** Xavf aniqlanganda miltillovchi ogohlantirish satri. */
@Composable
fun AlarmBanner(text: String) {
    val t = rememberInfiniteTransition(label = "alarm")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "a")
    Row(
        Modifier.background(Brand.Danger.copy(alpha = 0.12f * a)).hudFrame(Brand.Danger.copy(alpha = a), 6.dp, brackets = false),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(10.dp))
        Text("▲ ${text.uppercase()}", color = Brand.Danger.copy(alpha = 0.6f + 0.4f * a), fontFamily = Hud.Mono, fontSize = 11.sp, letterSpacing = 2.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.height(24.dp))
    }
}

