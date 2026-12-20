@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package fm.mrc.expensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.amountToInput
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.outstanding
import fm.mrc.expensetracker.domain.owed
import fm.mrc.expensetracker.domain.parseAmount
import fm.mrc.expensetracker.domain.splitBill
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Everything the Settlements card needs. [canEdit] is false in All Spaces, where there is no one Space to record in. */
class SettlementsUi(
    val debts: List<Debt>,
    val repayments: List<Repayment>,
    val canEdit: Boolean,
    val onSaveDebt: (Debt) -> Unit,
    val onRepay: (Debt, Long) -> Unit,
    val onDelete: (Debt) -> Unit,
    val onSplit: (Transaction, List<Debt>) -> Unit,
    val onBlocked: () -> Unit,
    /** Set by the Split bill widget button, to open the form at once. */
    val openSplit: Boolean = false,
    val onSplitOpened: () -> Unit = {}
)

private val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private enum class Method(val label: String) { EQUAL("Equal"), EXACT("Exact amounts"), PERCENT("Percentages") }

@Composable
fun SettlementsCard(ui: SettlementsUi) {
    // What is open: 0 none, 1 lent, 2 borrowed, 3 split.
    var creating by rememberSaveable { mutableIntStateOf(0) }
    var repayId by rememberSaveable { mutableLongStateOf(-1L) }
    var historyId by rememberSaveable { mutableLongStateOf(-1L) }
    var deleteId by rememberSaveable { mutableLongStateOf(-1L) }
    val today = LocalDate.now()
    val totals = owed(ui.debts, ui.repayments)
    val ordered = ui.debts.sortedWith(
        compareBy<Debt> { it.outstanding(ui.repayments) == 0L }.thenBy { it.person.lowercase() }.thenBy { it.id }
    )
    fun start(kind: Int) = if (ui.canEdit) creating = kind else ui.onBlocked()
    LaunchedEffect(ui.openSplit) {
        if (ui.openSplit) {
            start(3)
            ui.onSplitOpened()
        }
    }

    SectionCard("Settlements") {
        if (ui.debts.isEmpty()) {
            Text("Track money you lent or borrowed, and split bills. This money moves your balance but is never income or spending.")
        } else {
            LabelledAmount("Others owe you", formatMoney(totals.receivable))
            LabelledAmount("You owe others", formatMoney(totals.payable))
            LabelledAmount("Net", formatMoney(totals.net), if (totals.net >= 0) incomeColor() else expenseColor())
        }
        ordered.forEach { debt ->
            val left = debt.outstanding(ui.repayments)
            val due = debt.dueDay.takeIf { it != 0L }?.let { LocalDate.ofEpochDay(it) }
            HorizontalDivider()
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(debt.person, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (left == 0L) "Settled"
                        else (if (debt.lent) "Owes you " else "You owe ") + formatMoney(left),
                        fontWeight = FontWeight.SemiBold,
                        color = if (left == 0L) MaterialTheme.colorScheme.onSurfaceVariant
                        else if (debt.lent) incomeColor() else expenseColor()
                    )
                }
                Text(
                    (if (debt.lent) "Lent " else "Borrowed ") + formatMoney(debt.amountMinor) +
                        (if (debt.note.isNotBlank()) " · ${debt.note}" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (due != null && left > 0) {
                    Text(
                        (if (due < today) "Overdue since " else "Due ") + due.format(dateFormat),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (due < today) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (left > 0) {
                        TextButton(onClick = { repayId = debt.id }) { Text(if (debt.lent) "Record repayment" else "Repay") }
                        TextButton(onClick = { ui.onRepay(debt, left) }) { Text("Settle in full") }
                    }
                    TextButton(onClick = { historyId = debt.id }) { Text("History") }
                    TextButton(onClick = { deleteId = debt.id }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = { start(1) }) { Text("I lent money") }
            OutlinedButton(onClick = { start(2) }) { Text("I borrowed money") }
            OutlinedButton(onClick = { start(3) }) { Text("Split a bill") }
        }
    }

    when (creating) {
        1, 2 -> DebtDialog(
            lent = creating == 1,
            onSave = { ui.onSaveDebt(it); creating = 0 },
            onDismiss = { creating = 0 }
        )
        3 -> SplitDialog(
            onSave = { expense, friends -> ui.onSplit(expense, friends); creating = 0 },
            onDismiss = { creating = 0 }
        )
    }
    ui.debts.firstOrNull { it.id == repayId }?.let { debt ->
        val left = debt.outstanding(ui.repayments)
        AmountDialog(
            title = if (debt.lent) "Repayment from ${debt.person}" else "Repay ${debt.person}",
            hint = "Up to ${formatMoney(left)} is still unpaid. This is not income or an expense.",
            limit = left,
            onDone = { ui.onRepay(debt, it); repayId = -1L },
            onDismiss = { repayId = -1L }
        )
    }
    ui.debts.firstOrNull { it.id == historyId }?.let { debt ->
        val rows = ui.repayments.filter { it.debtId == debt.id }
        AlertDialog(
            onDismissRequest = { historyId = -1L },
            title = { Text("${debt.person}: history") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text((if (debt.lent) "Lent " else "Borrowed ") + formatMoney(debt.amountMinor) + " on " + dayOf(debt.date))
                    if (rows.isEmpty()) Text("No repayments yet.")
                    rows.forEach { Text("${dayOf(it.date)}: repaid ${formatMoney(it.amountMinor)}") }
                    Text("Still unpaid: ${formatMoney(debt.outstanding(ui.repayments))}", fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = { TextButton(onClick = { historyId = -1L }) { Text("Close") } }
        )
    }
    ui.debts.firstOrNull { it.id == deleteId }?.let { debt ->
        AlertDialog(
            onDismissRequest = { deleteId = -1L },
            title = { Text("Delete this record?") },
            text = { Text("${debt.person}, ${formatMoney(debt.amountMinor)}. It and its repayments are removed as if they never happened, and your balance changes back.") },
            confirmButton = {
                TextButton(onClick = { ui.onDelete(debt); deleteId = -1L }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteId = -1L }) { Text("Cancel") } }
        )
    }
}

private fun dayOf(epochSecond: Long): String =
    Instant.ofEpochSecond(epochSecond).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFormat)

@Composable
private fun AmountDialog(title: String, hint: String, limit: Long, onDone: (Long) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val amount = parseAmount(text)
    val tooMuch = amount != null && amount > limit
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, label = { Text("Amount") },
                    isError = tooMuch || (text.isNotBlank() && amount == null),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text(
                    hint, style = MaterialTheme.typography.bodySmall,
                    color = if (tooMuch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(enabled = amount != null && !tooMuch, onClick = { onDone(amount!!) }) { Text("Record") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DebtDialog(lent: Boolean, onSave: (Debt) -> Unit, onDismiss: () -> Unit) {
    var person by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableLongStateOf(0L) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val minor = parseAmount(amount)

    if (picking) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { due = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } }
        ) { DatePicker(state) }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (lent) "Money I lent" else "Money I borrowed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = person, onValueChange = { person = it.take(30) },
                    label = { Text(if (lent) "Who did you lend to?" else "Who did you borrow from?") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it }, label = { Text("Amount") },
                    isError = amount.isNotBlank() && minor == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note, onValueChange = { note = it.take(80) }, label = { Text("Note (optional)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row {
                    TextButton(onClick = { picking = true }) {
                        Text(if (due == 0L) "Set repayment date (optional)" else "Due: " + LocalDate.ofEpochDay(due).format(dateFormat))
                    }
                    if (due != 0L) TextButton(onClick = { due = 0L }) { Text("Clear") }
                }
                Text(
                    "Not an expense or income. " + if (lent) "Your balance goes down until it is repaid." else "Your balance goes up until you repay it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(enabled = person.isNotBlank() && minor != null, onClick = {
                onSave(
                    Debt(
                        person = person.trim(), amountMinor = minor!!, lent = lent, note = note.trim(),
                        date = Instant.now().epochSecond, dueDay = due
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** You paid the whole bill. Your share becomes an expense; each friend's share becomes money they owe you. */
@Composable
private fun SplitDialog(onSave: (Transaction, List<Debt>) -> Unit, onDismiss: () -> Unit) {
    var total by rememberSaveable { mutableStateOf("") }
    var people by rememberSaveable { mutableIntStateOf(2) }
    var method by rememberSaveable { mutableStateOf(Method.EQUAL) }
    var category by rememberSaveable { mutableStateOf("Food") }
    // Person 0 is you. Kept per row so changing the head count does not lose what was typed.
    val names = remember { mutableStateListOf(*Array(MAX_PEOPLE) { "" }) }
    val values = remember { mutableStateListOf(*Array(MAX_PEOPLE) { "" }) }

    val totalMinor = parseAmount(total)
    val parsed = (0 until people).map { parseAmount(values[it]) }
    val shares: List<Long>? = when {
        totalMinor == null -> null
        method == Method.EQUAL -> splitBill(totalMinor, List(people) { 1L })
        parsed.any { it == null } -> null
        method == Method.PERCENT -> if (parsed.sumOf { it!! } == 10_000L) splitBill(totalMinor, parsed.map { it!! }) else null
        else -> if (parsed.sumOf { it!! } == totalMinor) parsed.map { it!! } else null
    }
    val problem = when {
        totalMinor == null || method == Method.EQUAL -> null
        parsed.any { it == null } -> "Enter a value for everyone."
        method == Method.PERCENT -> "Percentages add up to ${amountToInput(parsed.sumOf { it ?: 0 })} and must be 100."
        else -> "Amounts add up to ${formatMoney(parsed.sumOf { it ?: 0 })}, not ${formatMoney(totalMinor)}."
    }.takeIf { shares == null }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split a bill") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = total, onValueChange = { total = it }, label = { Text("Total bill you paid") },
                    isError = total.isNotBlank() && totalMinor == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("People, including you: $people", Modifier.weight(1f))
                    TextButton(enabled = people > 2, onClick = { people-- }) { Text("-") }
                    TextButton(enabled = people < MAX_PEOPLE, onClick = { people++ }) { Text("+") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Method.values().forEach { FilterChip(selected = method == it, onClick = { method = it }, label = { Text(it.label) }) }
                }
                for (i in 0 until people) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (i == 0) {
                            Text("You", Modifier.width(96.dp))
                        } else {
                            OutlinedTextField(
                                value = names[i], onValueChange = { names[i] = it.take(30) },
                                label = { Text("Friend $i") }, singleLine = true, modifier = Modifier.weight(1f)
                            )
                        }
                        if (method != Method.EQUAL) {
                            OutlinedTextField(
                                value = values[i], onValueChange = { values[i] = it },
                                label = { Text(if (method == Method.PERCENT) "%" else "Amount") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.width(96.dp)
                            )
                        }
                        Text(
                            shares?.get(i)?.let { formatMoney(it) } ?: "-",
                            Modifier.width(88.dp), fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Text("Category for your share", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EXPENSE_CATEGORIES.forEach { FilterChip(selected = category == it, onClick = { category = it }, label = { Text(it) }) }
                }
                if (shares != null) {
                    Text(
                        "Your expense: ${formatMoney(shares[0])}. Others owe you: ${formatMoney(shares.drop(1).sum())}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = shares != null, onClick = {
                val now = Instant.now().epochSecond
                onSave(
                    Transaction(
                        description = "Bill split", amountMinor = shares!![0], isIncome = false,
                        category = category, date = now
                    ),
                    (1 until people).map {
                        Debt(
                            person = names[it].trim().ifEmpty { "Friend $it" }, amountMinor = shares[it],
                            lent = true, note = "Bill split", date = now
                        )
                    }
                )
            }) { Text("Save split") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private const val MAX_PEOPLE = 10
