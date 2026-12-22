# Himoyachi AI modeli — sinov hisoboti

- Ma'lumot: NATICUSdroid, 29332 ta ilova (14700 zararli, 14632 toza), 2010–2019
- Sinov: o'qitishda ishlatilmagan 8800 ta ilova (30%)
- Model: logistik regressiya, C=3.0 (5 karra kross-validatsiya AUC 0.9844)
- Chiqarib tashlangan eskirgan belgilar: android.permission.REQUEST_INSTALL_PACKAGES, com.google.android.c2dm.permission.RECEIVE, com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE
- **Sinov AUC: 0.9832**

| Daraja | Ostona | Zararlilarni aniqlash | Toza ilovani adashib belgilash | Aniqlik |
|---|---|---|---|---|
| Yuqori (≤1% xato) | 0.9085 | 79.9% | 1.4% | 98.3% |
| O'rtacha (≤5% xato) | 0.5624 | 95.2% | 5.7% | 94.4% |

## Shubhani eng ko'p oshiradigan ruxsatlar

- `android.permission.READ_PHONE_STATE` (+4.59)
- `com.android.launcher.permission.INSTALL_SHORTCUT` (+3.27)
- `android.permission.SEND_SMS` (+2.90)
- `android.permission.CHANGE_CONFIGURATION` (+2.82)
- `com.htc.launcher.permission.READ_SETTINGS` (+1.75)
- `android.permission.READ_LOGS` (+1.57)
- `android.permission.GET_TASKS` (+1.50)
- `android.permission.PROCESS_INCOMING_CALLS` (+1.30)
- `android.permission.RECEIVE_BOOT_COMPLETED` (+1.20)
- `android.permission.ACCESS_FINE_LOCATION` (+1.20)
- `android.permission.READ_PROFILE` (+1.18)
- `android.permission.RESTART_PACKAGES` (+1.11)

## Shubhani kamaytiradigan ruxsatlar

- `android.permission.USE_FINGERPRINT` (-4.11)
- `android.permission.FOREGROUND_SERVICE` (-4.03)
- `com.samsung.android.providers.context.permission.WRITE_USE_APP_FEATURE_SURVEY` (-3.43)
- `android.permission.NFC` (-3.30)
- `com.google.android.providers.gsf.permission.READ_GSERVICES` (-3.13)
- `android.permission.CLEAR_APP_CACHE` (-2.81)
- `android.permission.android.permission.READ_PHONE_STATE` (-2.74)
- `android.permission.RECEIVE_USER_PRESENT` (-2.29)
