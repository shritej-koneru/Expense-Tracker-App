package fm.mrc.expensetracker.viewmodel

import android.app.Application
import fm.mrc.expensetracker.ai.decodeActive
import fm.mrc.expensetracker.ai.encodeActive
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fm.mrc.expensetracker.ExpenseTrackerApp
import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Client
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.PendingPayment
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.data.Transfer
import fm.mrc.expensetracker.domain.ALL_SPACES
import fm.mrc.expensetracker.domain.BackupData
import fm.mrc.expensetracker.domain.inSpace
import fm.mrc.expensetracker.domain.summarize
import fm.mrc.expensetracker.domain.targetSpace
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
import kotlinx.coroutines.flow.combine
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
private const val SPACE_KEY = "space"
private const val LAST_SPACE_KEY = "lastSpace"

// ponytail: every screen filters one in-memory list, which is fine for thousands of rows.
// Move totals into SQL queries if the app ever feels slow.
class TransactionViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = (application as ExpenseTrackerApp).database.transactionDao()
    private val settings = application.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    private val allTransactions = dao.getAllTransactions()
    private val allBudgets = dao.getBudgets()
    private val allRecurring = dao.getRecurring().state(emptyList())
    private val allPending = dao.getPending().state(emptyList())

    val spaces: StateFlow<List<Space>> = dao.getSpaces().state(emptyList())

    /** Every goal in every Space, for working out what is reserved. */
    val allGoals: StateFlow<List<Goal>> = dao.getGoals().state(emptyList())

    private val _selected = MutableStateFlow(settings.getLong(SPACE_KEY, 1L))

    /** The Space on screen, or [ALL_SPACES]. */
    val selected = _selected.asStateFlow()

    /** Where a new record goes right now. */
    fun target(): Long =
        targetSpace(_selected.value, settings.getLong(LAST_SPACE_KEY, 1L), spaces.value.map { it.id })

    fun select(id: Long) {
        _selected.value = id
        settings.edit().putLong(SPACE_KEY, id).apply()
    }

    /** Null while the database is still loading. Only the selected Space's records. */
    val transactions: StateFlow<List<Transaction>?> =
        combine(allTransactions, _selected) { list, id ->
            list.inSpace(id) { it.spaceId } as List<Transaction>?
        }.state(null)

    val transfers: StateFlow<List<Transfer>> =
        combine(dao.getTransfers(), _selected) { list, id -> list.inSpace(id) }.state(emptyList())

    private val allDebts = dao.getDebts()
    private val allRepayments = dao.getRepayments()

    val summaries = combine(spaces, allTransactions, dao.getTransfers(), allDebts, allRepayments) { s, t, x, d, r ->
        summarize(s, t, x, d, r)
    }.state(emptyList())

    /** Every debt in every Space, for working out what you owe. */
    val allDebtList: StateFlow<List<Debt>> = allDebts.state(emptyList())

    /** Every project and client in every Space; the editor needs them to label a transaction. */
    val allProjects: StateFlow<List<Project>> = dao.getProjects().state(emptyList())
    val projects = combine(allProjects, _selected) { list, id -> list.inSpace(id) { it.spaceId } }.state(emptyList())
    val clients = combine(dao.getClients(), _selected) { list, id -> list.inSpace(id) { it.spaceId } }.state(emptyList())

    val debts = combine(allDebts, _selected) { list, id -> list.inSpace(id) { it.spaceId } }.state(emptyList())

    val repayments: StateFlow<List<Repayment>> = allRepayments.state(emptyList())

    /** Category name to monthly limit. All Spaces adds the limits up. */
    val budgets = combine(allBudgets, _selected) { list, id ->
        list.inSpace(id) { it.spaceId }.groupBy { it.category }
            .mapValues { (_, rows) -> rows.sumOf { it.limitMinor } }
    }.state(emptyMap())

    val goals = combine(allGoals, _selected) { list, id -> list.inSpace(id) { it.spaceId } }
        .state(emptyList())

    val recurring = combine(allRecurring, _selected) { list, id -> list.inSpace(id) { it.spaceId } }
        .state(emptyList())

    val pending = combine(allPending, _selected) { list, id -> list.inSpace(id) { it.spaceId } }
        .state(emptyList())

    private val core = combine(
        allTransactions, dao.getTransfers(), allBudgets, allGoals, allDebts
    ) { t, x, b, g, d ->
        fm.mrc.expensetracker.ai.CopilotData(
            spaces = emptyList(), transactions = t, transfers = x, budgets = b, goals = g, debts = d,
            repayments = emptyList(), projects = emptyList(), recurring = emptyList(),
            today = java.time.LocalDate.now(), selected = 0
        )
    }

    /** What the insight and recommendation engines read: everything, with the Space on screen. */
    private val snapshot: kotlinx.coroutines.flow.Flow<fm.mrc.expensetracker.ai.CopilotData> = combine(
        combine(core, allRepayments, allProjects, allRecurring, spaces) { c, r, p, rec, sp ->
            c.copy(repayments = r, projects = p, recurring = rec, spaces = sp)
        },
        allPending, _selected
    ) { c, pending, sel ->
        c.copy(pending = pending, selected = sel, today = java.time.LocalDate.now())
    }

    /** Every observation the app can make about the selected Space, worked out on the phone. */
    private val allInsights: StateFlow<List<fm.mrc.expensetracker.ai.Insight>> =
        snapshot.map { fm.mrc.expensetracker.ai.buildInsights(it) }.state(emptyList())

    private val _recPrefs = MutableStateFlow(loadRecPrefs())
    val recPrefs = _recPrefs.asStateFlow()

    private fun loadRecPrefs() = fm.mrc.expensetracker.ai.RecPrefs(
        protect = settings.getStringSet("recProtect", emptySet()).orEmpty(),
        reduce = settings.getStringSet("recReduce", emptySet()).orEmpty(),
        style = fm.mrc.expensetracker.ai.SavingStyle.values().firstOrNull { it.name == settings.getString("recStyle", null) }
            ?: fm.mrc.expensetracker.ai.SavingStyle.BALANCED,
        hidden = settings.getStringSet("recHidden", emptySet()).orEmpty(),
        active = settings.getStringSet("recActive", emptySet()).orEmpty().mapNotNull { decodeActive(it) },
        liked = settings.getStringSet("recLiked", emptySet()).orEmpty()
            .mapNotNull { name -> fm.mrc.expensetracker.ai.RecKind.values().firstOrNull { it.name == name } }.toSet(),
        snoozed = settings.getStringSet("recSnoozed", emptySet()).orEmpty().mapNotNull {
            val at = it.lastIndexOf('|')
            if (at < 0) null else it.substring(0, at) to (it.substring(at + 1).toLongOrNull() ?: return@mapNotNull null)
        }.toMap()
    )

    private fun saveRecPrefs(next: fm.mrc.expensetracker.ai.RecPrefs) {
        _recPrefs.value = next
        settings.edit()
            .putStringSet("recProtect", next.protect).putStringSet("recReduce", next.reduce)
            .putString("recStyle", next.style.name).putStringSet("recHidden", next.hidden)
            .putStringSet("recActive", next.active.map { encodeActive(it) }.toSet())
            .putStringSet("recLiked", next.liked.map { it.name }.toSet())
            .putStringSet("recSnoozed", next.snoozed.map { "${it.key}|${it.value}" }.toSet())
            .apply()
    }

    /** Personal suggestions for the selected Space, from local calculations only. */
    val recommendations: StateFlow<fm.mrc.expensetracker.ai.Recommendations> = combine(snapshot, _recPrefs) { d, p ->
        fm.mrc.expensetracker.ai.buildRecommendations(d, p)
    }.state(fm.mrc.expensetracker.ai.Recommendations(false, emptyList(), emptyList(), emptyList()))

    fun setRecProtect(categories: Set<String>) = saveRecPrefs(_recPrefs.value.copy(protect = categories, reduce = _recPrefs.value.reduce - categories))
    fun setRecReduce(categories: Set<String>) = saveRecPrefs(_recPrefs.value.copy(reduce = categories, protect = _recPrefs.value.protect - categories))
    fun setSavingStyle(style: fm.mrc.expensetracker.ai.SavingStyle) = saveRecPrefs(_recPrefs.value.copy(style = style))

    fun acceptRecommendation(rec: fm.mrc.expensetracker.ai.Recommendation) =
        saveRecPrefs(fm.mrc.expensetracker.ai.accept(_recPrefs.value, rec, java.time.YearMonth.now()))

    fun hideRecommendation(key: String) = saveRecPrefs(_recPrefs.value.copy(hidden = _recPrefs.value.hidden + key))

    /** Tells the app why a suggestion does not suit, so later suggestions change. */
    fun giveFeedback(rec: fm.mrc.expensetracker.ai.Recommendation, reason: fm.mrc.expensetracker.ai.FeedbackReason) =
        saveRecPrefs(fm.mrc.expensetracker.ai.applyFeedback(_recPrefs.value, rec, reason, java.time.LocalDate.now()))

    fun markHelpful(rec: fm.mrc.expensetracker.ai.Recommendation) =
        saveRecPrefs(fm.mrc.expensetracker.ai.markHelpful(_recPrefs.value, rec))

    fun stopFollowing(key: String) = saveRecPrefs(_recPrefs.value.copy(active = _recPrefs.value.active.filterNot { it.key == key }))

    /** Dismissed or snoozed insights: key to the last day it stays hidden. */
    private val _hidden = MutableStateFlow(loadHidden())
    private fun loadHidden(): Map<String, Long> =
        settings.getStringSet("insightsHidden", emptySet()).orEmpty().mapNotNull {
            val at = it.lastIndexOf('|')
            if (at < 0) null else it.substring(0, at) to (it.substring(at + 1).toLongOrNull() ?: return@mapNotNull null)
        }.toMap()

    val insights: StateFlow<List<fm.mrc.expensetracker.ai.Insight>> = combine(allInsights, _hidden) { all, hidden ->
        fm.mrc.expensetracker.ai.visibleInsights(all, hidden, java.time.LocalDate.now())
    }.state(emptyList())

    private fun hide(key: String, lastDay: Long) {
        // Entries that have already come back are dropped so the stored list stays small.
        val today = java.time.LocalDate.now().toEpochDay()
        val next = (_hidden.value + (key to lastDay)).filterValues { it >= today }
        _hidden.value = next
        settings.edit().putStringSet("insightsHidden", next.map { "${it.key}|${it.value}" }.toSet()).apply()
    }

    fun dismissInsight(key: String) = hide(key, Long.MAX_VALUE)

    /** Hides an insight for [days] days. */
    fun snoozeInsight(key: String, days: Int = 7) = hide(key, java.time.LocalDate.now().toEpochDay() + days - 1)

    private val _taxPercent = MutableStateFlow(settings.getInt(TAX_KEY, 0))

    /** Share of freelance income to keep aside. Zero means off. */
    val taxPercent = _taxPercent.asStateFlow()

    private val _restoreCandidate = MutableStateFlow<BackupData?>(null)

    /** A checked backup waiting for the user to confirm. Kept here so rotation keeps it. */
    val restoreCandidate = _restoreCandidate.asStateFlow()

    fun save(transaction: Transaction) {
        settings.edit().putLong(LAST_SPACE_KEY, transaction.spaceId).apply()
        viewModelScope.launch { dao.saveTransaction(transaction) }
    }

    fun saveSpace(space: Space) {
        viewModelScope.launch {
            val id = dao.saveSpace(space)
            if (space.id == 0L) select(id)
        }
    }

    /** Removes a Space and everything in it. The last Space cannot be removed. */
    fun deleteSpace(id: Long) {
        if (spaces.value.size < 2) return
        if (_selected.value == id) select(spaces.value.first { it.id != id }.id)
        viewModelScope.launch { dao.deleteSpace(id) }
    }

    /** A new debt goes to the selected Space. */
    fun saveProject(project: Project) {
        // A new project goes to the selected Space; an edit stays where it was made.
        val saved = if (project.id == 0L) project.copy(spaceId = target()) else project
        viewModelScope.launch { dao.saveProject(saved) }
    }

    fun deleteProject(project: Project) {
        viewModelScope.launch { dao.deleteProject(project.id) }
    }

    fun saveClient(client: Client) {
        val saved = if (client.id == 0L) client.copy(spaceId = target()) else client
        viewModelScope.launch { dao.saveClient(saved) }
    }

    fun deleteClient(client: Client) {
        viewModelScope.launch { dao.deleteClient(client.id) }
    }

    /** Money received for a project: an ordinary income entry, labelled with the project. */
    fun receivePayment(project: Project, amountMinor: Long) {
        save(
            Transaction(
                description = "Payment: ${project.name}", amountMinor = amountMinor, isIncome = true,
                category = "Freelance", date = java.time.Instant.now().epochSecond,
                spaceId = project.spaceId, projectId = project.id
            )
        )
    }

    fun saveDebt(debt: Debt) {
        viewModelScope.launch { dao.saveDebt(debt.copy(spaceId = target())) }
    }

    fun repay(debt: Debt, amountMinor: Long) {
        viewModelScope.launch {
            dao.saveRepayment(Repayment(debtId = debt.id, amountMinor = amountMinor, date = Instant.now().epochSecond))
        }
    }

    fun deleteDebt(debt: Debt) {
        viewModelScope.launch { dao.deleteDebt(debt.id) }
    }

    /** Your share is the only expense; each friend's share becomes money they owe you. */
    fun saveSplit(expense: Transaction, friends: List<Debt>) {
        val space = target()
        viewModelScope.launch {
            dao.saveSplit(expense.copy(spaceId = space), friends.map { it.copy(spaceId = space) })
        }
    }

    fun saveGoal(goal: Goal) {
        // A new goal goes to the selected Space; an edit stays where it was made.
        val saved = if (goal.id == 0L) goal.copy(spaceId = target()) else goal
        viewModelScope.launch { dao.saveGoal(saved) }
    }

    fun deleteGoal(goal: Goal) {
        viewModelScope.launch { dao.deleteGoal(goal.id) }
    }

    fun transfer(transfer: Transfer) {
        viewModelScope.launch { dao.saveTransfer(transfer) }
    }

    fun deleteTransfer(transfer: Transfer) {
        viewModelScope.launch { dao.deleteTransfer(transfer) }
    }

    fun delete(transaction: Transaction) {
        viewModelScope.launch { dao.deleteTransaction(transaction) }
    }

    /** A null limit removes the budget. */
    fun setBudget(category: String, limitMinor: Long?) {
        viewModelScope.launch {
            val space = target()
            if (limitMinor == null) dao.deleteBudget(space, category)
            else dao.saveBudget(Budget(category, limitMinor, space))
        }
    }

    fun saveRecurring(item: Recurring) {
        // An edit stays in the Space it was created in.
        val space = allRecurring.value.firstOrNull { it.id == item.id }?.spaceId ?: target()
        viewModelScope.launch { dao.saveRecurring(item.copy(spaceId = space)) }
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
            spaceId = item.spaceId,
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
        val space = allPending.value.firstOrNull { it.id == payment.id }?.spaceId ?: target()
        viewModelScope.launch { dao.savePending(payment.copy(spaceId = space)) }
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
            date = Instant.now().epochSecond,
            spaceId = payment.spaceId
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
        write(uri, onDone) { toCsv(dao.getAllTransactions().first(), spaces = dao.getSpaces().first()) }

    fun exportBackup(uri: Uri, onDone: (success: Boolean) -> Unit) = write(uri, onDone) {
        toBackupJson(
            BackupData(
                transactions = dao.getAllTransactions().first(),
                spaces = dao.getSpaces().first(),
                transfers = dao.getTransfers().first(),
                goals = dao.getGoals().first(),
                debts = dao.getDebts().first(),
                repayments = dao.getRepayments().first(),
                clients = dao.getClients().first(),
                projects = dao.getProjects().first(),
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
                dao.replaceAll(
                    data.transactions, data.budgets, data.recurring, data.pending, data.spaces, data.transfers, data.goals,
                    data.debts, data.repayments, data.clients, data.projects
                )
            }.isSuccess
            if (success) setTaxPercent(data.taxPercent)
            onDone(success)
        }
    }
}
