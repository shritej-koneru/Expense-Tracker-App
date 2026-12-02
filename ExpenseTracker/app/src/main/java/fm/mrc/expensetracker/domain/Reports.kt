package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

val EXPENSE_CATEGORIES =
    listOf("Food", "Transport", "Bills", "Shopping", "Software", "Health", "Entertainment", "Other")
val INCOME_CATEGORIES = listOf("Salary", "Freelance", "Investment", "Other")

fun Transaction.localDateTime(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
    LocalDateTime.ofInstant(Instant.ofEpochSecond(date), zone)

fun LocalDateTime.toEpochSecond(zone: ZoneId): Long = atZone(zone).toEpochSecond()

/**
 * The Material date picker reports the chosen day as midnight UTC. Only the day is taken
 * from it; the time of day stays as it was.
 */
fun withPickedDate(current: LocalDateTime, pickerMillis: Long): LocalDateTime {
    val day = Instant.ofEpochMilli(pickerMillis).atZone(ZoneOffset.UTC).toLocalDate()
    return LocalDateTime.of(day, current.toLocalTime())
}

fun List<Transaction>.inMonth(month: YearMonth, zone: ZoneId = ZoneId.systemDefault()) =
    filter { YearMonth.from(it.localDateTime(zone)) == month }

data class Totals(val income: Long, val expense: Long) {
    val net: Long get() = income - expense

    /** Percent of income kept. Negative when overspending, null without income. */
    val savingsRate: Int?
        get() = if (income == 0L) null else (net * 100.0 / income).roundToInt()
}

fun List<Transaction>.totals(): Totals {
    val (income, expense) = partition { it.isIncome }
    return Totals(income.sumOf { it.amountMinor }, expense.sumOf { it.amountMinor })
}

/** Category totals for one type, largest first. */
fun List<Transaction>.byCategory(isIncome: Boolean): List<Pair<String, Long>> =
    filter { it.isIncome == isIncome }
        .groupBy { it.category }
        .map { (category, rows) -> category to rows.sumOf { it.amountMinor } }
        .sortedByDescending { it.second }

/** Average spend per day. The current month only counts the days that have started. */
fun dailyAverage(expense: Long, month: YearMonth, today: LocalDate): Long {
    val days = if (month == YearMonth.from(today)) today.dayOfMonth else month.lengthOfMonth()
    return expense / days
}

/**
 * Last month's spend, to compare with [month]. While [month] is still running, only the same
 * days of last month count, so a half-finished month is not compared with a full one.
 */
fun previousSpend(
    all: List<Transaction>,
    month: YearMonth,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): Long {
    val running = month == YearMonth.from(today)
    return all.inMonth(month.minusMonths(1), zone)
        .filter { !running || it.localDateTime(zone).dayOfMonth <= today.dayOfMonth }
        .totals().expense
}

fun List<Transaction>.matching(query: String): List<Transaction> {
    val needle = query.trim()
    return filter {
        it.description.contains(needle, ignoreCase = true) ||
            it.category.contains(needle, ignoreCase = true)
    }
}

private val CSV_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun csvText(value: String): String {
    // A leading apostrophe stops spreadsheets from running the text as a formula.
    val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

fun toCsv(
    rows: List<Transaction>,
    zone: ZoneId = ZoneId.systemDefault(),
    spaces: List<Space> = emptyList()
): String = buildString {
    append("Date,Space,Type,Category,Description,Amount\r\n")
    rows.forEach {
        append(CSV_DATE.format(it.localDateTime(zone))).append(',')
        append(csvText(spaces.firstOrNull { s -> s.id == it.spaceId }?.name ?: "")).append(',')
        append(if (it.isIncome) "Income" else "Expense").append(',')
        append(csvText(it.category)).append(',')
        append(csvText(it.description)).append(',')
        append(BigDecimal.valueOf(it.amountMinor, 2).toPlainString()).append("\r\n")
    }
}
