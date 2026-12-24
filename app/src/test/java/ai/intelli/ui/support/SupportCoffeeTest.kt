package ai.intelli.ui.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportCoffeeTest {
    private val day = 24L * 60 * 60 * 1000
    private val firstSeen = 1_000_000L

    @Test
    fun neverShowsWhenUnconfiguredOrOptedOutOrBusy() {
        val later = firstSeen + 40 * day
        assertFalse(SupportCoffee.shouldShowPrompt(later, firstSeen, 0L, neverShow = false, configured = false, isIdle = true))
        assertFalse(SupportCoffee.shouldShowPrompt(later, firstSeen, 0L, neverShow = true, configured = true, isIdle = true))
        assertFalse(SupportCoffee.shouldShowPrompt(later, firstSeen, 0L, neverShow = false, configured = true, isIdle = false))
    }

    @Test
    fun waitsSevenDaysAfterFirstOpen() {
        assertFalse(SupportCoffee.shouldShowPrompt(firstSeen + 6 * day, firstSeen, 0L, false, true, true))
        assertFalse(SupportCoffee.shouldShowPrompt(firstSeen + 7 * day - 1, firstSeen, 0L, false, true, true))
        assertTrue(SupportCoffee.shouldShowPrompt(firstSeen + 7 * day, firstSeen, 0L, false, true, true))
    }

    @Test
    fun respectsThirtyDayCooldownBetweenPrompts() {
        val shownAt = firstSeen + 10 * day
        assertFalse(SupportCoffee.shouldShowPrompt(shownAt + 29 * day, firstSeen, shownAt, false, true, true))
        assertFalse(SupportCoffee.shouldShowPrompt(shownAt + 30 * day - 1, firstSeen, shownAt, false, true, true))
        assertTrue(SupportCoffee.shouldShowPrompt(shownAt + 30 * day, firstSeen, shownAt, false, true, true))
    }

    @Test
    fun buildsOpenAmountUpiUriWithoutPresetAmount() {
        val uri = SupportCoffee.buildUpiUri("krsin@slc", "KRISHNA")
        assertEquals("upi://pay?pa=krsin@slc&pn=KRISHNA&cu=INR", uri)
        assertFalse(uri.contains("am="))
    }
}
