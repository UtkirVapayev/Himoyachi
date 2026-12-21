package uz.himoyachi.guard

import android.content.Context
import uz.himoyachi.core.MessageContext

/** Oxirgi notanish qoʻngʻiroq vaqti — "qoʻngʻiroq + kod" ssenariysini aniqlash uchun. Faqat vaqt saqlanadi, raqam emas. */
object CallContext {
    private const val PREFS = "call_context"
    private const val KEY = "last_unknown_call"

    fun recordUnknownCall(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY, System.currentTimeMillis()).apply()
    }

    fun messageContext(context: Context): MessageContext {
        val at = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY, 0)
        if (at == 0L) return MessageContext()
        val minutes = ((System.currentTimeMillis() - at) / 60_000).toInt()
        return MessageContext(unknownCallMinutesAgo = minutes.takeIf { it >= 0 })
    }
}
