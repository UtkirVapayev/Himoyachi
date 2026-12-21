package uz.himoyachi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HardeningTest {
    private fun plan(
        unknown: List<String> = emptyList(), web: Boolean = true, msg: Boolean = true, call: Boolean? = true,
        lock: Boolean = true, notif: Boolean = true, age: Long? = 3,
    ) = Hardening.plan(unknown, web, msg, call, lock, notif, age)

    @Test fun everythingDoneIsHundredPercent() {
        val p = plan()
        assertEquals(100, p.percent)
        assertEquals(p.totalCount, p.doneCount)
    }

    @Test fun mostImportantMissingStepComesFirst() {
        val p = plan(unknown = listOf("Telegram"), web = false)
        assertEquals(HardeningStep.UNKNOWN_SOURCES, p.ordered.first().step)
        assertEquals(HardeningStep.WEB_PROTECTION, p.ordered[1].step)
        assertEquals(55, p.percent)
    }

    @Test fun listsAppsAllowedToInstall() {
        val item = plan(unknown = listOf("Telegram", "Chrome")).items.first { it.step == HardeningStep.UNKNOWN_SOURCES }
        assertFalse(item.done)
        assertEquals("Ruxsat berilgan: Telegram, Chrome", item.detailUz)
    }

    @Test fun unavailableCallProtectionDoesNotLowerScore() {
        val p = plan(call = null)
        assertEquals(100, p.percent)
        assertTrue(p.ordered.last().unavailable)
    }

    @Test fun staleOrMissingDatabaseIsNotDone() {
        assertFalse(plan(age = 72).items.first { it.step == HardeningStep.FRESH_DATABASE }.done)
        assertFalse(plan(age = null).items.first { it.step == HardeningStep.FRESH_DATABASE }.done)
    }
}
