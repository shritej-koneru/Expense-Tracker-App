package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.data.Transfer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpacesTest {
    private val freelancing = Space(1, "Freelancing", 0, openingMinor = 0)
    private val savings = Space(2, "Savings", 0, openingMinor = 1_200_000)
    private fun tx(space: Long, income: Boolean, rupees: Long) =
        Transaction(description = "", amountMinor = rupees * 100, isIncome = income, category = "c", date = 0, spaceId = space)

    private val rows = listOf(tx(1, true, 20_000), tx(1, false, 10_000))

    @Test
    fun transferMovesBalancesButNotInOrOut() {
        val before = summarize(listOf(freelancing, savings), rows, emptyList())
        val move = Transfer(fromSpace = 1, toSpace = 2, amountMinor = 200_000, date = 0)
        val after = summarize(listOf(freelancing, savings), rows, listOf(move))
        assertEquals(1_000_000L, before[0].balanceMinor)
        assertEquals(800_000L, after[0].balanceMinor)
        assertEquals(1_400_000L, after[1].balanceMinor)
        assertEquals(before.combinedBalance(), after.combinedBalance())
        assertEquals(before.map { it.inMinor to it.outMinor }, after.map { it.inMinor to it.outMinor })
    }

    @Test
    fun spaceNames() {
        assertNull(cleanSpaceName("  ", emptyList()))
        assertNull(cleanSpaceName("savings", listOf("Savings")))
        assertEquals("Trip", cleanSpaceName(" Trip ", listOf("Savings")))
    }

    @Test
    fun newRecordsGoToSelectedOrLastUsedSpace() {
        assertEquals(2L, targetSpace(2, 1, listOf(1, 2)))
        assertEquals(2L, targetSpace(ALL_SPACES, 2, listOf(1, 2)))
        assertEquals(1L, targetSpace(ALL_SPACES, 9, listOf(1, 2)))
    }
}

class PurchasePlanTest {
    @Test
    fun dailyAllowanceFallsAfterPurchase() {
        // Rs 5,000 balance, Rs 800 upcoming, Rs 500 protected, Rs 2,499 price, 15 days.
        val plan = purchasePlan(500_000, 80_000, 50_000, 249_900, 15)
        assertEquals(370_000L, plan.before)
        assertEquals(120_100L, plan.after)
        assertEquals(24_666L, plan.perDayBefore)
        assertEquals(8_006L, plan.perDayAfter)
        assertEquals(-130_000L, purchasePlan(0, 0, 0, 130_000, 0).after)
    }
}

class GoalTest {
    private val today = java.time.LocalDate.of(2026, 1, 1)
    private fun goal(saved: Long, days: Long, done: Boolean = false, space: Long = 1) = Goal(
        name = "g", color = 0, targetMinor = 1_000_000, savedMinor = saved,
        deadlineDay = if (days == 0L) 0 else today.toEpochDay() + days, completed = done, spaceId = space
    )

    @Test
    fun needSpreadsRemainingOverTheDeadline() {
        // Rs 2,500 saved of Rs 10,000 leaves Rs 7,500; 150 days is five months.
        val need = goalNeed(goal(250_000, 150), today)
        assertEquals(750_000L, need.remaining)
        assertEquals(150_000L, need.perMonth)
        assertEquals(35_000L, need.perWeek)
        assertEquals(5_000L, need.perDay)
        assertEquals(null, goalNeed(goal(0, 0), today).perMonth)
    }

    @Test
    fun reservedIgnoresCompletedGoalsAndOtherSpaces() {
        val goals = listOf(goal(100, 0), goal(200, 0, done = true), goal(400, 0, space = 2))
        assertEquals(500L, reservedForGoals(goals))
        assertEquals(100L, reservedForGoals(goals, space = 1))
    }
}

class SettlementTest {
    private val space = Space(1, "Main", 0, openingMinor = 100_000)
    private val lent = Debt(1, "A", 50_000, lent = true, date = 0)
    private val borrowed = Debt(2, "B", 60_000, lent = false, date = 0)

    @Test
    fun lendingAndRepayingMoveCashButNeverIncomeOrSpending() {
        val none = summarize(listOf(space), emptyList(), emptyList()).single()
        val after = summarize(listOf(space), emptyList(), emptyList(), listOf(lent, borrowed), emptyList()).single()
        // Lend 500 (-500), borrow 600 (+600).
        assertEquals(none.balanceMinor - 50_000 + 60_000, after.balanceMinor)
        assertEquals(0L, after.inMinor)
        assertEquals(0L, after.outMinor)
        val repaid = summarize(
            listOf(space), emptyList(), emptyList(), listOf(lent, borrowed),
            listOf(Repayment(1, 1, 20_000, 0), Repayment(2, 2, 60_000, 0))
        ).single()
        // 200 comes back in, 600 goes out.
        assertEquals(after.balanceMinor + 20_000 - 60_000, repaid.balanceMinor)
        assertEquals(0L, repaid.inMinor)
    }

    @Test
    fun owedTotalsUseWhatIsStillUnpaid() {
        val owed = owed(listOf(lent, borrowed), listOf(Repayment(1, 1, 20_000, 0)))
        assertEquals(30_000L, owed.receivable)
        assertEquals(60_000L, owed.payable)
        assertEquals(-30_000L, owed.net)
    }

    @Test
    fun billSplitAddsUpToThePaisa() {
        assertEquals(listOf(300_00L, 300_00L, 300_00L, 300_00L), splitBill(1200_00, listOf(1, 1, 1, 1)))
        assertEquals(listOf(334L, 333L, 333L), splitBill(1000, listOf(1, 1, 1)))
        // 40% / 60% of Rs 1,000.
        assertEquals(listOf(400_00L, 600_00L), splitBill(1000_00, listOf(40_00, 60_00)))
        assertEquals(1001L, splitBill(1001, listOf(1, 1, 1, 1, 1, 1, 7)).sum())
    }
}
