@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package fm.mrc.expensetracker.ui

import androidx.compose.runtime.remember
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transfer
import fm.mrc.expensetracker.domain.ALL_SPACES
import fm.mrc.expensetracker.domain.SPACE_COLORS
import fm.mrc.expensetracker.domain.SpaceSummary
import fm.mrc.expensetracker.domain.amountToInput
import fm.mrc.expensetracker.domain.cleanSpaceName
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.parseAmount
import java.time.Instant

/** Everything the Home screen needs to show and change Spaces. */
class SpacesUi(
    val spaces: List<Space>,
    val summaries: List<SpaceSummary>,
    val selected: Long,
    val transfers: List<Transfer>,
    val onSelect: (Long) -> Unit,
    val onNew: () -> Unit,
    val onEdit: (Space) -> Unit,
    val onTransfer: () -> Unit,
    val onDeleteTransfer: (Transfer) -> Unit
) {
    val current: Space? get() = spaces.firstOrNull { it.id == selected }
    val balance: Long
        get() = summaries.filter { selected == ALL_SPACES || it.space.id == selected }.sumOf { it.balanceMinor }

    fun name(id: Long) = spaces.firstOrNull { it.id == id }?.name ?: "Removed Space"
}

fun spaceColor(space: Space) = Color(space.color.toInt())

@Composable
fun SpaceBar(ui: SpacesUi) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = ui.selected == ALL_SPACES,
                onClick = { ui.onSelect(ALL_SPACES) },
                label = { Text("All Spaces") }
            )
            ui.spaces.forEach { space ->
                FilterChip(
                    selected = ui.selected == space.id,
                    onClick = { ui.onSelect(space.id) },
                    label = { Text(space.name) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = spaceColor(space).copy(alpha = 0.22f)
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = ui.selected == space.id,
                        selectedBorderColor = spaceColor(space)
                    )
                )
            }
            FilterChip(selected = false, onClick = ui.onNew, label = { Text("+ New") })
        }
    }
}

/** In All Spaces: one line per Space to compare. */
@Composable
fun SpaceComparison(ui: SpacesUi) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ui.summaries.forEach { s ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .border(BorderStroke(1.dp, spaceColor(s.space).copy(alpha = 0.6f)), MaterialTheme.shapes.medium)
                    .clickable { ui.onSelect(s.space.id) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.space.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        "In ${formatMoney(s.inMinor)} · Out ${formatMoney(s.outMinor)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(formatMoney(s.balanceMinor), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** A Space's goal progress, shown under its balance. Null when it has no goal. */
fun goalText(space: Space?, balance: Long): String? =
    space?.takeIf { it.goalMinor > 0 }?.let {
        "Goal ${formatMoney(it.goalMinor)} · ${(balance * 100 / it.goalMinor).coerceIn(0, 100)}%"
    }

@Composable
fun SpaceChips(spaces: List<Space>, selected: Long, onSelect: (Long) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        spaces.forEach {
            FilterChip(
                selected = it.id == selected,
                onClick = { onSelect(it.id) },
                label = { Text(it.name) }
            )
        }
    }
}

/** Creates a Space ([space] null) or edits one. [canDelete] is false for the last Space. */
@Composable
fun SpaceDialog(
    space: Space?,
    otherNames: List<String>,
    canDelete: Boolean,
    onSave: (Space) -> Unit,
    onDelete: (Space) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(space?.name ?: "") }
    var color by rememberSaveable { mutableStateOf(space?.color ?: SPACE_COLORS.first()) }
    var opening by rememberSaveable { mutableStateOf(space?.let { if (it.openingMinor != 0L) amountToInput(it.openingMinor) else "" } ?: "") }
    var goal by rememberSaveable { mutableStateOf(space?.let { if (it.goalMinor > 0) amountToInput(it.goalMinor) else "" } ?: "") }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val clean = cleanSpaceName(name, otherNames)
    // Empty means zero; anything else must be a real amount.
    val openingMinor = if (opening.isBlank()) 0L else parseAmount(opening)
    val goalMinor = if (goal.isBlank()) 0L else parseAmount(goal)

    if (confirmDelete && space != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${space.name}?") },
            text = { Text("Its transactions, budgets, recurring and client payments, and transfers in or out are deleted. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { onDelete(space) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (space == null) "New Space" else "Edit Space") },
        text = {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text("Name, such as Freelancing") },
                    isError = name.isNotBlank() && clean == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
                OutlinedTextField(
                    value = opening,
                    onValueChange = { opening = it },
                    label = { Text("Opening balance (optional)") },
                    isError = openingMinor == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it },
                    label = { Text("Savings goal (optional)") },
                    isError = goalMinor == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (space != null && canDelete) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete this Space", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = clean != null && openingMinor != null && goalMinor != null,
                onClick = {
                    onSave(
                        (space ?: Space(name = "", color = 0)).copy(
                            name = clean!!, color = color,
                            openingMinor = openingMinor!!, goalMinor = goalMinor!!
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Moves money between two Spaces. It is not income or spending. Everything here is blue. */
@Composable
fun TransferDialog(
    spaces: List<Space>,
    summaries: List<SpaceSummary>,
    initialFrom: Long,
    onTransfer: (Transfer) -> Unit,
    onDismiss: () -> Unit
) {
    var from by rememberSaveable { mutableStateOf(initialFrom.takeIf { f -> spaces.any { it.id == f } } ?: spaces.first().id) }
    var to by rememberSaveable { mutableStateOf(spaces.first { it.id != from }.id) }
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val minor = parseAmount(amount)
    val blue = transferColor()
    val fromBalance = summaries.firstOrNull { it.space.id == from }?.balanceMinor ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transfer", color = blue) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("From", style = MaterialTheme.typography.labelLarge, color = blue)
                SpaceChips(spaces, from) { from = it; if (to == it) to = spaces.first { s -> s.id != it }.id }
                Text("To", style = MaterialTheme.typography.labelLarge, color = blue)
                SpaceChips(spaces.filter { it.id != from }, to) { to = it }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount") },
                    isError = amount.isNotBlank() && minor == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(100) },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (minor != null && minor > fromBalance) {
                    Text(
                        "This takes ${spaces.first { it.id == from }.name} below zero.",
                        style = MaterialTheme.typography.bodySmall,
                        color = blue
                    )
                }
                Text(
                    "A transfer is not income or spending. Your combined balance stays the same.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = minor != null,
                onClick = {
                    onTransfer(
                        Transfer(
                            fromSpace = from, toSpace = to, amountMinor = minor!!,
                            date = Instant.now().epochSecond, note = note.trim()
                        )
                    )
                }
            ) { Text("Move", color = blue) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Transfer between Spaces and edit the one on screen. Nothing to show means no button. */
@Composable
fun SpaceMenu(ui: SpacesUi) {
    val canTransfer = ui.spaces.size > 1
    val space = ui.current
    if (!canTransfer && space == null) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Space actions") }
        DropdownMenu(
                        expanded = open,
                        onDismissRequest = { open = false },
                        // Gradient looks make the surface see-through, so the menu needs its own fill.
                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
            if (canTransfer) DropdownMenuItem(
                text = { Text("Transfer between Spaces") },
                onClick = { open = false; ui.onTransfer() }
            )
            space?.let {
                DropdownMenuItem(text = { Text("Edit ${it.name}") }, onClick = { open = false; ui.onEdit(it) })
            }
        }
    }
}
