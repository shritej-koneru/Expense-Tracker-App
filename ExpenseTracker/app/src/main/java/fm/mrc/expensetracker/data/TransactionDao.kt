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

    @Query("DELETE FROM budgets WHERE category = :category AND spaceId = :spaceId")
    suspend fun deleteBudget(spaceId: Long, category: String)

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

    @Query("SELECT * FROM spaces ORDER BY id")
    fun getSpaces(): Flow<List<Space>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSpace(space: Space): Long

    @Query("SELECT * FROM transfers ORDER BY date DESC, id DESC")
    fun getTransfers(): Flow<List<Transfer>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTransfer(transfer: Transfer): Long

    @Delete
    suspend fun deleteTransfer(transfer: Transfer)

    @Query("DELETE FROM transactions WHERE spaceId = :id")
    suspend fun deleteSpaceTransactions(id: Long)

    @Query("DELETE FROM budgets WHERE spaceId = :id")
    suspend fun deleteSpaceBudgets(id: Long)

    @Query("DELETE FROM recurring WHERE spaceId = :id")
    suspend fun deleteSpaceRecurring(id: Long)

    @Query("DELETE FROM pending_payments WHERE spaceId = :id")
    suspend fun deleteSpacePending(id: Long)

    @Query("DELETE FROM transfers WHERE fromSpace = :id OR toSpace = :id")
    suspend fun deleteSpaceTransfers(id: Long)

    @Query("DELETE FROM spaces WHERE id = :id")
    suspend fun deleteSpaceRow(id: Long)

    /** Removes a Space and everything in it, or nothing. */
    @Atomic
    suspend fun deleteSpace(id: Long) {
        deleteSpaceTransactions(id)
        deleteSpaceBudgets(id)
        deleteSpaceRecurring(id)
        deleteSpacePending(id)
        deleteSpaceTransfers(id)
        deleteSpaceGoals(id)
        deleteSpaceRepayments(id)
        deleteSpaceDebts(id)
        deleteSpaceProjects(id)
        deleteSpaceClients(id)
        deleteSpaceRow(id)
    }

    @Query("SELECT * FROM debts ORDER BY id")
    fun getDebts(): Flow<List<Debt>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDebt(debt: Debt): Long

    @Query("SELECT * FROM repayments ORDER BY date, id")
    fun getRepayments(): Flow<List<Repayment>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRepayment(repayment: Repayment): Long

    @Query("DELETE FROM repayments WHERE debtId = :id")
    suspend fun deleteRepaymentsOf(id: Long)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun deleteDebtRow(id: Long)

    /** Removes a debt and its repayments together. */
    @Atomic
    suspend fun deleteDebt(id: Long) {
        deleteRepaymentsOf(id)
        deleteDebtRow(id)
    }

    /** A bill you paid: your own share as an expense plus what each friend owes you, or nothing. */
    @Atomic
    suspend fun saveSplit(expense: Transaction, debts: List<Debt>) {
        saveTransaction(expense)
        debts.forEach { saveDebt(it) }
    }

    @Query("DELETE FROM repayments WHERE debtId IN (SELECT id FROM debts WHERE spaceId = :id)")
    suspend fun deleteSpaceRepayments(id: Long)

    @Query("DELETE FROM debts WHERE spaceId = :id")
    suspend fun deleteSpaceDebts(id: Long)

    @Query("DELETE FROM debts")
    suspend fun clearDebts()

    @Query("SELECT * FROM clients ORDER BY name COLLATE NOCASE, id")
    fun getClients(): Flow<List<Client>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveClient(client: Client): Long

    @Query("SELECT * FROM projects ORDER BY id")
    fun getProjects(): Flow<List<Project>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProject(project: Project): Long

    @Query("UPDATE transactions SET projectId = 0 WHERE projectId = :id")
    suspend fun unlinkProject(id: Long)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectRow(id: Long)

    /** The project goes; its transactions stay, just no longer labelled with it. */
    @Atomic
    suspend fun deleteProject(id: Long) {
        unlinkProject(id)
        deleteProjectRow(id)
    }

    @Query("UPDATE projects SET clientId = 0 WHERE clientId = :id")
    suspend fun unlinkClient(id: Long)

    @Query("DELETE FROM clients WHERE id = :id")
    suspend fun deleteClientRow(id: Long)

    @Atomic
    suspend fun deleteClient(id: Long) {
        unlinkClient(id)
        deleteClientRow(id)
    }

    @Query("DELETE FROM projects WHERE spaceId = :id")
    suspend fun deleteSpaceProjects(id: Long)

    @Query("DELETE FROM clients WHERE spaceId = :id")
    suspend fun deleteSpaceClients(id: Long)

    @Query("DELETE FROM projects")
    suspend fun clearProjects()

    @Query("DELETE FROM clients")
    suspend fun clearClients()

    @Query("DELETE FROM repayments")
    suspend fun clearRepayments()

    @Query("SELECT * FROM goals ORDER BY id")
    fun getGoals(): Flow<List<Goal>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveGoal(goal: Goal): Long

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteGoal(id: Long)

    @Query("DELETE FROM goals WHERE spaceId = :id")
    suspend fun deleteSpaceGoals(id: Long)

    @Query("DELETE FROM goals")
    suspend fun clearGoals()

    @Query("DELETE FROM spaces")
    suspend fun clearSpaces()

    @Query("DELETE FROM transfers")
    suspend fun clearTransfers()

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
        pending: List<PendingPayment>,
        spaces: List<Space>,
        transfers: List<Transfer>,
        goals: List<Goal> = emptyList(),
        debts: List<Debt> = emptyList(),
        repayments: List<Repayment> = emptyList(),
        clients: List<Client> = emptyList(),
        projects: List<Project> = emptyList()
    ) {
        clearProjects()
        clearClients()
        clearRepayments()
        clearDebts()
        clearGoals()
        clearSpaces()
        clearTransfers()
        clearTransactions()
        clearBudgets()
        clearRecurring()
        clearPending()
        transactions.forEach { saveTransaction(it) }
        budgets.forEach { saveBudget(it) }
        recurring.forEach { saveRecurring(it) }
        pending.forEach { savePending(it) }
        spaces.forEach { saveSpace(it) }
        transfers.forEach { saveTransfer(it) }
        goals.forEach { saveGoal(it) }
        debts.forEach { saveDebt(it) }
        repayments.forEach { saveRepayment(it) }
        clients.forEach { saveClient(it) }
        projects.forEach { saveProject(it) }
    }
}
