package fm.mrc.expensetracker.domain

/** What is left to spend before and after a purchase, in paise, and the per-day share of it. */
data class PurchasePlan(val before: Long, val after: Long, val perDayBefore: Long, val perDayAfter: Long)

/**
 * Money not already spoken for is balance minus [upcoming] expenses minus [protected] savings.
 * [days] runs until the next income, at least 1. Nothing here touches recorded transactions.
 */
fun purchasePlan(balance: Long, upcoming: Long, protected: Long, price: Long, days: Int): PurchasePlan {
    val free = balance - upcoming - protected
    val span = maxOf(days, 1)
    return PurchasePlan(free, free - price, free / span, (free - price) / span)
}
