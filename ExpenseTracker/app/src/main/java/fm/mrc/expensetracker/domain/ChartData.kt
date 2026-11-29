package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

data class MonthTotals(val month: YearMonth, val totals: Totals)

/** Every month from the first record to this month, or to a later record. No gaps. */
fun allMonths(
    all: List<Transaction>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): List<YearMonth> {
    val recorded = all.map { YearMonth.from(it.localDateTime(zone)) }
    val current = YearMonth.from(today)
    val first = minOf(recorded.minOrNull() ?: current, current)
    val last = maxOf(recorded.maxOrNull() ?: current, current)
    return generateSequence(first) { it.plusMonths(1) }.takeWhile { it <= last }.toList()
}

fun monthlyTotals(
    all: List<Transaction>,
    months: List<YearMonth>,
    zone: ZoneId = ZoneId.systemDefault()
): List<MonthTotals> {
    val grouped = all.groupBy { YearMonth.from(it.localDateTime(zone)) }
    return months.map { MonthTotals(it, grouped[it].orEmpty().totals()) }
}

/** The balance at the end of each month, counting everything recorded before it too. */
fun runningBalance(
    all: List<Transaction>,
    months: List<YearMonth>,
    zone: ZoneId = ZoneId.systemDefault()
): List<Long> {
    val net = all.groupBy { YearMonth.from(it.localDateTime(zone)) }
        .mapValues { it.value.totals().net }
    return months.map { month -> net.filterKeys { it <= month }.values.sum() }
}

/** Spending for each day of [month]; index 0 is the 1st. */
fun dailySpend(
    all: List<Transaction>,
    month: YearMonth,
    zone: ZoneId = ZoneId.systemDefault()
): List<Long> {
    val days = LongArray(month.lengthOfMonth())
    all.inMonth(month, zone).filter { !it.isIncome }.forEach {
        days[it.localDateTime(zone).dayOfMonth - 1] += it.amountMinor
    }
    return days.toList()
}

/** A share as text. A small but real share is never shown as 0%. */
fun percentLabel(part: Long, total: Long): String {
    if (total <= 0 || part <= 0) return "0%"
    val percent = (part * 100.0 / total).roundToInt()
    return when {
        percent == 0 -> "<1%"
        percent == 100 && part < total -> ">99%"
        else -> "$percent%"
    }
}
