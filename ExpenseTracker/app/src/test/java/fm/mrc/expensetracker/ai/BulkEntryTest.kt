package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class BulkEntryTest {
    private val zone = ZoneOffset.UTC
    private val now = LocalDateTime.of(2026, 12, 2, 10, 0)
    private val spaces = listOf(Space(1, "Main", 0), Space(2, "Pocket Money", 0))

    private fun reply(vararg records: String) = readChatReply(
        """{"reply":"Found them","records":[${records.joinToString(",")}]}""", now, zone
    )

    private fun rec(amount: String, type: String = "expense", date: String = "2026-12-02", space: String = "null") =
        """{"amount":$amount,"type":"$type","category":"Food","note":"x","date":"$date","time":null,"space":$space}"""

    @Test
    fun amountsAreWorkedOutLocally() {
        assertEquals(150_000L, readAmount("1.5k"))
        assertEquals(12_000L, readAmount("3*40"))
        assertEquals(8_400L, readAmount("80+4"))
        assertEquals(250_000L, readAmount("2.5K"))
        assertEquals(8_000L, readAmount("₹80"))
        assertNull(readAmount("lots"))
        assertNull(readAmount("0"))
    }

    @Test
    fun oneMessageGivesManyRecordsWithSpaceNames() {
        val r = reply(rec("\"1.5k\"", space = "\"pocket money\""), rec("30"), rec("\"2000\"", "income", "2026-12-01"))
        assertEquals(3, r.records.size)
        assertEquals(150_000L, r.records[0].amountMinor)
        assertEquals(listOf("pocket money", null, null), r.spaceNames)
        assertTrue(r.records[2].isIncome)
    }

    @Test
    fun oneBadRecordSavesNothing() {
        val r = reply(rec("30"), rec("\"abc\""))
        assertTrue(r.records.isEmpty())
        assertTrue(r.problem != null)
        assertTrue(reply(rec("30", date = "2027-01-01")).records.isEmpty()) // future date
    }

    @Test
    fun spacesResolveByNameOrFallBack() {
        assertEquals(2L, resolveSpace("pocket MONEY", spaces, 1))
        assertEquals(1L, resolveSpace("Holiday", spaces, 1))
        assertEquals(1L, resolveSpace(null, spaces, 1))
    }

    @Test
    fun duplicatesAreFlaggedAgainstSavedEntriesInTheSameSpace() {
        val day = LocalDate.of(2026, 12, 2).atStartOfDay(zone).toEpochSecond()
        val saved = listOf(Transaction(description = "Lunch", amountMinor = 8_000, isIncome = false, category = "Food", date = day + 3600))
        val lunch = Transaction(description = "lunch", amountMinor = 8_000, isIncome = false, category = "Other", date = day + 7200)
        val drafts = makeDrafts(listOf(lunch, lunch.copy(amountMinor = 9_000)), listOf(null, null), spaces, 1, saved, zone)
        assertTrue(drafts[0].duplicate)
        assertFalse(drafts[1].duplicate)
        assertFalse(makeDrafts(listOf(lunch), listOf("Pocket Money"), spaces, 1, saved, zone)[0].duplicate)
    }

    @Test
    fun totalsCountOnlyTickedDrafts() {
        val e = Transaction(description = "", amountMinor = 3_000, isIncome = false, category = "Food", date = 0)
        val i = e.copy(amountMinor = 200_000, isIncome = true)
        val t = draftTotals(listOf(Draft(0, e), Draft(1, e.copy(amountMinor = 8_000)), Draft(2, i), Draft(3, e, selected = false)))
        assertEquals(11_000L, t.expenses)
        assertEquals(200_000L, t.income)
        assertEquals(3, t.selected)
        assertEquals(4, t.total)
        assertEquals(189_000L, t.net)
    }
}
