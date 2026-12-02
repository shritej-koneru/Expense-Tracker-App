@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.ai.AiProvider
import fm.mrc.expensetracker.domain.Customization
import fm.mrc.expensetracker.domain.StyledComponent
import fm.mrc.expensetracker.viewmodel.AiState
import fm.mrc.expensetracker.viewmodel.ProviderState

@Composable
fun SettingsScreen(
    state: AiState,
    onConnect: (AiProvider, String) -> Unit,
    onChooseModel: (AiProvider, String) -> Unit,
    onRemove: (AiProvider) -> Unit,
    onActivate: (AiProvider) -> Unit,
    onAutoCategorise: (Boolean) -> Unit,
    onMode: (fm.mrc.expensetracker.ai.ProcessingMode) -> Unit,
    onAskBeforeCloud: (Boolean) -> Unit,
    memoryCount: Int,
    onOpenMemory: () -> Unit,
    swipeActionsEnabled: Boolean,
    onSwipeActionsChange: (Boolean) -> Unit,
    onRevisitTutorial: () -> Unit,
    customization: Customization,
    onCustomizationChange: (Customization) -> Unit,
    onPickBackground: (StyledComponent, Uri, () -> Unit) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    // null is the Settings home; otherwise the name of the category page that is open.
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val back = { if (page != null) page = null else onClose() }
    BackHandler(onBack = back)
    fun on(p: SettingsPage) = page == p.name
    // One provider is open at a time. NVIDIA comes first and starts open.
    var open by rememberSaveable { mutableStateOf<String?>(AiProvider.NVIDIA.name) }
    val tapHaptic = rememberTapHaptic()

    // A large title that collapses as the list scrolls, like the system Settings app.
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.imePadding().nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                scrollBehavior = scroll,
                title = { Text(page?.let { SettingsPage.valueOf(it).title } ?: "Settings") },
                navigationIcon = {
                    IconButton(onClick = {
                        tapHaptic()
                        back()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (page == null) SettingsHome(
                query = query,
                onQuery = { query = it },
                onOpen = { query = ""; page = it.name }
            )
            if (on(SettingsPage.GENERAL)) SectionCard("App tutorial") {
                Text(
                    "Need a refresher on permissions or how features work? Revisit the interactive walkthrough anytime.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.size(10.dp))
                val tutorialInteraction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = {
                        tapHaptic()
                        onRevisitTutorial()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale(tutorialInteraction),
                    shape = RoundedCornerShape(14.dp),
                    interactionSource = tutorialInteraction
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Revisit tutorial", fontWeight = FontWeight.SemiBold)
                }
            }
            if (on(SettingsPage.GENERAL)) SectionCard("Gesture micro-actions") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            "Swipe transactions to copy or delete",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Swipe right on an entry to copy it as new, or swipe left to delete. Deleting asks first and can be undone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = swipeActionsEnabled,
                        onCheckedChange = {
                            tapHaptic()
                            onSwipeActionsChange(it)
                        }
                    )
                }
            }
            if (on(SettingsPage.WIDGETS)) WidgetSettingsCard()
            if (on(SettingsPage.APPEARANCE)) ThemeCustomizationCard(
                theme = customization.theme,
                onChange = { onCustomizationChange(customization.copy(theme = it)) },
                onPickImage = { component, uri ->
                    onPickBackground(component, uri) {
                        Toast.makeText(context, "Could not use that image.", Toast.LENGTH_LONG).show()
                    }
                }
            )
            if (on(SettingsPage.APPEARANCE)) LayoutCustomizationCard(customization.layout) {
                onCustomizationChange(customization.copy(layout = it))
            }
            if (on(SettingsPage.AI_PRIVACY)) SectionCard("What AI sends") {
                Text(
                    "AI is off until you add a key. Your key and the text below go straight to " +
                        "the provider you choose, under its terms, and it may charge you.\n" +
                        "• Chat: what you type, plus entries saved earlier in that chat. When you ask " +
                        "about your money, the app also sends the figures the question needs: totals, " +
                        "categories, and the names of your goals, projects and Spaces. Never notes, " +
                        "client names or the people behind loans. Changes it suggests happen only " +
                        "after you tap Confirm.\n" +
                        "• Auto-categorise: the note and amount you are entering.\n" +
                        "• AI tips: monthly totals, category totals, budgets and amounts owed. " +
                        "No notes or client names.\n" +
                        "• Explain buttons: the suggestion, your saving style and the categories you chose to " +
                        "protect or reduce.\n" +
                        "• Memory: only the saved memories that match your question, and never in a private chat.\n" +
                        "• Short entries like \"Lunch 80, bus 30\" and simple questions like \"How much did I spend today?\" " +
                        "are handled on this phone and send nothing, unless you pick Cloud preferred.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (on(SettingsPage.AI_PRIVACY)) SectionCard("AI processing") {
                fm.mrc.expensetracker.ai.ProcessingMode.values().forEach { mode ->
                    Row(
                        Modifier.fillMaxWidth().clickable { tapHaptic(); onMode(mode) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = state.mode == mode, onClick = { tapHaptic(); onMode(mode) })
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(mode.label + if (mode == fm.mrc.expensetracker.ai.ProcessingMode.HYBRID) " (recommended)" else "", style = MaterialTheme.typography.titleSmall)
                            Text(mode.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (state.mode == fm.mrc.expensetracker.ai.ProcessingMode.HYBRID) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Ask before sending a request to the cloud",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        Switch(checked = state.askBeforeCloud, onCheckedChange = { tapHaptic(); onAskBeforeCloud(it) })
                    }
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    "Handled on this phone: ${state.localRequests}. Sent to your AI provider: ${state.cloudRequests}.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (on(SettingsPage.AI_PRIVACY)) SectionCard("Memory") {
                Text(
                    "$memoryCount saved. Preferences you ask the assistant to remember, kept on this phone and left out of backups.",
                    style = MaterialTheme.typography.bodyMedium
                )
                TextButton(onClick = { tapHaptic(); onOpenMemory() }) { Text("Manage memory") }
            }
            if (on(SettingsPage.AI_PRIVACY)) SectionCard("Auto-categorise") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Use AI to suggest a category from your note. Notes you have used " +
                            "before are matched on this phone without AI.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Switch(
                        checked = state.autoCategorise,
                        onCheckedChange = {
                            tapHaptic()
                            onAutoCategorise(it)
                        }
                    )
                }
            }
            if (on(SettingsPage.AI_PROVIDERS)) AiProvider.values().forEach { provider ->
                ProviderCard(
                    provider = provider,
                    state = state.providers[provider] ?: ProviderState(),
                    active = state.active == provider,
                    expanded = open == provider.name,
                    onToggle = {
                        tapHaptic()
                        open = if (open == provider.name) null else provider.name
                    },
                    onConnect = { onConnect(provider, it) },
                    onChooseModel = { onChooseModel(provider, it) },
                    onRemove = { onRemove(provider) },
                    onActivate = { onActivate(provider) }
                )
            }
        }
    }
}

@Composable
private fun ProviderCard(
    provider: AiProvider,
    state: ProviderState,
    active: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onConnect: (String) -> Unit,
    onChooseModel: (String) -> Unit,
    onRemove: () -> Unit,
    onActivate: () -> Unit
) {
    // Deliberately not saveable: a typed key must not be written into saved screen state.
    var key by remember { mutableStateOf("") }
    var choosing by remember { mutableStateOf(false) }
    val tapHaptic = rememberTapHaptic()
    // Clear the box once the key has been accepted and stored.
    LaunchedEffect(state.connected, state.testing) {
        if (state.connected && !state.testing && !state.failed) key = ""
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Column(Modifier.fillMaxWidth().clickable(onClick = onToggle)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        provider.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (active) {
                        StatusPill(
                            text = "Active",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Text(
                    when {
                        !state.connected -> "Not set up. Tap to " + if (expanded) "close" else "add a key"
                        active -> "In use · ${state.model}"
                        else -> "Key saved · ${state.model}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!expanded) return@Column

            if (state.connected && !active) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clickable {
                            tapHaptic()
                            onActivate()
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = false, onClick = {
                        tapHaptic()
                        onActivate()
                    })
                    Text("Use this provider")
                }
            }
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text(if (state.connected) "Replace API key" else "API key") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password, autoCorrect = false
                ),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                val saveInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        tapHaptic()
                        onConnect(key)
                    },
                    enabled = key.isNotBlank() && !state.testing,
                    modifier = Modifier.pressScale(saveInteraction),
                    shape = RoundedCornerShape(12.dp),
                    interactionSource = saveInteraction
                ) { Text("Save and test") }
                if (state.testing) {
                    CircularProgressIndicator(Modifier.padding(start = 12.dp).size(24.dp))
                    Text("Testing…", Modifier.padding(start = 8.dp))
                }
            }
            state.message?.let {
                Text(
                    it,
                    color = if (state.failed) expenseColor() else incomeColor(),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (state.connected) {
                Row(modifier = Modifier.padding(top = 4.dp)) {
                    TextButton(
                        onClick = {
                            tapHaptic()
                            choosing = true
                        },
                        enabled = !state.testing && state.models.isNotEmpty()
                    ) { Text("Change model") }
                    TextButton(
                        onClick = {
                            tapHaptic()
                            onRemove()
                        },
                        enabled = !state.testing
                    ) { Text("Remove key") }
                }
            }
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Choose a model") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "The model is tested before it is used. Prices differ between models.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    state.models.forEach { model ->
                        TextButton(onClick = {
                            choosing = false
                            onChooseModel(model)
                        }) { Text(model) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text("Cancel") } }
        )
    }
}

/** Search pill, then either the matching settings or the list of categories. */
@Composable
private fun SettingsHome(query: String, onQuery: (String) -> Unit, onOpen: (SettingsPage) -> Unit) {
    val tapHaptic = rememberTapHaptic()
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        placeholder = { Text("Search settings") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        singleLine = true,
        shape = CircleShape,
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth()
    )
    val hits = searchSettings(query)
    if (query.isNotBlank() && hits.isEmpty()) {
        Text(
            "No setting matches \"${query.trim()}\".",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
    // Rows share one rounded block with small gaps: big outer corners, tighter inner ones.
    val rows: List<Triple<String, String, SettingsPage>> =
        if (query.isBlank()) SettingsPage.values().map { Triple(it.title, it.blurb, it) }
        else hits.map { Triple(it.title, "In ${it.page.title}", it.page) }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { i, (title, subtitle, target) ->
            val big = 28.dp
            val small = 6.dp
            val shape = RoundedCornerShape(
                topStart = if (i == 0) big else small, topEnd = if (i == 0) big else small,
                bottomStart = if (i == rows.lastIndex) big else small, bottomEnd = if (i == rows.lastIndex) big else small
            )
            NavRow(title, subtitle, iconFor(target), shape) { tapHaptic(); onOpen(target) }
        }
    }
}

private fun iconFor(page: SettingsPage): ImageVector = when (page) {
    SettingsPage.APPEARANCE -> Icons.Default.Create
    SettingsPage.AI_PRIVACY -> Icons.Default.Lock
    SettingsPage.AI_PROVIDERS -> Icons.Default.Build
    SettingsPage.WIDGETS -> Icons.Default.Home
    SettingsPage.GENERAL -> Icons.Default.Settings
}

@Composable
private fun NavRow(title: String, subtitle: String, icon: ImageVector, shape: RoundedCornerShape, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
