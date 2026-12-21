package uz.himoyachi.core

/**
 * Maxfiylik maslahatchisi: qaysi ilova qaysi sezgir imkoniyatdan
 * foydalanish huquqiga ega ekanini guruhlab koʻrsatadi.
 */
enum class PrivacyGroup(val titleUz: String, val descriptionUz: String, val sensitive: Boolean) {
    ACCESSIBILITY("Telefonni boshqarish", "Accessibility yoqilgan: ekranni oʻqiydi va siz uchun bosadi", true),
    SMS("SMS xabarlar", "Bank kodlari keladigan xabarlarni oʻqiy oladi", true),
    OVERLAY("Ekran ustida oyna", "Boshqa ilovalar ustidan oyna chiqara oladi", true),
    NOTIFICATIONS("Bildirishnomalar", "Barcha bildirishnomalaringizni oʻqiy oladi", true),
    DEVICE_ADMIN("Qurilma administratori", "Oʻchirilishiga toʻsqinlik qila oladi", true),
    MICROPHONE("Mikrofon", "Ovoz yozib olishi mumkin", false),
    CAMERA("Kamera", "Rasm va video olishi mumkin", false),
    LOCATION("Joylashuv", "Qayerdaligingizni biladi", false),
    CONTACTS("Kontaktlar", "Telefon kitobingizni oʻqiy oladi", false),
    CALL_LOG("Qoʻngʻiroqlar", "Qoʻngʻiroqlar tarixini koʻra oladi", false),
}

object PrivacyAdvisor {
    private val permissionGroups = mapOf(
        Permissions.READ_SMS to PrivacyGroup.SMS,
        Permissions.RECEIVE_SMS to PrivacyGroup.SMS,
        Permissions.RECORD_AUDIO to PrivacyGroup.MICROPHONE,
        Permissions.CAMERA to PrivacyGroup.CAMERA,
        Permissions.ACCESS_FINE_LOCATION to PrivacyGroup.LOCATION,
        "android.permission.ACCESS_COARSE_LOCATION" to PrivacyGroup.LOCATION,
        Permissions.READ_CONTACTS to PrivacyGroup.CONTACTS,
        Permissions.READ_CALL_LOG to PrivacyGroup.CALL_LOG,
    )

    fun groupsOf(app: AppProfile): Set<PrivacyGroup> = buildSet {
        app.grantedPermissions.forEach { p -> permissionGroups[p]?.let(::add) }
        if (app.accessibilityEnabled) add(PrivacyGroup.ACCESSIBILITY)
        if (Permissions.SYSTEM_ALERT_WINDOW in app.grantedPermissions) add(PrivacyGroup.OVERLAY)
        if (app.hasNotificationListener && app.notificationAccessGranted) add(PrivacyGroup.NOTIFICATIONS)
        if (app.deviceAdminActive) add(PrivacyGroup.DEVICE_ADMIN)
    }

    /** Guruh → shu huquqqa ega tizimdan tashqari ilovalar, sezgirlari birinchi. */
    fun overview(apps: List<AppProfile>): Map<PrivacyGroup, List<AppProfile>> {
        val user = apps.filterNot { it.isSystemApp }
        return PrivacyGroup.entries.associateWith { g -> user.filter { g in groupsOf(it) }.sortedBy { it.label.lowercase() } }
    }
}
