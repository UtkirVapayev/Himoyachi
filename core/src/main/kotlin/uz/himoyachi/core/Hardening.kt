package uz.himoyachi.core

/**
 * "Maksimal himoya" — telefonni to'liq himoyalash uchun qadamlar ro'yxati.
 * Har bir qadam bitta aniq harakat; bajarilmaganlari muhimligi bo'yicha birinchi ko'rsatiladi.
 */
enum class HardeningStep(val titleUz: String, val whyUz: String, val weight: Int) {
    UNKNOWN_SOURCES(
        "Noma'lum manbalardan o'rnatishni yopish",
        "Telegram yoki brauzerga ilova o'rnatish ruxsati berilgan bo'lsa, zararli APK ikki bosishda o'rnatiladi.",
        25,
    ),
    WEB_PROTECTION("Veb himoyani yoqish", "Fishing va soxta bank saytlarini barcha ilovalarda to'sadi.", 20),
    MESSAGE_PROTECTION("Xabarlar himoyasini yoqish", "SMS va Telegram'dagi firibgar xabarlarni aniqlaydi.", 15),
    CALL_PROTECTION("Qo'ng'iroq himoyasini yoqish", "\"Bank xodimi\" qo'ng'iroqlari va undan keyingi SMS koddan ogohlantiradi.", 15),
    SCREEN_LOCK("Ekran qulfini o'rnatish", "Telefon yo'qolsa, ma'lumotlaringizni himoya qiladi.", 10),
    NOTIFICATIONS("Bildirishnomalarga ruxsat berish", "Ruxsatsiz Himoyachi xavf haqida ogohlantira olmaydi.", 10),
    FRESH_DATABASE("Tahdidlar bazasini yangilash", "Eski baza yangi zararli dasturlarni tanimaydi.", 5),
    ;

    companion object {
        /** Baza shu soatdan eski bo'lsa, "yangilash" qadami bajarilmagan hisoblanadi. */
        const val FRESH_HOURS = 48
    }
}

data class HardeningItem(
    val step: HardeningStep,
    val done: Boolean,
    /** Bu telefonda qadamni bajarib bo'lmaydi (masalan, Android versiyasi eski). */
    val unavailable: Boolean = false,
    /** Qo'shimcha tafsilot: masalan, ruxsat berilgan ilovalar nomlari. */
    val detailUz: String? = null,
)

data class HardeningPlan(val items: List<HardeningItem>) {
    private val applicable get() = items.filterNot { it.unavailable }

    /** 0–100: bajarilgan qadamlar og'irligi ulushi. */
    val percent: Int
        get() {
            val total = applicable.sumOf { it.step.weight }
            if (total == 0) return 100
            return applicable.filter { it.done }.sumOf { it.step.weight } * 100 / total
        }

    val doneCount: Int get() = applicable.count { it.done }
    val totalCount: Int get() = applicable.size

    /** Bajarilmaganlar — eng muhimi birinchi; keyin bajarilganlar; mavjud emaslar oxirida. */
    val ordered: List<HardeningItem>
        get() = items.sortedWith(compareBy<HardeningItem>({ it.unavailable }, { it.done }, { -it.step.weight }))
}

object Hardening {
    fun plan(
        unknownSourceApps: List<String>,
        webProtection: Boolean,
        messageProtection: Boolean,
        callProtection: Boolean?,
        screenLock: Boolean,
        notificationsAllowed: Boolean,
        databaseAgeHours: Long?,
    ): HardeningPlan = HardeningPlan(
        listOf(
            HardeningItem(
                HardeningStep.UNKNOWN_SOURCES, unknownSourceApps.isEmpty(),
                detailUz = unknownSourceApps.takeIf { it.isNotEmpty() }
                    ?.let { "Ruxsat berilgan: " + it.take(5).joinToString(", ") + if (it.size > 5) " va yana ${it.size - 5} ta" else "" },
            ),
            HardeningItem(HardeningStep.WEB_PROTECTION, webProtection),
            HardeningItem(HardeningStep.MESSAGE_PROTECTION, messageProtection),
            HardeningItem(HardeningStep.CALL_PROTECTION, callProtection == true, unavailable = callProtection == null),
            HardeningItem(HardeningStep.SCREEN_LOCK, screenLock),
            HardeningItem(HardeningStep.NOTIFICATIONS, notificationsAllowed),
            HardeningItem(
                HardeningStep.FRESH_DATABASE,
                databaseAgeHours != null && databaseAgeHours <= HardeningStep.FRESH_HOURS,
            ),
        ),
    )
}
