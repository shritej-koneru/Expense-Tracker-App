@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.amountToInput
import fm.mrc.expensetracker.domain.byCategory
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.inMonth
import fm.mrc.expensetracker.domain.parseAmount
import java.time.YearMonth

@Composable
fun BudgetsScreen(
    all: List<Transaction>,
    budgets: Map<String, Long>,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    onSetBudget: (String, Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val spent = all.inMonth(month).byCategory(isIncome = false).toMap()
    val categories = (EXPENSE_CATEGORIES + budgets.keys).distinct()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(LocalCustomization.current.layout.density.gap.dp)
    ) {
        MonthSelector(month, onMonthChange)
        Text(
            "Tap a category to set its monthly limit. A limit applies to every month.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        categories.forEach { category ->
            val used = spent[category] ?: 0L
            val limit = budgets[category]
            PressableCard(
                onClick = { editing = category },
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            category,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (limit == null) {
                            StatusPill(
                                text = "No limit",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val over = used > limit
                            StatusPill(
                                text = if (over) "Over" else "On track",
                                containerColor = if (over) MaterialTheme.colorScheme.errorContainer
                                else MaterialTheme.colorScheme.primaryContainer,
                                contentColor = if (over) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (limit == null) {
                        LabelledAmount("Spent this month", formatMoney(used))
                    } else {
                        val over = used > limit
                        LabelledAmount(
                            "${formatMoney(used)} of ${formatMoney(limit)}",
                            if (over) "${formatMoney(used - limit)} over"
                            else "${formatMoney(limit - used)} left",
                            if (over) expenseColor() else incomeColor()
                        )
                        AmountBar(used, limit, if (over) expenseColor() else incomeColor())
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    editing?.let { category ->
        BudgetDialog(
            category = category,
            current = budgets[category],
            onDismiss = { editing = null },
            onConfirm = {
                onSetBudget(category, it)
                editing = null
            }
        )
    }
}

@Composable
private fun BudgetDialog(
    category: String,
    current: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit
) {
    var text by rememberSaveable(category) {
        mutableStateOf(current?.let { amountToInput(it) } ?: "")
    }
    val limit = parseAmount(text)
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$category budget") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Monthly limit") },
                isError = text.isNotBlank() && limit == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.focusRequester(focus)
            )
            // Inside the dialog's content, so the field exists before focus is requested.
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(limit) }, enabled = limit != null) { Text("Save") }
        },
        dismissButton = {
            if (current != null) {
                TextButton(onClick = { onConfirm(null) }) { Text("Remove limit") }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
