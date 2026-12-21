package uz.himoyachi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRiskEngineTest {
    private fun app(
        perms: Set<String> = emptySet(),
        installer: String? = "com.android.vending",
        a11y: Boolean = false,
        admin: Boolean = false,
        launcher: Boolean = true,
        system: Boolean = false,
        sha: String? = null,
    ) = AppProfile("x.y", "X", installer, perms, a11y, false, admin, launcher, system, 34, sha)

    private val engine = AppRiskEngine(knownMalwareHashes = setOf("abc123"))

    @Test fun playStoreAppWithoutDangerousTraitsIsSafe() {
        assertEquals(RiskLevel.SAFE, engine.evaluate(app(setOf("android.permission.INTERNET"))).level)
    }

    @Test fun bankingTrojanPatternIsCritical() {
        val r = engine.evaluate(
            app(setOf(Permissions.READ_SMS, Permissions.SYSTEM_ALERT_WINDOW), installer = null, a11y = true, admin = true),
        )
        assertEquals(RiskLevel.CRITICAL, r.level)
        assertTrue(r.findings.any { it.code == "BANKER_PATTERN" })
    }

    @Test fun knownHashIsCriticalEvenForPlayApps() {
        assertEquals(RiskLevel.CRITICAL, engine.evaluate(app(sha = "ABC123")).level)
    }

    @Test fun systemAppsAreNotJudgedByPermissions() {
        val r = engine.evaluate(app(setOf(Permissions.READ_SMS), installer = null, a11y = true, system = true, launcher = false))
        assertEquals(RiskLevel.SAFE, r.level)
    }

    @Test fun enabledAccessibilityFromUnknownSourceIsHighRisk() {
        val base = AppProfile("x.y", "X", null, emptySet(), true, false, false, true, false, 34)
        val on = engine.evaluate(base.copy(accessibilityEnabled = true))
        assertTrue(on.score > engine.evaluate(base).score)
        assertTrue(on.level >= RiskLevel.HIGH)
    }

    @Test fun fakeCopyOfInstalledAppIsCritical() {
        val fake = AppProfile("uz.bank.app", "Bank", null, emptySet(), false, false, false, true, false, 34, impersonates = "Mening bankim")
        val r = engine.evaluate(fake)
        assertTrue(r.findings.any { it.code == "IMPERSONATION" })
        assertEquals(RiskLevel.CRITICAL, r.level)
    }

    @Test fun famousNameOnlyMattersWhenSideloaded() {
        val sideloaded = AppProfile("x.y", "Payme Bonus", null, emptySet(), false, false, false, true, false, 34)
        assertTrue(engine.evaluate(sideloaded).findings.any { it.code == "FAMOUS_NAME" })
        val fromPlay = sideloaded.copy(installerPackage = "com.android.vending")
        assertTrue(engine.evaluate(fromPlay).findings.none { it.code == "FAMOUS_NAME" })
    }

    @Test fun telegramApkLureWithSmsAndFakeNameIsHighRisk() {
        // Telegram orqali keladigan odatiy tuzoq: "Soliq.apk", SMS o'qiydi, rasmiy do'kondan emas
        val apk = AppProfile("com.soliq.check", "Soliq", null, setOf(Permissions.READ_SMS, Permissions.RECEIVE_SMS),
            false, false, false, true, false, 34)
        assertTrue(engine.evaluate(apk).level >= RiskLevel.HIGH)
    }

    @Test fun hiddenSpywareIsFlagged() {
        val r = engine.evaluate(
            app(setOf(Permissions.RECORD_AUDIO, Permissions.ACCESS_FINE_LOCATION, Permissions.READ_SMS, Permissions.READ_CONTACTS),
                installer = null, launcher = false),
        )
        assertTrue(r.findings.any { it.code == "SPYWARE_PATTERN" })
        assertTrue(r.level >= RiskLevel.HIGH)
    }
}

class PhishingDetectorTest {
    private val d = PhishingDetector(blockedDomains = listOf("evil-bank.com"))

    @Test fun officialDomainsAreAllowed() {
        assertEquals(UrlAction.ALLOW, d.check("my.gov.uz").action)
        assertEquals(UrlAction.ALLOW, d.check("www.uzcard.uz").action)
        assertEquals(UrlAction.ALLOW, d.check("click.uz").action)
    }

    @Test fun ordinaryServicesAreAllowed() {
        for (domain in listOf("googleapis.com", "fonts.gstatic.com", "kun.uz", "youtube.com", "doubleclick.net", "applovin.com")) {
            assertEquals(domain, UrlAction.ALLOW, d.check(domain).action)
        }
    }

    @Test fun blocklistMatchesSubdomains() {
        assertEquals(UrlAction.BLOCK, d.check("login.evil-bank.com.").action)
    }

    @Test fun brandImpersonationOnCheapTldIsBlocked() {
        assertEquals(UrlAction.BLOCK, d.check("uzcard-bonus.top").action)
        assertEquals(UrlAction.BLOCK, d.check("payme-verify.online").action)
        assertEquals(UrlAction.BLOCK, d.check("kapitalbankuz.xyz").action)
    }

    @Test fun punycodeIsSuspicious() {
        assertTrue(d.check("xn--pple-43d.com").action != UrlAction.ALLOW)
    }

    @Test fun hostExtraction() {
        assertEquals("a.b.uz", PhishingDetector.hostOf("https://user@a.b.uz:8080/x?y=1"))
        assertEquals("a.b.uz", PhishingDetector.hostOf("a.b.uz/path"))
    }
}

class ScamTextDetectorTest {
    private val t = ScamTextDetector()

    @Test fun classicCodeRequestIsScam() {
        val r = t.analyze("Assalomu alaykum, men bank xodimiman. Kartangiz bloklandi, SMSdagi kodni ayting.")
        assertEquals(TextVerdict.SCAM, r.verdict)
    }

    @Test fun russianScamIsDetected() {
        val r = t.analyze("Служба безопасности банка: ваша карта будет заблокирована. Срочно назовите код из СМС.")
        assertEquals(TextVerdict.SCAM, r.verdict)
    }

    @Test fun cyrillicUzbekPrizeWithLinkIsCaught() {
        val r = t.analyze("Табриклаймиз! Сиз ютдингиз! Совғани олиш учун: uzcard-bonus.top")
        assertEquals(TextVerdict.SCAM, r.verdict)
        assertEquals(listOf("uzcard-bonus.top"), r.urls)
    }

    @Test fun apkLureIsSuspiciousOrWorse() {
        val r = t.analyze("Rasmlaringizni ko'ring: Foto_2026.apk")
        assertTrue(r.verdict != TextVerdict.CLEAN)
    }

    @Test fun normalMessagesAreClean() {
        assertEquals(TextVerdict.CLEAN, t.analyze("Salom, ertaga soat 10 da uchrashamizmi?").verdict)
        assertEquals(TextVerdict.CLEAN, t.analyze("Hisobingizga 150 000 so'm tushdi. Balans: 1 200 000 so'm").verdict)
        assertEquals(TextVerdict.CLEAN, t.analyze("Yangiliklar: https://kun.uz/news/2026/12/21").verdict)
    }
}

class DnsPacketTest {
    /** example.com A so'rovi bilan IPv4/UDP paket yasaydi. */
    private fun queryPacket(): ByteArray {
        val name = byteArrayOf(7) + "example".toByteArray() + byteArrayOf(3) + "com".toByteArray() + byteArrayOf(0)
        val dns = byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0) + name + byteArrayOf(0, 1, 0, 1)
        val total = 28 + dns.size
        val p = ByteArray(total)
        p[0] = 0x45; p[2] = (total ushr 8).toByte(); p[3] = total.toByte(); p[8] = 64; p[9] = 17
        byteArrayOf(10, 111, 0, 2).copyInto(p, 12)
        byteArrayOf(10, 111, 0, 53).copyInto(p, 16)
        p[20] = (40000 ushr 8).toByte(); p[21] = 40000.toByte()
        p[23] = 53
        p[24] = ((8 + dns.size) ushr 8).toByte(); p[25] = (8 + dns.size).toByte()
        dns.copyInto(p, 28)
        return p
    }

    @Test fun parsesDomainAndPorts() {
        val q = DnsPacket.parse(queryPacket())
        assertNotNull(q)
        assertEquals("example.com", q!!.domain)
        assertEquals(40000, q.srcPort)
    }

    @Test fun ignoresNonDnsTraffic() {
        val p = queryPacket(); p[23] = 80
        assertNull(DnsPacket.parse(p))
    }

    @Test fun blockedResponseIsNxdomainWithSameId() {
        val q = DnsPacket.parse(queryPacket())!!
        val r = DnsPacket.blockedDnsResponse(q.dns)
        assertEquals(0x12, r[0].toInt()); assertEquals(0x34, r[1].toInt())
        assertEquals(3, r[3].toInt() and 0x0F)
        assertTrue(r[2].toInt() and 0x80 != 0)
        assertEquals("example.com", DnsPacket.parseQName(r))
    }

    @Test fun wrappedResponseSwapsAddressesAndHasValidChecksum() {
        val q = DnsPacket.parse(queryPacket())!!
        val p = DnsPacket.wrapResponse(q, DnsPacket.blockedDnsResponse(q.dns))
        assertEquals(53, p[15].toInt()) // manba = soxta DNS server 10.111.0.53
        assertEquals(2, p[19].toInt())  // qabul qiluvchi = so'rov yuborgan 10.111.0.2
        assertEquals(53, ((p[20].toInt() and 0xFF) shl 8) or (p[21].toInt() and 0xFF))
        assertEquals(0, DnsPacket.checksum(p, 0, 20))
    }
}

class SecurityScoreTest {
    @Test fun criticalAppMeansDanger() {
        val risk = AppRisk(
            AppProfile("a", "A", null, emptySet(), false, false, false, true, false, 34), 90, RiskLevel.CRITICAL, emptyList(),
        )
        assertEquals(OverallStatus.DANGER, SecurityScore.summarize(emptyList(), listOf(risk)).status)
    }

    @Test fun allGoodMeansProtected() {
        val s = SecurityScore.summarize(listOf(DeviceCheck("lock", "Ekran qulfi", true, 20, "")), emptyList())
        assertEquals(OverallStatus.PROTECTED, s.status)
        assertEquals(100, s.score)
    }
}

class PrivacyAdvisorTest {
    @Test fun onlyGrantedPermissionsCount() {
        val app = AppProfile(
            "a", "A", "com.android.vending", setOf(Permissions.CAMERA, Permissions.RECORD_AUDIO),
            false, false, false, true, false, 34, grantedPermissions = setOf(Permissions.CAMERA),
        )
        val o = PrivacyAdvisor.overview(listOf(app))
        assertEquals(1, o.getValue(PrivacyGroup.CAMERA).size)
        assertEquals(0, o.getValue(PrivacyGroup.MICROPHONE).size)
    }

    @Test fun systemAppsAreHidden() {
        val sys = AppProfile("s", "S", null, emptySet(), false, false, false, true, true, 34, grantedPermissions = setOf(Permissions.CAMERA))
        assertEquals(0, PrivacyAdvisor.overview(listOf(sys)).getValue(PrivacyGroup.CAMERA).size)
    }
}
