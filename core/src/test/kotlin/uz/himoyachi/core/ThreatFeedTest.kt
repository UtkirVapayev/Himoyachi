package uz.himoyachi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.zip.GZIPOutputStream

class ThreatFeedTest {
    private fun res(name: String): ByteArray = javaClass.classLoader.getResourceAsStream(name)!!.readBytes()

    /** tools/feed/build_feed.py yaratgan va imzolagan namunaviy baza. */
    @Test fun acceptsFeedSignedByPythonBuilder() {
        val verifier = FeedVerifier(String(res("test_feed_public_key.txt")))
        val r = verifier.open(res("test_feed.txt.gz"), res("test_feed.sig"))
        assertTrue(r.toString(), r is FeedResult.Accepted)
        val feed = (r as FeedResult.Accepted).feed
        assertEquals(setOf("uzcard-bonus.top"), feed.domains)
        assertEquals(1, feed.sha256.size)
    }

    @Test fun rejectsTamperedFeed() {
        val verifier = FeedVerifier(String(res("test_feed_public_key.txt")))
        val gz = res("test_feed.txt.gz").also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        assertEquals(FeedResult.BadSignature, verifier.open(gz, res("test_feed.sig")))
    }

    @Test fun rejectsFeedSignedByAnotherKey() {
        val (pub, sign) = newKey()
        val gz = gzip(ThreatFeedFormat.serialize(ThreatFeed(5, "t", setOf("evil.top"), emptySet())))
        assertEquals(FeedResult.BadSignature, FeedVerifier(String(res("test_feed_public_key.txt"))).open(gz, sign(gz)))
        assertTrue(FeedVerifier(pub).open(gz, sign(gz)) is FeedResult.Accepted)
    }

    @Test fun rejectsRollbackToOlderVersion() {
        val (pub, sign) = newKey()
        val gz = gzip(ThreatFeedFormat.serialize(ThreatFeed(100, "t", emptySet(), emptySet())))
        assertEquals(FeedResult.NotNewer(100), FeedVerifier(pub).open(gz, sign(gz), currentVersion = 100))
    }

    @Test fun skipsInvalidLinesAndUnknownSections() {
        val f = ThreatFeedFormat.parse(
            "HIMOYACHI-FEED 1\nversion: 7\n[domains]\nGood-Domain.top.\nbad domain\n-x.com\n[future]\nanything\n[sha256]\nzz\n" +
                "a".repeat(64) + "\n",
        )
        assertEquals(setOf("good-domain.top"), f.domains)
        assertEquals(setOf("a".repeat(64)), f.sha256)
    }

    @Test fun refusesDecompressionBomb() {
        val big = gzip("x".repeat(2_000_000))
        val thrown = runCatching { ThreatFeedFormat.gunzip(big, limit = 1_000_000) }.exceptionOrNull()
        assertTrue(thrown is IllegalArgumentException)
    }

    private fun gzip(s: String): ByteArray = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(s.toByteArray()) } }.toByteArray()

    private fun newKey(): Pair<String, (ByteArray) -> ByteArray> {
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val pub = Base64.getEncoder().encodeToString(kp.public.encoded)
        return pub to { data -> Signature.getInstance("SHA256withECDSA").run { initSign(kp.private); update(data); sign() } }
    }
}
