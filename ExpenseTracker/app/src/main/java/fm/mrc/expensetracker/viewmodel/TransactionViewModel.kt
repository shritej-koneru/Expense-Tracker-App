package fm.mrc.expensetracker.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fm.mrc.expensetracker.ExpenseTrackerApp
import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.PendingPayment
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.BackupData
import fm.mrc.expensetracker.domain.followingDue
import fm.mrc.expensetracker.domain.parseBackup
import fm.mrc.expensetracker.domain.toBackupJson
import fm.mrc.expensetracker.domain.toCsv
import fm.mrc.expensetracker.domain.toEpochSecond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val MAX_BACKUP_BYTES = 20 * 1024 * 1024
private const val TAX_KEY = "taxPercent"

// ponytail: every screen filters one in-memory list, which is fine for thousands of rows.
// Move totals into SQL queries if the app ever feels slow.
class TransactionViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = (application as ExpenseTrackerApp).database.transactionDao()
    private val settings = application.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    /** Null while the database is still loading. */
    val transactions: StateFlow<List<Transaction>?> =
        dao.getAllTransactions().map<List<Transaction>, List<Transaction>?> { it }.state(null)

    /** Category name to monthly limit. */
    val budgets = dao.getBudgets()
        .map { list -> list.associate { it.category to it.limitMinor } }
        .state(emptyMap())

    val recurring = dao.getRecurring().state(emptyList())

    val pending = dao.getPending().state(emptyList())

    private val _taxPercent = MutableStateFlow(settings.getInt(TAX_KEY, 0))

    /** Share of freelance income to keep aside. Zero means off. */
    val taxPercent = _taxPercent.asStateFlow()

    private val _restoreCandidate = MutableStateFlow<BackupData?>(null)

    /** A checked backup waiting for the user to confirm. Kept here so rotation keeps it. */
    val restoreCandidate = _restoreCandidate.asStateFlow()

    fun save(transaction: Transaction) {
        viewModelScope.launch { dao.saveTransaction(transaction) }
    }

    fun delete(transaction: Transaction) {
        viewModelScope.launch { dao.deleteTransaction(transaction) }
    }

    /** A null limit removes the budget. */
    fun setBudget(category: String, limitMinor: Long?) {
        viewModelScope.launch {
            if (limitMinor == null) dao.deleteBudget(category)
            else dao.saveBudget(Budget(category, limitMinor))
        }
    }

    fun saveRecurring(item: Recurring) {
        viewModelScope.launch { dao.saveRecurring(item) }
    }

    fun deleteRecurring(item: Recurring) {
        viewModelScope.launch { dao.deleteRecurring(item) }
    }

    /** Marks the current due date as paid, or skips it without recording anything. */
    fun settleRecurring(item: Recurring, paid: Boolean) {
        val due = LocalDate.ofEpochDay(item.nextDue)
        val entry = if (!paid) null else Transaction(
            description = item.name,
            amountMinor = item.amountMinor,
            isIncome = item.isIncome,
            category = item.category,
            // A late payment is filed on its due date; one paid early or on time, now.
            date = if (due < LocalDate.now()) {
                due.atTime(12, 0).toEpochSecond(ZoneId.systemDefault())
            } else {
                Instant.now().epochSecond
            }
        )
        val next = followingDue(due, item.dayOfMonth).toEpochDay()
        viewModelScope.launch { dao.settleRecurring(item, next, entry) }
    }

    fun savePending(payment: PendingPayment) {
        viewModelScope.launch { dao.savePending(payment) }
    }

    fun deletePending(payment: PendingPayment) {
        viewModelScope.launch { dao.deletePending(payment.id) }
    }

    fun receivePending(payment: PendingPayment) {
        val income = Transaction(
            description = payment.client,
            amountMinor = payment.amountMinor,
            isIncome = true,
            category = "Freelance",
            date = Instant.now().epochSecond
        )
        viewModelScope.launch { dao.receivePending(payment.id, income) }
    }

    fun setTaxPercent(percent: Int) {
        settings.edit().putInt(TAX_KEY, percent).apply()
        _taxPercent.value = percent
    }

    // The exports read from the database: the screen's lists may not have loaded yet if
    // Android recreated the app while the file picker was open.

    fun exportCsv(uri: Uri, onDone: (success: Boolean) -> Unit) =
        write(uri, onDone) { toCsv(dao.getAllTransactions().first()) }

    fun exportBackup(uri: Uri, onDone: (success: Boolean) -> Unit) = write(uri, onDone) {
        toBackupJson(
            BackupData(
                transactions = dao.getAllTransactions().first(),
                budgets = dao.getBudgets().first(),
                recurring = dao.getRecurring().first(),
                pending = dao.getPending().first(),
                taxPercent = settings.getInt(TAX_KEY, 0)
            )
        )
    }

    private fun write(uri: Uri, onDone: (Boolean) -> Unit, content: suspend () -> String) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    // Build the text first, so a failure here leaves the file untouched.
                    val text = content()
                    val stream = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                    requireNotNull(stream).bufferedWriter().use { it.write(text) }
                }.isSuccess
            }
            onDone(success)
        }
    }

    /** Reads and checks a backup. Nothing changes until [confirmRestore]. */
    fun readBackup(uri: Uri, onInvalid: () -> Unit) {
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = getApplication<Application>().contentResolver.openInputStream(uri)
                    parseBackup(requireNotNull(stream).use { it.readLimited() })
                }.getOrNull()
            }
            if (data == null) onInvalid() else _restoreCandidate.value = data
        }
    }

    private fun InputStream.readLimited(): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            out.write(buffer, 0, count)
            require(out.size() <= MAX_BACKUP_BYTES) { "File is too large" }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun cancelRestore() {
        _restoreCandidate.value = null
    }

    fun confirmRestore(onDone: (success: Boolean) -> Unit) {
        val data = _restoreCandidate.value ?: return
        _restoreCandidate.value = null
        viewModelScope.launch {
            val success = runCatching {
                dao.replaceAll(data.transactions, data.budgets, data.recurring, data.pending)
            }.isSuccess
            if (success) setTaxPercent(data.taxPercent)
            onDone(success)
        }
    }
}
