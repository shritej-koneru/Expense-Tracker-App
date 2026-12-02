package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WrappedTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 1).plusMonths(1) // report month is over
    private fun at(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(zone).toEpochSecond()
    private fun tx(amount: Long, income: Boolean, y: Int, m: Int, d: Int, cat: String = "Food", project: Long = 0) =
        Transaction(description = "x", amountMinor = amount, isIncome = income, category = cat, date = at(y, m, d), projectId = project)

    private val november = listOf(
        tx(845_000, true, 2026, 11, 1, "Salary"),
        tx(185_000, false, 2026, 11, 2, "Food"),
        tx(5_000, false, 2026, 11, 2, "Food"),     // small purchase
        tx(300_000, false, 2026, 11, 20, "Rent"),
        tx(33_000, false, 2026, 11, 30, "Transport"),
        tx(100_000, false, 2026, 10, 15, "Food")   // October: the comparison period
    )

    private fun stats(list: List<Transaction> = november, budgets: List<Budget> = emptyList()) = reportStats(
        ReportKind.MONTH, LocalDate.of(2026, 11, 10), list, budgets, emptyList(), emptyList(), emptyList(), emptyList(),
        today, zone
    )

    @Test
    fun totalsAndSavingsRateIgnoreOtherMonths() {
        val s = stats()
        assertEquals(845_000L, s.income)
        assertEquals(523_000L, s.expenses)
        assertEquals(322_000L, s.retained)
        assertEquals(38.1, s.savingsRate!!, 0.05)
        assertEquals(5, s.transactionCount)
    }

    @Test
    fun noSpendDaysAreDaysWithoutRecordedExpenses() {
        val s = stats()
        // Spending on 3 days of 30; the income day counts as quiet because it has no expense.
        assertEquals(27, s.noSpendDays)
        assertEquals(30, s.daysCounted)
        assertEquals(17, s.longestNoSpendStreak) // 3rd to 19th
    }

    @Test
    fun topCategoryBiggestSmallPurchasesAndAverage() {
        val s = stats()
        assertEquals("Rent", s.topCategories.first().category)
        assertEquals(300_000L, s.biggest!!.amountMinor)
        assertEquals(1, s.smallCount)
        assertEquals(5_000L, s.smallTotal)
        assertEquals(523_000L / 30, s.avgDaily)
    }

    @Test
    fun comparesWithThePreviousMonth() {
        val s = stats()
        assertEquals(100_000L, s.previousExpenses)
        assertEquals(423.0, s.expenseChangePercent!!, 0.01)
        assertNull(stats(november.filter { it.date >= at(2026, 11, 1) }).previousExpenses)
    }

    @Test
    fun budgetsAreCheckedPerCategoryForAMonth() {
        val s = stats(budgets = listOf(Budget("Food", 150_000), Budget("Rent", 400_000)))
        assertEquals(1, s.budgetsOver)  // food 195,000 > 150,000
        assertEquals(1, s.budgetsWithin)
    }

    @Test
    fun monthInProgressDoesNotCountFutureDays() {
        val s = reportStats(
            ReportKind.MONTH, LocalDate.of(2026, 11, 10), november, emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), LocalDate.of(2026, 11, 10), zone
        )
        assertEquals(10, s.daysCounted)
    }

    @Test
    fun yearGivesTwelveMonthlyTotals() {
        val s = reportStats(
            ReportKind.YEAR, LocalDate.of(2026, 6, 1), november, emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), today, zone
        )
        assertEquals(12, s.monthlyExpenses.size)
        assertEquals(523_000L, s.monthlyExpenses[10])
        assertEquals(100_000L, s.monthlyExpenses[9])
    }

    @Test
    fun repaymentsInThePeriodAreSettlementsNotIncome() {
        val debts = listOf(Debt(1, "A", 100_000, true, "", 0), Debt(2, "B", 50_000, false, "", 0))
        val repayments = listOf(
            Repayment(1, 1, 40_000, at(2026, 11, 5)), Repayment(2, 2, 10_000, at(2026, 11, 6)),
            Repayment(3, 1, 20_000, at(2026, 10, 5))
        )
        val s = reportStats(
            ReportKind.MONTH, LocalDate.of(2026, 11, 1), november, emptyList(), debts, repayments, emptyList(), emptyList(), today, zone
        )
        assertEquals(40_000L, s.settlementsReceived)
        assertEquals(10_000L, s.settlementsRepaid)
        assertEquals(845_000L, s.income) // unchanged
    }

    @Test
    fun privateReportShowsNoAmounts() {
        val s = stats()
        val text = reportText(s, hideAmounts = true)
        assertFalse(text.contains("₹"))
        assertFalse(text.contains("5,23"))
        assertTrue(text.contains("Savings rate"))
        assertTrue(reportText(s, hideAmounts = false).contains(formatMoney(523_000)))
        assertTrue(reportCsv(s).contains("Total expenses,5230"))
    }
}
