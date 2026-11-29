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
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Transaction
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
    modifier: Modifier = Modifier
) {
    val searching = query.isNotBlank()
    val inMonth = all.inMonth(month)
    // A search looks through all months; otherwise the list follows the month selector.
    val shown = (if (searching) all.matching(query) else inMonth).filter {
        when (filter) {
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
    val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
    val tapHaptic = rememberTapHaptic()
    val scope = rememberCoroutineScope()
    // Where the "History" heading sits: totals, month and summary, plus the optional cards.
    val historyIndex = 3 + (if (reminder != null) 1 else 0) + (if (overBudget.isNotEmpty()) 1 else 0)
    // The entry a swipe asked to delete. Saved, so rotating keeps the question open.
    var confirmDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        // The bottom space keeps the last row clear of the add button.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "totals") { TotalsCard(all.totals()) }
        if (reminder != null) {
            item(key = "reminder") {
                PressableCard(
                    onClick = onOpenTools,
                    modifier = Modifier
                        .fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    )
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .alertPulse()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Column(Modifier.weight(1f)) {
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
        item(key = "month") { MonthSelector(month, onMonthChange) }
        item(key = "summary") { SummaryCard(inMonth) }
        if (overBudget.isNotEmpty()) {
            item(key = "over") {
                Card(
                    Modifier
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .alertPulse()
                        )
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
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search notes or categories") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            tapHaptic()
                            onQueryChange("")
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                // Brings the history to the top, so results show above the keyboard.
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        if (it.isFocused) {
                            scope.launch { listState.animateScrollToItem(historyIndex) }
                        }
                    }
            )
        }
        item(key = "filters") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TypeFilter.values().forEach {
                    FilterChip(
                        selected = filter == it,
                        onClick = {
                            tapHaptic()
                            onFilterChange(it)
                        },
                        label = { Text(it.label) },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        }
        if (shown.isEmpty()) {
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
        byDay.forEach { (day, rows) ->
            item(key = "day-$day") {
                Text(
                    day.format(dayFormat),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 6.dp, start = 4.dp)
                )
            }
            items(rows, key = { it.id }) { tx ->
                SwipeableTransactionRow(
                    transaction = tx,
                    swipeEnabled = swipeActionsEnabled,
                    onClick = { onOpen(tx) },
                    onCopy = { onCopyTransaction(tx) },
                    onDelete = { confirmDeleteId = tx.id }
                )
            }
        }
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
private fun TotalsCard(totals: Totals) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .tutorialTarget(TutorialTargets.HOME_SUMMARY),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Total balance",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            AnimatedMoneyText(
                amountMinor = totals.net,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = if (totals.net >= 0) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    expenseColor()
                }
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TotalTile("Total income", totals.income, incomeColor(), Modifier.weight(1f))
                TotalTile("Total spent", totals.expense, expenseColor(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TotalTile(label: String, amountMinor: Long, color: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AnimatedMoneyText(
                amountMinor = amountMinor,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
private fun SummaryCard(inMonth: List<Transaction>) {
    val totals = inMonth.totals()
    val isPositive = totals.net >= 0
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isPositive) "Left this month" else "Overspent this month",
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
                    color = if (totals.expense > totals.income) expenseColor() else MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            "Income",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AnimatedMoneyText(
                            amountMinor = totals.income,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = incomeColor()
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            "Spent",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AnimatedMoneyText(
                            amountMinor = totals.expense,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = expenseColor()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeableTransactionRow(
    transaction: Transaction,
    swipeEnabled: Boolean,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!swipeEnabled) {
        TransactionRow(transaction, onClick, modifier)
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
                    .clip(RoundedCornerShape(18.dp))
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
        TransactionRow(transaction, onClick)
    }
}

@Composable
private fun TransactionRow(
    transaction: Transaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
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

    PressableCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    note ?: transaction.category,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (note == null) time else "${transaction.category} · $time",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
