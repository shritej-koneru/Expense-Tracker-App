@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package fm.mrc.expensetracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.ai.MAX_MEMORY_CHARS
import fm.mrc.expensetracker.ai.Memory
import fm.mrc.expensetracker.ai.MemoryType
import fm.mrc.expensetracker.ai.searchMemories
import fm.mrc.expensetracker.data.Space

/** Everything the assistant has been asked to remember. Kept on this phone and out of backups. */
@Composable
fun MemoryScreen(
    memories: List<Memory>,
    spaces: List<Space>,
    onSave: (Long?, String, MemoryType, Long) -> String?,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    var query by rememberSaveable { mutableStateOf("") }
    // null: closed. -1: a new memory. Otherwise the id being edited.
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<Memory?>(null) }
    val shown = searchMemories(memories, query).sortedByDescending { it.createdAt }
    val tapHaptic = rememberTapHaptic()

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text("Memory") },
                navigationIcon = {
                    IconButton(onClick = { tapHaptic(); onClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Things you asked the assistant to remember. Only the ones that match a question are sent with it. " +
                    "They stay on this phone, are left out of backups, and are never used in a private chat. " +
                    "Passwords, PINs, codes and account numbers are never saved.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Search memories") }, modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = { tapHaptic(); editing = -1L }, modifier = Modifier.fillMaxWidth()) { Text("Add a memory") }
            if (shown.isEmpty()) {
                Text(
                    if (memories.isEmpty()) "Nothing saved yet. The assistant will ask before it saves anything."
                    else "No memory matches that search.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { it.id }) { memory ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(memory.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                memory.type.label + " · " + (spaces.firstOrNull { it.id == memory.spaceId }?.name ?: "All Spaces"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row {
                                TextButton(onClick = { editing = memory.id }) { Text("Edit") }
                                TextButton(onClick = { deleting = memory }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { id ->
        val original = memories.firstOrNull { it.id == id }
        if (id != -1L && original == null) editing = null else MemoryDialog(original, spaces, onSave = { text, type, space ->
            val problem = onSave(original?.id, text, type, space)
            if (problem == null) editing = null
            problem
        }, onDismiss = { editing = null })
    }
    deleting?.let { memory ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this memory?") },
            text = { Text("The assistant will no longer use \"${memory.text}\".") },
            confirmButton = { TextButton(onClick = { onDelete(memory.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep") } }
        )
    }
}

@Composable
private fun MemoryDialog(
    original: Memory?,
    spaces: List<Space>,
    onSave: (String, MemoryType, Long) -> String?,
    onDismiss: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf(original?.text.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(original?.type ?: MemoryType.PREFERENCE) }
    var space by rememberSaveable { mutableStateOf(original?.spaceId ?: 0L) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (original == null) "Add a memory" else "Edit memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(MAX_MEMORY_CHARS); problem = null },
                    label = { Text("What to remember") }, isError = problem != null,
                    supportingText = { Text(problem ?: "For example: I keep food under 5,000 a month.") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Type", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MemoryType.values().forEach {
                        FilterChip(selected = type == it, onClick = { type = it }, label = { Text(it.label) })
                    }
                }
                Text("Applies to", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = space == 0L, onClick = { space = 0L }, label = { Text("All Spaces") })
                    spaces.forEach { FilterChip(selected = space == it.id, onClick = { space = it.id }, label = { Text(it.name) }) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { problem = onSave(text, type, space) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
