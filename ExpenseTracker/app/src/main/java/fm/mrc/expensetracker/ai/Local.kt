package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.localDateTime
import fm.mrc.expensetracker.domain.totals
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/** Where requests are handled. No language model runs on the phone: "local" means plain app logic. */
enum class ProcessingMode(val label: String, val blurb: String) {
    LOCAL_ONLY("Local only", "Nothing is sent to an AI provider. Simple entries and questions are handled on this phone."),
    HYBRID("Smart hybrid", "Handled on this phone when it can be, otherwise sent to your AI provider."),
    CLOUD("Cloud preferred", "Everything goes to your AI provider. This phone answers only when no provider is connected.")
}

enum class Route { LOCAL, CLOUD, ASK_CLOUD, NEEDS_KEY, LOCAL_ONLY_BLOCKED }

/** Picks where one request goes. [local] is true when the phone could handle it by itself. */
fun route(mode: ProcessingMode, local: Boolean, cloudReady: Boolean, askBeforeCloud: Boolean): Route = when {
    local && (mode != ProcessingMode.CLOUD || !cloudReady) -> Route.LOCAL
    mode == ProcessingMode.LOCAL_ONLY -> Route.LOCAL_ONLY_BLOCKED
    !cloudReady -> Route.NEEDS_KEY
    mode == ProcessingMode.HYBRID && askBeforeCloud -> Route.ASK_CLOUD
    else -> Route.CLOUD
}

// ----- Simple entries: "Lunch 80, bus 30" -----

private val AMOUNT = """(?:rs\.?|₹)?\s*(\d[\d,]*(?:\.\d+)?\s*[kK]?)"""
private val NOTE = """([\p{L}][\p{L}'&.-]*(?:\s+[\p{L}][\p{L}'&.-]*){0,2})"""
private val NOTE_THEN_AMOUNT = Regex("""^$NOTE\s+$AMOUNT$""", RegexOption.IGNORE_CASE)
private val AMOUNT_THEN_NOTE = Regex("""^$AMOUNT\s+(?:on\s+|for\s+)?$NOTE$""", RegexOption.IGNORE_CASE)
private val SPLIT = Regex("""\s*(?:,(?!\d{3}(?!\d))|;|\n|\band\b|&)\s*""", RegexOption.IGNORE_CASE)
private val DAY_WORD = Regex("""\b(yesterday|today)\b""", RegexOption.IGNORE_CASE)

private val INCOME_NOTES = mapOf("salary" to "Salary", "freelance" to "Freelance", "interest" to "Investment", "refund" to "Other")

private val CATEGORY_WORDS = mapOf(
    "Food" to listOf("lunch", "dinner", "breakfast", "tea", "coffee", "snack", "snacks", "food", "biryani", "pizza", "meal", "groceries", "milk", "juice", "chai"),
    "Transport" to listOf("bus", "auto", "cab", "uber", "ola", "metro", "train", "petrol", "diesel", "fuel", "taxi", "parking", "toll", "flight"),
    "Bills" to listOf("rent", "electricity", "water", "wifi", "internet", "recharge", "gas", "bill", "emi", "insurance"),
    "Shopping" to listOf("clothes", "shirt", "shoes", "amazon", "flipkart", "shopping", "gift"),
    "Software" to listOf("subscription", "hosting", "domain", "software", "app", "license"),
    "Health" to listOf("medicine", "medicines", "doctor", "hospital", "pharmacy", "gym", "clinic"),
    "Entertainment" to listOf("movie", "netflix", "spotify", "game", "games", "concert", "party")
)

/** The category for [note]: what you chose for the same note before, else a few common words, else Other. */
fun categorise(note: String, isIncome: Boolean, history: List<Transaction>): String {
    categoryFromHistory(history, note, isIncome)?.let { return it }
    val words = note.lowercase(Locale.US).split(Regex("""[^\p{L}]+""")).filter { it.isNotEmpty() }
    return CATEGORY_WORDS.entries.firstOrNull { (_, list) -> words.any { it in list } }?.key ?: "Other"
}

/**
 * Entries written in short notation, or null when anything in the message is not that plain,
 * so unclear text goes to the AI instead of being guessed at.
 */
fun parseQuickEntries(text: String, now: java.time.LocalDateTime, zone: ZoneId, history: List<Transaction>): List<Transaction>? {
    if ('?' in text || text.length > 300) return null
    val parts = text.trim().split(SPLIT).filter { it.isNotBlank() }
    if (parts.isEmpty() || parts.size > 10) return null
    val today = now.toLocalDate()
    val out = parts.map { raw ->
        val wordsOfDay = DAY_WORD.find(raw)?.value?.lowercase(Locale.US)
        val part = raw.replace(DAY_WORD, " ").replace(Regex("""\s+"""), " ").trim()
        val match = NOTE_THEN_AMOUNT.matchEntire(part) ?: AMOUNT_THEN_NOTE.matchEntire(part)
        match ?: return null
        val isNoteFirst = NOTE_THEN_AMOUNT.matchEntire(part) != null
        val note = match.groupValues[if (isNoteFirst) 1 else 2].trim()
        val amount = readAmount(match.groupValues[if (isNoteFirst) 2 else 1].replace(",", "")) ?: return null
        if (amount <= 0 || amount > 100_000_000_00L) return null
        val incomeCategory = INCOME_NOTES[note.lowercase(Locale.US).split(' ').first()]
        val isIncome = incomeCategory != null
        val day = if (wordsOfDay == "yesterday") today.minusDays(1) else today
        val moment = day.atTime(if (day == today) now.toLocalTime() else LocalTime.NOON)
        Transaction(
            description = note.replaceFirstChar { it.uppercase() }, amountMinor = amount, isIncome = isIncome,
            category = incomeCategory ?: categorise(note, false, history), date = moment.toEpochSecond(zone.rules.getOffset(moment))
        )
    }
    return out
}

// ----- Simple questions -----

private class Period(val label: String, val from: LocalDate, val to: LocalDate)

private fun periodIn(q: String, today: LocalDate): Period? = when {
    "last month" in q -> today.minusMonths(1).let { Period("last month", it.withDayOfMonth(1), it.withDayOfMonth(it.lengthOfMonth())) }
    "this month" in q -> Period("this month", today.withDayOfMonth(1), today)
    "this week" in q -> Period("this week", today.with(DayOfWeek.MONDAY), today)
    "this year" in q -> Period("this year", today.withDayOfYear(1), today)
    "yesterday" in q -> Period("yesterday", today.minusDays(1), today.minusDays(1))
    "today" in q -> Period("today", today, today)
    else -> null
}

/**
 * An answer worked out on the phone for a plain question about spending, income or balance,
 * or null when the question needs the AI. [d] is the app's own data for the selected Space.
 */
fun localAnswer(question: String, d: CopilotData): String? {
    val q = question.lowercase(Locale.US).replace(Regex("""[^\p{L}\p{N}\s]"""), " ").replace(Regex("""\s+"""), " ").trim()
    if (q.length > 80) return null
    val s = Scope(d)
    val where = if (d.selected == 0L) "across all Spaces" else s.spaces.firstOrNull()?.let { "in ${it.name}" } ?: ""
    val asksBalance = Regex("""\b(balance|how much money do i have|how much do i have)\b""").containsMatchIn(q)
    if (asksBalance && periodIn(q, d.today) == null) return "Your balance is ${formatMoney(s.balance)} $where.".trim()
    val spend = Regex("""\b(spend|spent|spending)\b""").containsMatchIn(q)
    val earn = Regex("""\b(earn|earned|income|received|make|made)\b""").containsMatchIn(q)
    if (spend == earn) return null
    if (q.startsWith("how much ").not() && q.startsWith("what ").not() && q.startsWith("total ").not()) return null
    val period = periodIn(q, d.today) ?: return null
    val category = EXPENSE_CATEGORIES.firstOrNull { Regex("""\b${it.lowercase(Locale.US)}\b""").containsMatchIn(q) }
    if (earn && category != null) return null
    val rows = s.transactions.filter {
        val day = it.localDateTime(d.zone).toLocalDate()
        day >= period.from && day <= period.to && (category == null || it.category == category)
    }
    val totals = rows.totals()
    val figure = if (spend) totals.expense else totals.income
    val what = if (spend) "spent" else "received"
    val on = if (category != null) " on $category" else ""
    return "You $what ${formatMoney(figure)}$on ${period.label} $where.".replace("  ", " ").replace(" .", ".")
}
