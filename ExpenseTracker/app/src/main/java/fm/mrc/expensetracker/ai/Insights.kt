package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.domain.SMALL_PURCHASE
import fm.mrc.expensetracker.domain.byCategory
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.goalPercent
import fm.mrc.expensetracker.domain.inMonth
import fm.mrc.expensetracker.domain.localDateTime
import fm.mrc.expensetracker.domain.outstanding
import fm.mrc.expensetracker.domain.owed
import fm.mrc.expensetracker.domain.projectStats
import fm.mrc.expensetracker.domain.totals
import fm.mrc.expensetracker.domain.unpaidRecurring
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/*
 * Observations worked out on the phone from the user's records. No AI and no network: the
 * dashboard works offline and costs nothing. Each rule needs a minimum amount of data so a
 * single entry cannot cause a misleading alarm. Keys include the month or the thing they
 * are about, so dismissing one does not hide the same problem next month.
 */

enum class Severity { ALERT, WATCH, GOOD, INFO }

/** Where "View" leads. */
enum class InsightTarget { BUDGETS, TOOLS, NONE }

data class Insight(
    val key: String,
    val severity: Severity,
    val title: String,
    val body: String,
    val target: InsightTarget = InsightTarget.NONE,
    /** Sent to the Financial Copilot by "Ask AI". It never contains notes or client names. */
    val ask: String
)

private const val MAX_INSIGHTS = 12

/** Insights not dismissed, and not snoozed past [today]. [hidden] maps a key to the last day it stays hidden. */
fun visibleInsights(all: List<Insight>, hidden: Map<String, Long>, today: LocalDate): List<Insight> =
    all.filter { (hidden[it.key] ?: Long.MIN_VALUE) < today.toEpochDay() }

fun buildInsights(d: CopilotData): List<Insight> {
    val s = Scope(d)
    val today = d.today
    val month = YearMonth.from(today)
    val last = month.minusMonths(1)
    val out = mutableListOf<Insight>()

    val rows = s.transactions.inMonth(month, d.zone)
    val expenses = rows.filterNot { it.isIncome }
    val dayNumber = today.dayOfMonth
    val daysLeft = month.lengthOfMonth() - dayNumber + 1

    // Budgets: over, close, or on pace to be exceeded.
    val spentBy = rows.byCategory(isIncome = false).toMap()
    s.budgets.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.limitMinor } }.forEach { (cat, limit) ->
        if (limit <= 0) return@forEach
        val spent = spentBy[cat] ?: 0L
        val percent = spent * 100 / limit
        val ask = "My $cat budget needs attention this month. What can I do?"
        when {
            spent > limit -> out += Insight(
                "budget-over:$cat:$month", Severity.ALERT, "$cat budget exceeded",
                "You have spent ${formatMoney(spent)} of ${formatMoney(limit)}, ${formatMoney(spent - limit)} over.",
                InsightTarget.BUDGETS, ask
            )
            percent >= 80 -> out += Insight(
                "budget-near:$cat:$month", Severity.WATCH, "$cat budget is at $percent%",
                "${formatMoney(limit - spent)} is left for ${daysLeft} day(s), about ${formatMoney((limit - spent) / daysLeft)} a day.",
                InsightTarget.BUDGETS, ask
            )
            dayNumber >= 7 && spent * month.lengthOfMonth() / dayNumber > limit -> out += Insight(
                "budget-pace:$cat:$month", Severity.WATCH, "$cat is on pace to exceed its budget",
                "At this pace you will spend about ${formatMoney(spent * month.lengthOfMonth() / dayNumber)} against " +
                    "${formatMoney(limit)}. Keep it near ${formatMoney((limit - spent) / daysLeft)} a day for the rest of the month.",
                InsightTarget.BUDGETS, ask
            )
        }
    }

    // Spending against the same days last month.
    if (dayNumber >= 7) {
        val before = s.transactions.inMonth(last, d.zone).filterNot { it.isIncome }
            .filter { it.localDateTime(d.zone).dayOfMonth <= dayNumber }
        val now = expenses.sumOf { it.amountMinor }
        val then = before.sumOf { it.amountMinor }
        if (then >= 50_000 && now >= 20_000) {
            val change = (now - then) * 100 / then
            if (change >= 25) out += Insight(
                "spend-up:$month", Severity.WATCH, "Spending is up $change% on last month",
                "${formatMoney(now)} so far, against ${formatMoney(then)} by the same day last month.",
                InsightTarget.NONE, "Why is my spending up compared with last month, and what can I cut?"
            ) else if (change <= -25) out += Insight(
                "spend-down:$month", Severity.GOOD, "Spending is down ${-change}% on last month",
                "${formatMoney(now)} so far, against ${formatMoney(then)} by the same day last month.",
                InsightTarget.NONE, "My spending is down this month. What changed?"
            )
        }
        val thenBy = before.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amountMinor } }
        spentBy.mapNotNull { (cat, amount) ->
            val prev = thenBy[cat] ?: return@mapNotNull null
            if (prev > 0 && amount - prev >= 30_000 && (amount - prev) * 100 / prev >= 30) Triple(cat, amount, prev) else null
        }.maxByOrNull { it.second - it.third }?.let { (cat, amount, prev) ->
            out += Insight(
                "cat-up:$cat:$month", Severity.WATCH, "$cat spending is up ${(amount - prev) * 100 / prev}%",
                "${formatMoney(amount)} so far, against ${formatMoney(prev)} by the same day last month.",
                InsightTarget.NONE, "Why is my $cat spending higher than last month?"
            )
        }
    }

    // Income fell between the last two finished months.
    val incomeLast = s.transactions.inMonth(last, d.zone).totals().income
    val incomeBefore = s.transactions.inMonth(last.minusMonths(1), d.zone).totals().income
    if (incomeBefore >= 100_000 && incomeLast * 100 <= incomeBefore * 70) out += Insight(
        "income-down:$last", Severity.INFO, "Income fell last month",
        "${formatMoney(incomeLast)} came in, down from ${formatMoney(incomeBefore)} the month before.",
        InsightTarget.NONE, "My income dropped last month. How should I plan?"
    )

    // Bills due within a week, and whether free money covers what is left this month.
    val dueSoon = s.recurring.filter { !it.isIncome && it.nextDue <= today.toEpochDay() + 7 }
    val free = s.balance - s.reserved
    if (dueSoon.isNotEmpty()) {
        val total = dueSoon.sumOf { it.amountMinor }
        val first = dueSoon.minOf { it.nextDue } - today.toEpochDay()
        val covered = free >= total
        out += Insight(
            "bills:${dueSoon.minOf { it.nextDue }}", if (covered) Severity.WATCH else Severity.ALERT,
            "${dueSoon.size} payment(s) due within a week",
            "${formatMoney(total)} in total" + when {
                first < 0 -> ", the first is overdue." else -> ", the first in $first day(s)."
            } + if (covered) "" else " Your free money is ${formatMoney(maxOf(free, 0))}.",
            InsightTarget.TOOLS, "I have bills due soon. Can I afford them and my plans this month?"
        )
    }
    val upcoming = unpaidRecurring(s.recurring, month.atEndOfMonth()) + owed(s.debts, s.repayments).payable
    if (upcoming > 0 && free < upcoming) out += Insight(
        "low-funds:$month", Severity.ALERT, "Free money may not cover what is due",
        "${formatMoney(maxOf(free, 0))} is free now, with ${formatMoney(upcoming)} still to pay this month.",
        InsightTarget.TOOLS, "My free money may not cover upcoming payments. What should I do?"
    )

    // Settlements and client payments.
    val day = today.toEpochDay()
    val lateOwed = s.debts.filter { it.lent && it.dueDay != 0L && it.dueDay < day && it.outstanding(s.repayments) > 0 }
    if (lateOwed.isNotEmpty()) out += Insight(
        "owed-late:${lateOwed.minOf { it.dueDay }}", Severity.WATCH,
        "${formatMoney(lateOwed.sumOf { it.outstanding(s.repayments) })} owed to you is overdue",
        "${lateOwed.size} settlement(s) are past their due date.", InsightTarget.TOOLS,
        "Some money owed to me is overdue. How should I follow up?"
    )
    val lateOwe = s.debts.filter { !it.lent && it.dueDay != 0L && it.dueDay < day && it.outstanding(s.repayments) > 0 }
    if (lateOwe.isNotEmpty()) out += Insight(
        "owe-late:${lateOwe.minOf { it.dueDay }}", Severity.ALERT,
        "You owe ${formatMoney(lateOwe.sumOf { it.outstanding(s.repayments) })} past the due date",
        "${lateOwe.size} settlement(s) are overdue.", InsightTarget.TOOLS, "I have overdue repayments. How can I clear them?"
    )
    val latePending = s.pending.filter { it.dueDay < day }
    val lateProjects = s.projects.filter { projectStats(it, s.transactions, today).overdue }
    val clientLate = latePending.sumOf { it.amountMinor } + lateProjects.sumOf { projectStats(it, s.transactions, today).outstanding }
    if (latePending.isNotEmpty() || lateProjects.isNotEmpty()) out += Insight(
        "client-late:$month", Severity.WATCH, "${formatMoney(clientLate)} in client payments is overdue",
        "${latePending.size + lateProjects.size} payment(s) are past their due date.", InsightTarget.TOOLS,
        "Some client payments are overdue. What should I do?"
    )

    // Project costs against what was agreed.
    s.projects.filter { !it.completed }.forEach { p ->
        val st = projectStats(p, s.transactions, today)
        when {
            p.budgetMinor > 0 && st.expenses > p.budgetMinor -> out += Insight(
                "proj-budget:${p.id}", Severity.ALERT, "A project is over its cost budget",
                "${p.name.take(40)}: ${formatMoney(st.expenses)} spent against a ${formatMoney(p.budgetMinor)} budget.",
                InsightTarget.TOOLS, "One of my projects is over its cost budget. How is its profit?"
            )
            p.agreedMinor > 0 && st.expenses * 100 / p.agreedMinor >= 80 -> out += Insight(
                "proj-cost:${p.id}", Severity.WATCH, "Project costs are near the agreed amount",
                "${p.name.take(40)}: ${formatMoney(st.expenses)} spent against ${formatMoney(p.agreedMinor)} agreed.",
                InsightTarget.TOOLS, "A project's costs are close to what the client agreed to pay. How is its profit?"
            )
        }
    }

    // Savings goals.
    s.goals.filter { !it.completed && !it.paused && it.targetMinor > 0 }.forEach { g ->
        val percent = goalPercent(g)
        val remaining = g.targetMinor - g.savedMinor
        val milestone = listOf(100, 90, 75, 50).firstOrNull { percent >= it }
        if (milestone != null) out += Insight(
            "goal-m:${g.id}:$milestone", Severity.GOOD,
            if (milestone == 100) "A savings goal is fully funded" else "A savings goal is $milestone% funded",
            "${g.name.take(40)}: " + if (milestone == 100) "${formatMoney(g.savedMinor)} saved." else "${formatMoney(remaining)} to go.",
            InsightTarget.TOOLS, "How is my savings goal doing?"
        )
        val left = g.deadlineDay - day
        if (g.deadlineDay != 0L && left in 0..30 && remaining > 0) out += Insight(
            "goal-due:${g.id}", Severity.WATCH, "A savings goal is due in $left day(s)",
            "${g.name.take(40)}: ${formatMoney(remaining)} still to save.", InsightTarget.TOOLS,
            "A savings goal is due soon. How can I reach it?"
        )
    }

    // Habits.
    val small = expenses.filter { it.amountMinor < SMALL_PURCHASE }
    if (small.size >= 8 && small.sumOf { it.amountMinor } >= 50_000) out += Insight(
        "small:$month", Severity.INFO, "Small purchases are adding up",
        "${small.size} purchases under ${formatMoney(SMALL_PURCHASE)} total ${formatMoney(small.sumOf { it.amountMinor })} this month.",
        InsightTarget.NONE, "My small purchases add up. Where can I save?"
    )
    val total = expenses.sumOf { it.amountMinor }
    val weekend = expenses.filter { it.localDateTime(d.zone).dayOfWeek.let { w -> w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY } }
    if (expenses.size >= 8 && total >= 100_000 && weekend.sumOf { it.amountMinor } * 100 / total >= 50) out += Insight(
        "weekend:$month", Severity.INFO, "Most spending happens on weekends",
        "${weekend.sumOf { it.amountMinor } * 100 / total}% of this month's spending was on a Saturday or Sunday.",
        InsightTarget.NONE, "Most of my spending is on weekends. How can I plan for it?"
    )

    // Every budget kept last month.
    val lastSpent = s.transactions.inMonth(last, d.zone).byCategory(isIncome = false).toMap()
    val limits = s.budgets.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.limitMinor } }.filterValues { it > 0 }
    if (limits.size >= 2 && limits.all { (c, l) -> (lastSpent[c] ?: 0L) <= l } && lastSpent.isNotEmpty()) out += Insight(
        "ach:$last", Severity.GOOD, "You stayed within every budget last month",
        "All ${limits.size} budgets were kept.", InsightTarget.BUDGETS, "I kept all my budgets last month. How do I keep it up?"
    )

    return out.distinctBy { it.key }.sortedBy { it.severity.ordinal }.take(MAX_INSIGHTS)
}
