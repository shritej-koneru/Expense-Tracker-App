package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Transaction
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class ChartDataTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun tx(amount: Long, isIncome: Boolean, month: Int, day: Int) = Transaction(
        0, "", amount, isIncome, "Bills",
        LocalDateTime.of(2026, month, day, 12, 0).toEpochSecond(zone)
    )

    private val rows = listOf(
        tx(1000, true, 8, 5), tx(300, false, 8, 5), tx(200, false, 10, 19), tx(50, false, 10, 19)
    )
    private val today = LocalDate.of(2026, 11, 29)

    @Test
    fun allMonthsRunsFromTheFirstRecordToNowWithoutGaps() {
        assertEquals((8..11).map { YearMonth.of(2026, it) }, allMonths(rows, today, zone))
        assertEquals(listOf(YearMonth.of(2026, 11)), allMonths(emptyList(), today, zone))
        assertEquals(YearMonth.of(2026, 12), allMonths(listOf(tx(1, true, 12, 1)), today, zone).last())
    }

    @Test
    fun monthlyTotalsAndRunningBalanceIncludeEmptyMonths() {
        val months = allMonths(rows, today, zone)
        assertEquals(listOf(300L, 0L, 250L, 0L), monthlyTotals(rows, months, zone).map { it.totals.expense })
        assertEquals(listOf(700L, 700L, 450L, 450L), runningBalance(rows, months, zone))
        // A shorter window still counts what came before it.
        assertEquals(listOf(450L), runningBalance(rows, months.takeLast(1), zone))
    }

    @Test
    fun dailySpendAddsExpensesOnTheirDayAndIgnoresIncome() {
        val october = dailySpend(rows, YearMonth.of(2026, 10), zone)
        assertEquals(31, october.size)
        assertEquals(250L, october[18])
        assertEquals(250L, october.sum())
        assertEquals(300L, dailySpend(rows, YearMonth.of(2026, 8), zone)[4])
    }

    @Test
    fun smallAndNearlyWholeSharesAreNotRoundedAway() {
        assertEquals("<1%", percentLabel(29, 100_000))
        assertEquals(">99%", percentLabel(99_999, 100_000))
        assertEquals("100%", percentLabel(5, 5))
        assertEquals("33%", percentLabel(1, 3))
        assertEquals("0%", percentLabel(0, 10))
        assertEquals("0%", percentLabel(5, 0))
    }
}
