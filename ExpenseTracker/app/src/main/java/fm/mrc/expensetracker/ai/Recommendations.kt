package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.SMALL_PURCHASE
import fm.mrc.expensetracker.domain.byCategory
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.inMonth
import java.time.YearMonth

/*
 * Suggestions worked out on the phone from the user's own history. Every amount is calculated
 * here; the numbers are estimates, never promises. Nothing in this file changes any data:
 * accepting a suggestion only starts tracking it, and a budget changes only when the user taps
 * "Set budget". The Space on screen decides whose records are used, so one Space's money is
 * never counted for another.
 */

enum class SavingStyle(val label: String, val blurb: String, val cutPercent: Int, val budgetFactor: Int) {
    RELAXED("Relaxed", "Only the categories you chose to reduce, with light targets.", 5, 100),
    BALANCED("Balanced", "Moderate targets across everyday spending.", 10, 95),
    AGGRESSIVE("Aggressive saving", "Bigger cuts to everyday spending.", 20, 85)
}

/** An accepted suggestion being followed. [baseline] and [target] are monthly amounts in paise. */
data class ActiveRec(
    val key: String,
    val title: String,
    /** Expense category it is about, or empty. */
    val category: String,
    val baseline: Long,
    val target: Long,
    val startMonth: String
)

/** What the user has told the app. Stored on the phone and never sent anywhere. */
data class RecPrefs(
    val protect: Set<String> = emptySet(),
    val reduce: Set<String> = emptySet(),
    val style: SavingStyle = SavingStyle.BALANCED,
    /** Suggestions marked "not interested", by key. */
    val hidden: Set<String> = emptySet(),
    val active: List<ActiveRec> = emptyList(),
    /** Kinds of suggestion the user found helpful; they are listed first. */
    val liked: Set<RecKind> = emptySet(),
    /** Suggestions put off, by key, until the given epoch day. */
    val snoozed: Map<String, Long> = emptyMap()
)

/** Why a suggestion does not suit the user. Each reason changes what is suggested next. */
enum class FeedbackReason(val label: String) {
    ESSENTIAL("This expense is essential"),
    ENJOY("I enjoy this"),
    ONE_TIME("It was a one-time purchase"),
    CANCELLED("I already cancelled this"),
    INCOME("My income has changed"),
    NOT_RELEVANT("Not relevant to me")
}

/** The reasons that make sense for [rec]. */
fun reasonsFor(rec: Recommendation): List<FeedbackReason> = when (rec.kind) {
    RecKind.CUT -> listOf(FeedbackReason.ESSENTIAL, FeedbackReason.ENJOY, FeedbackReason.ONE_TIME, FeedbackReason.INCOME, FeedbackReason.NOT_RELEVANT)
    RecKind.SMALL -> listOf(FeedbackReason.ENJOY, FeedbackReason.ONE_TIME, FeedbackReason.INCOME, FeedbackReason.NOT_RELEVANT)
    RecKind.SUBSCRIPTION -> listOf(FeedbackReason.CANCELLED, FeedbackReason.ESSENTIAL, FeedbackReason.ENJOY, FeedbackReason.NOT_RELEVANT)
}

private const val SNOOZE_DAYS = 30L

/**
 * Essential or enjoyed: stop suggesting cuts to that category. One-time or cancelled: drop this
 * suggestion. Income changed: ask again in a month. Not relevant: drop it and stop treating the
 * category as one to reduce.
 */
fun applyFeedback(prefs: RecPrefs, rec: Recommendation, reason: FeedbackReason, today: java.time.LocalDate): RecPrefs = when (reason) {
    FeedbackReason.ESSENTIAL, FeedbackReason.ENJOY ->
        if (rec.category.isNotEmpty() && !rec.category.startsWith("*"))
            prefs.copy(protect = prefs.protect + rec.category, reduce = prefs.reduce - rec.category, hidden = prefs.hidden + rec.key)
        else prefs.copy(hidden = prefs.hidden + rec.key)
    FeedbackReason.ONE_TIME, FeedbackReason.CANCELLED -> prefs.copy(hidden = prefs.hidden + rec.key)
    FeedbackReason.INCOME -> prefs.copy(snoozed = prefs.snoozed + (rec.key to today.toEpochDay() + SNOOZE_DAYS))
    FeedbackReason.NOT_RELEVANT -> prefs.copy(hidden = prefs.hidden + rec.key, reduce = prefs.reduce - rec.category)
}

fun markHelpful(prefs: RecPrefs, rec: Recommendation): RecPrefs = prefs.copy(liked = prefs.liked + rec.kind)

enum class RecKind { CUT, SMALL, SUBSCRIPTION }

data class Recommendation(
    val key: String,
    val kind: RecKind,
    val title: String,
    val body: String,
    /** Estimated saving each month, in paise. */
    val monthlySavings: Long,
    val category: String = "",
    /** The monthly amount spent today, which is the baseline if the user accepts. */
    val baseline: Long = 0,
    val target: Long = 0,
    /** What "Explain" sends to the Copilot. It holds amounts and categories, never notes or names. */
    val ask: String = ""
)

data class BudgetRec(val category: String, val average: Long, val recommended: Long, val current: Long?, val ask: String = "")

/**
 * How an accepted suggestion is going. [monthly] is the last three finished months and then this
 * month so far (empty when there is no category to measure), [labels] names them. [measured] is the
 * recent monthly level: this month's pace once a week has passed, else the last finished month.
 * [reduction] is baseline minus measured, so negative means spending went up.
 */
data class ActiveProgress(
    val rec: ActiveRec,
    val spentThisMonth: Long?,
    val monthly: List<Long> = emptyList(),
    val labels: List<String> = emptyList(),
    val measured: Long? = null,
    val reduction: Long? = null,
    val percent: Int? = null
)

data class Recommendations(
    val enoughHistory: Boolean,
    val suggestions: List<Recommendation>,
    val budgets: List<BudgetRec>,
    val active: List<ActiveProgress>
) {
    val opportunity: Long get() = suggestions.sumOf { it.monthlySavings }
}

/** Categories treated as essential: never suggested for cutting, and budgets keep a little room. */
private val ESSENTIAL = setOf("Bills", "Health", "Transport")

/** Categories where a cut makes sense. Other is too vague to advise on. */
private val DISCRETIONARY = listOf("Food", "Shopping", "Entertainment", "Software")

private val SUBSCRIPTION_CATEGORIES = setOf("Software", "Entertainment", "Shopping")

private const val MIN_SAVING = 10_000L // Rs 100 a month: smaller than that is not worth a card
private const val MIN_CATEGORY = 50_000L // Rs 500 a month
private const val MIN_BUDGET_BASE = 30_000L // Rs 300 a month
private const val STEP = 5_000L // budgets round up to Rs 50

private fun roundUp(value: Long) = (value + STEP - 1) / STEP * STEP

private fun monthSpend(s: Scope, d: CopilotData, m: YearMonth, category: String): Long {
    val rows = s.transactions.inMonth(m, d.zone).filterNot { it.isIncome }
    return when (category) {
        "*small" -> rows.filter { it.amountMinor < SMALL_PURCHASE }
        else -> rows.filter { it.amountMinor >= SMALL_PURCHASE && it.category == category }
    }.sumOf { it.amountMinor }
}

private fun progress(a: ActiveRec, s: Scope, d: CopilotData, month: YearMonth): ActiveProgress {
    if (a.category.isEmpty()) return ActiveProgress(a, null)
    val months = (3L downTo 0L).map { month.minusMonths(it) }
    val monthly = months.map { monthSpend(s, d, it, a.category) }
    val day = d.today.dayOfMonth
    val measured = when {
        day >= 7 -> monthly.last() * month.lengthOfMonth() / day
        monthly[2] > 0 -> monthly[2]
        else -> null
    }
    val reduction = measured?.let { a.baseline - it }
    val wanted = a.baseline - a.target
    val percent = if (reduction != null && wanted > 0) (reduction * 100 / wanted).toInt().coerceIn(-999, 999) else null
    return ActiveProgress(
        a, monthly.last(), monthly,
        months.map { it.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.US) },
        measured, reduction, percent
    )
}

fun buildRecommendations(d: CopilotData, prefs: RecPrefs): Recommendations {
    val s = Scope(d)
    val month = YearMonth.from(d.today)
    // The three finished months before this one; only months that have records count.
    val months = (1L..3L).map { month.minusMonths(it) }.filter { m -> s.transactions.inMonth(m, d.zone).isNotEmpty() }
    val active = prefs.active.map { progress(it, s, d, month) }
    if (months.size < 2) return Recommendations(false, emptyList(), emptyList(), active)

    val expenses = months.flatMap { m -> s.transactions.inMonth(m, d.zone).filterNot { it.isIncome } }
    val n = months.size
    val small = expenses.filter { it.amountMinor < SMALL_PURCHASE }
    // Small purchases get their own suggestion, so category cuts leave them out and nothing is counted twice.
    val byCategory = expenses.filter { it.amountMinor >= SMALL_PURCHASE }
        .groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amountMinor } / n }
    val allByCategory = expenses.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amountMinor } / n }
    val taken = prefs.active.map { it.key }.toSet() + prefs.hidden +
        prefs.snoozed.filterValues { it >= d.today.toEpochDay() }.keys
    val who = "My saving style is ${prefs.style.label}" +
        (if (prefs.protect.isEmpty()) "" else ", I want to protect ${prefs.protect.sorted().joinToString()}") +
        (if (prefs.reduce.isEmpty()) "" else ", and I am happy to reduce ${prefs.reduce.sorted().joinToString()}") + "."

    val out = mutableListOf<Recommendation>()

    DISCRETIONARY.forEach { cat ->
        val average = byCategory[cat] ?: return@forEach
        if (cat in prefs.protect || average < MIN_CATEGORY) return@forEach
        if (prefs.style == SavingStyle.RELAXED && cat !in prefs.reduce) return@forEach
        val percent = minOf(prefs.style.cutPercent * if (cat in prefs.reduce) 2 else 1, 30)
        val saving = average * percent / 100
        if (saving < MIN_SAVING) return@forEach
        out += Recommendation(
            "cut:$cat", RecKind.CUT, "Trim $cat by about $percent%",
            "You averaged ${formatMoney(average)} a month on $cat over the last $n month(s), not counting small purchases. " +
                "Aiming for ${formatMoney(average - saving)} would save about ${formatMoney(saving)} a month.",
            saving, cat, average, average - saving,
            "Explain this suggestion: trim $cat spending by about $percent%, from ${formatMoney(average)} to ${formatMoney(average - saving)} a month. " +
                "$who How could I do it without hurting my lifestyle?"
        )
    }

    val smallAverage = small.sumOf { it.amountMinor } / n
    if (smallAverage >= MIN_CATEGORY && small.size / n >= 8) {
        val saving = smallAverage * 25 / 100
        out += Recommendation(
            "small", RecKind.SMALL, "Trim small purchases by a quarter",
            "Purchases under ${formatMoney(SMALL_PURCHASE)} came to ${formatMoney(smallAverage)} a month " +
                "(${small.size / n} a month). Cutting 25% would save about ${formatMoney(saving)} a month, " +
                "about ${formatMoney(saving * 12)} a year, without stopping them.",
            saving, "*small", smallAverage, smallAverage - saving,
            "Explain this suggestion: cut my purchases under ${formatMoney(SMALL_PURCHASE)} by 25%, about ${formatMoney(saving)} a month. $who Give me practical ways to do it."
        )
    }

    s.recurring.filter { !it.isIncome && it.category in SUBSCRIPTION_CATEGORIES && it.category !in prefs.protect }.forEach {
        out += Recommendation(
            "sub:${it.id}", RecKind.SUBSCRIPTION, "Review ${it.name.take(40)}",
            "${formatMoney(it.amountMinor)} a month, ${formatMoney(it.amountMinor * 12)} a year. " +
                "The app cannot tell whether you still use it, so only you can decide. " +
                "If you stop, cancel it with the provider and remove it in Tools.",
            it.amountMinor, it.category, it.amountMinor, 0,
            "Explain why I should review a ${it.category} subscription of ${formatMoney(it.amountMinor)} a month and how to decide whether to keep it. $who"
        )
    }

    val suggestions = out.filter { it.key !in taken && it.monthlySavings >= MIN_SAVING }
        .sortedWith(compareByDescending<Recommendation> { it.kind in prefs.liked }.thenByDescending { it.monthlySavings })

    val limits = s.budgets.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.limitMinor } }
    val budgets = EXPENSE_CATEGORIES.filter { it != "Other" }.mapNotNull { cat ->
        val average = allByCategory[cat] ?: return@mapNotNull null
        if (average < MIN_BUDGET_BASE || "budget:$cat" in prefs.hidden) return@mapNotNull null
        val factor = when {
            cat in prefs.protect || cat in ESSENTIAL -> 105
            cat in prefs.reduce -> 80
            else -> prefs.style.budgetFactor
        }
        val recommended = roundUp(average * factor / 100)
        // An existing budget that already matches needs no card.
        if (limits[cat] == recommended) null else BudgetRec(
            cat, average, recommended, limits[cat],
            "Explain this budget suggestion: $cat at ${formatMoney(recommended)} a month, from an average of ${formatMoney(average)}. $who"
        )
    }
    return Recommendations(true, suggestions, budgets, active)
}

// ----- Saved form -----

fun encodeActive(a: ActiveRec): String =
    listOf(a.key, a.title.replace("|", " "), a.category, a.baseline, a.target, a.startMonth).joinToString("|")

fun decodeActive(text: String): ActiveRec? {
    val p = text.split("|")
    if (p.size != 6) return null
    return ActiveRec(p[0], p[1], p[2], p[3].toLongOrNull() ?: return null, p[4].toLongOrNull() ?: return null, p[5])
}

/** Starts following [rec]; [month] is when it was accepted. */
fun accept(prefs: RecPrefs, rec: Recommendation, month: YearMonth): RecPrefs =
    if (prefs.active.any { it.key == rec.key }) prefs
    else prefs.copy(active = prefs.active + ActiveRec(rec.key, rec.title, rec.category.takeIf { rec.kind != RecKind.SUBSCRIPTION } ?: "", rec.baseline, rec.target, month.toString()))
