package fm.mrc.expensetracker.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** A calendar of months: step through the years, then tap a month. */
@Composable
fun MonthPickerDialog(selected: YearMonth, onPick: (YearMonth) -> Unit, onDismiss: () -> Unit) {
    var year by rememberSaveable { mutableIntStateOf(selected.year) }
    val tapHaptic = rememberTapHaptic()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a month") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        tapHaptic()
                        year--
                    }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous year")
                    }
                    AnimatedContent(
                        targetState = year,
                        transitionSpec = {
                            val forward = targetState > initialState
                            val enter = slideInHorizontally(tween(200)) { if (forward) it / 3 else -it / 3 } +
                                fadeIn(tween(200))
                            val exit = slideOutHorizontally(tween(160)) { if (forward) -it / 3 else it / 3 } +
                                fadeOut(tween(160))
                            enter togetherWith exit
                        },
                        label = "pickerYear"
                    ) { targetYear ->
                        Text(
                            "$targetYear",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = {
                        tapHaptic()
                        year++
                    }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next year")
                    }
                }
                Month.values().toList().chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { month ->
                            val value = YearMonth.of(year, month)
                            val name = month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                            val full = month.getDisplayName(TextStyle.FULL, Locale.getDefault())
                            val interaction = remember { MutableInteractionSource() }
                            val button = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(interaction, pressedScale = 0.93f)
                                .semantics { contentDescription = "$full $year" }
                            if (value == selected) {
                                Button(
                                    onClick = {
                                        tapHaptic()
                                        onPick(value)
                                    },
                                    modifier = button,
                                    interactionSource = interaction,
                                    contentPadding = PaddingValues(0.dp)
                                ) { Text(name) }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        tapHaptic()
                                        onPick(value)
                                    },
                                    modifier = button,
                                    interactionSource = interaction,
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    // This month is marked in bold when it is not the chosen one.
                                    Text(
                                        name,
                                        fontWeight = if (value == YearMonth.now()) FontWeight.ExtraBold
                                        else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                tapHaptic()
                onPick(YearMonth.now())
            }) { Text("This month") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
