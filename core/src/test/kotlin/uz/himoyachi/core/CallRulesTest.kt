package uz.himoyachi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallRulesTest {
    @Test fun normalizesUzbekFormats() {
        assertEquals("+998901234567", CallRules.normalize("+998 90 123-45-67"))
        assertEquals("+998901234567", CallRules.normalize("998901234567"))
        assertEquals("+998901234567", CallRules.normalize("90 123 45 67"))
        assertEquals("+74951234567", CallRules.normalize("0074951234567"))
        assertEquals("1050", CallRules.normalize("1050"))
        assertNull(CallRules.normalize("   "))
    }

    @Test fun localUnknownNumberIsAllowedSilently() {
        assertEquals(CallAction.ALLOW, CallRules().evaluate("+998901234567").action)
    }

    @Test fun hiddenAndInternationalNumbersWarn() {
        assertEquals(CallAction.WARN, CallRules().evaluate(null).action)
        val v = CallRules().evaluate("+447700900123")
        assertEquals(CallAction.WARN, v.action)
        assertEquals(NumberKind.INTERNATIONAL, v.kind)
    }

    @Test fun spoofedNumberWarnsEvenIfLocal() {
        assertEquals(CallAction.WARN, CallRules().evaluate("+998901234567", verificationFailed = true).action)
    }

    @Test fun blocklistedNumberIsBlockedInAnyFormat() {
        val rules = CallRules(listOf("+998 90 000 00 00"))
        assertEquals(CallAction.BLOCK, rules.evaluate("900000000").action)
    }
}

class CallThenCodeTest {
    private val t = ScamTextDetector()
    private val otp = "Kapitalbank: tasdiqlash kodi 482913. Kodni hech kimga bermang."

    @Test fun bankCodeAloneIsNotAScam() {
        assertEquals(TextVerdict.CLEAN, t.analyze(otp).verdict)
    }

    @Test fun codeRightAfterUnknownCallIsFlagged() {
        val r = t.analyze(otp, MessageContext(unknownCallMinutesAgo = 2))
        assertEquals(TextVerdict.SCAM, r.verdict)
        assertTrue(r.reasons.first().contains("HECH KIMGA"))
    }

    @Test fun oldCallDoesNotTrigger() {
        assertEquals(TextVerdict.CLEAN, t.analyze(otp, MessageContext(unknownCallMinutesAgo = 90)).verdict)
    }

    @Test fun recognizesCodesInRussianAndEnglish() {
        assertTrue(t.isOneTimeCode(ScamTextDetector.normalize("Ваш код подтверждения: 1234")))
        assertTrue(t.isOneTimeCode(ScamTextDetector.normalize("Your code is 55120")))
        assertFalse(t.isOneTimeCode(ScamTextDetector.normalize("Hisobingizga 150000 so'm tushdi")))
    }

    @Test fun feedCarriesPhones() {
        val f = ThreatFeedFormat.parse("HIMOYACHI-FEED 1\nversion: 3\n[phones]\n+998 90 000 00 00\nabc\n")
        assertEquals(setOf("+998900000000"), f.phones)
    }
}

class LegitBankMessagesTest {
    private val t = ScamTextDetector()

    /** Banklarning o'z ogohlantirishlari firibgarlik deb belgilanmasligi kerak. */
    @Test fun realOtpMessagesAreClean() {
        listOf(
            "Kapitalbank: tasdiqlash kodi 482913. Kodni hech kimga bermang.",
            "Код подтверждения: 5521. Никому не сообщайте код.",
            "Payme: SMS kod 0937. Hech kimga aytmang!",
        ).forEach { assertEquals(it, TextVerdict.CLEAN, t.analyze(it).verdict) }
    }
}

class UzbekApostropheTest {
    /** Xabar oddiy apostrof, oʻkina (ʻ) yoki tutuq (’) bilan yozilgan bo'lsa ham natija bir xil. */
    @Test fun allApostropheVariantsAreDetectedTheSame() {
        val t = ScamTextDetector()
        val variants = listOf("o'tkazing", "o\u02bbtkazing", "o\u2018tkazing", "o\u2019tkazing")
            .map { t.analyze("Pulni kartaga $it, yutuq!") }
        assertTrue(variants.all { it.verdict == variants.first().verdict && it.score == variants.first().score })
        assertTrue(variants.first().verdict != TextVerdict.CLEAN)
    }
}
