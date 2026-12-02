package fm.mrc.expensetracker.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    @Test
    fun blankQueryMatchesNothing() = assertTrue(searchSettings("  ").isEmpty())

    @Test
    fun findsBySynonymAndPointsToItsCategory() {
        val hit = searchSettings("fingerprint").single()
        assertEquals(SettingsPage.WIDGETS, hit.page)
    }

    @Test
    fun everyWordMustMatch() {
        assertTrue(searchSettings("hide zebra").isEmpty())
        assertTrue(searchSettings("hide balance").any { it.title == "Hide balance" })
    }

    @Test
    fun categoryNameFindsItsSettings() {
        assertTrue(searchSettings("providers").all { it.page == SettingsPage.AI_PROVIDERS })
    }

    @Test
    fun everyCategoryHasSomethingToFind() {
        SettingsPage.values().forEach { p -> assertTrue(p.name, SETTING_INDEX.any { it.page == p }) }
    }
}
