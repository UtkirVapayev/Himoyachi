package uz.himoyachi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiAssessorTest {
    @Test fun mobileDataIsNotJudged() {
        val a = WifiAssessor.assess(NetworkSnapshot(onWifi = false))
        assertEquals(WifiVerdict.NOT_WIFI, a.verdict)
        assertFalse(a.shouldAlert)
    }

    @Test fun passwordProtectedHomeWifiIsSafe() {
        assertEquals(WifiVerdict.SAFE, WifiAssessor.assess(NetworkSnapshot(true, WifiSecurity.WPA_PERSONAL)).verdict)
        assertEquals(WifiVerdict.SAFE, WifiAssessor.assess(NetworkSnapshot(true, WifiSecurity.WPA3_PERSONAL)).verdict)
    }

    @Test fun openAndWepNetworksAreUnsafeAndAlert() {
        for (s in listOf(WifiSecurity.OPEN, WifiSecurity.WEP)) {
            val a = WifiAssessor.assess(NetworkSnapshot(true, s))
            assertEquals(WifiVerdict.UNSAFE, a.verdict)
            assertTrue(a.shouldAlert)
            assertTrue(a.adviceUz.contains("Veb himoyani yoqing"))
        }
    }

    @Test fun adviceChangesWhenWebProtectionIsOn() {
        val a = WifiAssessor.assess(NetworkSnapshot(true, WifiSecurity.OPEN, webProtectionOn = true))
        assertFalse(a.adviceUz.contains("Veb himoyani yoqing"))
    }

    @Test fun captivePortalAndOweNeedCaution() {
        assertEquals(WifiVerdict.CAUTION, WifiAssessor.assess(NetworkSnapshot(true, WifiSecurity.WPA_PERSONAL, captivePortal = true)).verdict)
        assertEquals(WifiVerdict.CAUTION, WifiAssessor.assess(NetworkSnapshot(true, WifiSecurity.OWE)).verdict)
    }

    @Test fun strictPrivateDnsWarnsOnlyWhenWebProtectionIsOn() {
        assertEquals(WifiVerdict.SAFE, WifiAssessor.assess(NetworkSnapshot(true, WifiSecurity.WPA_PERSONAL, strictPrivateDns = true)).verdict)
        assertEquals(
            WifiVerdict.CAUTION,
            WifiAssessor.assess(NetworkSnapshot(true, WifiSecurity.WPA_PERSONAL, strictPrivateDns = true, webProtectionOn = true)).verdict,
        )
    }
}
