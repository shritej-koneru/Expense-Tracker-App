@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fm.mrc.expensetracker.ai.categoryFromHistory
import fm.mrc.expensetracker.ai.tipsSummary
import fm.mrc.expensetracker.data.PendingPayment
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.ui.AiTipsCard
import fm.mrc.expensetracker.ui.AppOpeningSplash
import fm.mrc.expensetracker.ui.BudgetsScreen
import fm.mrc.expensetracker.ui.ChatScreen
import fm.mrc.expensetracker.ui.HomeScreen
import fm.mrc.expensetracker.ui.HomeSkeletonLoader
import fm.mrc.expensetracker.ui.InsightsScreen
import fm.mrc.expensetracker.ui.LiveTutorialOverlay
import fm.mrc.expensetracker.ui.LocalTutorialTargetRegistry
import fm.mrc.expensetracker.ui.PermissionsOnboardingScreen
import fm.mrc.expensetracker.ui.RestoreDialog
import fm.mrc.expensetracker.ui.SettingsScreen
import fm.mrc.expensetracker.ui.Suggestion
import fm.mrc.expensetracker.ui.ToolsScreen
import fm.mrc.expensetracker.ui.TransactionDetail
import fm.mrc.expensetracker.ui.TransactionEditor
import fm.mrc.expensetracker.ui.TutorialCompletedOverlay
import fm.mrc.expensetracker.ui.TutorialTargets
import fm.mrc.expensetracker.ui.TypeFilter
import fm.mrc.expensetracker.ui.overlayTutorialSteps
import fm.mrc.expensetracker.ui.pressScale
import fm.mrc.expensetracker.ui.rememberTapHaptic
import fm.mrc.expensetracker.ui.tutorialTarget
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

private enum class TutorialStage {
    OFF, PERMISSIONS, LIVE_OVERLAY, COMPLETED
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
private const val UI_PREFS = "ui_prefs"
private const val KEY_TUTORIAL_DONE = "tutorial_completed"
private const val KEY_SWIPE_ACTIONS = "swipe_actions_enabled"

@Composable
private fun ExpenseTrackerScreen(
    viewModel: TransactionViewModel = viewModel(),
    aiViewModel: AiViewModel = viewModel()
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
    }
    var showOpeningSplash by rememberSaveable { mutableStateOf(true) }
    var swipeActionsEnabled by rememberSaveable {
        mutableStateOf(prefs.getBoolean(KEY_SWIPE_ACTIONS, true))
    }
    var tutorialStage by rememberSaveable {
        mutableStateOf(
            if (prefs.getBoolean(KEY_TUTORIAL_DONE, false)) TutorialStage.OFF
            else TutorialStage.PERMISSIONS
        )
    }
    var overlayStepIndex by rememberSaveable { mutableIntStateOf(0) }
    var isRevisitingTutorial by rememberSaveable { mutableStateOf(false) }
    val targetBounds = remember { mutableStateMapOf<String, Rect>() }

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
    var insightsAllTime by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(TypeFilter.ALL) }
    var editingId by rememberSaveable { mutableStateOf(NOT_EDITING) }
    // The transaction whose details are open. The editor, when open, sits on top of it.
    var viewingId by rememberSaveable { mutableStateOf(NOT_EDITING) }
    // The transaction a new one is being copied from, or 0.
    var copyFromId by rememberSaveable { mutableStateOf(0L) }
    // Held here so the list keeps its place while the editor is open.
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val month = YearMonth.parse(monthText)
    val onMonthChange = { picked: YearMonth -> monthText = picked.toString() }
    val tapHaptic = rememberTapHaptic()

    // Sync the live app tab & scroll position with the current overlay tutorial step.
    LaunchedEffect(tutorialStage, overlayStepIndex) {
        if (tutorialStage == TutorialStage.LIVE_OVERLAY) {
            val step = overlayTutorialSteps.getOrNull(overlayStepIndex) ?: return@LaunchedEffect
            when (step.targetId) {
                TutorialTargets.HOME_SUMMARY -> {
                    tab = Tab.HOME
                    query = ""
                    listState.animateScrollToItem(0)
                }
                TutorialTargets.HOME_ADD_FAB, TutorialTargets.TOP_SETTINGS -> tab = Tab.HOME
                TutorialTargets.TAB_CHAT -> tab = Tab.CHAT
                TutorialTargets.TAB_INSIGHTS -> tab = Tab.INSIGHTS
                TutorialTargets.TAB_BUDGETS -> tab = Tab.BUDGETS
                TutorialTargets.TAB_TOOLS -> tab = Tab.TOOLS
            }
        }
    }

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

    AnimatedVisibility(
        visible = showOpeningSplash,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(280))
    ) {
        AppOpeningSplash(onFinished = { showOpeningSplash = false })
    }
    if (showOpeningSplash) return

    AnimatedVisibility(
        visible = tutorialStage == TutorialStage.PERMISSIONS,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(240))
    ) {
        PermissionsOnboardingScreen(
            isRevisiting = isRevisitingTutorial,
            onContinue = {
                overlayStepIndex = 0
                tab = Tab.HOME
                query = ""
                tutorialStage = TutorialStage.LIVE_OVERLAY
            },
            onSkip = {
                tutorialStage = TutorialStage.OFF
                isRevisitingTutorial = false
            }
        )
    }
    if (tutorialStage == TutorialStage.PERMISSIONS) return

    AnimatedVisibility(
        visible = tutorialStage == TutorialStage.COMPLETED,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(280))
    ) {
        TutorialCompletedOverlay(
            onDone = {
                prefs.edit().putBoolean(KEY_TUTORIAL_DONE, true).apply()
                tab = Tab.HOME
                tutorialStage = TutorialStage.OFF
                isRevisitingTutorial = false
            }
        )
    }
    if (tutorialStage == TutorialStage.COMPLETED) return

    val all = transactions
    if (all == null) {
        HomeSkeletonLoader()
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

    AnimatedVisibility(
        visible = showSettings,
        enter = slideInVertically(tween(260)) { it / 12 } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(200)) { it / 12 } + fadeOut(tween(180))
    ) {
        SettingsScreen(
            state = ai,
            onConnect = aiViewModel::connect,
            onChooseModel = aiViewModel::chooseModel,
            onRemove = aiViewModel::remove,
            onActivate = aiViewModel::activate,
            onAutoCategorise = aiViewModel::setAutoCategorise,
            swipeActionsEnabled = swipeActionsEnabled,
            onSwipeActionsChange = { enabled ->
                swipeActionsEnabled = enabled
                prefs.edit().putBoolean(KEY_SWIPE_ACTIONS, enabled).apply()
            },
            onRevisitTutorial = {
                showSettings = false
                editingId = NOT_EDITING
                tab = Tab.HOME
                overlayStepIndex = 0
                isRevisitingTutorial = true
                tutorialStage = TutorialStage.PERMISSIONS
            },
            onClose = { showSettings = false }
        )
    }
    if (showSettings) return

    if (editingId != NOT_EDITING) {
        val original = all.firstOrNull { it.id == editingId }
        if (original != null || editingId == NEW_TRANSACTION) {
            // A new key gives the form fresh fields when it switches to a copy.
            key(editingId, copyFromId) {
                TransactionEditor(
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
                        viewingId = NOT_EDITING
                        copyFromId = it.id
                        editingId = NEW_TRANSACTION
                    },
                    onSave = viewModel::save,
                    onDelete = { deleted ->
                        // Otherwise an Undo would bring the details screen back by itself.
                        viewingId = NOT_EDITING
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
                )
            }
            return
        }
    }

    val viewing = all.firstOrNull { it.id == viewingId }
    if (viewing != null) {
        TransactionDetail(
            transaction = viewing,
            // Closing the editor returns here, showing the saved changes.
            onEdit = { editingId = viewing.id },
            onClose = { viewingId = NOT_EDITING }
        )
        return
    }

    val isHomeScrolled by remember {
        derivedStateOf {
            tab == Tab.HOME && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24)
        }
    }
    val topBarColor by animateColorAsState(
        targetValue = if (isHomeScrolled) MaterialTheme.colorScheme.surfaceContainerLow
        else MaterialTheme.colorScheme.surface,
        animationSpec = tween(220),
        label = "topBarColor"
    )

    CompositionLocalProvider(
        LocalTutorialTargetRegistry provides { id, rect -> targetBounds[id] = rect }
    ) {
        Box(Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    Column {
                        TopAppBar(
                            title = { Text("Expense Tracker") },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = topBarColor),
                            actions = {
                                IconButton(
                                    onClick = {
                                        tapHaptic()
                                        export.launch("expenses-${LocalDate.now()}.csv")
                                    },
                                    enabled = all.isNotEmpty()
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Export all to CSV")
                                }
                                IconButton(
                                    onClick = {
                                        tapHaptic()
                                        showSettings = true
                                    },
                                    modifier = Modifier.tutorialTarget(TutorialTargets.TOP_SETTINGS)
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = "Settings")
                                }
                            }
                        )
                        AnimatedVisibility(visible = isHomeScrolled, enter = fadeIn(), exit = fadeOut()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                },
                bottomBar = {
                    NavigationBar {
                        Tab.values().forEach {
                            val targetMod = when (it) {
                                Tab.CHAT -> Modifier.tutorialTarget(TutorialTargets.TAB_CHAT)
                                Tab.INSIGHTS -> Modifier.tutorialTarget(TutorialTargets.TAB_INSIGHTS)
                                Tab.BUDGETS -> Modifier.tutorialTarget(TutorialTargets.TAB_BUDGETS)
                                Tab.TOOLS -> Modifier.tutorialTarget(TutorialTargets.TAB_TOOLS)
                                Tab.HOME -> Modifier
                            }
                            NavigationBarItem(
                                selected = tab == it,
                                onClick = {
                                    if (tab != it) tapHaptic()
                                    tab = it
                                },
                                modifier = targetMod,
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
                    AnimatedVisibility(
                        visible = tab == Tab.HOME,
                        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                        exit = scaleOut(tween(150)) + fadeOut(tween(150))
                    ) {
                        val fabInteraction = remember { MutableInteractionSource() }
                        ExtendedFloatingActionButton(
                            onClick = {
                                tapHaptic()
                                copyFromId = 0
                                editingId = NEW_TRANSACTION
                            },
                            interactionSource = fabInteraction,
                            modifier = Modifier
                                .tutorialTarget(TutorialTargets.HOME_ADD_FAB)
                                .pressScale(fabInteraction, pressedScale = 0.94f),
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text("Add") }
                        )
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) }
            ) { padding ->
                val content = Modifier.padding(padding)
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                    },
                    label = "tabTransition"
                ) { currentTab ->
                    when (currentTab) {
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
                            onOpen = { viewingId = it.id },
                            swipeActionsEnabled = swipeActionsEnabled,
                            onCopyTransaction = { tx ->
                                copyFromId = tx.id
                                editingId = NEW_TRANSACTION
                            },
                            onDeleteTransaction = { deleted ->
                                viewModel.delete(deleted)
                                scope.launch {
                                    val result = snackbar.showSnackbar(
                                        "Transaction deleted",
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Long
                                    )
                                    if (result == SnackbarResult.ActionPerformed) viewModel.save(deleted)
                                }
                            },
                            listState = listState,
                            modifier = content.consumeWindowInsets(padding).imePadding()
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
                            allTime = insightsAllTime,
                            onAllTimeChange = { insightsAllTime = it },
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

            // Live-UI spotlight coach-mark overlay
            AnimatedVisibility(
                visible = tutorialStage == TutorialStage.LIVE_OVERLAY,
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(200))
            ) {
                val currentStep = overlayTutorialSteps[overlayStepIndex]
                LiveTutorialOverlay(
                    stepIndex = overlayStepIndex,
                    totalSteps = 1 + overlayTutorialSteps.size,
                    step = currentStep,
                    targetWindowBounds = targetBounds[currentStep.targetId],
                    onTargetTap = if (currentStep.targetId == TutorialTargets.HOME_ADD_FAB) {
                        {
                            copyFromId = 0
                            editingId = NEW_TRANSACTION
                        }
                    } else null,
                    onBack = {
                        if (overlayStepIndex == 0) {
                            tutorialStage = TutorialStage.PERMISSIONS
                        } else {
                            overlayStepIndex -= 1
                        }
                    },
                    onNext = {
                        if (overlayStepIndex < overlayTutorialSteps.lastIndex) {
                            overlayStepIndex += 1
                        } else {
                            tutorialStage = TutorialStage.COMPLETED
                        }
                    },
                    onSkip = {
                        tutorialStage = TutorialStage.COMPLETED
                    }
                )
            }
        }
    }
}
