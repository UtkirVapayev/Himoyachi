package uz.himoyachi.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.himoyachi.R

/** Birinchi ishga tushirishdagi bitta qadam. [done] — himoya allaqachon yoqilgan. */
private data class OnboardingPage(
    val icon: ImageVector?,
    val title: String,
    val body: String,
    val action: String?,
    val done: Boolean,
    val onAction: () -> Unit,
)

/**
 * Birinchi ishga tushirish: Himoyachi nima qiladi, maxfiylik kafolati va har bir himoyani
 * bittadan yoqish. Har bir qadamni oʻtkazib yuborish mumkin — keyin "Maksimal himoya"dan yoqiladi.
 */
@Composable
fun OnboardingScreen(
    state: UiState,
    vpnOn: Boolean,
    onNotifications: () -> Unit,
    onStartVpn: () -> Unit,
    onMessages: () -> Unit,
    onCalls: () -> Unit,
    onFinish: () -> Unit,
) {
    val pages = buildList {
        add(
            OnboardingPage(
                null, "Himoyachi’ga xush kelibsiz",
                "Telefoningizni zararli ilovalar, fishing saytlar, firibgar xabar va qoʻngʻiroqlardan himoya qilamiz.\n\n" +
                    "Hamma tekshiruv telefoningizning oʻzida bajariladi. Xabarlaringiz, kontaktlaringiz va internet " +
                    "trafigingiz hech qayerga yuborilmaydi.",
                null, false, {},
            ),
        )
        add(
            OnboardingPage(
                Icons.Filled.Notifications, "Ogohlantirishlar",
                "Xavf paydo boʻlganda darhol xabar beramiz: zararli ilova, xavfli Wi-Fi yoki firibgar qoʻngʻiroq.",
                "Ruxsat berish", state.notificationsAllowed, onNotifications,
            ),
        )
        add(
            OnboardingPage(
                Icons.Filled.Language, "Veb himoya",
                "Fishing va soxta bank saytlarini barcha ilovalarda — Telegram, brauzer, Instagram — toʻsib qoʻyamiz.\n\n" +
                    "Android \"VPN ulanish\" ruxsatini soʻraydi. Bu faqat sayt nomlarini telefonda tekshirish uchun: " +
                    "trafigingiz hech qanday serverga yuborilmaydi.",
                "Yoqish", vpnOn, onStartVpn,
            ),
        )
        add(
            OnboardingPage(
                Icons.Filled.Forum, "Xabarlar himoyasi",
                "SMS, Telegram va WhatsApp’dagi firibgar xabarlarni aniqlaymiz: \"kodni ayting\", soxta yutuqlar, xavfli havolalar.\n\n" +
                    "Sozlamalarda \"Himoyachi: xabarlar himoyasi\"ni yoqing. Matn faqat telefoningizda oʻqiladi.",
                "Sozlamalarni ochish", state.listenerEnabled, onMessages,
            ),
        )
        if (state.callGuard != null) {
            add(
                OnboardingPage(
                    Icons.Filled.Call, "Qoʻngʻiroq himoyasi",
                    "Yashirin, chet el va soxta raqamlardan qoʻngʻiroqda ogohlantiramiz. Qoʻngʻiroqdan keyin SMS kod kelsa — " +
                        "\"Kodni hech kimga aytmang\" deb eslatamiz.\n\nKontaktlaringizdagi qoʻngʻiroqlar tekshirilmaydi.",
                    "Yoqish", state.callGuard == true, onCalls,
                ),
            )
        }
        add(
            OnboardingPage(
                Icons.Filled.Lock, "Tayyor!",
                "Himoyachi ishga tushdi. \"Himoya\" boʻlimidagi \"Maksimal himoya\" rejasidan qolgan qadamlarni " +
                    "istalgan vaqtda bajarishingiz mumkin.",
                null, false, {},
            ),
        )
    }

    var index by rememberSaveable { mutableIntStateOf(0) }
    val page = pages[index.coerceIn(0, pages.lastIndex)]
    val last = index >= pages.lastIndex
    fun next() { if (last) onFinish() else index++ }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().weight(0.42f)
                .background(Brand.headerGradient)
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            // Sahifa obyekti har chizishda qayta yaratiladi (lambdalar), shuning uchun animatsiya raqam va holatga bogʻlangan.
            AnimatedContent(index to page.done, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "icon") { (i, _) ->
                val p = pages[i.coerceIn(0, pages.lastIndex)]
                if (p.icon == null) {
                    Box(contentAlignment = Alignment.Center) {
                        ScoreRing(score = null, color = Hud.Cyan, label = "", size = 200.dp)
                        Image(painterResource(R.drawable.ic_logo), null, Modifier.size(84.dp))
                    }
                } else {
                    Box(Modifier.size(120.dp).clip(CutCornerShape(24.dp)).background(Hud.Cyan.copy(alpha = 0.10f)).hudFrame(if (p.done) Brand.Safe else Hud.Cyan, 24.dp), contentAlignment = Alignment.Center) {
                        Icon(if (p.done) Icons.Filled.CheckCircle else p.icon, null, tint = if (p.done) Brand.Safe else Hud.Cyan, modifier = Modifier.size(60.dp))
                    }
                }
            }
        }

        Column(
            Modifier.weight(0.58f).fillMaxWidth().padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pages.indices.forEach { i ->
                    Box(
                        Modifier.height(6.dp).width(if (i == index) 22.dp else 6.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (i <= index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(page.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(
                page.body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (page.done) {
                Spacer(Modifier.height(12.dp))
                Pill("Yoqilgan", Brand.Safe)
            }
        }

        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            val primaryIsAction = page.action != null && !page.done
            Button(
                onClick = { if (primaryIsAction) page.onAction() else next() },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text(
                    when {
                        primaryIsAction -> page.action!!
                        last -> "Boshlash"
                        index == 0 -> "Davom etish"
                        else -> "Keyingisi"
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (primaryIsAction) {
                TextButton(onClick = ::next, modifier = Modifier.fillMaxWidth()) { Text("Keyinroq") }
            } else if (!last) {
                TextButton(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text("Oʻtkazib yuborish") }
            }
        }
    }
}
