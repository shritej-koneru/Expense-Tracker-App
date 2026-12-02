@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package fm.mrc.expensetracker.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Client
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.amountToInput
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.parseAmount
import fm.mrc.expensetracker.domain.projectReport
import fm.mrc.expensetracker.domain.projectStats
import fm.mrc.expensetracker.domain.projectTotals
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Everything the Projects card needs. [canEdit] is false in All Spaces, where there is no one Space to add to. */
class ProjectsUi(
    val projects: List<Project>,
    val clients: List<Client>,
    val transactions: List<Transaction>,
    val canEdit: Boolean,
    val onSaveProject: (Project) -> Unit,
    val onDeleteProject: (Project) -> Unit,
    val onSaveClient: (Client) -> Unit,
    val onDeleteClient: (Client) -> Unit,
    val onPayment: (Project, Long) -> Unit,
    val onBlocked: () -> Unit
)

private val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** Blank means "not set" (0); anything else must be a valid amount. */
private fun optionalAmount(text: String): Long? = if (text.isBlank()) 0L else parseAmount(text)

@Composable
fun ProjectsCard(ui: ProjectsUi) {
    // Which dialog is open: -1 none, 0 a new project, otherwise that project's id.
    var editId by rememberSaveable { mutableLongStateOf(-1L) }
    var detailId by rememberSaveable { mutableLongStateOf(-1L) }
    var payId by rememberSaveable { mutableLongStateOf(-1L) }
    var showClients by rememberSaveable { mutableStateOf(false) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    val active = ui.projects.filter { !it.archived }
    val archived = ui.projects.filter { it.archived }
    val totals = projectTotals(active, ui.transactions, today)
    fun clientName(p: Project) = ui.clients.firstOrNull { it.id == p.clientId }?.name
    fun guard(action: () -> Unit) = if (ui.canEdit) action() else ui.onBlocked()

    SectionCard("Projects and clients") {
        if (ui.projects.isEmpty()) {
            Text("Track what each freelance project earns and costs. Link payments and expenses to a project from the transaction editor. Linking never changes your balance.")
        } else {
            LabelledAmount("Revenue received", formatMoney(totals.received))
            LabelledAmount("Expenses", formatMoney(totals.expenses))
            LabelledAmount("Net profit", formatMoney(totals.profit), if (totals.profit >= 0) incomeColor() else expenseColor())
            LabelledAmount("Pending payments", formatMoney(totals.pending))
        }
        (active.sortedWith(compareBy<Project> { it.completed }.thenBy { it.name.lowercase() }) +
            if (showArchived) archived else emptyList()).forEach { project ->
            val stats = projectStats(project, ui.transactions, today)
            HorizontalDivider()
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(project.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(
                        formatMoney(stats.profit) + " profit", fontWeight = FontWeight.SemiBold,
                        color = if (stats.profit >= 0) incomeColor() else expenseColor()
                    )
                }
                Text(
                    listOfNotNull(
                        clientName(project),
                        if (project.archived) "Archived" else if (project.completed) "Completed" else "In progress"
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (stats.outstanding > 0) {
                    val due = project.dueDay.takeIf { it != 0L }?.let { LocalDate.ofEpochDay(it) }
                    Text(
                        formatMoney(stats.outstanding) + " outstanding" +
                            (if (stats.overdue) ", overdue since ${due!!.format(dateFormat)}"
                            else if (due != null) ", due ${due.format(dateFormat)}" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (stats.overdue) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { detailId = project.id }) { Text("Details") }
                    if (!project.archived) {
                        TextButton(onClick = { guard { payId = project.id } }) { Text("Record payment") }
                        TextButton(onClick = { guard { editId = project.id } }) { Text("Edit") }
                    }
                    TextButton(onClick = { guard { ui.onSaveProject(project.copy(archived = !project.archived)) } }) {
                        Text(if (project.archived) "Restore" else "Archive")
                    }
                }
            }
        }
        if (archived.isNotEmpty()) {
            TextButton(onClick = { showArchived = !showArchived }) {
                Text(if (showArchived) "Hide archived" else "Show archived (${archived.size})")
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = { guard { editId = 0L } }) { Text("New project") }
            OutlinedButton(onClick = { showClients = true }) { Text("Clients (${ui.clients.size})") }
        }
    }

    if (editId >= 0) {
        ProjectDialog(
            initial = ui.projects.firstOrNull { it.id == editId },
            clients = ui.clients,
            onSave = { ui.onSaveProject(it); editId = -1L },
            onDelete = { ui.onDeleteProject(it); editId = -1L },
            onDismiss = { editId = -1L }
        )
    }
    ui.projects.firstOrNull { it.id == detailId }?.let { project ->
        DetailsDialog(project, ui.clients.firstOrNull { it.id == project.clientId }, ui.transactions) { detailId = -1L }
    }
    ui.projects.firstOrNull { it.id == payId }?.let { project ->
        val stats = projectStats(project, ui.transactions, today)
        PaymentDialog(
            project = project,
            hint = if (project.agreedMinor > 0) "${formatMoney(stats.outstanding)} is still outstanding." else "Added to your income and linked to this project.",
            onDone = { ui.onPayment(project, it); payId = -1L },
            onDismiss = { payId = -1L }
        )
    }
    if (showClients) {
        ClientsDialog(ui, onClose = { showClients = false })
    }
}

@Composable
private fun PaymentDialog(project: Project, hint: String, onDone: (Long) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val amount = parseAmount(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Payment for ${project.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, label = { Text("Amount received") },
                    isError = text.isNotBlank() && amount == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(enabled = amount != null, onClick = { onDone(amount!!) }) { Text("Record") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DetailsDialog(project: Project, client: Client?, transactions: List<Transaction>, onClose: () -> Unit) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val stats = projectStats(project, transactions, today)
    val own = transactions.filter { it.projectId == project.id }.sortedByDescending { it.date }
    fun day(t: Transaction) = Instant.ofEpochSecond(t.date).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFormat)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(project.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (client != null) Text("Client: ${client.name}" + if (client.contact.isNotBlank()) " (${client.contact})" else "")
                if (project.agreedMinor > 0) LabelledAmount("Agreed amount", formatMoney(project.agreedMinor))
                LabelledAmount("Received", formatMoney(stats.received))
                if (project.agreedMinor > 0) LabelledAmount("Outstanding", formatMoney(stats.outstanding))
                LabelledAmount("Expenses", formatMoney(stats.expenses))
                if (project.budgetMinor > 0) {
                    val over = stats.expenses > project.budgetMinor
                    LabelledAmount(
                        "Expense budget", formatMoney(project.budgetMinor),
                        if (over) expenseColor() else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (over) "Over budget by ${formatMoney(stats.expenses - project.budgetMinor)}"
                        else "${formatMoney(project.budgetMinor - stats.expenses)} of the budget left",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (over) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LabelledAmount(
                    "Profit before tax", formatMoney(stats.profit),
                    if (stats.profit >= 0) incomeColor() else expenseColor()
                )
                stats.marginPercent?.let {
                    Text(
                        "%.1f%% profit margin, %.1f%% of what you received went on expenses".format(it, 100 - it),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                if (own.isEmpty()) Text("No payments or expenses linked yet. Pick this project when you add or edit a transaction.")
                own.forEach {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            day(it) + "  " + it.description.ifBlank { it.category },
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            (if (it.isIncome) "+" else "-") + formatMoney(it.amountMinor),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (it.isIncome) incomeColor() else expenseColor()
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, project.name)
                    .putExtra(Intent.EXTRA_TEXT, projectReport(project, client, transactions, today))
                context.startActivity(Intent.createChooser(send, "Share project report"))
            }) { Text("Share report") }
        }
    )
}

@Composable
private fun ProjectDialog(
    initial: Project?,
    clients: List<Client>,
    onSave: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var clientId by rememberSaveable { mutableLongStateOf(initial?.clientId ?: 0L) }
    var agreed by rememberSaveable { mutableStateOf(initial?.agreedMinor?.takeIf { it > 0 }?.let(::amountToInput) ?: "") }
    var budget by rememberSaveable { mutableStateOf(initial?.budgetMinor?.takeIf { it > 0 }?.let(::amountToInput) ?: "") }
    var due by rememberSaveable { mutableLongStateOf(initial?.dueDay ?: 0L) }
    var completed by rememberSaveable { mutableStateOf(initial?.completed ?: false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val agreedMinor = optionalAmount(agreed)
    val budgetMinor = optionalAmount(budget)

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
    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${initial.name}?") },
            text = { Text("Its payments and expenses stay in your records as ordinary transactions. Only the project label goes.") },
            confirmButton = { TextButton(onClick = { onDelete(initial) }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New project" else "Edit project") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) }, label = { Text("Project name") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text("Client", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = clientId == 0L, onClick = { clientId = 0L }, label = { Text("None") })
                    clients.forEach { FilterChip(selected = clientId == it.id, onClick = { clientId = it.id }, label = { Text(it.name) }) }
                }
                if (clients.isEmpty()) Text("Add clients from the Clients button.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = agreed, onValueChange = { agreed = it }, label = { Text("Agreed amount (optional)") },
                    isError = agreedMinor == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = budget, onValueChange = { budget = it }, label = { Text("Expense budget (optional)") },
                    isError = budgetMinor == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row {
                    TextButton(onClick = { picking = true }) {
                        Text(if (due == 0L) "Set payment due date (optional)" else "Payment due: " + LocalDate.ofEpochDay(due).format(dateFormat))
                    }
                    if (due != 0L) TextButton(onClick = { due = 0L }) { Text("Clear") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !completed, onClick = { completed = false }, label = { Text("In progress") })
                    FilterChip(selected = completed, onClick = { completed = true }, label = { Text("Completed") })
                }
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Delete project", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && agreedMinor != null && budgetMinor != null, onClick = {
                onSave(
                    (initial ?: Project(name = "")).copy(
                        name = name.trim(), clientId = clientId, agreedMinor = agreedMinor!!,
                        budgetMinor = budgetMinor!!, dueDay = due, completed = completed
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ClientsDialog(ui: ProjectsUi, onClose: () -> Unit) {
    // -1 none, 0 a new client, otherwise that client's id.
    var editId by rememberSaveable { mutableLongStateOf(-1L) }
    var deleteId by rememberSaveable { mutableLongStateOf(-1L) }
    if (editId >= 0) {
        ClientDialog(
            initial = ui.clients.firstOrNull { it.id == editId },
            onSave = { ui.onSaveClient(it); editId = -1L },
            onDismiss = { editId = -1L }
        )
        return
    }
    ui.clients.firstOrNull { it.id == deleteId }?.let { client ->
        val used = ui.projects.count { it.clientId == client.id }
        AlertDialog(
            onDismissRequest = { deleteId = -1L },
            title = { Text("Delete ${client.name}?") },
            text = { Text(if (used > 0) "$used project(s) keep their records but will have no client." else "This client has no projects.") },
            confirmButton = { TextButton(onClick = { ui.onDeleteClient(client); deleteId = -1L }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteId = -1L }) { Text("Cancel") } }
        )
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Clients") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (ui.clients.isEmpty()) Text("No clients yet.")
                ui.clients.forEach { client ->
                    val projects = ui.projects.filter { it.clientId == client.id }
                    val billed = projects.sumOf { projectStats(it, ui.transactions, LocalDate.now()).received }
                    Text(client.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(
                            client.contact.takeIf { it.isNotBlank() },
                            "${projects.size} project(s)", "${formatMoney(billed)} received"
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row {
                        TextButton(onClick = { editId = client.id }) { Text("Edit") }
                        TextButton(onClick = { deleteId = client.id }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        dismissButton = { TextButton(onClick = { if (ui.canEdit) editId = 0L else ui.onBlocked() }) { Text("Add client") } }
    )
}

@Composable
private fun ClientDialog(initial: Client?, onSave: (Client) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var contact by rememberSaveable { mutableStateOf(initial?.contact ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New client" else "Edit client") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) }, label = { Text("Client name") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contact, onValueChange = { contact = it.take(60) }, label = { Text("Contact (optional)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave((initial ?: Client(name = "")).copy(name = name.trim(), contact = contact.trim()))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Pick the project a payment or cost belongs to; 0 is none. */
@Composable
fun ProjectChips(projects: List<Project>, selected: Long, onSelect: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Project (optional)", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(selected = selected == 0L, onClick = { onSelect(0L) }, label = { Text("None") })
            projects.forEach { FilterChip(selected = selected == it.id, onClick = { onSelect(it.id) }, label = { Text(it.name) }) }
        }
    }
}
