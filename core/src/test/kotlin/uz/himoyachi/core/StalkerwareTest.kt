package uz.himoyachi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StalkerwareTest {
    private val feed = ThreatFeedFormat.parse(
        "HIMOYACHI-FEED 1\nversion: 4\n" +
            "[stalkerware-packages]\ncom.thetruth\tTheTruthSpy\nnot a package\tX\n" +
            "[stalkerware-certs]\n31a6ececd97cf39bc4126b8745cd94a7c30bf81c\tTheTruthSpy\nZZZ\tY\n",
    )
    private val engine = AppRiskEngine(stalkerware = StalkerwareIndex(feed.stalkerPackages, feed.stalkerCerts))

    private fun app(pkg: String, certs: Set<String> = emptySet()) =
        AppProfile(pkg, "System Service", "com.android.vending", emptySet(), false, false, false, true, false, 34, signerSha1 = certs)

    @Test fun parsesOnlyValidEntries() {
        assertEquals(mapOf("com.thetruth" to "TheTruthSpy"), feed.stalkerPackages)
        assertEquals(setOf("31A6ECECD97CF39BC4126B8745CD94A7C30BF81C"), feed.stalkerCerts.keys)
    }

    @Test fun matchesByPackageName() {
        val r = engine.evaluate(app("com.thetruth"))
        assertEquals(RiskLevel.CRITICAL, r.level)
        assertTrue(r.findings.first().messageUz.contains("TheTruthSpy"))
    }

    /** Paket nomini o'zgartirgan nusxa ham imzo sertifikati orqali topiladi. */
    @Test fun matchesRenamedCopyBySigningCertificate() {
        val r = engine.evaluate(app("com.renamed.service", setOf("31a6ececd97cf39bc4126b8745cd94a7c30bf81c")))
        assertTrue(r.findings.any { it.code == AppRiskEngine.STALKERWARE })
    }

    @Test fun ordinaryAppIsNotFlagged() {
        assertNull(engine.evaluate(app("uz.kun.app", setOf("A".repeat(40)))).findings.firstOrNull { it.code == AppRiskEngine.STALKERWARE })
    }

    @Test fun formatRoundTrips() {
        assertEquals(feed, ThreatFeedFormat.parse(ThreatFeedFormat.serialize(feed)))
    }

    @Test fun headlineDoesNotTellToUninstallStalkerwareImmediately() {
        val s = SecurityScore.summarize(emptyList(), listOf(engine.evaluate(app("com.thetruth"))))
        assertTrue(s.headlineUz.startsWith("Kuzatuv dasturi topildi"))
        assertEquals(OverallStatus.DANGER, s.status)
    }
}
