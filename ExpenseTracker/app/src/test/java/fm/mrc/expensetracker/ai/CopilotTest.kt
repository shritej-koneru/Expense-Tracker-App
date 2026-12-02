package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class CopilotTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 11, 15)
    private fun at(d: Int) = LocalDate.of(2026, 11, d).atStartOfDay(zone).toEpochSecond()

    private val data = CopilotData(
        spaces = listOf(Space(1, "Main", 0, openingMinor = 100_000), Space(2, "Work", 0)),
        transactions = listOf(
            Transaction(description = "secret client dinner", amountMinor = 800_000, isIncome = true, category = "Salary", date = at(1)),
            Transaction(description = "private note", amountMinor = 200_000, isIncome = false, category = "Food", date = at(3)),
            Transaction(description = "x", amountMinor = 50_000, isIncome = false, category = "Transport", date = at(5)),
            Transaction(description = "work", amountMinor = 900_000, isIncome = true, category = "Freelance", date = at(2), spaceId = 2)
        ),
        transfers = emptyList(),
        budgets = listOf(Budget("Food", 150_000)),
        goals = listOf(Goal(7, "Laptop", 0, targetMinor = 600_000, savedMinor = 100_000, deadlineDay = today.plusDays(60).toEpochDay())),
        debts = listOf(Debt(1, "Asha Verma", 100_000, true, "", 0)),
        repayments = emptyList(),
        projects = listOf(Project(5, "Site redesign", agreedMinor = 500_000)),
        recurring = emptyList(),
        today = today, selected = 1, zone = zone
    )

    private fun run(name: String, args: String = "{}", d: CopilotData = data) = runTool(name, JSONObject(args), d)

    @Test
    fun overviewCountsOnlyTheSelectedSpaceAndKeepsGoalMoneyOutOfFree() {
        val r = run("get_overview").result
        // 1,000 opening + 8,000 - 2,000 - 500 - 1,000 lent = 5,500
        assertEquals(5500.0, r.getDouble("balance"), 0.001)
        assertEquals(1000.0, r.getDouble("setAsideForGoals"), 0.001)
        assertEquals(4500.0, r.getDouble("freeToSpend"), 0.001)
        assertEquals(1000.0, r.getDouble("owedToUser"), 0.001)
    }

    @Test
    fun allSpacesAddsTheOtherSpace() {
        val r = run("get_overview", d = data.copy(selected = 0)).result
        assertEquals(14500.0, r.getDouble("balance"), 0.001)
    }

    @Test
    fun resultsNeverContainNotesOrPeople() {
        val all = listOf("get_overview", "get_report", "largest_expenses", "spending_by_category", "settlements_summary")
            .joinToString { run(it).result.toString() }
        assertFalse(all.contains("secret"))
        assertFalse(all.contains("private"))
        assertFalse(all.contains("Asha"))
    }

    @Test
    fun budgetStatusShowsOverspending() {
        val b = run("budgets_status").result.getJSONArray("budgets").getJSONObject(0)
        assertEquals(1500.0, b.getDouble("limit"), 0.001)
        assertEquals(2000.0, b.getDouble("spent"), 0.001)
        assertTrue(b.getBoolean("over"))
    }

    @Test
    fun purchasePlanProtectsGoalsAndSaysIfAffordable() {
        val r = run("plan_purchase", """{"price":"3000","days":10}""").result
        assertEquals(4500.0, r.getDouble("freeBefore"), 0.001)
        assertEquals(1500.0, r.getDouble("freeAfter"), 0.001)
        assertTrue(r.getBoolean("affordable"))
        assertFalse(run("plan_purchase", """{"price":"9000"}""").result.getBoolean("affordable"))
        assertTrue(run("plan_purchase", """{"price":"abc"}""").result.has("error"))
    }

    @Test
    fun actionToolsOnlyProposeAndValidate() {
        val budget = run("propose_set_budget", """{"category":"food","limit":"2500"}""")
        assertEquals(ActionKind.SET_BUDGET, budget.action!!.kind)
        assertEquals(250_000L, budget.action!!.amountMinor)
        assertEquals("Food", budget.action!!.text)
        assertNull(run("propose_set_budget", """{"category":"Rent","limit":"10"}""").action)

        assertNotNull(run("propose_create_goal", """{"name":"Trip","target":"20000","deadline":"2027-03-01"}""").action)
        assertNull(run("propose_create_goal", """{"name":"Trip","target":"20000","deadline":"2026-01-01"}""").action)

        assertEquals(7L, run("propose_add_to_goal", """{"goal":7,"amount":"500"}""").action!!.targetId)
        assertNull(run("propose_add_to_goal", """{"goal":7,"amount":"99999"}""").action)  // more than free money
        assertNull(run("propose_add_to_goal", """{"goal":99,"amount":"5"}""").action)

        assertEquals(5L, run("propose_project_payment", """{"project":5,"amount":"1000"}""").action!!.targetId)
        assertNull(run("propose_project_payment", """{"project":6,"amount":"1000"}""").action)
        assertTrue(run("nonsense").result.has("error"))
    }

    @Test
    fun falseClaimsOfChangeAreCorrected() {
        assertTrue(checkClaim("OK, I've set a budget.", false).contains("Nothing was changed"))
        assertEquals("OK, I've set a budget.", checkClaim("OK, I've set a budget.", true))
        assertEquals("You have 4,200 free.", checkClaim("You have 4,200 free.", false))
        // A copied app note is removed, and "tap Confirm" with no card is corrected.
        val copied = checkClaim("Add 5000 to the goal. Tap Confirm to save. [Proposed: Add to goal; confirmed and done]", false)
        assertTrue(!copied.contains("[Proposed") && copied.contains("no Confirm button"))
        assertEquals("Add 5000.", checkClaim("Add 5000. [Proposed: x; waiting for the user to confirm]", true))
    }

    @Test
    fun readsToolCallsButNotNormalReplies() {
        val call = readToolCall("""Sure: ```{"tool":"get_overview","args":{}}```""")
        assertEquals("get_overview", call!!.name)
        assertNull(readToolCall("""{"reply":"hello","records":[]}"""))
        assertNull(readToolCall("just words"))
    }
}
