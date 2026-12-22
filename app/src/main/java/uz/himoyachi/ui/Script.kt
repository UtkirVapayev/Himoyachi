package uz.himoyachi.ui

import android.content.Context
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import uz.himoyachi.core.UzTranslit

/** Foydalanuvchi tanlagan yozuv: lotin yoki kirill. Matnlar lotinda yoziladi va kerak boʻlsa oʻgiriladi. */
object ScriptPrefs {
    private const val PREFS = "app"
    private const val KEY = "cyrillic"
    private val _cyrillic = MutableStateFlow(false)
    val cyrillic: StateFlow<Boolean> = _cyrillic

    fun init(context: Context) {
        _cyrillic.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
    }

    fun set(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
        _cyrillic.value = value
    }

    fun tr(text: String): String = if (_cyrillic.value) UzTranslit.toCyrillic(text) else text
}

/** Bildirishnomalar va boshqa Compose'dan tashqaridagi matnlar uchun. */
fun tr(text: String?): String? = text?.let(ScriptPrefs::tr)

val LocalCyrillic = staticCompositionLocalOf { false }

/**
 * Ilova boʻylab ishlatiladigan matn komponenti: material3 Text bilan bir xil, lekin
 * kirill yozuvi tanlangan boʻlsa matnni avtomatik oʻgiradi.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    style: TextStyle = LocalTextStyle.current,
) {
    val cyr = LocalCyrillic.current
    val shown = remember(text, cyr) { if (cyr) UzTranslit.toCyrillic(text) else text }
    androidx.compose.material3.Text(
        shown, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
        fontFamily = fontFamily, letterSpacing = letterSpacing,
        textAlign = textAlign, maxLines = maxLines, overflow = overflow, style = style,
    )
}
