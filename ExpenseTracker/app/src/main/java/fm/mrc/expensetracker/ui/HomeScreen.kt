@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.data.Transfer
import fm.mrc.expensetracker.domain.ALL_SPACES
import java.time.Instant
import java.time.ZoneId
import fm.mrc.expensetracker.domain.HomeSection
import fm.mrc.expensetracker.domain.RowStyle
import fm.mrc.expensetracker.domain.StyledComponent
import fm.mrc.expensetracker.domain.Totals
import fm.mrc.expensetracker.domain.byCategory
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.inMonth
import fm.mrc.expensetracker.domain.localDateTime
import fm.mrc.expensetracker.domain.matching
import fm.mrc.expensetracker.domain.totals
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

enum class TypeFilter(val label: String) { ALL("All"), EXPENSE("Expenses"), INCOME("Income") }

@Composable
fun HomeScreen(
    all: List<Transaction>,
    budgets: Map<String, Long>,
    reminder: String?,
    onOpenTools: () -> Unit,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: TypeFilter,
    onFilterChange: (TypeFilter) -> Unit,
    onOpen: (Transaction) -> Unit,
    swipeActionsEnabled: Boolean,
    onCopyTransaction: (Transaction) -> Unit,
    onDeleteTransaction: (Transaction) -> Unit,
    listState: LazyListState,
    spaces: SpacesUi,
    topInsight: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val layout = LocalCustomization.current.layout
    val searchShown = layout.section(HomeSection.SEARCH).visible
    val filtersShown = layout.section(HomeSection.FILTERS).visible
    // A hidden search box or filter must not keep hiding entries.
    val searching = searchShown && query.isNotBlank()
    val activeFilter = if (filtersShown) filter else TypeFilter.ALL
    val inMonth = all.inMonth(month)
    // A search looks through all months; otherwise the list follows the month selector.
    val shown = (if (searching) all.matching(query) else inMonth).filter {
        when (activeFilter) {
            TypeFilter.ALL -> true
            TypeFilter.EXPENSE -> !it.isIncome
            TypeFilter.INCOME -> it.isIncome
        }
    }
    val overBudget = inMonth.byCategory(isIncome = false)
        .filter { (category, spent) -> budgets[category]?.let { spent > it } == true }
    // Do not add animateItemPlacement to this list: with this Compose version it left new
    // entries hidden behind older ones until the app restarted.
    val byDay = shown.groupBy { it.localDateTime().toLocalDate() }
    // Transfers are not transactions: they only show here, and only when nothing narrows the list.
    val zone = ZoneId.systemDefault()
    val transfersByDay = (if (searching || activeFilter != TypeFilter.ALL) emptyList() else spaces.transfers)
        .groupBy { Instant.ofEpochSecond(it.date).atZone(zone).toLocalDate() }
        .filter { searching || YearMonth.from(it.key) == month }
    val days = (byDay.keys + transfersByDay.keys).sortedDescending()
    val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
    val tapHaptic = rememberTapHaptic()
    val scope = rememberCoroutineScope()
    // The sections above and below the History heading, in the user's order.
    val (historySections, topSections) = layout.sections.filter {
        it.visible && when (it.section) {
            HomeSection.REMINDER -> reminder != null
            HomeSection.OVER_BUDGET -> overBudget.isNotEmpty()
            else -> true
        }
    }.partition { it.section.inHistory }
    // Total balance comes before them, so the heading's position is one more than their count.
    val historyIndex = 1 + topSections.size + if (topInsight != null) 1 else 0
    // The entry a swipe asked to delete. Saved, so rotating keeps the question open.
    var confirmDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmDeleteTransfer by rememberSaveable { mutableStateOf<Long?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        // The bottom space keeps the last row clear of the add button.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(layout.density.gap.dp)
    ) {
        item(key = "spaces") { SpaceBar(spaces) }
        item(key = "totals") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TotalsCard(all.totals(), spaces)
                if (spaces.selected == ALL_SPACES) SpaceComparison(spaces)
            }
        }
        if (topInsight != null) item(key = "insight") { topInsight() }
        topSections.forEach { config ->
            item(key = config.section.name) {
                val compact = config.variant == 1
                when (config.section) {
                    HomeSection.REMINDER -> ReminderCard(reminder.orEmpty(), compact, onOpenTools)
                    HomeSection.MONTH -> MonthSelector(month, onMonthChange, plain = compact)
                    HomeSection.SUMMARY -> SummaryCard(inMonth, config.variant)
                    HomeSection.OVER_BUDGET -> OverBudgetCard(overBudget, budgets, compact)
                    else -> Unit
                }
            }
        }
        item(key = "history") {
            Column(Modifier.padding(top = 8.dp, start = 4.dp)) {
                Text(
                    "History",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (searching) {
                    Text(
                        "Searching all months",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        historySections.forEach { config ->
            item(key = config.section.name) {
                if (config.section == HomeSection.SEARCH) {
                    SearchBox(
                        query = query,
                        // Scrolls again once typing starts: when the box first gets focus the
                        // keyboard is not up yet, so a short list cannot scroll far enough.
                        onQueryChange = {
                            onQueryChange(it)
                            scope.launch { listState.animateScrollToItem(historyIndex) }
                        },
                        iconOnly = config.variant == 1,
                        // Brings the history to the top, so results show above the keyboard.
                        onFocused = { scope.launch { listState.animateScrollToItem(historyIndex) } }
                    )
                } else {
                    FilterRow(filter, onFilterChange, segmented = config.variant == 1)
                }
            }
        }
        if (shown.isEmpty() && transfersByDay.isEmpty()) {
            item(key = "empty") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            when {
                                searching -> "Nothing matches your search."
                                all.isEmpty() -> "No transactions yet. Tap Add to record your first one."
                                else -> "Nothing to show for this month."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        days.forEach { day ->
            val rows = byDay[day].orEmpty()
            item(key = "day-$day") {
                Text(
                    day.format(dayFormat),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 6.dp, start = 4.dp)
                )
            }
            items(transfersByDay[day].orEmpty(), key = { "transfer-${it.id}" }) { transfer ->
                TransferRow(transfer, spaces, onClick = { confirmDeleteTransfer = transfer.id })
            }
            items(rows, key = { it.id }) { tx ->
                SwipeableTransactionRow(
                    transaction = tx,
                    style = layout.rows,
                    swipeEnabled = swipeActionsEnabled,
                    onClick = { onOpen(tx) },
                    onCopy = { onCopyTransaction(tx) },
                    onDelete = { confirmDeleteId = tx.id }
                )
            }
        }
    }

    spaces.transfers.firstOrNull { it.id == confirmDeleteTransfer }?.let { transfer ->
        val blue = transferColor()
        AlertDialog(
            onDismissRequest = { confirmDeleteTransfer = null },
            title = { Text("Transfer", color = blue) },
            text = {
                Text(
                    "${formatMoney(transfer.amountMinor)} from ${spaces.name(transfer.fromSpace)} to " +
                        "${spaces.name(transfer.toSpace)}" +
                        (if (transfer.note.isBlank()) "" else "\n${transfer.note}") +
                        "\n\nDeleting it puts the money back where it came from.",
                    color = blue
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteTransfer = null
                    spaces.onDeleteTransfer(transfer)
                }) { Text("Delete transfer", color = blue) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteTransfer = null }) { Text("Close") } }
        )
    }
    all.firstOrNull { it.id == confirmDeleteId }?.let { target ->
        DeleteDialog(
            transaction = target,
            onConfirm = {
                confirmDeleteId = null
                onDeleteTransaction(target)
            },
            onDismiss = { confirmDeleteId = null }
        )
    }
}

@Composable
private fun ReminderCard(reminder: String, compact: Boolean, onClick: () -> Unit) {
    PressableCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        )
    ) {
        Row(
            Modifier.padding(if (compact) 10.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 24.dp else 38.dp)
                    .alertPulse()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(if (compact) 16.dp else 24.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                if (compact) {
                    Text(reminder.replace("\n", " · "), style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(reminder, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Tap to open Tools",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OverBudgetCard(
    overBudget: List<Pair<String, Long>>,
    budgets: Map<String, Long>,
    compact: Boolean
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = cardShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Row(
            Modifier.padding(if (compact) 10.dp else 16.dp),
            verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .padding(top = if (compact) 0.dp else 2.dp)
                    .alertPulse()
            )
            if (compact) {
                Text(
                    "Over budget: " + overBudget.joinToString { it.first },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            } else {
                Column {
                    Text(
                        "Over budget",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Spacer(Modifier.height(4.dp))
                    overBudget.forEach { (category, spent) ->
                        Text(
                            "$category: ${formatMoney(spent - budgets.getValue(category))} over",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}

/** [iconOnly] starts as a single button and opens into the box when tapped. */
@Composable
private fun SearchBox(
    query: String,
    onQueryChange: (String) -> Unit,
    iconOnly: Boolean,
    onFocused: () -> Unit
) {
    val tapHaptic = rememberTapHaptic()
    var opened by rememberSaveable { mutableStateOf(false) }
    if (iconOnly && !opened && query.isEmpty()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            IconButton(onClick = {
                tapHaptic()
                opened = true
            }) {
                Icon(Icons.Default.Search, contentDescription = "Search notes or categories")
            }
        }
        return
    }
    val focus = remember { FocusRequester() }
    if (iconOnly) LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("Search notes or categories") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty() || iconOnly) {
                IconButton(onClick = {
                    tapHaptic()
                    onQueryChange("")
                    opened = false
                }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                }
            }
        },
        singleLine = true,
        shape = cardShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged { if (it.isFocused) onFocused() }
    )
}

@Composable
private fun FilterRow(filter: TypeFilter, onChange: (TypeFilter) -> Unit, segmented: Boolean) {
    val tapHaptic = rememberTapHaptic()
    if (segmented) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            TypeFilter.values().forEachIndexed { index, option ->
                SegmentedButton(
                    selected = filter == option,
                    onClick = {
                        tapHaptic()
                        onChange(option)
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, TypeFilter.values().size)
                ) { Text(option.label) }
            }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TypeFilter.values().forEach {
                FilterChip(
                    selected = filter == it,
                    onClick = {
                        tapHaptic()
                        onChange(it)
                    },
                    label = { Text(it.label) },
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }
    }
}

@Composable
private fun DeleteDialog(transaction: Transaction, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val name = transaction.description.ifBlank { transaction.category }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete transaction?") },
        text = {
            Text(
                "$name\n" +
                    (if (transaction.isIncome) "Income of " else "Expense of ") +
                    formatMoney(transaction.amountMinor)
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** All-time figures: the balance first and largest, then everything earned and spent. */
@Composable
private fun TotalsCard(totals: Totals, spaces: SpacesUi) {
    val shape = cardShape(24.dp)
    val space = spaces.current
    val balance = spaces.balance
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .tutorialTarget(TutorialTargets.HOME_SUMMARY)
            .componentBackground(StyledComponent.SUMMARY, shape),
        shape = shape,
        border = space?.let { BorderStroke(2.dp, spaceColor(it)) },
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(
            Modifier.fillMaxWidth().padding((LocalCustomization.current.layout.density.pad + 2).dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                if (space == null) "All Spaces combined balance" else "${space.name} balance",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            AnimatedMoneyText(
                amountMinor = balance,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = if (balance >= 0) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    expenseColor()
                }
            )
            goalText(space, balance)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TotalTile("Total income", totals.income, incomeColor(), Modifier.weight(1f))
                TotalTile("Total spent", totals.expense, expenseColor(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TotalTile(
    label: String,
    amountMinor: Long,
    color: Color,
    modifier: Modifier,
    small: Boolean = false,
    background: Color = MaterialTheme.colorScheme.surface
) {
    Surface(
        modifier = modifier,
        shape = cardShape(if (small) 14.dp else 16.dp),
        color = background
    ) {
        Column(Modifier.padding(if (small) 10.dp else 12.dp)) {
            Text(
                label,
                style = if (small) MaterialTheme.typography.labelSmall
                else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AnimatedMoneyText(
                amountMinor = amountMinor,
                style = if (small) MaterialTheme.typography.titleSmall
                else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

/** [variant]: 0 full, 1 compact (just the figure left), 2 the three figures as separate tiles. */
@Composable
private fun SummaryCard(inMonth: List<Transaction>, variant: Int) {
    val totals = inMonth.totals()
    val isPositive = totals.net >= 0
    val title = if (isPositive) "Left this month" else "Overspent this month"
    val pad = LocalCustomization.current.layout.density.pad.dp
    val shape = cardShape(22.dp)
    val line = null
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .componentBackground(
                StyledComponent.SUMMARY,
                shape,
                base = MaterialTheme.colorScheme.surfaceContainerLow,
                defaultBorder = line
            ),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        when (variant) {
            1 -> Row(
                Modifier.fillMaxWidth().padding(horizontal = pad, vertical = pad * 0.7f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                AnimatedMoneyText(
                    amountMinor = totals.net,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isPositive) incomeColor() else expenseColor()
                )
            }
            // The figure left gets a whole line: three across split large amounts in two.
            2 -> Column(
                Modifier.fillMaxWidth().padding(pad * 0.6f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TotalTile(
                    title,
                    totals.net,
                    if (isPositive) incomeColor() else expenseColor(),
                    Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TotalTile("Income", totals.income, incomeColor(), Modifier.weight(1f), small = true)
                    TotalTile("Spent", totals.expense, expenseColor(), Modifier.weight(1f), small = true)
                }
            }
            else -> Column(Modifier.padding(pad)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    StatusPill(
                        text = if (isPositive) "On track" else "Over",
                        containerColor = if (isPositive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        contentColor = if (isPositive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = if (!isPositive) Modifier.alertPulse() else Modifier
                    )
                }
                Spacer(Modifier.height(6.dp))
                AnimatedMoneyText(
                    amountMinor = totals.net,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isPositive) incomeColor() else expenseColor()
                )
                if (totals.income > 0 || totals.expense > 0) {
                    Spacer(Modifier.height(10.dp))
                    AmountBar(
                        value = totals.expense,
                        max = maxOf(totals.income, totals.expense),
                        color = if (totals.expense > totals.income) expenseColor()
                        else MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TotalTile(
                        "Income", totals.income, incomeColor(), Modifier.weight(1f), small = true,
                        background = MaterialTheme.colorScheme.surfaceContainer
                    )
                    TotalTile(
                        "Spent", totals.expense, expenseColor(), Modifier.weight(1f), small = true,
                        background = MaterialTheme.colorScheme.surfaceContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeableTransactionRow(
    transaction: Transaction,
    style: RowStyle,
    swipeEnabled: Boolean,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!swipeEnabled) {
        TransactionRow(transaction, style, onClick, modifier)
        return
    }
    val haptic = LocalHapticFeedback.current
    // The swipe state is saved and reused, even after an edit or an undo. Without these it
    // would keep acting on the entry as it was when the row first appeared.
    val copyCurrent by rememberUpdatedState(onCopy)
    val deleteCurrent by rememberUpdatedState(onDelete)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    copyCurrent()
                    false // Keep original row in place while opening copy editor
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    deleteCurrent()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                targetValue = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                    SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                animationSpec = tween(180),
                label = "swipeBg"
            )
            val contentColor = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.onPrimaryContainer
                SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.onErrorContainer
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(cardShape(18.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Alignment.CenterStart
                } else {
                    Alignment.CenterEnd
                }
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Copy", tint = contentColor)
                        Text(
                            "Copy",
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor
                        )
                    }
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "Delete",
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor
                        )
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = contentColor)
                    }
                }
            }
        }
    ) {
        TransactionRow(transaction, style, onClick)
    }
}

/** Money moved between Spaces. Blue, with no plus or minus: it is neither income nor spending. */
@Composable
private fun TransferRow(transfer: Transfer, spaces: SpacesUi, onClick: () -> Unit) {
    val blue = transferColor()
    PressableCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().border(BorderStroke(1.dp, blue.copy(alpha = 0.5f)), cardShape(18.dp)),
        component = StyledComponent.ROWS
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(blue.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) { Text("\u2192", style = MaterialTheme.typography.titleMedium, color = blue) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    "${spaces.name(transfer.fromSpace)} to ${spaces.name(transfer.toSpace)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = blue,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (transfer.note.isBlank()) "Transfer" else "Transfer · ${transfer.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                formatMoney(transfer.amountMinor),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = blue
            )
        }
    }
}

@Composable
private fun TransactionRow(
    transaction: Transaction,
    style: RowStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val compact = style == RowStyle.COMPACT
    val detailed = style == RowStyle.DETAILED
    val time = transaction.localDateTime()
        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    val note = transaction.description.ifBlank { null }
    val badgeBg = if (transaction.isIncome) {
        incomeColor().copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    }
    val badgeFg = if (transaction.isIncome) {
        incomeColor()
    } else {
        MaterialTheme.colorScheme.primary
    }
    val initial = transaction.category.firstOrNull()?.uppercaseChar()?.toString() ?: "•"

    // 12 dp at the balanced spacing.
    val vertical = (LocalCustomization.current.layout.density.pad * 2 / 3).dp
    PressableCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        component = StyledComponent.ROWS
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = if (compact) vertical * 0.6f else vertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!compact) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    note ?: transaction.category,
                    style = if (compact) MaterialTheme.typography.bodyLarge
                    else MaterialTheme.typography.titleMedium,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (detailed) {
                    Text(
                        transaction.category + " · " + (if (transaction.isIncome) "Income" else "Expense"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        transaction.localDateTime()
                            .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (!compact) {
                    Text(
                        if (note == null) time else "${transaction.category} · $time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // The sign means colour is not the only way to tell income from spending.
            Text(
                (if (transaction.isIncome) "+" else "−") + formatMoney(transaction.amountMinor),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (transaction.isIncome) incomeColor() else expenseColor()
            )
        }
    }
}
