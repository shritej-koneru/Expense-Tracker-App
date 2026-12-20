package fm.mrc.expensetracker.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.ai.Insight
import fm.mrc.expensetracker.ai.InsightTarget
import fm.mrc.expensetracker.ai.Severity

/** One observation with the actions that make sense for it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightCard(
    insight: Insight,
    onOpen: (InsightTarget) -> Unit,
    onAsk: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onSnooze: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val color = when (insight.severity) {
        Severity.ALERT -> MaterialTheme.colorScheme.errorContainer
        Severity.WATCH -> MaterialTheme.colorScheme.tertiaryContainer
        Severity.GOOD -> MaterialTheme.colorScheme.primaryContainer
        Severity.INFO -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Card(colors = CardDefaults.cardColors(containerColor = color), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(insight.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(insight.body, style = MaterialTheme.typography.bodyMedium)
            // Wraps whole buttons when the card is narrow, such as beside the side rail.
            FlowRow {
                if (insight.target != InsightTarget.NONE) {
                    TextButton(onClick = { onOpen(insight.target) }) {
                        Text(if (insight.target == InsightTarget.BUDGETS) "Open budgets" else "Open tools")
                    }
                }
                TextButton(onClick = { onAsk(insight.ask) }) { Text("Ask AI") }
                var more by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { more = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Snooze or dismiss")
                    }
                    DropdownMenu(
                        expanded = more,
                        onDismissRequest = { more = false },
                        // Gradient looks make the surface see-through, so the menu needs its own fill.
                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        DropdownMenuItem(text = { Text("Snooze") }, onClick = { more = false; onSnooze(insight.key) })
                        DropdownMenuItem(text = { Text("Dismiss") }, onClick = { more = false; onDismiss(insight.key) })
                    }
                }
            }
        }
    }
}

/** The Insights tab list. Empty when there is nothing worth saying. */
@Composable
fun InsightsSection(
    insights: List<Insight>,
    onOpen: (InsightTarget) -> Unit,
    onAsk: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onSnooze: (String) -> Unit
) {
    SectionCard("Smart insights") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (insights.isEmpty()) {
                Text(
                    "Nothing needs your attention right now. These are worked out on your phone from " +
                        "your own records, and appear as budgets, goals and payments need a look.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            insights.forEach { InsightCard(it, onOpen, onAsk, onDismiss, onSnooze) }
        }
    }
}
