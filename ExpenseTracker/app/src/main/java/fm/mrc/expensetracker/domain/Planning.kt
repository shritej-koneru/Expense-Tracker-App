package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

/** The due date one month after [due], keeping the intended day where the month is long enough. */
fun followingDue(due: LocalDate, dayOfMonth: Int): LocalDate {
    val next = YearMonth.from(due).plusMonths(1)
    return next.atDay(minOf(dayOfMonth, next.lengthOfMonth()))
}

/** Recurring expenses still unpaid up to [end], counting every missed month. */
fun unpaidRecurring(items: List<Recurring>, end: LocalDate): Long =
    items.filter { !it.isIncome }.sumOf { item ->
        generateSequence(LocalDate.ofEpochDay(item.nextDue)) { followingDue(it, item.dayOfMonth) }
            .takeWhile { it <= end }
            .take(120) // A very old due date must not loop for long.
            .count() * item.amountMinor
    }

private fun List<Transaction>.upTo(day: LocalDate, zone: ZoneId) =
    filter { it.localDateTime(zone).toLocalDate() <= day }

data class SpendingPlan(
    /** This month's income minus spending minus recurring expenses still to pay. */
    val available: Long,
    val perDay: Long,
    val daysLeft: Int,
    val stillToPay: Long,
    val projectedSpend: Long
)

/** For the month that contains [today]. */
fun spendingPlan(
    all: List<Transaction>,
    recurring: List<Recurring>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): SpendingPlan {
    val month = YearMonth.from(today)
    val rows = all.inMonth(month, zone)
    val stillToPay = unpaidRecurring(recurring, month.atEndOfMonth())
    val available = rows.totals().net - stillToPay
    val daysLeft = month.lengthOfMonth() - today.dayOfMonth + 1
    // ponytail: straight-line pace. A large early bill such as rent pushes it high; separate
    // fixed costs from daily spending if the estimate needs to be better.
    val spentSoFar = rows.upTo(today, zone).totals().expense
    return SpendingPlan(
        available = available,
        perDay = maxOf(available, 0) / daysLeft,
        daysLeft = daysLeft,
        stillToPay = stillToPay,
        projectedSpend = spentSoFar * month.lengthOfMonth() / today.dayOfMonth
    )
}

data class CategoryChange(val category: String, val now: Long, val before: Long) {
    val difference: Long get() = now - before
}

/**
 * Expense categories that moved since the month before, largest change first. While [month]
 * is still running, both sides count the same days.
 */
fun categoryChanges(
    all: List<Transaction>,
    month: YearMonth,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): List<CategoryChange> {
    val running = month == YearMonth.from(today)
    fun spend(of: YearMonth) = all.inMonth(of, zone)
        .filter { !running || it.localDateTime(zone).dayOfMonth <= today.dayOfMonth }
        .byCategory(isIncome = false)
        .toMap()

    val now = spend(month)
    val before = spend(month.minusMonths(1))
    return (now.keys + before.keys)
        .map { CategoryChange(it, now[it] ?: 0, before[it] ?: 0) }
        .filter { it.difference != 0L }
        .sortedByDescending { abs(it.difference) }
}

data class Cushion(
    val months: Int,
    val averageIncome: Long,
    val averageSpend: Long,
    val balance: Long
) {
    /** How long the balance covers average spending. Null when there is no spending. */
    val monthsCovered: Double?
        get() = if (averageSpend <= 0) null else maxOf(balance, 0).toDouble() / averageSpend
}

/**
 * Averages over the last six finished months, starting at the first one among them that has a
 * record, so a long break before it does not count. Later empty months count as zero. Null
 * when none of the six has a record.
 */
fun cushion(
    all: List<Transaction>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): Cushion? {
    val current = YearMonth.from(today)
    val window = (1L..6L).map { current.minusMonths(it) }
    val first = all.map { YearMonth.from(it.localDateTime(zone)) }
        .filter { it in window }
        .minOrNull() ?: return null
    val months = window.filter { it >= first }
    val totals = months.map { all.inMonth(it, zone).totals() }
    return Cushion(
        months = months.size,
        averageIncome = totals.sumOf { it.income } / months.size,
        averageSpend = totals.sumOf { it.expense } / months.size,
        balance = all.upTo(today, zone).totals().net
    )
}

/** India's financial year runs from April to March. */
fun financialYearStart(month: YearMonth): YearMonth =
    YearMonth.of(if (month.monthValue >= 4) month.year else month.year - 1, 4)

fun List<Transaction>.freelanceIncome(
    from: YearMonth,
    to: YearMonth,
    zone: ZoneId = ZoneId.systemDefault()
): Long = filter {
    it.isIncome && it.category == "Freelance" && YearMonth.from(it.localDateTime(zone)) in from..to
}.sumOf { it.amountMinor }

fun percentOf(amount: Long, percent: Int): Long = amount * percent / 100
