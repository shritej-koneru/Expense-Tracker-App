package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.localDateTime
import java.time.ZoneId

/**
 * One entry the AI found in a message, waiting for the user's review. Nothing here has been
 * saved: [transaction] has id 0 until the batch is confirmed.
 */
data class Draft(
    val id: Int,
    val transaction: Transaction,
    val selected: Boolean = true,
    /** A similar entry already exists, so the user is warned before saving it again. */
    val duplicate: Boolean = false
)

data class DraftTotals(val income: Long, val expenses: Long, val selected: Int, val total: Int) {
    val net: Long get() = income - expenses
}

/** Totals over the ticked drafts only. */
fun draftTotals(drafts: List<Draft>): DraftTotals {
    val chosen = drafts.filter { it.selected }
    return DraftTotals(
        income = chosen.filter { it.transaction.isIncome }.sumOf { it.transaction.amountMinor },
        expenses = chosen.filterNot { it.transaction.isIncome }.sumOf { it.transaction.amountMinor },
        selected = chosen.size,
        total = drafts.size
    )
}

/** The Space named by the model if it matches one of the user's, else [fallback]. */
fun resolveSpace(named: String?, spaces: List<Space>, fallback: Long): Long {
    val wanted = named?.trim().orEmpty()
    if (wanted.isEmpty()) return fallback
    return spaces.firstOrNull { it.name.equals(wanted, ignoreCase = true) }?.id ?: fallback
}

/** True when a saved entry has the same direction, amount and day, and the same category or note. */
fun looksDuplicate(draft: Transaction, saved: List<Transaction>, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val day = draft.localDateTime(zone).toLocalDate()
    return saved.any {
        it.isIncome == draft.isIncome && it.amountMinor == draft.amountMinor &&
            it.localDateTime(zone).toLocalDate() == day &&
            (it.category == draft.category || it.description.trim().equals(draft.description.trim(), ignoreCase = true))
    }
}

fun makeDrafts(
    records: List<Transaction>,
    spaceNames: List<String?>,
    spaces: List<Space>,
    fallbackSpace: Long,
    saved: List<Transaction>,
    zone: ZoneId = ZoneId.systemDefault()
): List<Draft> = records.mapIndexed { i, record ->
    val placed = record.copy(spaceId = resolveSpace(spaceNames.getOrNull(i), spaces, fallbackSpace))
    Draft(i, placed, duplicate = looksDuplicate(placed, saved.filter { it.spaceId == placed.spaceId }, zone))
}
