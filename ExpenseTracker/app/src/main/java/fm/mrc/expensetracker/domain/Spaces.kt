package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.data.Transfer

/** Space 1 holds everything recorded before Spaces existed. */
const val MAIN_SPACE_ID = 1L

/** The "All Spaces" choice. Real Spaces start at 1. */
const val ALL_SPACES = 0L

val DEFAULT_SPACE = Space(MAIN_SPACE_ID, "Main", 0xFF0B6E4FL)

val SPACE_COLORS = listOf(
    0xFF0B6E4FL, 0xFF1565C0L, 0xFF8E24AAL, 0xFFE65100L,
    0xFFC62828L, 0xFF00838FL, 0xFF6D4C41L, 0xFF455A64L
)

data class SpaceSummary(val space: Space, val balanceMinor: Long, val inMinor: Long, val outMinor: Long)

/**
 * One row per Space. In and Out are real income and spending only; the balance also counts
 * the opening balance and transfers, which is why a transfer moves balances but not In or Out.
 */
fun summarize(
    spaces: List<Space>,
    transactions: List<Transaction>,
    transfers: List<Transfer>,
    debts: List<Debt> = emptyList(),
    repayments: List<Repayment> = emptyList()
): List<SpaceSummary> = spaces.map { space ->
    val own = transactions.filter { it.spaceId == space.id }
    val income = own.filter { it.isIncome }.sumOf { it.amountMinor }
    val spent = own.filterNot { it.isIncome }.sumOf { it.amountMinor }
    val moved = transfers.filter { it.toSpace == space.id }.sumOf { it.amountMinor } -
        transfers.filter { it.fromSpace == space.id }.sumOf { it.amountMinor }
    val ownDebts = debts.filter { it.spaceId == space.id }
    val lending = cashEffect(ownDebts, repayments.filter { r -> ownDebts.any { it.id == r.debtId } })
    SpaceSummary(space, space.openingMinor + income - spent + moved + lending, income, spent)
}

fun List<SpaceSummary>.combinedBalance(): Long = sumOf { it.balanceMinor }

/** The transfers that touch [selected]; all of them for [ALL_SPACES]. */
fun List<Transfer>.inSpace(selected: Long): List<Transfer> =
    if (selected == ALL_SPACES) this else filter { it.fromSpace == selected || it.toSpace == selected }

fun <T> List<T>.inSpace(selected: Long, spaceOf: (T) -> Long): List<T> =
    if (selected == ALL_SPACES) this else filter { spaceOf(it) == selected }

/** Where a new record goes: the selected Space, or the last one used when viewing All Spaces. */
fun targetSpace(selected: Long, lastUsed: Long, known: List<Long>): Long = when {
    selected != ALL_SPACES && selected in known -> selected
    lastUsed in known -> lastUsed
    else -> known.firstOrNull() ?: MAIN_SPACE_ID
}

/** A usable Space name, or null when it is empty, too long or already used. */
fun cleanSpaceName(raw: String, others: List<String>): String? {
    val name = raw.trim()
    if (name.isEmpty() || name.length > 30) return null
    return name.takeUnless { n -> others.any { it.equals(n, ignoreCase = true) } }
}

/** Money held for goals that are not finished. It is part of the balance, just not free to spend. */
fun reservedForGoals(goals: List<Goal>, space: Long? = null): Long =
    goals.filter { !it.completed && (space == null || it.spaceId == space) }.sumOf { it.savedMinor }

/** What is left to save and what that means per month, week and day. Null rates: no usable deadline. */
data class GoalNeed(val remaining: Long, val perMonth: Long?, val perWeek: Long?, val perDay: Long?)

fun goalNeed(goal: Goal, today: java.time.LocalDate): GoalNeed {
    val remaining = maxOf(goal.targetMinor - goal.savedMinor, 0)
    val days = goal.deadlineDay - today.toEpochDay()
    if (goal.deadlineDay == 0L || days < 1 || remaining == 0L) return GoalNeed(remaining, null, null, null)
    fun per(span: Long) = (remaining * span + days - 1) / days
    return GoalNeed(remaining, per(30), per(7), per(1))
}

fun goalPercent(goal: Goal): Int = (goal.savedMinor * 100 / goal.targetMinor).toInt().coerceIn(0, 100)
