@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package fm.mrc.expensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.domain.SPACE_COLORS
import fm.mrc.expensetracker.domain.amountToInput
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.goalNeed
import fm.mrc.expensetracker.domain.goalPercent
import fm.mrc.expensetracker.domain.parseAmount
import fm.mrc.expensetracker.domain.reservedForGoals
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Everything the Goals card needs. [canEdit] is false in All Spaces, where there is no one Space to add to. */
class GoalsUi(
    val goals: List<Goal>,
    val canEdit: Boolean,
    /** Balance of a Space minus what its goals already hold. */
    val free: (Long) -> Long,
    val currentSpace: Long,
    val onSave: (Goal) -> Unit,
    val onDelete: (Goal) -> Unit,
    val onBlocked: () -> Unit
)

private const val NONE = -1L
private const val NEW = 0L
private val PRIORITIES = listOf("Low", "Medium", "High")

@Composable
fun GoalsCard(ui: GoalsUi) {
    var editingId by rememberSaveable { mutableLongStateOf(NONE) }
    // Add or withdraw money: the goal's id, and which of the two.
    var moneyId by rememberSaveable { mutableLongStateOf(NONE) }
    var withdrawing by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableLongStateOf(NONE) }
    val today = LocalDate.now()
    val ordered = ui.goals.sortedWith(
        compareBy<Goal> { it.completed }.thenByDescending { it.priority }.thenBy { it.name.lowercase() }
    )

    SectionCard("Goals") {
        if (ordered.isEmpty()) {
            Text("Set money aside for something you want. Saved money stays in your balance but is not counted as free to spend, and it is never an expense.")
        } else {
            LabelledAmount("Reserved for goals", formatMoney(reservedForGoals(ordered)))
        }
        ordered.forEach { goal ->
            val need = goalNeed(goal, today)
            val color = Color(goal.color.toInt())
            HorizontalDivider()
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(goal.name, fontWeight = FontWeight.SemiBold, color = color)
                LinearProgressIndicator(
                    progress = { goalPercent(goal) / 100f },
                    color = color,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("${goalPercent(goal)}%  ·  ${formatMoney(goal.savedMinor)} of ${formatMoney(goal.targetMinor)}  ·  ${formatMoney(need.remaining)} left")
                Text(
                    buildString {
                        append(PRIORITIES[goal.priority] + " priority")
                        if (goal.completed) append("  ·  Completed")
                        else if (goal.paused) append("  ·  Paused")
                        if (goal.deadlineDay != 0L) {
                            append("  ·  By " + LocalDate.ofEpochDay(goal.deadlineDay)
                                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!goal.completed && !goal.paused && need.remaining > 0) {
                    val perMonth = need.perMonth
                    if (perMonth != null) {
                        Text(
                            "To finish on time: ${formatMoney(perMonth)} a month, " +
                                "${formatMoney(need.perWeek!!)} a week, ${formatMoney(need.perDay!!)} a day.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else if (goal.deadlineDay != 0L) {
                        Text("The target date has passed.", style = MaterialTheme.typography.bodySmall, color = expenseColor())
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!goal.completed) {
                        if (!goal.paused) TextButton(onClick = { moneyId = goal.id; withdrawing = false }) { Text("Add money") }
                        if (goal.savedMinor > 0) TextButton(onClick = { moneyId = goal.id; withdrawing = true }) { Text("Withdraw") }
                        TextButton(onClick = { ui.onSave(goal.copy(paused = !goal.paused)) }) {
                            Text(if (goal.paused) "Resume" else "Pause")
                        }
                        TextButton(onClick = { ui.onSave(goal.copy(completed = true)) }) { Text("Mark completed") }
                    } else {
                        TextButton(onClick = { ui.onSave(goal.copy(completed = false)) }) { Text("Reopen") }
                    }
                    TextButton(onClick = { editingId = goal.id }) { Text("Edit") }
                    TextButton(onClick = { deleteId = goal.id }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        Button(onClick = { if (ui.canEdit) editingId = NEW else ui.onBlocked() }, modifier = Modifier.padding(top = 8.dp)) {
            Text("Add goal")
        }
    }

    if (editingId != NONE) {
        val goal = ui.goals.firstOrNull { it.id == editingId }
        if (goal != null || editingId == NEW) {
            GoalDialog(
                goal = goal,
                freeForInitial = ui.free(goal?.spaceId ?: ui.currentSpace),
                onSave = { ui.onSave(it); editingId = NONE },
                onDismiss = { editingId = NONE }
            )
        }
    }
    ui.goals.firstOrNull { it.id == moneyId }?.let { goal ->
        MoneyDialog(
            goal = goal,
            withdrawing = withdrawing,
            limit = if (withdrawing) goal.savedMinor else ui.free(goal.spaceId),
            onDone = { ui.onSave(goal.copy(savedMinor = goal.savedMinor + if (withdrawing) -it else it)); moneyId = NONE },
            onDismiss = { moneyId = NONE }
        )
    }
    ui.goals.firstOrNull { it.id == deleteId }?.let { goal ->
        AlertDialog(
            onDismissRequest = { deleteId = NONE },
            title = { Text("Delete ${goal.name}?") },
            text = { Text("The ${formatMoney(goal.savedMinor)} saved becomes free to spend again. No transaction is created.") },
            confirmButton = {
                TextButton(onClick = { ui.onDelete(goal); deleteId = NONE }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteId = NONE }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun MoneyDialog(goal: Goal, withdrawing: Boolean, limit: Long, onDone: (Long) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val amount = parseAmount(text)
    val tooMuch = amount != null && amount > limit
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (withdrawing) "Withdraw from ${goal.name}" else "Add to ${goal.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, label = { Text("Amount") },
                    isError = tooMuch || (text.isNotBlank() && amount == null),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (withdrawing) "Up to ${formatMoney(limit)} saved. It goes back to free money."
                    else "Free money available: ${formatMoney(maxOf(limit, 0))}. This is not an expense.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (tooMuch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(enabled = amount != null && !tooMuch, onClick = { onDone(amount!!) }) {
                Text(if (withdrawing) "Withdraw" else "Add")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun GoalDialog(goal: Goal?, freeForInitial: Long, onSave: (Goal) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(goal?.name ?: "") }
    var target by rememberSaveable { mutableStateOf(goal?.let { amountToInput(it.targetMinor) } ?: "") }
    var saved by rememberSaveable { mutableStateOf("") }
    var deadline by rememberSaveable { mutableLongStateOf(goal?.deadlineDay ?: 0L) }
    var priority by rememberSaveable { mutableStateOf(goal?.priority ?: 1) }
    var color by rememberSaveable { mutableLongStateOf(goal?.color ?: SPACE_COLORS[1]) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val targetMinor = parseAmount(target)
    val savedMinor = if (saved.isBlank()) 0L else parseAmount(saved)
    val tooMuch = savedMinor != null && savedMinor > freeForInitial
    val valid = name.isNotBlank() && targetMinor != null && savedMinor != null && !tooMuch

    if (pickingDate) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        deadline = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Cancel") } }
        ) { DatePicker(state) }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (goal == null) "New goal" else "Edit goal") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(30) }, label = { Text("Name, such as Headphones") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = target, onValueChange = { target = it }, label = { Text("Target amount") },
                    isError = target.isNotBlank() && targetMinor == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (goal == null) {
                    OutlinedTextField(
                        value = saved, onValueChange = { saved = it }, label = { Text("Already saved (optional)") },
                        isError = savedMinor == null || tooMuch,
                        supportingText = { Text("Free money available: ${formatMoney(maxOf(freeForInitial, 0))}") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                Row {
                    TextButton(onClick = { pickingDate = true }) {
                        Text(
                            if (deadline == 0L) "Set target date (optional)"
                            else "Target: " + LocalDate.ofEpochDay(deadline).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                        )
                    }
                    if (deadline != 0L) TextButton(onClick = { deadline = 0L }) { Text("Clear") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PRIORITIES.forEachIndexed { index, label ->
                        FilterChip(selected = priority == index, onClick = { priority = index }, label = { Text("$label priority") })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SPACE_COLORS.forEach {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(it.toInt()))
                                .border(if (it == color) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .clickable { color = it }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val base = goal ?: Goal(name = "", color = 0, targetMinor = 1)
                onSave(
                    base.copy(
                        name = name.trim(), color = color, targetMinor = targetMinor!!, deadlineDay = deadline,
                        priority = priority, savedMinor = if (goal == null) savedMinor!! else goal.savedMinor
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
