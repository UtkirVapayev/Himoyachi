# Himoyachi — Android xavfsizlik ilovasi (v0.2)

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
| "Maksimal himoya": qadamma-qadam to'liq himoyalash rejasi, noma'lum manbalardan o'rnatish ruxsati berilgan ilovalar | `core/Hardening.kt`, `app/scanner/UnknownSources.kt` | Tayyor |
| Qurilmadagi AI modeli: ruxsatlar to'plami bo'yicha zararli ilovani taxmin qilish, sababini tushuntiradi; faqat rasmiy do'kondan tashqari ilovalar va APK tekshiruvi uchun. Natijalar: `tools/ml/REPORT.md` | `core/MalwareModel.kt`, `tools/ml/train.py` | Tayyor |
| Kuzatuv dasturlarini (stalkerware) aniqlash: paket nomi va imzo sertifikati bo'yicha, xavfsiz ogohlantirish, yordam raqamlari | `core/AppRiskEngine.kt` (StalkerwareIndex), `app/scanner/SigningCerts.kt` | Tayyor |
| Qo'ng'iroq himoyasi: yashirin, chet el va soxta raqamlar, firibgar raqamlar ro'yxati, "qo'ng'iroq + SMS kod" ssenariysi | `core/CallRules.kt`, `app/guard/CallGuardService.kt` | Tayyor |
| Wi-Fi xavfsizligi (ochiq/WEP tarmoq, kirish sahifasi, "Shaxsiy DNS" tekshiruvi) va ogohlantirish | `core/WifiAssessment.kt`, `app/audit/WifiMonitor.kt` | Tayyor |
| APK faylni o'rnatishdan oldin tekshirish ("Ochish/Ulashish → Himoyachi"), soxta nusxa va mashhur nom belgilari | `app/scanner/ApkInspector.kt`, `app/ui/ApkCheckActivity.kt` | Tayyor |
| Maxfiylik maslahatchisi (qaysi ilova nimaga ruxsat olgan) | `core/PrivacyAdvisor.kt`, `app/ui/Screens.kt` | Tayyor |
| Umumiy xavfsizlik bali va interfeys (Holat / Ilovalar / Maxfiylik / Himoya), kunduzgi va tungi rejim | `core/SecurityScore.kt`, `app/ui/` | Tayyor |

## Tahdidlar bazasi va uning yangilanishi

```
data/threats/*.txt ─┐
URLhaus (abuse.ch) ─┼─► tools/feed/build_feed.py ─► imzo (ECDSA P-256) ─► `feed` branchi ─► telefonlar (har 6 soatda)
MalwareBazaar ──────┤        (GitHub Actions, har 6 soatda)
Stalkerware IOC ────┤  → paketlar, sertifikatlar, xeshlar, boshqaruv serverlari
Phishing.Database ──┘  → phish.bloom (~390 ming fishing domeni, ~1,4 MB, kuniga bir marta)
```

- **Fishing filtri (Bloom)** — [Phishing.Database](https://github.com/mitchellkrogza/Phishing.Database) (MIT)
  ro'yxati telefonda ixcham Bloom filtri sifatida saqlanadi. Xato ehtimoli ~1/1 000 000; rasmiy va mashhur
  saytlar filtrdan oldin oq ro'yxat orqali o'tkaziladi. Filtr fayli xeshi imzolangan bazada turadi.
  Mobil internetda yangi filtr Wi-Fi'gacha kutadi, eski filtr ishlayveradi.

- **Mahalliy ro'yxatlar** — `data/threats/domains.txt` (fishing domenlar) va `sha256.txt` (zararli APK xeshlari).
  Faqat tasdiqlangan yozuvlarni, manbasi va sanasi bilan qo'shing.
- **Oq ro'yxatlar** — `allowlist.txt`: domen va barcha subdomenlari hech qachon to'silmaydi (banklar, Google...);
  `phones.txt`: tasdiqlangan firibgar telefon raqamlari (xalqaro formatda).
  `hosting.txt`: faqat domenning o'zi himoyalangan (pages.dev, github.io...), foydalanuvchi subdomenlari to'silishi mumkin.
- **Imzo** — telefon faqat ilova ichidagi ochiq kalitga mos imzoli bazani qabul qiladi. Server yoki tarmoq
  buzilsa ham soxta baza o'tmaydi; eski versiyaga qaytarish ham rad etiladi.
- **Kerakli GitHub Secrets** (Settings → Secrets and variables → Actions):
  - `FEED_SIGNING_KEY` — maxfiy imzo kaliti (PEM). Majburiy.
  - `ABUSECH_AUTH_KEY` — [auth.abuse.ch](https://auth.abuse.ch/) dan bepul kalit. Ixtiyoriy: bo'lmasa faqat mahalliy ro'yxatlar ishlatiladi.
- Yangi kalit juftligi: `python tools/feed/build_feed.py --generate-key` (ochiq qismini `app/build.gradle.kts` ga yozing).

### Ma'lumot manbalari va litsenziyalar

| Manba | Nima beradi | Litsenziya |
|---|---|---|
| [abuse.ch URLhaus](https://urlhaus.abuse.ch/), [MalwareBazaar](https://bazaar.abuse.ch/) | zararli domenlar, Android zararli fayl xeshlari | CC0 |
| [Phishing.Database](https://github.com/mitchellkrogza/Phishing.Database) | faol fishing domenlari | MIT |
| [AssoEchap Stalkerware Indicators](https://github.com/AssoEchap/stalkerware-indicators) | kuzatuv dasturlari: paketlar, sertifikatlar, xeshlar, serverlar | CC BY 4.0 |
| [NATICUSdroid](https://doi.org/10.24432/C5FS64) (Mathur va b., UCI ML Repository) | AI modelini o'qitish uchun 29 332 ta ilovaning ruxsatlari | CC BY 4.0 |

Manbalar ilovaning Himoya bo'limida ham ko'rsatiladi (CC BY talabi).

## Tuzilishi

```
himoyachi/
├── core/   Android'ga bog'liq bo'lmagan himoya mantiqi + 67 ta unit test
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

## Telefonga o'rnatish (kompyutersiz)

Eng oxirgi versiya doim shu yerda: **[Releases → Latest](https://github.com/UtkirVapayev/Himoyachi/releases/latest)**.
Telefon brauzerida oching, `himoyachi-0.3.N.apk` ni bosing — fayl zip'siz, to'g'ridan-to'g'ri yuklanadi.

## Yangilash (oldingisini o'chirmasdan)

CI har bir APK'ni bir xil doimiy kalit bilan imzolaydi va versiya raqamini oshiradi, shuning uchun
yangi APK eskisining ustidan o'rnatiladi. Buning uchun GitHub Secrets'da `APP_SIGNING` bo'lishi kerak
(1-qator — parol, 2-qator — base64 PKCS12 kalit, alias `himoyachi`).

**Bu kalitni yo'qotmang:** Google Play'ga chiqarilgan ilovani faqat shu kalit bilan yangilash mumkin.
Uni xavfsiz joyda (masalan, parollar menejerida) zaxira qilib saqlang.

## Birinchi ishga tushirishda

Ilova birinchi marta ochilganda qisqa tanishtiruv ekranlari chiqadi: maxfiylik kafolati va har bir
himoyani bittadan yoqish (istalgan qadamni o'tkazib yuborish mumkin):

- **Bildirishnomalar** ruxsatini bering — ogohlantirishlar shu orqali keladi.
- **Himoya → Veb himoya** — VPN ruxsatini so'raydi. Trafik hech qayerga yuborilmaydi: faqat DNS
  so'rovlari telefonning o'zida tekshiriladi.
- **Xabarlar himoyasi** — Sozlamalarda "Himoyachi: xabarlar himoyasi"ni yoqing.
- **Qo'ng'iroq himoyasi** (Android 10+) — Himoyachi'ni qo'ng'iroqlarni aniqlovchi ilova sifatida tanlang.

## Ma'lum cheklovlar (v0.1)

- Mahalliy ro'yxatlar hozircha bo'sh: ularni UZCERT, banklar va foydalanuvchi shikoyatlari bilan to'ldirish kerak.
- Baza `raw.githubusercontent.com` orqali tarqatiladi — repozitoriy ochiq bo'lishi kerak. Private qilinsa,
  bazani alohida ochiq manzilga (alohida ochiq repozitoriy yoki o'z serveringiz) ko'chirish kerak (`FEED_URL`).
- "Shaxsiy DNS" (Private DNS) qo'lda yozilgan server bilan yoqilgan bo'lsa, veb himoya ishlamaydi
  (Holat bo'limida bu haqda tavsiya chiqadi).
- Wi-Fi shifrlash turi Android 12+ da aniqlanadi; eski versiyalarda faqat kirish sahifasi tekshiriladi.
- Fon tekshiruvi ilova yopiq bo'lsa 15 daqiqagacha kechikishi mumkin (Android cheklovi).
- Brendlar va firibgarlik iboralari ro'yxati boshlang'ich: real xabarlar bilan kengaytirish kerak.
- Google Play'ga joylash uchun `QUERY_ALL_PACKAGES` ruxsati bo'yicha deklaratsiya to'ldiriladi
  (antivirus toifasi uchun ruxsat etilgan).

## Keyingi qadamlar (loyiha hujjatidagi yo'l xaritasi bo'yicha)

1. Domen va xesh bo'yicha onlayn so'rov (Reputatsiya API) — bazada hali yo'q yangi tahdidlar uchun.
2. Qurilmadagi ML modeli (TensorFlow Lite) — imzosiz yangi troyanlarni aniqlash.
3. v2 modullari: qo'ng'iroq himoyasi, Wi-Fi tekshiruvi, stalkerware, fayllar karantini, ilova firewall.
4. Real zararli namunalar to'plamida aniqlash va xato signal darajasini o'lchash, so'ng AV-TEST'ga topshirish.
