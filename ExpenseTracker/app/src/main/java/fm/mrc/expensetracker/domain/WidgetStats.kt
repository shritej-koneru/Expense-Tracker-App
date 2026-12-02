package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.data.Transfer
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class MonthTotal(val month: YearMonth, val income: Long, val spent: Long)

/** What the home screen widgets show, in paise. [spaceId] may be [ALL_SPACES]. */
data class WidgetStats(
    val balance: Long,
    val income: Long,
    val spent: Long,
    /** Balance not held for goals or owed to others, spread over the days left in the month. */
    val safeToday: Long,
    val goalName: String?,
    val goalPercent: Int,
    val goalLeft: Long,
    val spaceName: String,
    val spentToday: Long,
    /** Spending in last month up to the same day of the month, so a part month is compared fairly. */
    val lastMonthSameDays: Long,
    /** This month's biggest expense category and its total, or null with no spending. */
    val topCategory: Pair<String, Long>?,
    /** The last six months, oldest first, ending with this one. */
    val months: List<MonthTotal>
)

fun widgetStats(
    spaceId: Long,
    spaces: List<Space>,
    transactions: List<Transaction>,
    transfers: List<Transfer>,
    debts: List<Debt>,
    repayments: List<Repayment>,
    goals: List<Goal>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): WidgetStats {
    val summaries = summarize(spaces, transactions, transfers, debts, repayments)
        .filter { spaceId == ALL_SPACES || it.space.id == spaceId }
    val inScope = transactions.inSpace(spaceId) { it.spaceId }
    val dated = inScope.map { it to java.time.Instant.ofEpochSecond(it.date).atZone(zone).toLocalDate() }
    val thisMonth = YearMonth.from(today)
    val months = (5L downTo 0L).map { back ->
        val m = thisMonth.minusMonths(back)
        val rows = dated.filter { YearMonth.from(it.second) == m }.map { it.first }
        MonthTotal(m, rows.filter { it.isIncome }.sumOf { it.amountMinor }, rows.filterNot { it.isIncome }.sumOf { it.amountMinor })
    }
    val month = dated.filter { YearMonth.from(it.second) == thisMonth }.map { it.first }
    val expenses = dated.filterNot { it.first.isIncome }
    val scopedDebts = debts.inSpace(spaceId) { it.spaceId }
    val balance = summaries.sumOf { it.balanceMinor }
    val free = balance - reservedForGoals(goals.inSpace(spaceId) { it.spaceId }) -
        owed(scopedDebts, repayments).payable
    val daysLeft = today.lengthOfMonth() - today.dayOfMonth + 1
    val goal = goals.inSpace(spaceId) { it.spaceId }.firstOrNull { !it.completed && !it.paused }
    return WidgetStats(
        balance = balance,
        income = month.filter { it.isIncome }.sumOf { it.amountMinor },
        spent = month.filterNot { it.isIncome }.sumOf { it.amountMinor },
        safeToday = maxOf(free, 0) / daysLeft,
        goalName = goal?.name,
        goalPercent = goal?.let { goalPercent(it) } ?: 0,
        goalLeft = goal?.let { maxOf(it.targetMinor - it.savedMinor, 0) } ?: 0,
        spaceName = summaries.singleOrNull()?.takeIf { spaceId != ALL_SPACES }?.space?.name ?: "All Spaces",
        spentToday = expenses.filter { it.second == today }.sumOf { it.first.amountMinor },
        lastMonthSameDays = expenses.filter {
            YearMonth.from(it.second) == thisMonth.minusMonths(1) && it.second.dayOfMonth <= today.dayOfMonth
        }.sumOf { it.first.amountMinor },
        topCategory = month.filterNot { it.isIncome }.groupBy { it.category }
            .map { (name, rows) -> name to rows.sumOf { it.amountMinor } }
            .maxByOrNull { it.second },
        months = months
    )
}
