package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class RecommendationsTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 2)
    private fun at(m: Int, d: Int) = LocalDate.of(2026, m, d).atStartOfDay(zone).toEpochSecond()
    private fun spend(amount: Long, m: Int, d: Int, cat: String = "Food", space: Long = 1) =
        Transaction(description = "private", amountMinor = amount, isIncome = false, category = cat, date = at(m, d), spaceId = space)

    /** Food: three payments of Rs 1,000 in each of Sep, Oct and Nov. */
    private val food = listOf(9, 10, 11).flatMap { m -> (1..3).map { spend(100_000, m, it * 5) } }

    private fun data(tx: List<Transaction>, recurring: List<Recurring> = emptyList(), budgets: List<Budget> = emptyList(), selected: Long = 1) = CopilotData(
        spaces = listOf(Space(1, "Main", 0), Space(2, "Work", 0)), transactions = tx, transfers = emptyList(), budgets = budgets,
        goals = emptyList(), debts = emptyList(), repayments = emptyList(), projects = emptyList(), recurring = recurring,
        today = today, selected = selected, zone = zone
    )

    private fun rec(tx: List<Transaction>, prefs: RecPrefs = RecPrefs(), recurring: List<Recurring> = emptyList()) =
        buildRecommendations(data(tx, recurring), prefs)

    @Test
    fun needsTwoMonthsOfRecords() {
        assertFalse(rec(food.filter { it.date >= at(11, 1) }).enoughHistory)
        assertTrue(rec(food).enoughHistory)
        assertTrue(rec(food.filter { it.date >= at(11, 1) }).suggestions.isEmpty())
    }

    @Test
    fun cutsFollowTheSavingStyleAndPreferences() {
        val balanced = rec(food).suggestions.first { it.key == "cut:Food" }
        assertEquals(300_000L, balanced.baseline)
        assertEquals(30_000L, balanced.monthlySavings) // 10% of Rs 3,000
        assertEquals(270_000L, balanced.target)

        assertNull(rec(food, RecPrefs(style = SavingStyle.RELAXED)).suggestions.firstOrNull { it.key == "cut:Food" })
        val reduced = rec(food, RecPrefs(style = SavingStyle.RELAXED, reduce = setOf("Food"))).suggestions.first { it.key == "cut:Food" }
        assertEquals(30_000L, reduced.monthlySavings) // 5% doubled for a chosen category

        assertEquals(60_000L, rec(food, RecPrefs(style = SavingStyle.AGGRESSIVE)).suggestions.first { it.key == "cut:Food" }.monthlySavings)
        assertNull(rec(food, RecPrefs(protect = setOf("Food"))).suggestions.firstOrNull { it.key == "cut:Food" })
    }

    @Test
    fun essentialCategoriesAreNeverCut() {
        val bills = listOf(9, 10, 11).map { spend(500_000, it, 3, "Bills") }
        assertTrue(rec(bills).suggestions.isEmpty())
    }

    @Test
    fun smallPurchasesAreCountedOnceNotTwice() {
        val smalls = listOf(9, 10, 11).flatMap { m -> (1..10).map { spend(6_000, m, it) } } // Rs 600 a month in 10 buys
        val r = rec(food + smalls)
        val small = r.suggestions.first { it.key == "small" }
        assertEquals(15_000L, small.monthlySavings) // 25% of Rs 600
        // The Food cut is still based on Rs 3,000, not Rs 3,600.
        assertEquals(300_000L, r.suggestions.first { it.key == "cut:Food" }.baseline)
        assertEquals(30_000L + 15_000L, r.opportunity)
    }

    @Test
    fun subscriptionsAreSuggestedForReviewNotCancelled() {
        val sub = Recurring(id = 4, name = "Design tool", amountMinor = 29_900, isIncome = false, category = "Software", dayOfMonth = 5, nextDue = 0)
        val bill = Recurring(id = 5, name = "Rent", amountMinor = 800_000, isIncome = false, category = "Bills", dayOfMonth = 1, nextDue = 0)
        val s = rec(food, recurring = listOf(sub, bill)).suggestions
        assertEquals(29_900L, s.first { it.key == "sub:4" }.monthlySavings)
        assertNull(s.firstOrNull { it.key == "sub:5" })
        assertNull(rec(food, RecPrefs(protect = setOf("Software")), listOf(sub)).suggestions.firstOrNull { it.key == "sub:4" })
    }

    @Test
    fun hiddenAndAcceptedSuggestionsLeaveTheList() {
        val first = rec(food).suggestions.first { it.key == "cut:Food" }
        assertNull(rec(food, RecPrefs(hidden = setOf("cut:Food"))).suggestions.firstOrNull { it.key == "cut:Food" })
        val prefs = accept(RecPrefs(), first, YearMonth.of(2026, 12))
        val after = rec(food, prefs)
        assertNull(after.suggestions.firstOrNull { it.key == "cut:Food" })
        assertEquals("Food", after.active.single().rec.category)
        assertEquals(0L, after.active.single().spentThisMonth)
        assertEquals(prefs, accept(prefs, first, YearMonth.of(2026, 12))) // accepting twice does nothing
    }

    @Test
    fun budgetsRoundUpAndAllowEssentialsRoom() {
        val tx = food + listOf(9, 10, 11).map { spend(80_000, it, 7, "Transport") }
        val r = rec(tx)
        assertEquals(285_000L, r.budgets.first { it.category == "Food" }.recommended) // 95% of 3,000
        assertEquals(85_000L, r.budgets.first { it.category == "Transport" }.recommended) // 105% of 800 = 840 -> 850
        val withBudget = buildRecommendations(data(tx, budgets = listOf(Budget("Food", 285_000))), RecPrefs())
        assertNull(withBudget.budgets.firstOrNull { it.category == "Food" })
        assertEquals(285_000L, buildRecommendations(data(tx, budgets = listOf(Budget("Food", 100_000))), RecPrefs()).budgets.first { it.category == "Food" }.recommended)
        assertNull(rec(tx, RecPrefs(hidden = setOf("budget:Food"))).budgets.firstOrNull { it.category == "Food" })
    }

    @Test
    fun oneSpacesMoneyIsNotCountedForAnother() {
        val work = food.map { it.copy(spaceId = 2) }
        assertFalse(buildRecommendations(data(work, selected = 1), RecPrefs()).enoughHistory)
        assertTrue(buildRecommendations(data(work, selected = 2), RecPrefs()).enoughHistory)
    }

    private fun cut() = rec(food).suggestions.first { it.key == "cut:Food" }

    @Test
    fun feedbackReasonsChangeWhatIsSuggestedNext() {
        val essential = applyFeedback(RecPrefs(reduce = setOf("Food")), cut(), FeedbackReason.ESSENTIAL, today)
        assertTrue("Food" in essential.protect)
        assertFalse("Food" in essential.reduce)
        assertNull(rec(food, essential).suggestions.firstOrNull { it.key == "cut:Food" })

        val oneTime = applyFeedback(RecPrefs(), cut(), FeedbackReason.ONE_TIME, today)
        assertTrue("cut:Food" in oneTime.hidden)
        assertTrue("Food" !in oneTime.protect)

        val notRelevant = applyFeedback(RecPrefs(reduce = setOf("Food")), cut(), FeedbackReason.NOT_RELEVANT, today)
        assertFalse("Food" in notRelevant.reduce)
        assertTrue("cut:Food" in notRelevant.hidden)

        val cancelled = reasonsFor(rec(food, recurring = listOf(Recurring(id = 4, name = "Tool", amountMinor = 29_900, isIncome = false, category = "Software", dayOfMonth = 5, nextDue = 0))).suggestions.first { it.kind == RecKind.SUBSCRIPTION })
        assertTrue(FeedbackReason.CANCELLED in cancelled)
        assertFalse(FeedbackReason.CANCELLED in reasonsFor(cut()))
    }

    @Test
    fun incomeChangedBringsTheSuggestionBackAfterAMonth() {
        val prefs = applyFeedback(RecPrefs(), cut(), FeedbackReason.INCOME, today)
        assertNull(rec(food, prefs).suggestions.firstOrNull { it.key == "cut:Food" })
        val later = buildRecommendations(data(food).copy(today = today.plusDays(31)), prefs)
        assertNotNull(later.suggestions.firstOrNull { it.key == "cut:Food" })
    }

    @Test
    fun helpfulKindsAreListedFirst() {
        val sub = Recurring(id = 4, name = "Tool", amountMinor = 29_900, isIncome = false, category = "Software", dayOfMonth = 5, nextDue = 0)
        assertEquals("cut:Food", rec(food, recurring = listOf(sub)).suggestions.first().key)
        val liked = markHelpful(RecPrefs(), rec(food, recurring = listOf(sub)).suggestions.first { it.kind == RecKind.SUBSCRIPTION })
        assertEquals("sub:4", rec(food, liked, listOf(sub)).suggestions.first().key)
    }

    @Test
    fun progressMeasuresTheReductionAgainstTheBaseline() {
        val prefs = accept(RecPrefs(), cut(), YearMonth.of(2026, 12))
        val december = food + spend(100_000, 12, 3)
        val p = buildRecommendations(data(december).copy(today = LocalDate.of(2026, 12, 20)), prefs).active.single()
        assertEquals(listOf("Sep", "Oct", "Nov", "Dec"), p.labels)
        assertEquals(listOf(300_000L, 300_000L, 300_000L, 100_000L), p.monthly)
        assertEquals(155_000L, p.measured) // Rs 1,000 in 20 days is about Rs 1,550 over December
        assertEquals(145_000L, p.reduction)
        assertEquals(483, p.percent)
        // Early in the month the last finished month is the measure, so nothing has changed yet.
        val early = buildRecommendations(data(december), prefs).active.single()
        assertEquals(0L, early.reduction)
        // A rise is shown as a negative reduction.
        val worse = buildRecommendations(data(food + spend(900_000, 12, 3)).copy(today = LocalDate.of(2026, 12, 20)), prefs).active.single()
        assertTrue(worse.reduction!! < 0)
    }

    @Test
    fun smallPurchaseSuggestionsCanBeTrackedToo() {
        val smalls = listOf(9, 10, 11).flatMap { m -> (1..10).map { spend(6_000, m, it) } }
        val small = rec(food + smalls).suggestions.first { it.key == "small" }
        val p = buildRecommendations(data(food + smalls), accept(RecPrefs(), small, YearMonth.of(2026, 12))).active.single()
        assertEquals("*small", p.rec.category)
        assertEquals(60_000L, p.monthly[2])
    }

    @Test
    fun explanationPromptsCarryPreferencesButNoNotes() {
        val ask = rec(food, RecPrefs(protect = setOf("Health"), reduce = setOf("Shopping"))).suggestions.first { it.key == "cut:Food" }.ask
        assertTrue(ask.contains("Balanced"))
        assertTrue(ask.contains("protect Health"))
        assertTrue(ask.contains("reduce Shopping"))
        assertFalse(ask.contains("private"))
        assertTrue(rec(food).budgets.first().ask.contains("Explain"))
    }

    @Test
    fun activeRecordsSurviveSaving() {
        val a = ActiveRec("cut:Food", "Trim Food | a lot", "Food", 300_000, 270_000, "2026-12")
        assertEquals(a.copy(title = "Trim Food   a lot"), decodeActive(encodeActive(a)))
        assertNotNull(decodeActive(encodeActive(a.copy(category = ""))))
        assertNull(decodeActive("broken"))
    }
}
