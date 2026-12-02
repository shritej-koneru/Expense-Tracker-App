package fm.mrc.expensetracker.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.ai.Draft
import fm.mrc.expensetracker.ai.draftTotals
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.INCOME_CATEGORIES
import fm.mrc.expensetracker.domain.amountToInput
import fm.mrc.expensetracker.domain.calculateAmount
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.localDateTime
import fm.mrc.expensetracker.viewmodel.ChatMessage
import fm.mrc.expensetracker.viewmodel.DraftState
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The entries the AI found, for the user to tick, edit and confirm. Nothing here is saved yet. */
@Composable
fun DraftPreview(
    message: ChatMessage,
    spaces: List<Space>,
    onToggle: (Int) -> Unit,
    onEdit: (Draft) -> Unit,
    onConfirm: () -> Unit,
    onDiscard: () -> Unit
) {
    if (message.drafts.isEmpty() || message.draftState == DraftState.SAVED || message.draftState == DraftState.NONE) return
    if (message.draftState == DraftState.DISCARDED) {
        Text("Discarded. Nothing was saved.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        return
    }
    val open = message.draftState == DraftState.PENDING
    var editing by remember { mutableStateOf<Draft?>(null) }
    val totals = draftTotals(message.drafts)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("Review before saving", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            message.drafts.forEach { draft ->
                val t = draft.transaction
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = draft.selected, onCheckedChange = { onToggle(draft.id) }, enabled = open)
                    Column(Modifier.weight(1f)) {
                        Text(
                            t.description.ifBlank { t.category },
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium
                        )
                        val date = t.localDateTime().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                        val where = if (spaces.size > 1) " · " + (spaces.firstOrNull { it.id == t.spaceId }?.name ?: "") else ""
                        Text("${t.category} · $date$where", style = MaterialTheme.typography.bodySmall)
                        if (t.isIncome && t.category == "Other") {
                            Text(
                                "Not income? Loans, repayments and shared bills belong in Tools",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (draft.duplicate) {
                            Text(
                                "Similar to an entry you already have",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Text(
                        (if (t.isIncome) "+" else "−") + formatMoney(t.amountMinor),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { editing = draft }, enabled = open) { Text("Edit") }
                }
            }
            Text(
                "Income ${formatMoney(totals.income)} · Expenses ${formatMoney(totals.expenses)}",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = onConfirm, enabled = open && totals.selected > 0) {
                    Text("Confirm & save ${totals.selected}")
                }
                TextButton(onClick = onDiscard, enabled = open) { Text("Discard") }
            }
        }
    }

    editing?.let { draft ->
        DraftDialog(
            draft = draft, spaces = spaces,
            onSave = { onEdit(it); editing = null },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun DraftDialog(draft: Draft, spaces: List<Space>, onSave: (Draft) -> Unit, onDismiss: () -> Unit) {
    val t = draft.transaction
    var amount by remember { mutableStateOf(amountToInput(t.amountMinor)) }
    var note by remember { mutableStateOf(t.description) }
    var category by remember { mutableStateOf(t.category) }
    var space by remember { mutableStateOf(t.spaceId) }
    val minor = calculateAmount(amount)
    val categories = if (t.isIncome) INCOME_CATEGORIES else EXPENSE_CATEGORIES

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit entry") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it }, label = { Text("Amount") },
                    isError = minor == null, singleLine = true,
                    supportingText = { Text(if (minor != null) formatMoney(minor) else "Enter an amount, such as 120 or 3*40") }
                )
                OutlinedTextField(value = note, onValueChange = { note = it.take(200) }, label = { Text("Note") }, singleLine = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { FilterChip(selected = category == it, onClick = { category = it }, label = { Text(it) }) }
                }
                if (spaces.size > 1) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        spaces.forEach { FilterChip(selected = space == it.id, onClick = { space = it.id }, label = { Text(it.name) }) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = minor != null,
                onClick = {
                    onSave(draft.copy(transaction = t.copy(amountMinor = minor!!, description = note.trim(), category = category, spaceId = space), duplicate = false))
                }
            ) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
