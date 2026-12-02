package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Client
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProjectsTest {
    private val today = LocalDate.of(2026, 12, 2)
    private val site = Project(id = 1, name = "Website", clientId = 1, agreedMinor = 1_500_000, dueDay = today.toEpochDay() - 1)
    private fun tx(amount: Long, income: Boolean, project: Long = 1) = Transaction(
        description = "x", amountMinor = amount, isIncome = income, category = "Other", date = 0, projectId = project
    )

    // Rs 15,000 agreed, Rs 5,000 advance, Rs 10,000 final; costs 800 + 1,200 + 500.
    private val money = listOf(
        tx(500_000, true), tx(1_000_000, true), tx(80_000, false), tx(120_000, false), tx(50_000, false),
        tx(999_999, true, project = 2) // another project: ignored
    )

    @Test
    fun profitAndMarginForAFinishedProject() {
        val stats = projectStats(site, money, today)
        assertEquals(1_500_000L, stats.received)
        assertEquals(250_000L, stats.expenses)
        assertEquals(1_250_000L, stats.profit)
        assertEquals(0L, stats.outstanding)
        assertEquals(83.3, stats.marginPercent!!, 0.05)
        assertFalse(stats.overdue)
    }

    @Test
    fun partialPaymentLeavesOutstandingAndOverdueAfterTheDueDate() {
        val stats = projectStats(site, listOf(tx(500_000, true)), today)
        assertEquals(1_000_000L, stats.outstanding)
        assertTrue(stats.overdue)
        assertEquals(1, overdueProjects(listOf(site), listOf(tx(500_000, true)), today))
        assertEquals(0, overdueProjects(listOf(site.copy(archived = true)), listOf(tx(500_000, true)), today))
    }

    @Test
    fun noPaymentMeansNoMarginAndOverpayingNeverGoesNegative() {
        assertNull(projectStats(site, emptyList(), today).marginPercent)
        assertEquals(0L, projectStats(site, listOf(tx(2_000_000, true)), today).outstanding)
        // No agreed amount: nothing is outstanding, so nothing can be overdue.
        assertFalse(projectStats(site.copy(agreedMinor = 0), emptyList(), today).overdue)
    }

    @Test
    fun totalsAddUpAcrossProjects() {
        val other = Project(id = 2, name = "App", agreedMinor = 900_000)
        val totals = projectTotals(listOf(site, other), money, today)
        assertEquals(1_500_000L + 999_999, totals.received)
        assertEquals(250_000L, totals.expenses)
        assertEquals(0L + 0, totals.pending) // site is paid in full; App's agreed 9,000 is exceeded
    }

    @Test
    fun linkingATransactionDoesNotChangeTheBalance() {
        val spaces = listOf(Space(1, "Main", 0))
        val plain = money.map { it.copy(projectId = 0) }
        assertEquals(
            summarize(spaces, plain, emptyList()).single().balanceMinor,
            summarize(spaces, money, emptyList()).single().balanceMinor
        )
    }

    @Test
    fun reportMentionsTheKeyFigures() {
        val text = projectReport(site, Client(1, "Example Technologies"), money, today)
        assertTrue(text.contains("Client: Example Technologies"))
        assertTrue(text.contains("Profit before tax: " + formatMoney(1_250_000)))
        assertTrue(text.contains("83.3%"))
    }
}
