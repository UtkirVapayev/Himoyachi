# Himoyachi — Android xavfsizlik ilovasi (v0.1, MVP)

O'zbekiston foydalanuvchilari uchun Android himoya ilovasi. Bu versiya loyiha hujjatidagi
MVP'ning asosiy modullarini o'z ichiga oladi.

## Nimalar tayyor

| Modul | Fayl | Holat |
|---|---|---|
| Ilova skaneri (xavf bali, bank troyani va josus dastur birikmalari, SHA-256 bazasi) | `core/AppRiskEngine.kt`, `app/scanner/AppInventory.kt` | Tayyor |
| Qurilma auditi (ekran qulfi, yamoq, root, USB debugging, shifrlash) | `app/audit/DeviceAuditor.kt` | Tayyor |
| Fishing filtri — lokal VPN orqali DNS darajasida to'sish | `core/PhishingDetector.kt`, `core/DnsPacket.kt`, `app/vpn/DnsFilterVpnService.kt` | Tayyor |
| SMS va messenjer firibgarligi detektori (o'zbek lotin/kirill + rus) | `core/ScamTextDetector.kt`, `app/guard/ScamNotificationListener.kt` | Tayyor |
| Yangi o'rnatilgan ilovalarni avtomatik tekshirish | `app/work/NewAppScanWorker.kt` | Tayyor |
| Xabar yoki havolani qo'lda tekshirish | `app/ui/Screens.kt` | Tayyor |
| Maxfiylik maslahatchisi (qaysi ilova nimaga ruxsat olgan) | `core/PrivacyAdvisor.kt`, `app/ui/Screens.kt` | Tayyor |
| Umumiy xavfsizlik bali va interfeys (Holat / Ilovalar / Maxfiylik / Himoya), kunduzgi va tungi rejim | `core/SecurityScore.kt`, `app/ui/` | Tayyor |

## Tuzilishi

```
himoyachi/
├── core/   Android'ga bog'liq bo'lmagan himoya mantiqi + 25 ta unit test
└── app/    Android ilova: skaner, VPN, bildirishnomalar, interfeys (Jetpack Compose)
```

Himoya mantiqi `core` modulida ataylab alohida: uni oddiy kompyuterda tez sinash va
keyinchalik server tomonda ham qayta ishlatish mumkin.

## Qanday yig'ish

1. [Android Studio](https://developer.android.com/studio) (Ladybug yoki yangiroq) o'rnating.
2. `File → Open` orqali `himoyachi` papkasini oching. Studio Gradle va kutubxonalarni o'zi yuklaydi.
3. Telefonda "Dasturchi rejimi" va "USB debugging"ni yoqib, kompyuterga ulang (yoki emulyator).
4. `Run ▶` tugmasini bosing.

Testlar: `./gradlew :core:test`

## Birinchi ishga tushirishda

- **Bildirishnomalar** ruxsatini bering — ogohlantirishlar shu orqali keladi.
- **Himoya → Veb himoya** — VPN ruxsatini so'raydi. Trafik hech qayerga yuborilmaydi: faqat DNS
  so'rovlari telefonning o'zida tekshiriladi.
- **Himoya → Xabarlar himoyasi → Yoqish** — Sozlamalarda "Himoyachi: xabarlar himoyasi"ni yoqing.

## Ma'lum cheklovlar (v0.1)

- Tahdidlar bazasi (`app/src/main/assets/*.txt`) hozircha bo'sh: fishing filtri asosan evristika
  bilan ishlaydi. Bazani UZCERT, banklar va ochiq manbalar (URLhaus, MalwareBazaar) bilan to'ldirish kerak.
- "Shaxsiy DNS" (Private DNS) qo'lda yozilgan server bilan yoqilgan bo'lsa, veb himoya ishlamaydi.
- Fon tekshiruvi ilova yopiq bo'lsa 15 daqiqagacha kechikishi mumkin (Android cheklovi).
- Brendlar va firibgarlik iboralari ro'yxati boshlang'ich: real xabarlar bilan kengaytirish kerak.
- Google Play'ga joylash uchun `QUERY_ALL_PACKAGES` ruxsati bo'yicha deklaratsiya to'ldiriladi
  (antivirus toifasi uchun ruxsat etilgan).

## Keyingi qadamlar (loyiha hujjatidagi yo'l xaritasi bo'yicha)

1. Serverdan imzolangan baza yangilanishlari (Reputatsiya API).
2. Qurilmadagi ML modeli (TensorFlow Lite) — imzosiz yangi troyanlarni aniqlash.
3. v2 modullari: qo'ng'iroq himoyasi, Wi-Fi tekshiruvi, stalkerware, fayllar karantini, ilova firewall.
4. Real zararli namunalar to'plamida aniqlash va xato signal darajasini o'lchash, so'ng AV-TEST'ga topshirish.
