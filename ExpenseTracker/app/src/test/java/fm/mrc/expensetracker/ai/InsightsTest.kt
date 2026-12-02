package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class InsightsTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 11, 20)
    private fun at(m: Int, d: Int) = LocalDate.of(2026, m, d).atStartOfDay(zone).toEpochSecond()
    private fun spend(amount: Long, m: Int, d: Int, cat: String = "Food") =
        Transaction(description = "private", amountMinor = amount, isIncome = false, category = cat, date = at(m, d))
    private fun earn(amount: Long, m: Int, d: Int) =
        Transaction(description = "x", amountMinor = amount, isIncome = true, category = "Salary", date = at(m, d))

    private fun data(
        tx: List<Transaction> = emptyList(), budgets: List<Budget> = emptyList(), goals: List<Goal> = emptyList(),
        debts: List<Debt> = emptyList(), projects: List<Project> = emptyList(), recurring: List<Recurring> = emptyList()
    ) = CopilotData(
        spaces = listOf(Space(1, "Main", 0)), transactions = tx, transfers = emptyList(), budgets = budgets,
        goals = goals, debts = debts, repayments = emptyList(), projects = projects, recurring = recurring,
        today = today, selected = 1, zone = zone
    )

    private fun keys(d: CopilotData) = buildInsights(d).map { it.key }

    @Test
    fun nothingToSayWithoutData() = assertTrue(buildInsights(data()).isEmpty())

    @Test
    fun budgetOverNearAndOnPace() {
        val over = keys(data(listOf(spend(160_000, 11, 3)), listOf(Budget("Food", 150_000))))
        assertTrue(over.contains("budget-over:Food:2026-11"))
        val near = keys(data(listOf(spend(135_000, 11, 3)), listOf(Budget("Food", 150_000))))
        assertTrue(near.contains("budget-near:Food:2026-11"))
        // 600 in 20 days projects to 900 in 30 days, over a 800 limit, but is only 75% used.
        val pace = keys(data(listOf(spend(60_000, 11, 3)), listOf(Budget("Food", 80_000))))
        assertTrue(pace.contains("budget-pace:Food:2026-11"))
        assertTrue(keys(data(listOf(spend(10_000, 11, 3)), listOf(Budget("Food", 150_000)))).isEmpty())
    }

    @Test
    fun spendingChangeNeedsEnoughHistory() {
        val up = data(listOf(spend(100_000, 10, 5), spend(200_000, 11, 5)))
        assertTrue(keys(up).contains("spend-up:2026-11"))
        // Last month has too little to compare with.
        assertFalse(keys(data(listOf(spend(10_000, 10, 5), spend(200_000, 11, 5)))).contains("spend-up:2026-11"))
        val down = data(listOf(spend(200_000, 10, 5), spend(100_000, 11, 5)))
        assertTrue(keys(down).contains("spend-down:2026-11"))
    }

    @Test
    fun billsDueSoonAndLowFunds() {
        val bill = Recurring(name = "Net", amountMinor = 49_900, isIncome = false, category = "Bills", dayOfMonth = 23, nextDue = today.plusDays(3).toEpochDay())
        val poor = buildInsights(data(listOf(earn(10_000, 11, 1)), recurring = listOf(bill)))
        assertEquals(Severity.ALERT, poor.first { it.key.startsWith("bills") }.severity)
        assertTrue(poor.any { it.key.startsWith("low-funds") })
        val rich = buildInsights(data(listOf(earn(500_000, 11, 1)), recurring = listOf(bill)))
        assertEquals(Severity.WATCH, rich.first { it.key.startsWith("bills") }.severity)
        assertFalse(rich.any { it.key.startsWith("low-funds") })
    }

    @Test
    fun overdueSettlementsAndProjects() {
        val owed = Debt(1, "Rahul", 50_000, true, "", 0, dueDay = today.minusDays(3).toEpochDay())
        val project = Project(5, "Site", agreedMinor = 500_000, dueDay = today.minusDays(7).toEpochDay())
        val list = buildInsights(data(debts = listOf(owed), projects = listOf(project)))
        assertTrue(list.any { it.key.startsWith("owed-late") })
        assertTrue(list.any { it.key.startsWith("client-late") })
        assertFalse(list.joinToString { it.title + it.body + it.ask }.contains("Rahul"))
    }

    @Test
    fun goalMilestonesDeadlinesAndProjectCosts() {
        val goal = Goal(7, "Laptop", 0, targetMinor = 100_000, savedMinor = 80_000, deadlineDay = today.plusDays(10).toEpochDay())
        val project = Project(5, "Site", agreedMinor = 100_000)
        val list = buildInsights(data(listOf(spend(85_000, 11, 4, "Software").copy(projectId = 5)), goals = listOf(goal), projects = listOf(project)))
        assertTrue(list.any { it.key == "goal-m:7:75" })
        assertTrue(list.any { it.key == "goal-due:7" })
        assertTrue(list.any { it.key == "proj-cost:5" })
    }

    @Test
    fun achievementAndOrdering() {
        val tx = listOf(spend(100_000, 10, 5), spend(50_000, 10, 6, "Transport"))
        val budgets = listOf(Budget("Food", 150_000), Budget("Transport", 100_000))
        val list = buildInsights(data(tx, budgets))
        assertTrue(list.any { it.key == "ach:2026-10" })
        val mixed = buildInsights(data(listOf(spend(160_000, 11, 3)), listOf(Budget("Food", 150_000), Budget("Transport", 10_000))))
        assertEquals(mixed.sortedBy { it.severity.ordinal }.map { it.key }, mixed.map { it.key })
    }

    @Test
    fun dismissedAndSnoozedInsightsAreHidden() {
        val all = listOf(
            Insight("a", Severity.INFO, "t", "b", ask = "q"), Insight("b", Severity.INFO, "t", "b", ask = "q"),
            Insight("c", Severity.INFO, "t", "b", ask = "q")
        )
        val hidden = mapOf("a" to Long.MAX_VALUE, "b" to today.toEpochDay(), "c" to today.toEpochDay() - 1)
        // "b" is snoozed through today only, so it returns tomorrow; "c" has already come back.
        assertEquals(listOf("c"), visibleInsights(all, hidden, today).map { it.key })
        assertEquals(listOf("b", "c"), visibleInsights(all, hidden, today.plusDays(1)).map { it.key })
    }
}
