package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Transaction
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth

enum class ReportKind { MONTH, YEAR }

data class CategoryShare(val category: String, val amount: Long, val percent: Double)

/** Purchases below this count as "small": Rs 100, in paise. */
const val SMALL_PURCHASE = 10_000L

/**
 * Everything a report shows for one month or year, in paise. Only real income and spending count:
 * transfers, loans and repayments, and money set aside for goals are kept in other tables and never
 * reach these totals.
 */
data class ReportStats(
    val kind: ReportKind,
    val start: LocalDate,
    val endExclusive: LocalDate,
    /** Days of the period that have happened so far. A month in progress is not padded with future days. */
    val daysCounted: Int,
    val income: Long,
    val expenses: Long,
    val transactionCount: Int,
    /** Days that had no recorded expense. They may include days the user forgot to log. */
    val noSpendDays: Int,
    val longestNoSpendStreak: Int,
    val topCategories: List<CategoryShare>,
    val biggest: Transaction?,
    val avgDaily: Long,
    val smallCount: Int,
    val smallTotal: Long,
    val weekdayPerDay: Long,
    val weekendPerDay: Long,
    /** Spending in the period before, or null if nothing was recorded then. */
    val previousExpenses: Long?,
    val budgetsWithin: Int,
    val budgetsOver: Int,
    /** Money received back from people you lent to, and money you repaid, within the period. */
    val settlementsReceived: Long,
    val settlementsRepaid: Long,
    val projectRevenue: Long,
    val projectExpenses: Long,
    val goalsCompleted: Int,
    val projectsCompleted: Int,
    /** Twelve monthly totals for a year, empty for a month. */
    val monthlyExpenses: List<Long>,
    val dailyExpenses: Map<LocalDate, Long>,
    val milestones: List<String>
) {
    val retained: Long get() = income - expenses

    /** Share of income kept, or null when nothing was earned. */
    val savingsRate: Double? get() = if (income > 0) retained * 100.0 / income else null

    /** Negative means spending fell. Null without a previous period to compare with. */
    val expenseChangePercent: Double?
        get() = previousExpenses?.takeIf { it > 0 }?.let { (expenses - it) * 100.0 / it }
}

fun periodStart(kind: ReportKind, anchor: LocalDate): LocalDate =
    if (kind == ReportKind.MONTH) anchor.withDayOfMonth(1) else anchor.withDayOfYear(1)

fun periodEnd(kind: ReportKind, start: LocalDate): LocalDate =
    if (kind == ReportKind.MONTH) start.plusMonths(1) else start.plusYears(1)

fun reportTitle(kind: ReportKind, start: LocalDate): String =
    if (kind == ReportKind.MONTH) {
        YearMonth.from(start).month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) + " " + start.year
    } else start.year.toString()

fun reportStats(
    kind: ReportKind,
    anchor: LocalDate,
    transactions: List<Transaction>,
    budgets: List<Budget>,
    debts: List<Debt>,
    repayments: List<Repayment>,
    goals: List<Goal>,
    projects: List<Project>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): ReportStats {
    val start = periodStart(kind, anchor)
    val end = periodEnd(kind, start)
    fun day(seconds: Long) = Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()
    fun inPeriod(d: LocalDate, from: LocalDate, to: LocalDate) = !d.isBefore(from) && d.isBefore(to)

    val rows = transactions.filter { inPeriod(day(it.date), start, end) }
    val spending = rows.filterNot { it.isIncome }
    val income = rows.filter { it.isIncome }.sumOf { it.amountMinor }
    val expenses = spending.sumOf { it.amountMinor }

    val counted = minOf(end, today.plusDays(1))
    val daysCounted = maxOf(0L, counted.toEpochDay() - start.toEpochDay()).toInt()
    val perDay = spending.groupBy { day(it.date) }.mapValues { (_, list) -> list.sumOf { it.amountMinor } }
    val dates = (0 until daysCounted).map { start.plusDays(it.toLong()) }
    val quiet = dates.map { it !in perDay }
    var streak = 0
    var longest = 0
    quiet.forEach { if (it) { streak++; longest = maxOf(longest, streak) } else streak = 0 }

    val top = spending.groupBy { it.category }
        .map { (category, list) -> category to list.sumOf { it.amountMinor } }
        .sortedByDescending { it.second }
        .take(5)
        .map { CategoryShare(it.first, it.second, if (expenses > 0) it.second * 100.0 / expenses else 0.0) }

    val weekend = dates.filter { it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY }
    val weekdays = dates - weekend.toSet()
    fun average(days: List<LocalDate>) = if (days.isEmpty()) 0L else days.sumOf { perDay[it] ?: 0L } / days.size

    val previousStart = if (kind == ReportKind.MONTH) start.minusMonths(1) else start.minusYears(1)
    val previous = transactions.filter { !it.isIncome && inPeriod(day(it.date), previousStart, start) }
    val previousExpenses = previous.takeIf { it.isNotEmpty() }?.sumOf { it.amountMinor }

    // Budgets are monthly limits, so they only mean something for a month.
    val limits = budgets.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.limitMinor } }
    val spentByCategory = spending.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amountMinor } }
    val over = if (kind == ReportKind.MONTH) limits.count { (c, limit) -> (spentByCategory[c] ?: 0L) > limit } else 0
    val within = if (kind == ReportKind.MONTH) limits.size - over else 0

    val debtById = debts.associateBy { it.id }
    val settled = repayments.filter { inPeriod(day(it.date), start, end) }
    val received = settled.filter { debtById[it.debtId]?.lent == true }.sumOf { it.amountMinor }
    val repaid = settled.filter { debtById[it.debtId]?.lent == false }.sumOf { it.amountMinor }

    val project = rows.filter { it.projectId != 0L }
    val small = spending.filter { it.amountMinor < SMALL_PURCHASE }
    val goalsDone = goals.count { it.completed }

    val monthly = if (kind == ReportKind.YEAR) {
        (1..12).map { m -> spending.filter { day(it.date).monthValue == m }.sumOf { it.amountMinor } }
    } else emptyList()

    val stats = ReportStats(
        kind = kind, start = start, endExclusive = end, daysCounted = daysCounted,
        income = income, expenses = expenses, transactionCount = rows.size,
        noSpendDays = quiet.count { it }, longestNoSpendStreak = longest,
        topCategories = top, biggest = spending.maxByOrNull { it.amountMinor },
        avgDaily = if (daysCounted > 0) expenses / daysCounted else 0,
        smallCount = small.size, smallTotal = small.sumOf { it.amountMinor },
        weekdayPerDay = average(weekdays), weekendPerDay = average(weekend),
        previousExpenses = previousExpenses,
        budgetsWithin = within, budgetsOver = over,
        settlementsReceived = received, settlementsRepaid = repaid,
        projectRevenue = project.filter { it.isIncome }.sumOf { it.amountMinor },
        projectExpenses = project.filterNot { it.isIncome }.sumOf { it.amountMinor },
        goalsCompleted = goalsDone,
        projectsCompleted = projects.count { it.completed },
        monthlyExpenses = monthly, dailyExpenses = perDay, milestones = emptyList()
    )
    return stats.copy(milestones = milestones(stats))
}

private fun milestones(s: ReportStats): List<String> = buildList {
    s.savingsRate?.takeIf { it >= 20 }?.let { add("You kept %.0f%% of your income.".format(it)) }
    s.expenseChangePercent?.takeIf { it < 0 }?.let { add("You spent %.0f%% less than the period before.".format(-it)) }
    if (s.longestNoSpendStreak >= 3) add("${s.longestNoSpendStreak} days in a row with no recorded spending.")
    if (s.budgetsOver == 0 && s.budgetsWithin > 0) add("You stayed within every budget.")
    if (s.goalsCompleted > 0) add("${s.goalsCompleted} savings goal(s) completed so far.")
}

/**
 * A plain text report for sharing or PDF. With [hideAmounts] it gives only percentages and counts,
 * so it can be shared without revealing how much money there is.
 */
fun reportText(s: ReportStats, hideAmounts: Boolean): String = buildString {
    fun money(value: Long) = if (hideAmounts) "hidden" else formatMoney(value)
    appendLine(reportTitle(s.kind, s.start) + " money report")
    appendLine()
    if (!hideAmounts) {
        appendLine("Total income: ${formatMoney(s.income)}")
        appendLine("Total expenses: ${formatMoney(s.expenses)}")
        appendLine("Kept: ${formatMoney(s.retained)}")
    }
    s.savingsRate?.let { appendLine("Savings rate: %.1f%%".format(it)) }
    appendLine("Transactions: ${s.transactionCount}")
    appendLine("Days without recorded spending: ${s.noSpendDays} of ${s.daysCounted}")
    s.expenseChangePercent?.let {
        appendLine((if (it <= 0) "Spending down %.1f%%" else "Spending up %.1f%%").format(kotlin.math.abs(it)) + " on the period before")
    }
    if (s.topCategories.isNotEmpty()) {
        appendLine()
        appendLine("Top categories")
        s.topCategories.forEach {
            appendLine("  ${it.category}: %.1f%%".format(it.percent) + if (hideAmounts) "" else " (${formatMoney(it.amount)})")
        }
    }
    if (!hideAmounts) {
        s.biggest?.let { appendLine(); appendLine("Biggest purchase: ${formatMoney(it.amountMinor)} (${it.description.ifBlank { it.category }})") }
        if (s.avgDaily > 0) appendLine("Average daily spending: ${formatMoney(s.avgDaily)}")
        if (s.smallCount > 0) appendLine("Small purchases under Rs 100: ${s.smallCount} totalling ${formatMoney(s.smallTotal)}")
        if (s.weekdayPerDay > 0 || s.weekendPerDay > 0) {
            appendLine("Per day: ${formatMoney(s.weekdayPerDay)} on weekdays, ${formatMoney(s.weekendPerDay)} on weekends")
        }
    }
    if (s.budgetsWithin + s.budgetsOver > 0) appendLine("Budgets: ${s.budgetsWithin} within, ${s.budgetsOver} over")
    if (s.settlementsReceived > 0) appendLine("Received back from others: ${money(s.settlementsReceived)}")
    if (s.settlementsRepaid > 0) appendLine("Repaid to others: ${money(s.settlementsRepaid)}")
    if (s.projectRevenue > 0 || s.projectExpenses > 0) {
        appendLine("Project revenue: ${money(s.projectRevenue)}, project expenses: ${money(s.projectExpenses)}")
    }
    if (s.milestones.isNotEmpty()) {
        appendLine()
        appendLine("Milestones")
        s.milestones.forEach { appendLine("  $it") }
    }
}.trimEnd()

/** The report's numbers as CSV, one metric per row. */
fun reportCsv(s: ReportStats): String = buildString {
    appendLine("Metric,Value")
    fun row(name: String, value: String) = appendLine("$name,$value")
    row("Period", reportTitle(s.kind, s.start))
    row("Total income", amountToInput(s.income))
    row("Total expenses", amountToInput(s.expenses))
    row("Kept", amountToInput(s.retained))
    row("Savings rate percent", s.savingsRate?.let { "%.1f".format(it) } ?: "")
    row("Transactions", s.transactionCount.toString())
    row("Days without recorded spending", s.noSpendDays.toString())
    row("Average daily spending", amountToInput(s.avgDaily))
    row("Small purchases count", s.smallCount.toString())
    row("Small purchases total", amountToInput(s.smallTotal))
    s.topCategories.forEach { row("Category: " + it.category.replace(',', ' '), amountToInput(it.amount)) }
    s.dailyExpenses.toSortedMap().forEach { (d, v) -> row("Spent on $d", amountToInput(v)) }
}
