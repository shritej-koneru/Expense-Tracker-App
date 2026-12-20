@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker

import fm.mrc.expensetracker.ui.UpdatePopup
import androidx.lifecycle.lifecycleScope
import android.content.Intent
import android.content.Context
import android.os.Bundle
import androidx.activity.SystemBarStyle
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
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
import fm.mrc.expensetracker.ui.LocalCustomization
import fm.mrc.expensetracker.ui.ProvideCustomization
import fm.mrc.expensetracker.ui.cardShape
import fm.mrc.expensetracker.ui.componentBackground
import fm.mrc.expensetracker.ui.componentBase
import fm.mrc.expensetracker.ui.theme.isDarkTheme
import fm.mrc.expensetracker.domain.brutal
import fm.mrc.expensetracker.domain.ComponentStyle
import fm.mrc.expensetracker.domain.NavStyle
import fm.mrc.expensetracker.domain.StyledComponent
import fm.mrc.expensetracker.viewmodel.CustomizationViewModel
import fm.mrc.expensetracker.ui.BudgetsScreen
import fm.mrc.expensetracker.ui.ChatScreen
import fm.mrc.expensetracker.ui.InsightCard
import fm.mrc.expensetracker.ui.InsightsSection
import fm.mrc.expensetracker.ui.RecommendationActions
import fm.mrc.expensetracker.ui.RecommendationsSection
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
import fm.mrc.expensetracker.ui.SpaceDialog
import fm.mrc.expensetracker.ui.GoalsUi
import fm.mrc.expensetracker.ui.SettlementsUi
import fm.mrc.expensetracker.ui.ProjectsUi
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.domain.overdueProjects
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.domain.outstanding
import fm.mrc.expensetracker.domain.reservedForGoals
import fm.mrc.expensetracker.ui.SpacesUi
import fm.mrc.expensetracker.ui.TransferDialog
import fm.mrc.expensetracker.domain.ALL_SPACES
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.ui.overlayTutorialSteps
import fm.mrc.expensetracker.ui.pressScale
import fm.mrc.expensetracker.ui.rememberTapHaptic
import fm.mrc.expensetracker.ui.tutorialTarget
import fm.mrc.expensetracker.ui.theme.ExpenseTrackerTheme
import fm.mrc.expensetracker.viewmodel.AiViewModel
import fm.mrc.expensetracker.viewmodel.Tips
import fm.mrc.expensetracker.viewmodel.TransactionViewModel
import kotlinx.coroutines.launch
import fm.mrc.expensetracker.data.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    companion object {
        /** Opens the Tools tab, where the Purchase Planner and bill splitting are. */
        const val OPEN_TOOLS = "fm.mrc.expensetracker.OPEN_TOOLS"
        const val OPEN_PLANNER = "fm.mrc.expensetracker.OPEN_PLANNER"
        const val OPEN_SPLIT = "fm.mrc.expensetracker.OPEN_SPLIT"
        /** The Space a widget was showing when it was tapped. */
        const val EXTRA_SPACE = "space"
    }

    /** A widget or shortcut tap still to be acted on. */
    private var request by mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        request = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only on a fresh start: a rotation must not repeat the tap or the update check.
        if (savedInstanceState == null) {
            request = intent
            lifecycleScope.launch { Updates.check(applicationContext) }
        }
        enableEdgeToEdge()
        setContent {
            val customizationViewModel: CustomizationViewModel = viewModel()
            val customization by customizationViewModel.state.collectAsStateWithLifecycle()
            ExpenseTrackerTheme(customization.theme, behindEverything = true) {
                // The status and navigation bar icons must follow the app's mode, not the phone's.
                val dark = isDarkTheme(customization.theme.mode)
                SideEffect {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(
                            android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
                        ) { dark },
                        navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark }
                    )
                }
                ProvideCustomization(customization) {
                    Surface(Modifier.fillMaxSize()) {
                        ExpenseTrackerScreen(
                            customizationViewModel = customizationViewModel,
                            request = request,
                            onRequestHandled = { request = null }
                        )
                    }
                }
            }
        }
    }
}

private enum class Tab(val label: String) {
    HOME("Home"), CHAT("Chat"), INSIGHTS("Insights"), BUDGETS("Budgets"), TOOLS("Tools")
}

// The scrims Android uses behind a three-button navigation bar.
private val LIGHT_SCRIM = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

private fun Tab.icon() = when (this) {
    Tab.HOME -> Icons.Default.Home
    Tab.CHAT -> Icons.Default.Face
    Tab.INSIGHTS -> Icons.Default.DateRange
    Tab.BUDGETS -> Icons.Default.Star
    Tab.TOOLS -> Icons.Default.Build
}

@Composable
private fun Modifier.tutorialTab(tab: Tab): Modifier = when (tab) {
    Tab.CHAT -> tutorialTarget(TutorialTargets.TAB_CHAT)
    Tab.INSIGHTS -> tutorialTarget(TutorialTargets.TAB_INSIGHTS)
    Tab.BUDGETS -> tutorialTarget(TutorialTargets.TAB_BUDGETS)
    Tab.TOOLS -> tutorialTarget(TutorialTargets.TAB_TOOLS)
    Tab.HOME -> this
}

/** The bottom bar, either full width or floating as a pill. */
@Composable
private fun BottomNavigation(pill: Boolean, selected: Tab, onSelect: (Tab) -> Unit) {
    val bar: @Composable (Modifier, WindowInsets) -> Unit = { modifier, insets ->
        NavigationBar(modifier = modifier, containerColor = Color.Transparent, windowInsets = insets) {
            Tab.values().forEach {
                NavigationBarItem(
                    selected = selected == it,
                    onClick = { onSelect(it) },
                    modifier = Modifier.tutorialTab(it),
                    icon = { Icon(it.icon(), contentDescription = null) },
                    label = { Text(it.label) }
                )
            }
        }
    }
    if (!pill) {
        bar(
            Modifier.componentBackground(StyledComponent.NAV_BAR),
            NavigationBarDefaults.windowInsets
        )
    } else {
        Box(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            bar(
                Modifier.componentBackground(
                    StyledComponent.NAV_BAR,
                    shape = RoundedCornerShape(50),
                    defaultBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ),
                WindowInsets(left = 8.dp, right = 8.dp)
            )
        }
    }
}

@Composable
private fun SideNavigation(selected: Tab, onSelect: (Tab) -> Unit) {
    NavigationRail(
        modifier = Modifier.componentBackground(StyledComponent.NAV_BAR),
        containerColor = Color.Transparent
    ) {
        Tab.values().forEach {
            NavigationRailItem(
                selected = selected == it,
                onClick = { onSelect(it) },
                modifier = Modifier.tutorialTab(it),
                icon = { Icon(it.icon(), contentDescription = null) },
                label = { Text(it.label) }
            )
        }
    }
}

private enum class TutorialStage {
    OFF, PERMISSIONS, LIVE_OVERLAY, COMPLETED
}

private fun reminderText(
    recurring: List<Recurring>,
    pending: List<PendingPayment>,
    debts: List<Debt>,
    repayments: List<Repayment>,
    projects: List<Project>,
    transactions: List<Transaction>,
    today: LocalDate
): String? {
    val due = recurring.count { it.nextDue <= today.toEpochDay() }
    val late = pending.count { it.dueDay < today.toEpochDay() }
    val overdue = debts.count { it.dueDay != 0L && it.dueDay < today.toEpochDay() && it.outstanding(repayments) > 0 }
    return listOfNotNull(
        if (due > 0) "Recurring payments due: $due" else null,
        if (late > 0) "Overdue client payments: $late" else null,
        if (overdue > 0) "Overdue settlements: $overdue" else null,
        overdueProjects(projects, transactions, today).let { if (it > 0) "Overdue project payments: $it" else null }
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
    aiViewModel: AiViewModel = viewModel(),
    customizationViewModel: CustomizationViewModel,
    request: Intent? = null,
    onRequestHandled: () -> Unit = {}
) {
    val customization = LocalCustomization.current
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
    val chatHistory by aiViewModel.chatHistory.collectAsStateWithLifecycle()
    val memories by aiViewModel.memories.collectAsStateWithLifecycle()
    val privateChat by aiViewModel.privateChat.collectAsStateWithLifecycle()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showMemory by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showReports by rememberSaveable { mutableStateOf(false) }
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val recurring by viewModel.recurring.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val taxPercent by viewModel.taxPercent.collectAsStateWithLifecycle()
    val spaceList by viewModel.spaces.collectAsStateWithLifecycle()
    val selectedSpace by viewModel.selected.collectAsStateWithLifecycle()
    val summaries by viewModel.summaries.collectAsStateWithLifecycle()
    val transfers by viewModel.transfers.collectAsStateWithLifecycle()
    // 0 = closed, -1 = new Space, otherwise the id of the Space being edited.
    var spaceDialog by rememberSaveable { mutableStateOf(0L) }
    var showTransfer by rememberSaveable { mutableStateOf(false) }
    val goalList by viewModel.goals.collectAsStateWithLifecycle()
    val allGoals by viewModel.allGoals.collectAsStateWithLifecycle()
    val debtList by viewModel.debts.collectAsStateWithLifecycle()
    val repaymentList by viewModel.repayments.collectAsStateWithLifecycle()
    val projectList by viewModel.projects.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val recPrefs by viewModel.recPrefs.collectAsStateWithLifecycle()
    val allProjectList by viewModel.allProjects.collectAsStateWithLifecycle()
    val clientList by viewModel.clients.collectAsStateWithLifecycle()
    val inAll = selectedSpace == ALL_SPACES
    val spacesUi = SpacesUi(
        spaces = spaceList,
        summaries = summaries,
        selected = selectedSpace,
        transfers = transfers,
        onSelect = viewModel::select,
        onNew = { spaceDialog = -1L },
        onEdit = { spaceDialog = it.id },
        onTransfer = { showTransfer = true },
        onDeleteTransfer = viewModel::deleteTransfer
    )
    val restoreCandidate by viewModel.restoreCandidate.collectAsStateWithLifecycle()

    var tab by rememberSaveable {
        mutableStateOf(Tab.valueOf(customization.layout.start.name))
    }
    val openInsight: (fm.mrc.expensetracker.ai.InsightTarget) -> Unit = {
        when (it) {
            fm.mrc.expensetracker.ai.InsightTarget.BUDGETS -> tab = Tab.BUDGETS
            fm.mrc.expensetracker.ai.InsightTarget.TOOLS -> tab = Tab.TOOLS
            else -> Unit
        }
    }
    // Opens the Copilot and asks; without a key the Chat tab explains how to connect one.
    val askInsight: (String) -> Unit = {
        tab = Tab.CHAT
        if (ai.ready) aiViewModel.send(it)
    }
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

    var openSplit by remember { mutableStateOf(false) }
    var showPlanner by remember { mutableStateOf(false) }
    LaunchedEffect(request) {
        val tapped = request ?: return@LaunchedEffect
        if (tapped.hasExtra(MainActivity.EXTRA_SPACE)) {
            viewModel.select(tapped.getLongExtra(MainActivity.EXTRA_SPACE, ALL_SPACES))
        }
        val tools = tapped.action in listOf(MainActivity.OPEN_TOOLS, MainActivity.OPEN_PLANNER, MainActivity.OPEN_SPLIT)
        if (tools) {
            showSettings = false
            showMemory = false
            showHistory = false
            showReports = false
            editingId = NOT_EDITING
            viewingId = NOT_EDITING
            tab = Tab.TOOLS
            openSplit = tapped.action == MainActivity.OPEN_SPLIT
            showPlanner = tapped.action == MainActivity.OPEN_PLANNER
        }
        onRequestHandled()
    }
    if (tutorialStage == TutorialStage.OFF) UpdatePopup()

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

    if (spaceDialog != 0L) {
        val editing = spaceList.firstOrNull { it.id == spaceDialog }
        SpaceDialog(
            space = editing,
            otherNames = spaceList.filter { it.id != editing?.id }.map { it.name },
            canDelete = spaceList.size > 1,
            onSave = {
                viewModel.saveSpace(it)
                spaceDialog = 0L
            },
            onDelete = {
                viewModel.deleteSpace(it.id)
                spaceDialog = 0L
            },
            onDismiss = { spaceDialog = 0L }
        )
    }
    if (showTransfer && spaceList.size > 1) {
        TransferDialog(
            spaces = spaceList,
            summaries = summaries,
            initialFrom = selectedSpace,
            onTransfer = {
                viewModel.transfer(it)
                showTransfer = false
                notify("Moved ${formatMoney(it.amountMinor)} from ${spacesUi.name(it.fromSpace)} to ${spacesUi.name(it.toSpace)}")
            },
            onDismiss = { showTransfer = false }
        )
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
        visible = showSettings && !showMemory,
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
            onMode = aiViewModel::setMode,
            onAskBeforeCloud = aiViewModel::setAskBeforeCloud,
            memoryCount = memories.size,
            onOpenMemory = { showMemory = true },
            customization = customization,
            onCustomizationChange = customizationViewModel::update,
            onPickBackground = customizationViewModel::pickImage,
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
    if (showHistory) {
        fm.mrc.expensetracker.ui.ChatHistoryScreen(
            chats = chatHistory,
            onOpen = { aiViewModel.openChat(it); showHistory = false },
            onDelete = aiViewModel::deleteChat, onClearAll = aiViewModel::clearHistory,
            onClose = { showHistory = false }
        )
        return
    }
    if (showMemory) {
        fm.mrc.expensetracker.ui.MemoryScreen(
            memories = memories, spaces = spaceList, onSave = aiViewModel::saveMemory,
            onDelete = aiViewModel::deleteMemory, onClose = { showMemory = false }
        )
        return
    }
    if (showSettings) return

    if (showReports) {
        fm.mrc.expensetracker.ui.ReportsScreen(
            all = all, budgets = budgets.map { fm.mrc.expensetracker.data.Budget(it.key, it.value) }, debts = debtList, repayments = repaymentList,
            goals = allGoals, projects = projectList, onClose = { showReports = false }
        )
        return
    }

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
                    spaces = spaceList,
                    defaultSpace = viewModel.target(),
                    chooseSpace = inAll,
                    projects = allProjectList,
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
        val selectTab: (Tab) -> Unit = {
            if (tab != it) tapHaptic()
            tab = it
        }
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize()) {
            if (customization.layout.nav == NavStyle.RAIL) SideNavigation(tab, selectTab)
            Scaffold(
                modifier = Modifier.weight(1f),
                topBar = {
                    Column {
                        TopAppBar(
                            title = { Text(if (tab == Tab.HOME) "Expense Tracker" else tab.label) },
                            modifier = Modifier.componentBackground(
                                StyledComponent.TOP_BAR,
                                base = topBarColor
                            ),
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent,
                                scrolledContainerColor = Color.Transparent
                            ),
                            actions = {
                                if (tab == Tab.HOME) IconButton(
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
                    if (customization.layout.nav != NavStyle.RAIL) {
                        BottomNavigation(customization.layout.nav == NavStyle.PILL, tab, selectTab)
                    }
                },
                floatingActionButton = {
                    AnimatedVisibility(
                        visible = tab == Tab.HOME,
                        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                        exit = scaleOut(tween(150)) + fadeOut(tween(150))
                    ) {
                        val fabInteraction = remember { MutableInteractionSource() }
                        val fabShape = cardShape(16.dp)
                        // A see-through button would show its own shadow, so a styled one is flat.
                        val styled = customization.theme.style(StyledComponent.FAB) != ComponentStyle() ||
                            customization.theme.brutal
                        ExtendedFloatingActionButton(
                            onClick = {
                                tapHaptic()
                                copyFromId = 0
                                editingId = NEW_TRANSACTION
                            },
                            interactionSource = fabInteraction,
                            shape = fabShape,
                            containerColor = if (styled) Color.Transparent
                            else componentBase(StyledComponent.FAB),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            elevation = if (styled) {
                                FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
                            } else FloatingActionButtonDefaults.elevation(),
                            modifier = Modifier
                                .tutorialTarget(TutorialTargets.HOME_ADD_FAB)
                                .pressScale(fabInteraction, pressedScale = 0.94f)
                                .then(
                                    if (styled) Modifier.componentBackground(StyledComponent.FAB, fabShape)
                                    else Modifier
                                ),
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
                            reminder = reminderText(recurring, pending, debtList, repaymentList, projectList, all, LocalDate.now()),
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
                            spaces = spacesUi,
                            topInsight = insights.firstOrNull()?.let { first ->
                                {
                                    InsightCard(
                                        first, onOpen = openInsight, onAsk = askInsight,
                                        onDismiss = viewModel::dismissInsight, onSnooze = { viewModel.snoozeInsight(it) }
                                    )
                                }
                            },
                            modifier = content.consumeWindowInsets(padding).imePadding()
                        )
                        Tab.CHAT -> ChatScreen(
                            ready = ai.ready || ai.mode != fm.mrc.expensetracker.ai.ProcessingMode.CLOUD,
                            providerName = ai.active?.label,
                            messages = chat,
                            sending = sending,
                            onSend = aiViewModel::send,
                            onUndo = aiViewModel::undo,
                            onConfirm = aiViewModel::confirm,
                            onDismiss = aiViewModel::dismiss,
                            spaces = spaceList,
                            onToggleDraft = aiViewModel::toggleDraft,
                            onEditDraft = aiViewModel::editDraft,
                            onConfirmDrafts = aiViewModel::confirmDrafts,
                            onDiscardDrafts = aiViewModel::discardDrafts,
                            onClear = aiViewModel::clearChat,
                            extras = fm.mrc.expensetracker.ui.ChatExtras(
                                privateChat = privateChat, onPrivate = aiViewModel::setPrivate,
                                onAcceptMemory = aiViewModel::acceptMemory, onDismissMemory = aiViewModel::dismissMemory,
                                onSendCloud = aiViewModel::sendToCloud, onKeepLocal = aiViewModel::keepLocal,
                                onOpenMemory = { showMemory = true }, onOpenHistory = { showHistory = true }
                            ),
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
                            onOpenReports = { showReports = true },
                            insightsCard = {
                                InsightsSection(
                                    insights, onOpen = openInsight, onAsk = askInsight,
                                    onDismiss = viewModel::dismissInsight, onSnooze = { viewModel.snoozeInsight(it) }
                                )
                                RecommendationsSection(
                                    recommendations, recPrefs,
                                    RecommendationActions(
                                        onAccept = viewModel::acceptRecommendation, onHide = viewModel::hideRecommendation,
                                        onFeedback = viewModel::giveFeedback, onHelpful = viewModel::markHelpful,
                                        onExplain = askInsight,
                                        onSetBudget = { category, limit ->
                                            if (inAll) notify("Pick a Space to change its budgets")
                                            else {
                                                viewModel.setBudget(category, limit)
                                                notify("$category budget set")
                                            }
                                        },
                                        onStop = viewModel::stopFollowing, onProtect = viewModel::setRecProtect,
                                        onReduce = viewModel::setRecReduce, onStyle = viewModel::setSavingStyle
                                    )
                                )
                            },
                            modifier = content
                        )
                        Tab.BUDGETS -> BudgetsScreen(
                            all, budgets, month, onMonthChange,
                            if (inAll) { _, _ -> notify("Pick a Space to change its budgets") }
                            else viewModel::setBudget,
                            content
                        )
                        Tab.TOOLS -> ToolsScreen(
                            showPlanner = showPlanner,
                            onPlannerShown = { showPlanner = false },
                            recurring = recurring,
                            pending = pending,
                            onSaveRecurring = if (inAll) { _ -> notify("Pick a Space to edit") }
                            else viewModel::saveRecurring,
                            onDeleteRecurring = viewModel::deleteRecurring,
                            onSettleRecurring = viewModel::settleRecurring,
                            onSavePending = if (inAll) { _ -> notify("Pick a Space to edit") }
                            else viewModel::savePending,
                            onDeletePending = viewModel::deletePending,
                            onReceivePending = {
                                viewModel.receivePending(it)
                                notify("Added to income")
                            },
                            balance = spacesUi.balance,
                            goals = GoalsUi(
                                goals = goalList,
                                canEdit = !inAll,
                                free = { sp ->
                                    (summaries.firstOrNull { it.space.id == sp }?.balanceMinor ?: 0L) -
                                        reservedForGoals(allGoals, sp)
                                },
                                currentSpace = selectedSpace,
                                onSave = viewModel::saveGoal,
                                onDelete = viewModel::deleteGoal,
                                onBlocked = { notify("Pick a Space to add a goal") }
                            ),
                            settlements = SettlementsUi(
                                openSplit = openSplit,
                                onSplitOpened = { openSplit = false },
                                debts = debtList,
                                repayments = repaymentList,
                                canEdit = !inAll,
                                onSaveDebt = viewModel::saveDebt,
                                onRepay = viewModel::repay,
                                onDelete = viewModel::deleteDebt,
                                onSplit = viewModel::saveSplit,
                                onBlocked = { notify("Pick a Space to record it in") }
                            ),
                            projects = ProjectsUi(
                                projects = projectList,
                                clients = clientList,
                                transactions = all,
                                canEdit = !inAll,
                                onSaveProject = viewModel::saveProject,
                                onDeleteProject = viewModel::deleteProject,
                                onSaveClient = viewModel::saveClient,
                                onDeleteClient = viewModel::deleteClient,
                                onPayment = viewModel::receivePayment,
                                onBlocked = { notify("Pick a Space to add a project") }
                            ),
                            onBuy = {
                                if (inAll) notify("Pick a Space to record it in")
                                else {
                                    viewModel.save(
                                        Transaction(
                                            description = "Planned purchase", amountMinor = it,
                                            isIncome = false, category = "Shopping",
                                            date = Instant.now().epochSecond, spaceId = viewModel.target()
                                        )
                                    )
                                    notify("Recorded ${formatMoney(it)} as an expense")
                                }
                            },
                            onBackUp = { backUp.launch("expense-backup-${LocalDate.now()}.json") },
                            onRestore = { pickBackup.launch(arrayOf("*/*")) },
                            onExportCsv = { export.launch("expenses-${LocalDate.now()}.csv") },
                            modifier = content
                        )
                    }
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
