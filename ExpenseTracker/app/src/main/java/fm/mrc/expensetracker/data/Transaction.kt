package fm.mrc.expensetracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val description: String,
    /** Amount in hundredths (paise), so totals never drift. */
    val amountMinor: Long,
    val isIncome: Boolean,
    val category: String,
    /** Seconds since the Unix epoch. */
    val date: Long
)

/** A spending limit that applies to every month. */
@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey val category: String,
    val limitMinor: Long
)

/** A payment that comes round every month, such as rent or a subscription. */
@Entity(tableName = "recurring")
data class Recurring(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountMinor: Long,
    val isIncome: Boolean,
    val category: String,
    /** The intended day, 1 to 31. Short months use their last day. */
    val dayOfMonth: Int,
    /** Next unpaid date, as days since 1970-01-01. */
    val nextDue: Long
)

/** Money a client still owes. It is not income until it is marked received. */
@Entity(tableName = "pending_payments")
data class PendingPayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val client: String,
    val amountMinor: Long,
    /** Days since 1970-01-01. */
    val dueDay: Long
)
