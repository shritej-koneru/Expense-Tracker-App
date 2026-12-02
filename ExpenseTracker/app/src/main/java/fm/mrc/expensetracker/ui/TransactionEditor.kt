@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker.ui

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import fm.mrc.expensetracker.data.Space
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.INCOME_CATEGORIES
import fm.mrc.expensetracker.domain.amountToInput
import fm.mrc.expensetracker.domain.calculateAmount
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.isCalculation
import fm.mrc.expensetracker.domain.toEpochSecond
import fm.mrc.expensetracker.domain.withPickedDate
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A category picked for the user, and where it came from. */
data class Suggestion(val category: String, val reason: String)

/**
 * Full screen form for a new transaction ([original] is null) or an existing one. A new one
 * can start as a copy of [template], dated now.
 */
@Composable
fun TransactionEditor(
    original: Transaction?,
    template: Transaction?,
    suggest: suspend (note: String, isIncome: Boolean, amount: Long?) -> Suggestion?,
    onCopy: (Transaction) -> Unit,
    onSave: (Transaction) -> Unit,
    onDelete: (Transaction) -> Unit,
    onClose: () -> Unit,
    spaces: List<Space> = emptyList(),
    defaultSpace: Long = 1L,
    /** True in All Spaces, where the record needs a Space picked. */
    chooseSpace: Boolean = false,
    /** For a new entry opened from a shortcut: start on Income. */
    startIncome: Boolean = false,
    /** Every project, so a payment or cost can be labelled with one. Empty hides the choice. */
    projects: List<fm.mrc.expensetracker.data.Project> = emptyList()
) {
    val start = original ?: template
    var spaceId by rememberSaveable { mutableStateOf(original?.spaceId ?: defaultSpace) }
    var projectId by rememberSaveable { mutableStateOf((original ?: template)?.projectId ?: 0L) }
    // Saveable state survives rotation and the app being closed in the background.
    var isIncome by rememberSaveable { mutableStateOf(start?.isIncome ?: startIncome) }
    // The cursor is kept with the text, so an operator button can move it past the symbol.
    var amountField by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val initial = start?.let { amountToInput(it.amountMinor) } ?: ""
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    var category by rememberSaveable { mutableStateOf(start?.category ?: "") }
    var note by rememberSaveable { mutableStateOf(start?.description ?: "") }
    var epochSecond by rememberSaveable {
        mutableStateOf(original?.date ?: Instant.now().epochSecond)
    }
    // A category the user chose, or one that came with the entry, is never replaced.
    var pickedByHand by rememberSaveable { mutableStateOf(start != null) }
    var suggestion by rememberSaveable { mutableStateOf<String?>(null) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    var savingConfirmed by rememberSaveable { mutableStateOf(false) }

    val zone = ZoneId.systemDefault()
    val dateTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(epochSecond), zone)
    val amountText = amountField.text
    val amount = calculateAmount(amountText)

    // The entry is already saved by now, so leaving or rotating early loses nothing.
    LaunchedEffect(savingConfirmed) {
        if (savingConfirmed) {
            delay(320)
            onClose()
        }
    }
    val amountInvalid = amountText.isNotBlank() && amount == null
    val standard = if (isIncome) INCOME_CATEGORIES else EXPENSE_CATEGORIES
    // Keep a category from older data selectable while editing it.
    val categories = standard + listOfNotNull(
        start?.takeIf { it.isIncome == isIncome && it.category !in standard }?.category
    )

    val amountFocus = remember { FocusRequester() }
    val tapHaptic = rememberTapHaptic()
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) { if (start == null) amountFocus.requestFocus() }
    BackHandler(onBack = onClose)

    // Restarts on each change, so only a note left alone for a moment is looked up.
    LaunchedEffect(note, isIncome, pickedByHand) {
        if (pickedByHand) return@LaunchedEffect
        // Drop an earlier suggestion: it belonged to the old note.
        if (suggestion != null) {
            category = ""
            suggestion = null
        }
        if (note.trim().length < 3) return@LaunchedEffect
        delay(900)
        suggest(note.trim(), isIncome, calculateAmount(amountField.text))?.let {
            if (!pickedByHand) {
                category = it.category
                suggestion = it.reason
            }
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(if (original == null) "Add transaction" else "Edit transaction") },
                navigationIcon = {
                    IconButton(onClick = {
                        tapHaptic()
                        onClose()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (original != null) {
                        TextButton(onClick = {
                            tapHaptic()
                            onCopy(original)
                        }) { Text("Copy as new") }
                        IconButton(onClick = {
                            tapHaptic()
                            onDelete(original)
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                }
            )
        },
        bottomBar = {
            val saveInteraction = remember { MutableInteractionSource() }
            val btnColor by animateColorAsState(
                targetValue = if (savingConfirmed) incomeColor() else MaterialTheme.colorScheme.primary,
                animationSpec = tween(200),
                label = "saveBtnColor"
            )
            Button(
                onClick = {
                    if (amount != null && !savingConfirmed) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        savingConfirmed = true
                        onSave(
                            Transaction(
                                id = original?.id ?: 0,
                                description = note.trim(),
                                amountMinor = amount,
                                isIncome = isIncome,
                                category = category,
                                date = epochSecond,
                                spaceId = spaceId,
                                projectId = projectId
                            )
                        )
                    }
                },
                enabled = amount != null && category.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = btnColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(52.dp)
                    .pressScale(saveInteraction),
                shape = RoundedCornerShape(16.dp),
                interactionSource = saveInteraction
            ) {
                AnimatedContent(
                    targetState = savingConfirmed,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "saveBtnContent"
                ) { confirmed ->
                    if (confirmed) {
                        Row {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Saved!",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            "Save",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (chooseSpace && original == null && spaces.size > 1) {
                SpaceChips(spaces, spaceId) { spaceId = it }
            }
            TypeToggle(isIncome) {
                isIncome = it
                category = ""
            }
            OutlinedTextField(
                value = amountField,
                onValueChange = { amountField = it },
                label = { Text("Amount") },
                isError = amountInvalid,
                supportingText = when {
                    amountInvalid -> {
                        { Text("Enter an amount above zero, such as 1,500 or 120+45") }
                    }
                    amount != null && isCalculation(amountText) -> {
                        { Text("= " + formatMoney(amount), fontWeight = FontWeight.SemiBold) }
                    }
                    else -> null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.headlineMedium,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().focusRequester(amountFocus)
            )
            // The number keyboard has no operator keys, so offer them here.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("+" to "Plus", "−" to "Minus", "×" to "Times", "÷" to "Divide by")
                    .forEach { (symbol, name) ->
                        val opInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = {
                                tapHaptic()
                                val cursor = amountField.selection
                                amountField = TextFieldValue(
                                    amountText.replaceRange(cursor.min, cursor.max, symbol),
                                    TextRange(cursor.min + symbol.length)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            interactionSource = opInteraction,
                            modifier = Modifier
                                .weight(1f)
                                .pressScale(opInteraction, pressedScale = 0.93f)
                                .semantics { contentDescription = name }
                        ) {
                            Text(
                                symbol,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(200) },
                label = { Text("Note, such as \"Auto to office\"") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            CategoryChips(categories, category) {
                category = it
                pickedByHand = true
                suggestion = null
            }
            val choices = projects.filter { it.spaceId == spaceId && (!it.archived || it.id == projectId) }
            if (choices.isNotEmpty()) ProjectChips(choices, projectId) { projectId = it }
            AnimatedVisibility(
                visible = suggestion != null,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut()
            ) {
                suggestion?.let {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                    ) {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        tapHaptic()
                        showDate = true
                    },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(dateTime.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)))
                }
                OutlinedButton(
                    onClick = {
                        tapHaptic()
                        showTime = true
                    },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(dateTime.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)))
                }
            }
        }
    }

    if (showDate) {
        DayPickerDialog(dateTime.toLocalDate(), onDismiss = { showDate = false }) { millis ->
            epochSecond = withPickedDate(dateTime, millis).toEpochSecond(zone)
        }
    }

    if (showTime) {
        val state = rememberTimePickerState(
            initialHour = dateTime.hour,
            initialMinute = dateTime.minute,
            is24Hour = DateFormat.is24HourFormat(LocalContext.current)
        )
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    epochSecond = dateTime.withHour(state.hour).withMinute(state.minute)
                        .toEpochSecond(zone)
                    showTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) }
        )
    }
}
