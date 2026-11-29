@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fm.mrc.expensetracker.ai.categoryFromHistory
import fm.mrc.expensetracker.ai.tipsSummary
import fm.mrc.expensetracker.data.PendingPayment
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.ui.AiTipsCard
import fm.mrc.expensetracker.ui.BudgetsScreen
import fm.mrc.expensetracker.ui.ChatScreen
import fm.mrc.expensetracker.ui.SettingsScreen
import fm.mrc.expensetracker.ui.Suggestion
import fm.mrc.expensetracker.ui.RestoreDialog
import fm.mrc.expensetracker.ui.ToolsScreen
import fm.mrc.expensetracker.ui.HomeScreen
import fm.mrc.expensetracker.ui.InsightsScreen
import fm.mrc.expensetracker.ui.TransactionEditor
import fm.mrc.expensetracker.ui.TypeFilter
import fm.mrc.expensetracker.ui.theme.ExpenseTrackerTheme
import fm.mrc.expensetracker.viewmodel.AiViewModel
import fm.mrc.expensetracker.viewmodel.Tips
import fm.mrc.expensetracker.viewmodel.TransactionViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ExpenseTrackerTheme {
                Surface(Modifier.fillMaxSize()) { ExpenseTrackerScreen() }
            }
        }
    }
}

private enum class Tab(val label: String) {
    HOME("Home"), CHAT("Chat"), INSIGHTS("Insights"), BUDGETS("Budgets"), TOOLS("Tools")
}

private fun reminderText(
    recurring: List<Recurring>,
    pending: List<PendingPayment>,
    today: LocalDate
): String? {
    val due = recurring.count { it.nextDue <= today.toEpochDay() }
    val late = pending.count { it.dueDay < today.toEpochDay() }
    return listOfNotNull(
        if (due > 0) "Recurring payments due: $due" else null,
        if (late > 0) "Overdue client payments: $late" else null
    ).joinToString("\n").ifEmpty { null }
}

private const val NOT_EDITING = -1L
private const val NEW_TRANSACTION = 0L

@Composable
private fun ExpenseTrackerScreen(
    viewModel: TransactionViewModel = viewModel(),
    aiViewModel: AiViewModel = viewModel()
) {
    val ai by aiViewModel.state.collectAsStateWithLifecycle()
    val chat by aiViewModel.chat.collectAsStateWithLifecycle()
    val sending by aiViewModel.sending.collectAsStateWithLifecycle()
    val tips by aiViewModel.tips.collectAsStateWithLifecycle()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val recurring by viewModel.recurring.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val taxPercent by viewModel.taxPercent.collectAsStateWithLifecycle()
    val restoreCandidate by viewModel.restoreCandidate.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(TypeFilter.ALL) }
    var editingId by rememberSaveable { mutableStateOf(NOT_EDITING) }
    // The transaction a new one is being copied from, or 0.
    var copyFromId by rememberSaveable { mutableStateOf(0L) }
    // Held here so the list keeps its place while the editor is open.
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val month = YearMonth.parse(monthText)
    val onMonthChange = { picked: YearMonth -> monthText = picked.toString() }

    val notify: (String) -> Unit = { message ->
        scope.launch { snackbar.showSnackbar(message) }
    }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsv(uri) { notify(if (it) "Exported" else "Export failed. Try again.") }
        }
    }
    val backUp = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri) {
                notify(if (it) "Backup saved" else "Backup failed. Try again.")
            }
        }
    }
    // Any type: file managers often label a .json file as something else.
    val pickBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.readBackup(uri) { notify("That file is not a usable backup. Nothing changed.") }
        }
    }

    val all = transactions
    if (all == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    restoreCandidate?.let { data ->
        RestoreDialog(
            data = data,
            currentCount = all.size,
            onCancel = viewModel::cancelRestore,
            onConfirm = {
                viewModel.confirmRestore {
                    notify(if (it) "Backup restored" else "Restore failed. Nothing changed.")
                }
            }
        )
    }

    if (showSettings) {
        SettingsScreen(
            state = ai,
            onConnect = aiViewModel::connect,
            onChooseModel = aiViewModel::chooseModel,
            onRemove = aiViewModel::remove,
            onActivate = aiViewModel::activate,
            onAutoCategorise = aiViewModel::setAutoCategorise,
            onClose = { showSettings = false }
        )
        return
    }

    if (editingId != NOT_EDITING) {
        val original = all.firstOrNull { it.id == editingId }
        if (original != null || editingId == NEW_TRANSACTION) {
            // A new key gives the form fresh fields when it switches to a copy.
            key(editingId, copyFromId) { TransactionEditor(
                original = original,
                template = if (editingId == NEW_TRANSACTION) {
                    all.firstOrNull { it.id == copyFromId }
                } else null,
                suggest = { note, isIncome, amount ->
                    // What you chose last time wins, and needs no network.
                    categoryFromHistory(all, note, isIncome)
                        ?.let { Suggestion(it, "Suggested from your earlier entries") }
                        ?: aiViewModel.suggestCategory(note, isIncome, amount)
                            ?.let { Suggestion(it, "Suggested by AI. Tap another to change it") }
                },
                onCopy = {
                    copyFromId = it.id
                    editingId = NEW_TRANSACTION
                },
                onSave = {
                    viewModel.save(it)
                    editingId = NOT_EDITING
                },
                onDelete = { deleted ->
                    viewModel.delete(deleted)
                    editingId = NOT_EDITING
                    scope.launch {
                        val result = snackbar.showSnackbar(
                            "Transaction deleted",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Long
                        )
                        if (result == SnackbarResult.ActionPerformed) viewModel.save(deleted)
                    }
                },
                onClose = { editingId = NOT_EDITING }
            ) }
            return
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Expense Tracker") },
                actions = {
                    IconButton(
                        onClick = { export.launch("expenses-${LocalDate.now()}.csv") },
                        enabled = all.isNotEmpty()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Export all to CSV")
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.values().forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = {
                            Icon(
                                when (it) {
                                    Tab.HOME -> Icons.Default.Home
                                    Tab.CHAT -> Icons.Default.Face
                                    Tab.INSIGHTS -> Icons.Default.DateRange
                                    Tab.BUDGETS -> Icons.Default.Star
                                    Tab.TOOLS -> Icons.Default.Build
                                },
                                contentDescription = null
                            )
                        },
                        label = { Text(it.label) }
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == Tab.HOME) {
                ExtendedFloatingActionButton(
                    onClick = {
                        copyFromId = 0
                        editingId = NEW_TRANSACTION
                    },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Add") }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val content = Modifier.padding(padding)
        when (tab) {
            Tab.HOME -> HomeScreen(
                all = all,
                budgets = budgets,
                reminder = reminderText(recurring, pending, LocalDate.now()),
                onOpenTools = { tab = Tab.TOOLS },
                month = month,
                onMonthChange = onMonthChange,
                query = query,
                onQueryChange = { query = it },
                filter = filter,
                onFilterChange = { filter = it },
                onOpen = { editingId = it.id },
                listState = listState,
                modifier = content
            )
            Tab.CHAT -> ChatScreen(
                ready = ai.ready,
                providerName = ai.active?.label,
                messages = chat,
                sending = sending,
                onSend = aiViewModel::send,
                onUndo = aiViewModel::undo,
                onClear = aiViewModel::clearChat,
                onOpenEntry = { editingId = it.id },
                onOpenSettings = { showSettings = true },
                modifier = content.consumeWindowInsets(padding).imePadding()
            )
            Tab.INSIGHTS -> InsightsScreen(
                all = all,
                recurring = recurring,
                taxPercent = taxPercent,
                onTaxPercentChange = viewModel::setTaxPercent,
                aiCard = {
                    AiTipsCard(
                        ready = ai.ready,
                        tips = tips[monthText] ?: Tips(),
                        onGet = {
                            aiViewModel.getTips(
                                monthText,
                                tipsSummary(all, budgets, recurring, pending, month, LocalDate.now())
                            )
                        },
                        onOpenSettings = { showSettings = true }
                    )
                },
                month = month,
                onMonthChange = onMonthChange,
                modifier = content
            )
            Tab.BUDGETS -> BudgetsScreen(
                all, budgets, month, onMonthChange, viewModel::setBudget, content
            )
            Tab.TOOLS -> ToolsScreen(
                recurring = recurring,
                pending = pending,
                onSaveRecurring = viewModel::saveRecurring,
                onDeleteRecurring = viewModel::deleteRecurring,
                onSettleRecurring = viewModel::settleRecurring,
                onSavePending = viewModel::savePending,
                onDeletePending = viewModel::deletePending,
                onReceivePending = {
                    viewModel.receivePending(it)
                    notify("Added to income")
                },
                onBackUp = { backUp.launch("expense-backup-${LocalDate.now()}.json") },
                onRestore = { pickBackup.launch(arrayOf("*/*")) },
                onExportCsv = { export.launch("expenses-${LocalDate.now()}.csv") },
                modifier = content
            )
        }
    }
}
