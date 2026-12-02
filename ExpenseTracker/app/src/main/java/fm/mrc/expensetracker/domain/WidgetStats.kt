package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.data.Transfer
import java.time.LocalDate
import java.time.ZoneId

/** What the home screen widgets show, in paise. [spaceId] may be [ALL_SPACES]. */
data class WidgetStats(
    val balance: Long,
    val income: Long,
    val spent: Long,
    /** Balance not held for goals or owed to others, spread over the days left in the month. */
    val safeToday: Long,
    val goalName: String?,
    val goalPercent: Int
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
    val month = inScope.filter {
        java.time.Instant.ofEpochSecond(it.date).atZone(zone).toLocalDate().let { d ->
            d.year == today.year && d.month == today.month
        }
    }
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
        goalPercent = goal?.let { goalPercent(it) } ?: 0
    )
}
