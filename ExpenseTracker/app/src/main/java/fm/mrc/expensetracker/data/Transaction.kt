package fm.mrc.expensetracker.data

import androidx.room.ColumnInfo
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
    val date: Long,
    @ColumnInfo(defaultValue = "1") val spaceId: Long = 1,
    /** The project this belongs to, or 0. Only a label: it never adds or moves money. */
    @ColumnInfo(defaultValue = "0") val projectId: Long = 0
)

/** A spending limit that applies to every month, in one Space. */
@Entity(tableName = "budgets", primaryKeys = ["spaceId", "category"])
data class Budget(
    val category: String,
    val limitMinor: Long,
    @ColumnInfo(defaultValue = "1") val spaceId: Long = 1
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
    val nextDue: Long,
    @ColumnInfo(defaultValue = "1") val spaceId: Long = 1
)

/** Money a client still owes. It is not income until it is marked received. */
@Entity(tableName = "pending_payments")
data class PendingPayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val client: String,
    val amountMinor: Long,
    /** Days since 1970-01-01. */
    val dueDay: Long,
    @ColumnInfo(defaultValue = "1") val spaceId: Long = 1
)

/**
 * A separate pot of money with its own records. The balance is [openingMinor] plus what the
 * Space's own transactions and transfers add up to.
 */
@Entity(tableName = "spaces")
data class Space(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** ARGB. */
    val color: Long,
    val openingMinor: Long = 0,
    /** Zero means no savings goal. */
    val goalMinor: Long = 0
)

/**
 * Money moved between two Spaces. It is not a transaction, so it never counts as income or
 * spending: one balance goes down, the other up, and the total stays the same.
 */
@Entity(tableName = "transfers")
data class Transfer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromSpace: Long,
    val toSpace: Long,
    val amountMinor: Long,
    /** Seconds since the Unix epoch. */
    val date: Long,
    val note: String = ""
)

/**
 * Money set aside for something you want. The saved amount is a note on top of the Space's
 * balance, not a transaction, so it never counts as spending.
 */
@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** ARGB. */
    val color: Long,
    val targetMinor: Long,
    val savedMinor: Long = 0,
    /** Days since 1970-01-01, or 0 for no deadline. */
    val deadlineDay: Long = 0,
    /** 0 low, 1 medium, 2 high. */
    val priority: Int = 1,
    val paused: Boolean = false,
    val completed: Boolean = false,
    @ColumnInfo(defaultValue = "1") val spaceId: Long = 1
)

/**
 * Money lent to or borrowed from someone. It moves the Space's cash balance but is never income
 * or spending, so reports stay honest.
 */
@Entity(tableName = "debts")
data class Debt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val person: String,
    /** The original amount, in paise. */
    val amountMinor: Long,
    /** True: you lent it and they owe you. False: you borrowed it and you owe them. */
    val lent: Boolean,
    val note: String = "",
    /** Seconds since the Unix epoch. */
    val date: Long,
    /** Days since 1970-01-01, or 0 for no deadline. */
    val dueDay: Long = 0,
    @ColumnInfo(defaultValue = "1") val spaceId: Long = 1
)

/** A full or partial repayment of a [Debt]. */
@Entity(tableName = "repayments")
data class Repayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    val amountMinor: Long,
    /** Seconds since the Unix epoch. */
    val date: Long
)

/** Someone you do freelance work for. */
@Entity(tableName = "clients")
data class Client(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val contact: String = "",
    @ColumnInfo(defaultValue = "1") val spaceId: Long = 1
)

/**
 * A piece of freelance work. Payments and costs are ordinary transactions that point at it, so the
 * balance and totals are the same whether or not a project exists.
 */
@Entity(tableName = "projects")
data class Project(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 0 for no client. */
    val clientId: Long = 0,
    /** What the client agreed to pay, or 0 if not set. */
    val agreedMinor: Long = 0,
    /** Most you plan to spend on this project, or 0 for no limit. */
    val budgetMinor: Long = 0,
    /** Day the payment is due, as days since 1970-01-01, or 0. */
    val dueDay: Long = 0,
    val completed: Boolean = false,
    val archived: Boolean = false,
    @ColumnInfo(defaultValue = "1") val spaceId: Long = 1
)
