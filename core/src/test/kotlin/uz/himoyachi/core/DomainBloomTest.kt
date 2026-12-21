package uz.himoyachi.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainBloomTest {
    private val pythonBloom = javaClass.classLoader.getResourceAsStream("test.bloom")!!.readBytes()
    private val domains = listOf("uzcard-login.top", "www.payme-bonus.xyz", "phish.pages.dev", "evil.example.com")

    /** tools/feed/build_feed.py yasagan fayl Kotlin'dagi bilan bayt-bayt bir xil. */
    @Test fun kotlinAndPythonProduceIdenticalFiles() {
        assertArrayEquals(pythonBloom, DomainBloom.build(domains).serialize())
    }

    @Test fun findsEveryAddedDomainIncludingWwwForm() {
        val b = DomainBloom.parse(pythonBloom)
        domains.forEach { assertTrue(it, b.mightContain(it)) }
        assertTrue(b.mightContain("payme-bonus.xyz"))
        assertTrue(b.mightContain("UZCARD-LOGIN.TOP."))
    }

    @Test fun falsePositivesAreRare() {
        val b = DomainBloom.build((1..20_000).map { "phish-$it.top" })
        val fp = (1..200_000).count { b.mightContain("legit-$it.com") }
        assertTrue("xato ijobiy: $fp", fp <= 2)
    }

    @Test fun rejectsCorruptFiles() {
        assertTrue(runCatching { DomainBloom.parse(pythonBloom.copyOf(pythonBloom.size - 1)) }.isFailure)
        assertTrue(runCatching { DomainBloom.parse(byteArrayOf(1, 2, 3)) }.isFailure)
    }

    @Test fun detectorBlocksBloomHitsButNeverOfficialOrHostingRoots() {
        val bloom = DomainBloom.build(listOf("phish.pages.dev", "pages.dev", "uzcard.uz"))
        val d = PhishingDetector(bloom = bloom, exactAllow = listOf("pages.dev"))
        assertEquals(UrlAction.BLOCK, d.check("phish.pages.dev").action)
        assertEquals(UrlAction.ALLOW, d.check("pages.dev").action)
        assertEquals(UrlAction.ALLOW, d.check("uzcard.uz").action)
    }

    @Test fun feedCarriesBloomHashAndAllowLists() {
        val f = ThreatFeedFormat.parse(
            "HIMOYACHI-FEED 1\nversion: 9\nbloom-sha256: ${"b".repeat(64)}\nbloom-count: 42\n" +
                "[allow]\nkun.uz\n[allow-exact]\npages.dev\n",
        )
        assertEquals("b".repeat(64), f.bloomSha256)
        assertEquals(42, f.bloomCount)
        assertEquals(setOf("kun.uz"), f.allow)
        assertEquals(setOf("pages.dev"), f.allowExact)
        assertEquals(f, ThreatFeedFormat.parse(ThreatFeedFormat.serialize(f)))
    }
}
