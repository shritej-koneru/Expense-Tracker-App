package fm.mrc.expensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.localDateTime
import fm.mrc.expensetracker.viewmodel.ChatMessage
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun ChatScreen(
    ready: Boolean,
    providerName: String?,
    messages: List<ChatMessage>,
    sending: Boolean,
    onSend: (String) -> Unit,
    onUndo: (Long) -> Unit,
    onClear: () -> Unit,
    onOpenEntry: (Transaction) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!ready) {
        Column(
            modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Record by chatting", style = MaterialTheme.typography.titleLarge)
            Text("Describe what happened and the assistant adds the entries. It needs an AI key.")
            Button(onClick = onOpenSettings) { Text("Open Settings") }
        }
        return
    }

    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size)
    }

    Column(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "intro") {
                Text(
                    "Say what happened, for example: \"Paid 250 for lunch and 1,200 for the " +
                        "electricity bill yesterday\". Entries are saved straight away and can " +
                        "be undone. What you type is sent to ${providerName ?: "your provider"}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (messages.isNotEmpty()) {
                    TextButton(onClick = onClear, enabled = !sending) { Text("Clear chat") }
                }
            }
            items(messages, key = { it.id }) { Bubble(it, onUndo, onOpenEntry) }
        }
        if (sending) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(Modifier.size(20.dp))
                Text("Thinking…", Modifier.padding(start = 8.dp))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(1000) },
                placeholder = { Text("What happened?") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 4,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    onSend(draft)
                    draft = ""
                },
                enabled = draft.isNotBlank() && !sending
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
            }
        }
    }
}

@Composable
private fun Bubble(message: ChatMessage, onUndo: (Long) -> Unit, onOpen: (Transaction) -> Unit) {
    val color = when {
        message.fromUser -> MaterialTheme.colorScheme.primaryContainer
        message.isError -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = color),
            modifier = Modifier.fillMaxWidth(0.9f)
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(message.text)
                // This list comes from the app, so it shows what was really saved.
                if (message.saved.isNotEmpty()) {
                    Text(
                        if (message.undone) "Removed:" else "Saved ${message.saved.size}:",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    message.saved.forEach { entry ->
                        val date = entry.localDateTime()
                            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                        Text(
                            (if (entry.isIncome) "+" else "−") + formatMoney(entry.amountMinor) +
                                " · ${entry.category} · $date" +
                                if (entry.description.isBlank()) "" else " · ${entry.description}"
                        )
                        if (!message.undone) {
                            TextButton(onClick = { onOpen(entry) }) { Text("Edit") }
                        }
                    }
                    if (!message.undone) {
                        TextButton(onClick = { onUndo(message.id) }) { Text("Undo all") }
                    }
                }
            }
        }
    }
}
