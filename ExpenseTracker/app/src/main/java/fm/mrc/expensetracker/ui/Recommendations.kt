package fm.mrc.expensetracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.ai.ActiveProgress
import fm.mrc.expensetracker.ai.BudgetRec
import fm.mrc.expensetracker.ai.FeedbackReason
import fm.mrc.expensetracker.ai.RecPrefs
import fm.mrc.expensetracker.ai.Recommendation
import fm.mrc.expensetracker.ai.Recommendations
import fm.mrc.expensetracker.ai.SavingStyle
import fm.mrc.expensetracker.ai.reasonsFor
import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.amountToInput
import fm.mrc.expensetracker.domain.calculateAmount
import fm.mrc.expensetracker.domain.formatMoney

class RecommendationActions(
    val onAccept: (Recommendation) -> Unit,
    val onHide: (String) -> Unit,
    val onFeedback: (Recommendation, FeedbackReason) -> Unit,
    val onHelpful: (Recommendation) -> Unit,
    /** Opens the Copilot with this question. */
    val onExplain: (String) -> Unit,
    val onSetBudget: (String, Long) -> Unit,
    val onStop: (String) -> Unit,
    val onProtect: (Set<String>) -> Unit,
    val onReduce: (Set<String>) -> Unit,
    val onStyle: (SavingStyle) -> Unit
)

/** Suggestions for the Space on screen. Every figure is an estimate worked out on the phone. */
@Composable
fun RecommendationsSection(recs: Recommendations, prefs: RecPrefs, actions: RecommendationActions) {
    var personalizing by remember { mutableStateOf(false) }
    SectionCard("Recommended for you") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!recs.enoughHistory) {
                Text(
                    "Suggestions need at least two finished months of records in this Space. Keep recording and they will appear.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text("Estimated monthly savings opportunity", style = MaterialTheme.typography.bodySmall)
                Text(formatMoney(recs.opportunity), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Estimates from your own history, not guarantees. Accepting a suggestion only tracks it; " +
                        "it never changes a budget or cancels anything.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (recs.suggestions.isEmpty()) {
                    Text("No suggestions right now.", style = MaterialTheme.typography.bodyMedium)
                }
                recs.suggestions.forEach { SuggestionCard(it, actions) }
            }
            OutlinedButton(onClick = { personalizing = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Personalize (${prefs.style.label})")
            }
        }
    }
    if (recs.active.isNotEmpty()) {
        SectionCard("Active improvements") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recs.active.forEach { ActiveCard(it, actions.onStop) }
            }
        }
    }
    if (recs.enoughHistory && recs.budgets.isNotEmpty()) {
        SectionCard("Recommended monthly budgets") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Based on your recent finished months. Set, edit or reject each one.", style = MaterialTheme.typography.bodySmall)
                recs.budgets.forEach { BudgetCard(it, actions) }
            }
        }
    }
    if (personalizing) PersonalizeDialog(prefs, actions) { personalizing = false }
}

@Composable
private fun SuggestionCard(rec: Recommendation, actions: RecommendationActions) {
    var asking by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(rec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(rec.body, style = MaterialTheme.typography.bodyMedium)
            Text("Potential monthly savings ${formatMoney(rec.monthlySavings)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Row {
                TextButton(onClick = { actions.onAccept(rec) }) { Text("Track this") }
                TextButton(onClick = { actions.onExplain(rec.ask) }) { Text("Explain") }
                TextButton(onClick = { actions.onHelpful(rec) }) { Text("Helpful") }
            }
            TextButton(onClick = { asking = true }) { Text("Not interested") }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Why not?") },
            text = {
                Column {
                    reasonsFor(rec).forEach { reason ->
                        TextButton(onClick = { actions.onFeedback(rec, reason); asking = false }, modifier = Modifier.fillMaxWidth()) {
                            Text(reason.label, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ActiveCard(progress: ActiveProgress, onStop: (String) -> Unit) {
    val a = progress.rec
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                if (a.target > 0) "Baseline ${formatMoney(a.baseline)} a month, target ${formatMoney(a.target)}."
                else "About ${formatMoney(a.baseline)} a month, which you decided to review.",
                style = MaterialTheme.typography.bodyMedium
            )
            progress.spentThisMonth?.let {
                Text("This month so far: ${formatMoney(it)}", style = MaterialTheme.typography.bodyMedium)
            }
            if (progress.monthly.isNotEmpty()) {
                ProgressChart(progress)
                val reduction = progress.reduction
                if (reduction != null) {
                    Text(
                        (if (reduction >= 0) "Latest reduction from baseline " else "Latest increase over baseline ") +
                            formatMoney(kotlin.math.abs(reduction)),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium
                    )
                    progress.percent?.let {
                        Text(
                            if (reduction >= 0) "$it% of the reduction target reached" else "Spending is above the baseline",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    Text("Too early to measure. This month is the first.", style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(onClick = { onStop(a.key) }) { Text("Stop tracking") }
        }
    }
}

/** Monthly spending as bars, with dashed lines for the baseline and the target. */
@Composable
private fun ProgressChart(progress: ActiveProgress) {
    val a = progress.rec
    val bar = MaterialTheme.colorScheme.primary
    val baseLine = MaterialTheme.colorScheme.onSurfaceVariant
    val targetLine = MaterialTheme.colorScheme.tertiary
    val top = maxOf(progress.monthly.max(), a.baseline, a.target, 1L).toFloat() * 1.1f
    val description = "Monthly spending: " + progress.labels.zip(progress.monthly).joinToString { (m, v) -> "$m ${formatMoney(v)}" } +
        ". Baseline ${formatMoney(a.baseline)}, target ${formatMoney(a.target)}."
    Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = description }) {
        val slot = size.width / progress.monthly.size
        val width = slot * 0.5f
        progress.monthly.forEachIndexed { i, value ->
            val h = size.height * value / top
            drawRect(
                bar.copy(alpha = if (i == progress.monthly.lastIndex) 0.55f else 1f),
                Offset(slot * i + (slot - width) / 2, size.height - h), Size(width, h)
            )
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
        fun line(value: Long, color: androidx.compose.ui.graphics.Color) {
            val y = size.height - size.height * value / top
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 3f, pathEffect = dash)
        }
        line(a.baseline, baseLine)
        if (a.target > 0) line(a.target, targetLine)
    }
    Row(Modifier.fillMaxWidth()) {
        progress.labels.forEachIndexed { i, label ->
            Text(
                if (i == progress.labels.lastIndex) "$label (so far)" else label,
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f)
            )
        }
    }
    Text("Dashed lines: baseline (grey) and target (colour)", style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun BudgetCard(b: BudgetRec, actions: RecommendationActions) {
    var editing by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(b.category, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("Historical average ${formatMoney(b.average)}", style = MaterialTheme.typography.bodyMedium)
            Text("Recommended budget ${formatMoney(b.recommended)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            b.current?.let { Text("Current budget ${formatMoney(it)}", style = MaterialTheme.typography.bodySmall) }
            Row {
                TextButton(onClick = { actions.onSetBudget(b.category, b.recommended) }) { Text("Set budget") }
                TextButton(onClick = { editing = true }) { Text("Edit") }
                TextButton(onClick = { actions.onHide("budget:${b.category}") }) { Text("Reject") }
            }
            TextButton(onClick = { actions.onExplain(b.ask) }) { Text("Explain") }
        }
    }
    if (editing) {
        var text by remember { mutableStateOf(amountToInput(b.recommended)) }
        val minor = calculateAmount(text)
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("${b.category} budget") },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true, label = { Text("Monthly budget") },
                    isError = minor == null, supportingText = { Text(if (minor != null) formatMoney(minor) else "Enter an amount") }
                )
            },
            confirmButton = {
                TextButton(enabled = minor != null, onClick = { actions.onSetBudget(b.category, minor!!); editing = false }) { Text("Set budget") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PersonalizeDialog(prefs: RecPrefs, actions: RecommendationActions, onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Personalize") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Saving style", style = MaterialTheme.typography.titleSmall)
                SavingStyle.values().forEach { style ->
                    Row(
                        Modifier.fillMaxWidth().selectable(prefs.style == style, role = Role.RadioButton) { actions.onStyle(style) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = prefs.style == style, onClick = null)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(style.label, style = MaterialTheme.typography.bodyMedium)
                            Text(style.blurb, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text("Protect: never suggest cutting", style = MaterialTheme.typography.titleSmall)
                CategoryChips(prefs.protect, actions.onProtect)
                Text("Reduce: happy to cut back", style = MaterialTheme.typography.titleSmall)
                CategoryChips(prefs.reduce, actions.onReduce)
                Text(
                    "Kept on this phone. When you tap Explain, your saving style and these categories are " +
                        "sent to your AI provider with that question.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Done") } }
    )
}

@Composable
private fun CategoryChips(chosen: Set<String>, onChange: (Set<String>) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        EXPENSE_CATEGORIES.filter { it != "Other" }.forEach { cat ->
            FilterChip(
                selected = cat in chosen, label = { Text(cat) },
                onClick = { onChange(if (cat in chosen) chosen - cat else chosen + cat) }
            )
        }
    }
}
