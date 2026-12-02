package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Repayment

/** What is still unpaid on a debt. */
fun Debt.outstanding(repayments: List<Repayment>): Long =
    amountMinor - repayments.filter { it.debtId == id }.sumOf { it.amountMinor }

/** Money others still owe you, money you still owe them, in paise. */
data class Owed(val receivable: Long, val payable: Long) {
    val net: Long get() = receivable - payable
}

fun owed(debts: List<Debt>, repayments: List<Repayment>): Owed {
    val open = debts.map { it to it.outstanding(repayments) }
    return Owed(
        receivable = open.filter { it.first.lent }.sumOf { it.second },
        payable = open.filterNot { it.first.lent }.sumOf { it.second }
    )
}

/**
 * Cash a debt and its repayments have moved in or out of a Space: lending takes cash out and
 * repayments bring it back; borrowing brings cash in and repaying sends it out.
 */
fun cashEffect(debts: List<Debt>, repayments: List<Repayment>): Long {
    val byId = debts.associateBy { it.id }
    val lentOrBorrowed = debts.sumOf { if (it.lent) -it.amountMinor else it.amountMinor }
    val repaid = repayments.sumOf { r ->
        val debt = byId[r.debtId] ?: return@sumOf 0L
        if (debt.lent) r.amountMinor else -r.amountMinor
    }
    return lentOrBorrowed + repaid
}

/**
 * Splits [total] in proportion to [weights], to the paisa: shares add up to exactly [total], and
 * the left-over paise go to the largest remainders, earliest person first on a tie.
 */
fun splitBill(total: Long, weights: List<Long>): List<Long> {
    require(weights.isNotEmpty() && weights.all { it > 0 }) { "Every share needs a weight" }
    val sum = weights.sum()
    val shares = weights.map { total * it / sum }.toLongArray()
    var left = total - shares.sum()
    for (index in weights.indices.sortedByDescending { total * weights[it] % sum }) {
        if (left <= 0) break
        shares[index] = shares[index] + 1
        left--
    }
    return shares.toList()
}
