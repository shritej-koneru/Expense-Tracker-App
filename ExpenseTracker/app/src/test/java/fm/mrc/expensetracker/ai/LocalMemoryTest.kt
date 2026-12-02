package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class LocalMemoryTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 2)
    private val now = LocalDateTime.of(2026, 12, 2, 10, 0)
    private fun at(m: Int, d: Int) = LocalDate.of(2026, m, d).atTime(12, 0).toEpochSecond(zone)
    private fun spend(amount: Long, m: Int, d: Int, cat: String = "Food", note: String = "x", income: Boolean = false, space: Long = 1) =
        Transaction(description = note, amountMinor = amount, isIncome = income, category = cat, date = at(m, d), spaceId = space)

    private fun data(tx: List<Transaction>, selected: Long = 1) = CopilotData(
        spaces = listOf(Space(1, "Main", 0), Space(2, "Work", 0)), transactions = tx, transfers = emptyList(), budgets = emptyList(),
        goals = emptyList(), debts = emptyList(), repayments = emptyList(), projects = emptyList(), recurring = emptyList(),
        today = today, selected = selected, zone = zone
    )

    private fun parse(text: String, history: List<Transaction> = emptyList()) = parseQuickEntries(text, now, zone, history)

    @Test
    fun shortNotationBecomesEntriesOnThePhone() {
        val r = parse("Lunch 80, bus 30")!!
        assertEquals(listOf(8_000L, 3_000L), r.map { it.amountMinor })
        assertEquals(listOf("Food", "Transport"), r.map { it.category })
        assertEquals(listOf("Lunch", "Bus"), r.map { it.description })
        assertTrue(r.none { it.isIncome })
    }

    @Test
    fun amountsMayComeFirstAndUseCommasAndK() {
        val r = parse("rent 12,000, 1.5k shopping and tea 10")!!
        assertEquals(listOf(1_200_000L, 150_000L, 1_000L), r.map { it.amountMinor })
        assertEquals(listOf("Bills", "Shopping", "Food"), r.map { it.category })
    }

    @Test
    fun yesterdayAndIncomeWordsAreUnderstood() {
        val r = parse("Salary 50000, cab 200 yesterday")!!
        assertTrue(r[0].isIncome)
        assertEquals("Salary", r[0].category)
        assertEquals(at(12, 1), r[1].date)
    }

    @Test
    fun earlierChoicesBeatWordGuessing() {
        val history = listOf(spend(100, 11, 1, "Shopping", "Coffee"))
        assertEquals("Shopping", parse("coffee 40", history)!![0].category)
        assertEquals("Food", parse("coffee 40")!![0].category)
        assertEquals("Other", parse("zzz 40")!![0].category)
    }

    @Test
    fun anythingUnclearGoesToTheAiInsteadOfBeingGuessed() {
        assertNull(parse("Paid 250 for lunch and the electricity bill yesterday"))
        assertNull(parse("how much did I spend today?"))
        assertNull(parse("lunch 80, bus"))
        assertNull(parse("lunch 0"))
        assertNull(parse(""))
    }

    @Test
    fun simpleQuestionsAreAnsweredFromTheData() {
        val tx = listOf(
            spend(10_000, 12, 2), spend(5_000, 12, 2, "Transport"), spend(7_000, 12, 1), spend(90_000, 11, 20),
            spend(200_000, 12, 1, "Salary", income = true), spend(9_999, 12, 2, space = 2)
        )
        val d = data(tx)
        assertEquals("You spent ₹150.00 today in Main.", localAnswer("How much did I spend today?", d))
        assertEquals("You spent ₹100.00 on Food today in Main.", localAnswer("how much did i spend on food today", d))
        assertEquals("You spent ₹220.00 this month in Main.", localAnswer("How much have I spent this month?", d))
        assertEquals("You spent ₹900.00 last month in Main.", localAnswer("how much did I spend last month", d))
        assertEquals("You received ₹2,000.00 this month in Main.", localAnswer("how much did I earn this month", d))
        assertTrue(localAnswer("What is my balance?", d)!!.startsWith("Your balance is"))
        assertTrue(localAnswer("how much did I spend today", data(tx, selected = 0))!!.contains("across all Spaces"))
    }

    @Test
    fun questionsThatNeedThoughtAreNotAnsweredLocally() {
        val d = data(listOf(spend(10_000, 12, 2)))
        assertNull(localAnswer("Can I afford a laptop this month?", d))
        assertNull(localAnswer("Why did I spend so much this month?", d))
        assertNull(localAnswer("How much did I spend", d))
    }

    @Test
    fun routerFollowsTheModeAndTheKey() {
        val h = ProcessingMode.HYBRID
        assertEquals(Route.LOCAL, route(h, true, true, false))
        assertEquals(Route.CLOUD, route(h, false, true, false))
        assertEquals(Route.ASK_CLOUD, route(h, false, true, true))
        assertEquals(Route.NEEDS_KEY, route(h, false, false, false))
        assertEquals(Route.LOCAL_ONLY_BLOCKED, route(ProcessingMode.LOCAL_ONLY, false, true, false))
        assertEquals(Route.LOCAL, route(ProcessingMode.LOCAL_ONLY, true, true, false))
        assertEquals(Route.CLOUD, route(ProcessingMode.CLOUD, true, true, true))
        assertEquals(Route.LOCAL, route(ProcessingMode.CLOUD, true, false, false))
    }

    // ----- Memory -----

    @Test
    fun secretsAndLiveFiguresAreNeverMemories() {
        listOf(
            "My bank password is hunter2", "my PIN is 1234", "OTP 482913", "api key nvapi-abc", "card 4111 1111 1111 1111",
            "My balance is 5000", "I have 20000 left"
        ).forEach { assertNotNull(it, memoryProblem(it)) }
        assertNull(memoryProblem("I try to keep food under 5000 a month"))
        assertNotNull(memoryProblem("ab"))
        assertNotNull(memoryProblem("x".repeat(MAX_MEMORY_CHARS + 1)))
    }

    private val memories = listOf(
        Memory(1, "I keep my food spending under 5000 a month", MemoryType.RULE, 0, 10),
        Memory(2, "Work Space is only for client expenses", MemoryType.SPACE, 2, 20),
        Memory(3, "Reply in short sentences", MemoryType.AI, 0, 30),
        Memory(4, "I like to save before spending on travel", MemoryType.LIFESTYLE, 0, 40)
    )

    @Test
    fun onlyRelevantMemoriesAreSent() {
        val food = relevantMemories(memories, "Can I spend more on food this month?", 1).map { it.id }
        assertEquals(listOf(1L, 3L), food)
        // The Work memory is for the Work Space only; All Spaces sees everything.
        assertFalse(2L in relevantMemories(memories, "client expenses", 1).map { it.id })
        assertTrue(2L in relevantMemories(memories, "client expenses", 2).map { it.id })
        assertTrue(2L in relevantMemories(memories, "client expenses", 0).map { it.id })
        assertEquals(listOf(3L), relevantMemories(memories, "hello there", 1).map { it.id })
        assertEquals("", memoryBlock(emptyList()))
        assertTrue(memoryBlock(food.let { relevantMemories(memories, "food", 1) }).contains("food spending"))
    }

    @Test
    fun suggestionsAreCheckedBeforeTheyAreOffered() {
        fun answer(text: String) = """{"reply":"ok","records":[],"remember":{"text":"$text","type":"rule","space":null}}"""
        assertEquals("I never eat out on Sundays", readSuggestion(answer("I never eat out on Sundays"), memories)!!.text)
        assertEquals(MemoryType.RULE, readSuggestion(answer("I never eat out on Sundays"), memories)!!.type)
        assertNull(readSuggestion(answer("My PIN is 4321"), memories))
        assertNull(readSuggestion(answer("Reply in short sentences"), memories))
        assertNull(readSuggestion("""{"reply":"ok","records":[]}""", memories))
    }

    @Test
    fun memoriesSurviveSavingAndCanBeSearched() {
        assertEquals(memories, decodeMemories(encodeMemories(memories)))
        assertEquals(emptyList<Memory>(), decodeMemories("not json"))
        assertEquals(listOf(1L), searchMemories(memories, "FOOD").map { it.id })
        assertEquals(listOf(3L), searchMemories(memories, "ai preference").map { it.id })
        assertEquals(4, searchMemories(memories, " ").size)
    }
}
