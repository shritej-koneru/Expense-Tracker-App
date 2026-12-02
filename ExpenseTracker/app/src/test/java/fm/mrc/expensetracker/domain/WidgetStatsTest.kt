package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WidgetStatsTest {
    private val today = LocalDate.of(2026, 12, 2)
    private val zone = ZoneOffset.UTC
    private fun at(day: LocalDate) = day.atStartOfDay(zone).toEpochSecond()
    private fun tx(amount: Long, income: Boolean, day: LocalDate) =
        Transaction(description = "t", amountMinor = amount, isIncome = income, category = "Other", date = at(day))

    @Test
    fun monthTotalsBalanceAndSafeToSpend() {
        val spaces = listOf(Space(1, "Main", 0))
        val transactions = listOf(
            tx(800_000, true, today), tx(276_000, false, today),
            tx(100_000, false, LocalDate.of(2026, 11, 20)) // last month: in balance, not in this month
        )
        val goals = listOf(Goal(name = "Trip", color = 0, targetMinor = 100_000, savedMinor = 50_000))
        val debts = listOf(Debt(person = "A", amountMinor = 0, lent = false, note = "", date = 0))
        val stats = widgetStats(1, spaces, transactions, emptyList(), debts, emptyList(), goals, today, zone)

        assertEquals(800_000L - 276_000 - 100_000, stats.balance)
        assertEquals(800_000L, stats.income)
        assertEquals(276_000L, stats.spent)
        // (424,000 balance - 50,000 held for the goal) over the 30 days left in December.
        assertEquals((424_000L - 50_000) / 30, stats.safeToday)
        assertEquals("Trip", stats.goalName)
        assertEquals(50, stats.goalPercent)
        assertEquals(50_000L, stats.goalLeft)
        assertEquals("Main", stats.spaceName)
        assertEquals(276_000L, stats.spentToday)
        // November's spending was on the 20th, after the 2nd, so it is not compared yet.
        assertEquals(0L, stats.lastMonthSameDays)
        assertEquals("Other" to 276_000L, stats.topCategory)
        assertEquals(6, stats.months.size)
        assertEquals(100_000L, stats.months[4].spent)
        assertEquals(800_000L, stats.months[5].income)
    }

    @Test
    fun safeToSpendNeverGoesNegative() {
        val spaces = listOf(Space(1, "Main", 0))
        val goals = listOf(Goal(name = "Big", color = 0, targetMinor = 1_000_000, savedMinor = 900_000))
        val stats = widgetStats(1, spaces, listOf(tx(100, true, today)), emptyList(), emptyList(), emptyList(), goals, today, zone)
        assertEquals(0L, stats.safeToday)
    }
}
