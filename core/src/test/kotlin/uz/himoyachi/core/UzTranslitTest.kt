package uz.himoyachi.core

import org.junit.Assert.assertEquals
import org.junit.Test

class UzTranslitTest {
    private fun t(s: String) = UzTranslit.toCyrillic(s)

    @Test fun basicWords() {
        assertEquals("Телефонингиз ҳимояланган", t("Telefoningiz himoyalangan"))
        assertEquals("Янгиланиш", t("Yangilanish"))
        assertEquals("ишонч телефони", t("ishonch telefoni"))
    }

    @Test fun okinaLettersAndTutuq() {
        assertEquals("Ўрнатманг", t("O\u02BBrnatmang"))
        assertEquals("Қўнғироқ", t("Qo\u02BBng\u02BBiroq"))
        assertEquals("йўқ", t("yo\u02BBq"))
        assertEquals("Маълумот", t("Ma\u2019lumot"))
        assertEquals("ўрнатманг", t("o'rnatmang")) // oddiy apostrof ham
    }

    @Test fun eAtStartAndAfterVowelBecomesE() {
        assertEquals("экран", t("ekran"))
        assertEquals("эҳтиёт", t("ehtiyot"))
        assertEquals("етакчи", t("yetakchi"))
        assertEquals("тасдиқлаш", t("tasdiqlash"))
    }

    @Test fun capitalsArePreserved() {
        assertEquals("ЎРНАТМАНГ", t("O\u02BBRNATMANG"))
        assertEquals("ҲЕЧ КИМГА", t("HECH KIMGA"))
        assertEquals("Шахсий", t("Shaxsiy"))
        assertEquals("ОЛДИН", t("OLDIN"))
    }

    @Test fun brandsAcronymsDomainsAndNumbersStayLatin() {
        assertEquals("Telegram ва WhatsApp", t("Telegram va WhatsApp"))
        assertEquals("SMS код", t("SMS kod"))
        assertEquals("uzcard-bonus.top", t("uzcard-bonus.top"))
        assertEquals("Ишонч телефони 1146", t("Ishonch telefoni 1146"))
        assertEquals("Accessibility хизмати", t("Accessibility xizmati"))
        assertEquals("Telegram\u2019дан ўчиринг", t("Telegram\u2019dan o\u02BBchiring"))
    }

    @Test fun realSentenceFromApp() {
        assertEquals(
            "Ҳеч кимга SMS код, карта рақами ёки CVV айтманг.",
            t("Hech kimga SMS kod, karta raqami yoki CVV aytmang."),
        )
    }
}
