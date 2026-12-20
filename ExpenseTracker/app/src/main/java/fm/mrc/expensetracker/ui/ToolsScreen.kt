package fm.mrc.expensetracker.ui

import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.PendingPayment
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.domain.BackupData
import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.INCOME_CATEGORIES
import fm.mrc.expensetracker.domain.amountToInput
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.owed
import fm.mrc.expensetracker.domain.parseAmount
import fm.mrc.expensetracker.domain.purchasePlan
import fm.mrc.expensetracker.domain.reservedForGoals
import fm.mrc.expensetracker.domain.unpaidRecurring
import fm.mrc.expensetracker.domain.withPickedDate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val NONE = -1L
private const val NEW = 0L

private fun dayText(day: LocalDate): String =
    day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToolsScreen(
    recurring: List<Recurring>,
    pending: List<PendingPayment>,
    onSaveRecurring: (Recurring) -> Unit,
    onDeleteRecurring: (Recurring) -> Unit,
    onSettleRecurring: (Recurring, Boolean) -> Unit,
    onSavePending: (PendingPayment) -> Unit,
    onDeletePending: (PendingPayment) -> Unit,
    onReceivePending: (PendingPayment) -> Unit,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
    onExportCsv: () -> Unit,
    balance: Long,
    goals: GoalsUi,
    settlements: SettlementsUi,
    projects: ProjectsUi,
    onBuy: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Set by the Planner widget button, to scroll the planner into view. */
    showPlanner: Boolean = false,
    onPlannerShown: () -> Unit = {}
) {
    var recurringId by rememberSaveable { mutableStateOf(NONE) }
    var pendingId by rememberSaveable { mutableStateOf(NONE) }
    // Marking money received adds income, so ask first.
    var receivingId by rememberSaveable { mutableStateOf(NONE) }
    val today = LocalDate.now()
    val tapHaptic = rememberTapHaptic()

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy((LocalCustomization.current.layout.density.gap + 2).dp)
    ) {
        GoalsCard(goals)

        SettlementsCard(settlements)

        ProjectsCard(projects)

        val planner = remember { BringIntoViewRequester() }
        LaunchedEffect(showPlanner) {
            if (showPlanner) {
                // Wait a frame, so the cards above have their height.
                withFrameNanos { }
                planner.bringIntoView()
                onPlannerShown()
            }
        }
        Box(Modifier.bringIntoViewRequester(planner)) {
            PurchasePlanner(
                balance, reservedForGoals(goals.goals),
                owed(settlements.debts, settlements.repayments).payable, recurring, onBuy
            )
        }

        SectionCard("Recurring payments", modifier = Modifier.animateContentSize()) {
            if (recurring.isEmpty()) {
                Text("Add rent, subscriptions or EMIs that come round every month.")
            }
            recurring.forEach { item ->
                val due = LocalDate.ofEpochDay(item.nextDue)
                LabelledAmount(
                    item.name,
                    (if (item.isIncome) "+" else "−") + formatMoney(item.amountMinor),
                    if (item.isIncome) incomeColor() else expenseColor()
                )
                Text(
                    (if (due <= today) "Due " else "Next ") + dayText(due) + " · " + item.category,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (due <= today) expenseColor()
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Payments can be recorded up to a week early.
                    if (due <= today.plusDays(7)) {
                        TextButton(onClick = { onSettleRecurring(item, true) }) { Text("Record") }
                        TextButton(onClick = { onSettleRecurring(item, false) }) { Text("Skip") }
                    }
                    TextButton(onClick = { recurringId = item.id }) { Text("Edit") }
                }
                HorizontalDivider()
            }
            val addRecurringInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    tapHaptic()
                    recurringId = NEW
                },
                interactionSource = addRecurringInteraction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .padding(top = 8.dp)
                    .pressScale(addRecurringInteraction)
            ) {
                Text("Add recurring")
            }
        }

        SectionCard("Pending client payments", modifier = Modifier.animateContentSize()) {
            if (pending.isEmpty()) {
                Text("Track money clients still owe you. It counts as income once received.")
            } else {
                LabelledAmount("Total owed", formatMoney(pending.sumOf { it.amountMinor }))
            }
            pending.forEach { payment ->
                val due = LocalDate.ofEpochDay(payment.dueDay)
                LabelledAmount(payment.client, formatMoney(payment.amountMinor))
                Text(
                    (if (due < today) "Overdue since " else "Due ") + dayText(due),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (due < today) expenseColor()
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { receivingId = payment.id }) { Text("Mark received") }
                    TextButton(onClick = { pendingId = payment.id }) { Text("Edit") }
                }
                HorizontalDivider()
            }
            val addPendingInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    tapHaptic()
                    pendingId = NEW
                },
                interactionSource = addPendingInteraction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .padding(top = 8.dp)
                    .pressScale(addPendingInteraction)
            ) {
                Text("Add pending payment")
            }
        }

        SectionCard("Backup and export") {
            Text(
                "A backup holds all your records and settings. It is not encrypted, so keep it " +
                    "somewhere private, and keep a copy outside this phone."
            )
            val backupInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    tapHaptic()
                    onBackUp()
                },
                interactionSource = backupInteraction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(backupInteraction)
            ) { Text("Save backup") }
            val restoreInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
                onClick = {
                    tapHaptic()
                    onRestore()
                },
                interactionSource = restoreInteraction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(restoreInteraction)
            ) {
                Text("Restore from backup")
            }
            val csvInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
                onClick = {
                    tapHaptic()
                    onExportCsv()
                },
                interactionSource = csvInteraction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(csvInteraction)
            ) {
                Text("Export spreadsheet (CSV)")
            }
        }
    }

    if (recurringId != NONE) {
        val item = recurring.firstOrNull { it.id == recurringId }
        if (item != null || recurringId == NEW) {
            RecurringDialog(
                item = item,
                onDismiss = { recurringId = NONE },
                onSave = {
                    onSaveRecurring(it)
                    recurringId = NONE
                },
                onDelete = {
                    onDeleteRecurring(it)
                    recurringId = NONE
                }
            )
        }
    }
    if (pendingId != NONE) {
        val payment = pending.firstOrNull { it.id == pendingId }
        if (payment != null || pendingId == NEW) {
            PendingDialog(
                payment = payment,
                onDismiss = { pendingId = NONE },
                onSave = {
                    onSavePending(it)
                    pendingId = NONE
                },
                onDelete = {
                    onDeletePending(it)
                    pendingId = NONE
                }
            )
        }
    }
    pending.firstOrNull { it.id == receivingId }?.let { payment ->
        AlertDialog(
            onDismissRequest = { receivingId = NONE },
            title = { Text("Payment received?") },
            text = {
                Text(
                    "${formatMoney(payment.amountMinor)} from ${payment.client} will be added " +
                        "as Freelance income today."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onReceivePending(payment)
                    receivingId = NONE
                }) { Text("Add income") }
            },
            dismissButton = { TextButton(onClick = { receivingId = NONE }) { Text("Cancel") } }
        )
    }
}

/** The shared frame of the add and edit dialogs. */
@Composable
private fun FormDialog(
    title: String,
    canSave: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                content()
                if (onDelete != null) {
                    // Two taps, because there is no undo here.
                    var armed by rememberSaveable { mutableStateOf(false) }
                    TextButton(onClick = { if (armed) onDelete() else armed = true }) {
                        Text(if (armed) "Tap again to delete" else "Delete", color = expenseColor())
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onSave, enabled = canSave) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun NameAndAmount(
    nameLabel: String,
    name: String,
    onNameChange: (String) -> Unit,
    amount: String,
    onAmountChange: (String) -> Unit
) {
    OutlinedTextField(
        value = name,
        onValueChange = { onNameChange(it.take(100)) },
        label = { Text(nameLabel) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        singleLine = true
    )
    OutlinedTextField(
        value = amount,
        onValueChange = onAmountChange,
        label = { Text("Amount") },
        isError = amount.isNotBlank() && parseAmount(amount) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true
    )
}

@Composable
private fun DueDateField(epochDay: Long, onChange: (Long) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val day = LocalDate.ofEpochDay(epochDay)
    OutlinedButton(onClick = { picking = true }) { Text("Due " + dayText(day)) }
    if (picking) {
        DayPickerDialog(day, onDismiss = { picking = false }) {
            onChange(withPickedDate(day.atStartOfDay(), it).toLocalDate().toEpochDay())
        }
    }
}

@Composable
private fun RecurringDialog(
    item: Recurring?,
    onDismiss: () -> Unit,
    onSave: (Recurring) -> Unit,
    onDelete: (Recurring) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(item?.name ?: "") }
    var amountText by rememberSaveable {
        mutableStateOf(item?.let { amountToInput(it.amountMinor) } ?: "")
    }
    var isIncome by rememberSaveable { mutableStateOf(item?.isIncome ?: false) }
    var category by rememberSaveable { mutableStateOf(item?.category ?: "") }
    var dueDay by rememberSaveable { mutableStateOf(item?.nextDue ?: LocalDate.now().toEpochDay()) }
    val amount = parseAmount(amountText)

    FormDialog(
        title = if (item == null) "Add recurring" else "Edit recurring",
        canSave = name.isNotBlank() && amount != null && category.isNotEmpty(),
        onDismiss = onDismiss,
        onSave = {
            if (amount != null) {
                // Keep the intended day (say the 31st) unless the date itself was changed.
                val dayOfMonth = if (item != null && item.nextDue == dueDay) item.dayOfMonth
                else LocalDate.ofEpochDay(dueDay).dayOfMonth
                onSave(
                    Recurring(
                        item?.id ?: 0, name.trim(), amount, isIncome, category, dayOfMonth, dueDay
                    )
                )
            }
        },
        onDelete = item?.let { { onDelete(it) } }
    ) {
        TypeToggle(isIncome) {
            isIncome = it
            category = ""
        }
        NameAndAmount("Name", name, { name = it }, amountText, { amountText = it })
        CategoryChips(
            if (isIncome) INCOME_CATEGORIES else EXPENSE_CATEGORIES, category
        ) { category = it }
        DueDateField(dueDay) { dueDay = it }
    }
}

@Composable
private fun PendingDialog(
    payment: PendingPayment?,
    onDismiss: () -> Unit,
    onSave: (PendingPayment) -> Unit,
    onDelete: (PendingPayment) -> Unit
) {
    var client by rememberSaveable { mutableStateOf(payment?.client ?: "") }
    var amountText by rememberSaveable {
        mutableStateOf(payment?.let { amountToInput(it.amountMinor) } ?: "")
    }
    var dueDay by rememberSaveable {
        mutableStateOf(payment?.dueDay ?: LocalDate.now().plusDays(14).toEpochDay())
    }
    val amount = parseAmount(amountText)

    FormDialog(
        title = if (payment == null) "Add pending payment" else "Edit pending payment",
        canSave = client.isNotBlank() && amount != null,
        onDismiss = onDismiss,
        onSave = {
            if (amount != null) {
                onSave(PendingPayment(payment?.id ?: 0, client.trim(), amount, dueDay))
            }
        },
        onDelete = payment?.let { { onDelete(it) } }
    ) {
        NameAndAmount("Client or project", client, { client = it }, amountText, { amountText = it })
        DueDateField(dueDay) { dueDay = it }
    }
}

@Composable
fun RestoreDialog(
    data: BackupData,
    currentCount: Int,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Replace everything?") },
        text = {
            Text(
                "The backup has ${data.spaces.size} Space(s), ${data.transactions.size} transaction(s), " +
                    "${data.transfers.size} transfer(s), " +
                    "${data.budgets.size} budget(s), ${data.recurring.size} recurring and " +
                    "${data.pending.size} pending payment(s). It will replace all current " +
                    "records, including $currentCount transaction(s). This cannot be undone."
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Replace") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}

/** "Can I afford this?" Works on the balance and recurring payments without recording anything. */
@Composable
private fun PurchasePlanner(balance: Long, reserved: Long, payable: Long, recurring: List<Recurring>, onBuy: (Long) -> Unit) {
    var price by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableStateOf("30") }
    var savings by rememberSaveable { mutableStateOf("") }
    val priceMinor = parseAmount(price)
    val daysCount = days.toIntOrNull()?.takeIf { it in 1..366 }
    val savingsMinor = if (savings.isBlank()) 0L else parseAmount(savings)
    val upcoming = unpaidRecurring(recurring, LocalDate.now().plusDays((daysCount ?: 30).toLong()))
    val plan = if (priceMinor != null && daysCount != null && savingsMinor != null) {
        purchasePlan(balance - reserved - payable, upcoming, savingsMinor, priceMinor, daysCount)
    } else null
    val numbers = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    SectionCard("Can I afford this?") {
        LabelledAmount("Current balance", formatMoney(balance))
        if (reserved > 0) LabelledAmount("Reserved for goals", formatMoney(reserved))
        if (payable > 0) LabelledAmount("You owe others", formatMoney(payable))
        LabelledAmount("Recurring payments before next income", formatMoney(upcoming))
        OutlinedTextField(
            value = price, onValueChange = { price = it }, label = { Text("Product price") },
            isError = price.isNotBlank() && priceMinor == null, keyboardOptions = numbers,
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = days, onValueChange = { days = it.filter(Char::isDigit).take(3) },
            label = { Text("Days until next income") }, isError = daysCount == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = savings, onValueChange = { savings = it }, label = { Text("Protected savings (optional)") },
            isError = savingsMinor == null, keyboardOptions = numbers,
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        if (plan == null) {
            Text(
                "Enter a price to see how it changes what you can spend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LabelledAmount("Free to spend before", formatMoney(plan.before))
            LabelledAmount("Free to spend after", formatMoney(plan.after))
            LabelledAmount("Per day before", formatMoney(plan.perDayBefore))
            LabelledAmount("Per day after", formatMoney(plan.perDayAfter))
            Text(
                if (plan.after < 0) "You cannot afford this without dipping into savings or upcoming bills."
                else "It fits, leaving ${formatMoney(plan.perDayAfter)} per day until your next income.",
                color = if (plan.after < 0) expenseColor() else MaterialTheme.colorScheme.onSurface
            )
            TextButton(onClick = {
                onBuy(priceMinor!!)
                price = ""
            }) { Text("I bought it: record as an expense") }
        }
    }
}
