package fm.mrc.expensetracker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import androidx.room.Transaction as Atomic

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    fun getAllTransactions(): Flow<List<Transaction>>

    /** Inserts a new row (id 0) or replaces the row with the same id, so it also covers edit and undo. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTransaction(transaction: Transaction): Long

    /** Saves a batch completely or not at all, returning the new ids in order. */
    @Atomic
    suspend fun saveAll(transactions: List<Transaction>): List<Long> =
        transactions.map { saveTransaction(it) }

    @Delete
    suspend fun deleteTransaction(transaction: Transaction)

    @Query("SELECT * FROM budgets")
    fun getBudgets(): Flow<List<Budget>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveBudget(budget: Budget)

    @Query("DELETE FROM budgets WHERE category = :category")
    suspend fun deleteBudget(category: String)

    @Query("SELECT * FROM recurring ORDER BY nextDue, id")
    fun getRecurring(): Flow<List<Recurring>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRecurring(item: Recurring)

    @Delete
    suspend fun deleteRecurring(item: Recurring)

    @Query("UPDATE recurring SET nextDue = :next WHERE id = :id AND nextDue = :expected")
    suspend fun advanceRecurring(id: Long, expected: Long, next: Long): Int

    /**
     * Moves to the next due date and records [entry] (null means skipped) in one step.
     * A second tap finds the date already moved and does nothing.
     */
    @Atomic
    suspend fun settleRecurring(item: Recurring, next: Long, entry: Transaction?) {
        if (advanceRecurring(item.id, item.nextDue, next) == 1 && entry != null) saveTransaction(entry)
    }

    @Query("SELECT * FROM pending_payments ORDER BY dueDay, id")
    fun getPending(): Flow<List<PendingPayment>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePending(payment: PendingPayment)

    @Query("DELETE FROM pending_payments WHERE id = :id")
    suspend fun deletePending(id: Long): Int

    /** Turns a pending payment into income exactly once. */
    @Atomic
    suspend fun receivePending(id: Long, income: Transaction) {
        if (deletePending(id) == 1) saveTransaction(income)
    }

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    @Query("DELETE FROM budgets")
    suspend fun clearBudgets()

    @Query("DELETE FROM recurring")
    suspend fun clearRecurring()

    @Query("DELETE FROM pending_payments")
    suspend fun clearPending()

    /** Restore: either everything is replaced or nothing changes. */
    @Atomic
    suspend fun replaceAll(
        transactions: List<Transaction>,
        budgets: List<Budget>,
        recurring: List<Recurring>,
        pending: List<PendingPayment>
    ) {
        clearTransactions()
        clearBudgets()
        clearRecurring()
        clearPending()
        transactions.forEach { saveTransaction(it) }
        budgets.forEach { saveBudget(it) }
        recurring.forEach { saveRecurring(it) }
        pending.forEach { savePending(it) }
    }
}
