package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.widget.WidgetSettings.Companion.resolve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    @Test
    fun comparesVersionNumbersNotText() {
        assertTrue(isNewer("v2.6", "2.5"))
        assertTrue(isNewer("v2.10", "2.9"))
        assertTrue(isNewer("2.5.1", "2.5"))
        assertFalse(isNewer("v2.5", "2.5"))
        assertFalse(isNewer("v2.5.0", "2.5"))
        assertFalse(isNewer("v1.9", "2.5"))
    }

    @Test
    fun widgetKeepsItsSpaceUnlessItFollowsOrTheSpaceIsGone() {
        assertEquals(2L, resolve(chosen = 2, selected = 1, known = listOf(1, 2)))
        assertEquals(0L, resolve(chosen = 0, selected = 1, known = listOf(1, 2)))
        assertEquals(1L, resolve(chosen = -1, selected = 1, known = listOf(1, 2)))
        assertEquals(1L, resolve(chosen = 9, selected = 1, known = listOf(1, 2)))
    }
}
