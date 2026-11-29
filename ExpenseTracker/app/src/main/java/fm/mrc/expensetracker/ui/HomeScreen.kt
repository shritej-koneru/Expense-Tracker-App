@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.byCategory
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.inMonth
import fm.mrc.expensetracker.domain.localDateTime
import fm.mrc.expensetracker.domain.matching
import fm.mrc.expensetracker.domain.totals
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
    val byDay = shown.groupBy { it.localDateTime().toLocalDate() }
    val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        // The bottom space keeps the last row clear of the add button.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search notes or categories") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (reminder != null) {
            item(key = "reminder") {
                Card(onClick = onOpenTools, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(reminder, style = MaterialTheme.typography.titleSmall)
                        Text("Tap to open Tools", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (!searching) {
            item(key = "month") { MonthSelector(month, onMonthChange) }
            item(key = "summary") { SummaryCard(inMonth, all.totals().net) }
            if (overBudget.isNotEmpty()) {
                item(key = "over") {
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Over budget", style = MaterialTheme.typography.titleMedium)
                            overBudget.forEach { (category, spent) ->
                                Text("$category: ${formatMoney(spent - budgets.getValue(category))} over")
                            }
                        }
                    }
                }
            }
        }
        item(key = "filters") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TypeFilter.values().forEach {
                    FilterChip(
                        selected = filter == it,
                        onClick = { onFilterChange(it) },
                        label = { Text(it.label) }
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                Text(
                    when {
                        searching -> "Nothing matches your search."
                        all.isEmpty() -> "No transactions yet. Tap Add to record your first one."
                        else -> "Nothing to show for this month."
                    },
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }
        byDay.forEach { (day, rows) ->
            item(key = "day-$day") {
                Text(
                    day.format(dayFormat),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(rows, key = { it.id }) { TransactionRow(it, onClick = { onOpen(it) }) }
        }
    }
}

@Composable
private fun SummaryCard(inMonth: List<Transaction>, balance: Long) {
    val totals = inMonth.totals()
    SectionCard(title = if (totals.net >= 0) "Left this month" else "Overspent this month") {
        Text(
            formatMoney(totals.net),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = if (totals.net >= 0) incomeColor() else expenseColor()
        )
        LabelledAmount("Income", formatMoney(totals.income), incomeColor())
        LabelledAmount("Spent", formatMoney(totals.expense), expenseColor())
        LabelledAmount("Balance, all time", formatMoney(balance))
    }
}

@Composable
private fun TransactionRow(transaction: Transaction, onClick: () -> Unit) {
    val time = transaction.localDateTime()
        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    val note = transaction.description.ifBlank { null }
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                color = if (transaction.isIncome) incomeColor() else expenseColor()
            )
        }
    }
}
