package fm.mrc.expensetracker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Face
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.localDateTime
import fm.mrc.expensetracker.viewmodel.ChatMessage
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Memory, private chat and ask-before-cloud controls for the chat. */
class ChatExtras(
    val privateChat: Boolean,
    val onPrivate: (Boolean) -> Unit,
    val onAcceptMemory: (Long) -> Unit,
    val onDismissMemory: (Long) -> Unit,
    val onSendCloud: (Long) -> Unit,
    val onKeepLocal: (Long) -> Unit,
    val onOpenMemory: () -> Unit,
    val onOpenHistory: () -> Unit
)

@Composable
fun ChatScreen(
    ready: Boolean,
    providerName: String?,
    messages: List<ChatMessage>,
    sending: Boolean,
    onSend: (String) -> Unit,
    onUndo: (Long) -> Unit,
    onConfirm: (Long, Int) -> Unit,
    onDismiss: (Long, Int) -> Unit,
    spaces: List<fm.mrc.expensetracker.data.Space>,
    onToggleDraft: (Long, Int) -> Unit,
    onEditDraft: (Long, fm.mrc.expensetracker.ai.Draft) -> Unit,
    onConfirmDrafts: (Long) -> Unit,
    onDiscardDrafts: (Long) -> Unit,
    onClear: () -> Unit,
    extras: ChatExtras,
    onOpenEntry: (Transaction) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tapHaptic = rememberTapHaptic()

    if (!ready) {
        Box(
            modifier = modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Face,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Text(
                        "Record by chatting",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "Describe what happened and the assistant adds the entries. Connect an AI key in Settings to get started.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    val interaction = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            tapHaptic()
                            onOpenSettings()
                        },
                        modifier = Modifier.pressScale(interaction),
                        shape = RoundedCornerShape(14.dp),
                        interactionSource = interaction
                    ) { Text("Open Settings") }
                }
            }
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "intro") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "Say what happened, for example: \"Paid 250 for lunch and 1,200 for the " +
                                "electricity bill yesterday\". Entries are shown for you to review and edit before they are saved, and a saved batch can " +
                                "be undone. Ask about your balance, budgets, goals or a purchase and the app works it out " +
                                "on your phone; changes it suggests need your Confirm. What you type is sent to ${providerName ?: "your provider"}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Private chat", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (extras.privateChat) "Memory is not used or saved, and this chat is not kept. Switching starts a fresh chat."
                                    else "Relevant saved memories are sent with your question. Switching starts a fresh chat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = extras.privateChat, onCheckedChange = { tapHaptic(); extras.onPrivate(it) }, enabled = !sending)
                        }
                        Row {
                            TextButton(onClick = { tapHaptic(); extras.onOpenHistory() }) { Text("History") }
                            TextButton(onClick = { tapHaptic(); extras.onOpenMemory() }) { Text("Memory") }
                        }
                        if (messages.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    tapHaptic()
                                    onClear()
                                },
                                enabled = !sending
                            ) { Text("New chat") }
                        }
                    }
                }
            }
            items(messages, key = { it.id }) {
                Bubble(
                    message = it,
                    onUndo = onUndo,
                    onConfirm = onConfirm,
                    onDismiss = onDismiss,
                    spaces = spaces,
                    onToggleDraft = onToggleDraft,
                    onEditDraft = onEditDraft,
                    onConfirmDrafts = onConfirmDrafts,
                    onDiscardDrafts = onDiscardDrafts,
                    onOpen = onOpenEntry,
                    extras = extras
                )
            }
        }
        AnimatedVisibility(visible = sending, enter = fadeIn(), exit = fadeOut()) {
            ThinkingIndicator()
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, bottom = 10.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(1000) },
                placeholder = { Text("What happened?") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 4,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f)
            )
            val sendInteraction = remember { MutableInteractionSource() }
            FilledIconButton(
                onClick = {
                    tapHaptic()
                    onSend(draft)
                    draft = ""
                },
                enabled = draft.isNotBlank() && !sending,
                modifier = Modifier
                    .size(48.dp)
                    .pressScale(sendInteraction, pressedScale = 0.90f),
                interactionSource = sendInteraction
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
            }
        }
    }
}

@Composable
private fun ThinkingIndicator() {
    val infinite = rememberInfiniteTransition(label = "thinkingDots")
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(3) { idx ->
            val alpha by infinite.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(500, delayMillis = idx * 140),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot$idx"
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer { this.alpha = alpha }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        Text(
            "Thinking…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

@Composable
private fun Bubble(
    message: ChatMessage,
    onUndo: (Long) -> Unit,
    onConfirm: (Long, Int) -> Unit,
    onDismiss: (Long, Int) -> Unit,
    spaces: List<fm.mrc.expensetracker.data.Space>,
    onToggleDraft: (Long, Int) -> Unit,
    onEditDraft: (Long, fm.mrc.expensetracker.ai.Draft) -> Unit,
    onConfirmDrafts: (Long) -> Unit,
    onDiscardDrafts: (Long) -> Unit,
    onOpen: (Transaction) -> Unit,
    extras: ChatExtras,
    modifier: Modifier = Modifier
) {
    val color = when {
        message.fromUser -> MaterialTheme.colorScheme.primaryContainer
        message.isError -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val shape = if (message.fromUser) {
        RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
    } else {
        RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    }
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = color),
            shape = shape,
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(message.text, style = MaterialTheme.typography.bodyMedium)
                DraftPreview(
                    message, spaces,
                    onToggle = { onToggleDraft(message.id, it) },
                    onEdit = { onEditDraft(message.id, it) },
                    onConfirm = { onConfirmDrafts(message.id) },
                    onDiscard = { onDiscardDrafts(message.id) }
                )
                message.actions.forEachIndexed { index, action ->
                    val state = message.resolved[index]
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(action.summary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            when {
                                state == null -> Row {
                                    TextButton(onClick = { onConfirm(message.id, index) }) { Text("Confirm") }
                                    TextButton(onClick = { onDismiss(message.id, index) }) { Text("Dismiss") }
                                }
                                else -> Text(
                                    state.replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                message.memory?.let { suggestion ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Remember this?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(suggestion.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                suggestion.type.label + (suggestion.spaceName?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (message.memoryDone == null) Row {
                                TextButton(onClick = { extras.onAcceptMemory(message.id) }) { Text("Save") }
                                TextButton(onClick = { extras.onDismissMemory(message.id) }) { Text("Dismiss") }
                            } else Text(message.memoryDone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                message.cloudAsk?.let {
                    if (message.cloudDone == null) Row {
                        TextButton(onClick = { extras.onSendCloud(message.id) }) { Text("Send to AI") }
                        TextButton(onClick = { extras.onKeepLocal(message.id) }) { Text("Do not send") }
                    } else Text(message.cloudDone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // This list comes from the app, so it shows what was really saved.
                if (message.saved.isNotEmpty()) {
                    Text(
                        if (message.undone) "Removed:" else "Saved ${message.saved.size}:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    message.saved.forEach { entry ->
                        val date = entry.localDateTime()
                            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                        Text(
                            (if (entry.isIncome) "+" else "−") + formatMoney(entry.amountMinor) +
                                " · ${entry.category} · $date" +
                                if (entry.description.isBlank()) "" else " · ${entry.description}",
                            style = MaterialTheme.typography.bodySmall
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
