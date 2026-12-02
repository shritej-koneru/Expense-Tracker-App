@file:OptIn(ExperimentalLayoutApi::class)

package fm.mrc.expensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.ExpenseTrackerApp
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.domain.ALL_SPACES
import fm.mrc.expensetracker.widget.WidgetSettings
import fm.mrc.expensetracker.widget.refreshWidgets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

/** Privacy choices for the home screen widgets. Changes redraw the widgets at once. */
@Composable
fun WidgetSettingsCard() {
    val context = LocalContext.current
    val settings = remember { WidgetSettings(context) }
    val scope = rememberCoroutineScope()
    var hideBalance by remember { mutableStateOf(settings.hideBalance) }
    var hideFlows by remember { mutableStateOf(settings.hideFlows) }
    var requireAuth by remember { mutableStateOf(settings.requireAuth) }
    var space by remember { mutableStateOf(settings.space) }
    val spaces by produceState(emptyList<Space>()) {
        value = (context.applicationContext as ExpenseTrackerApp).database.transactionDao().getSpaces().first()
    }

    fun changed(apply: () -> Unit) {
        apply()
        scope.launch { refreshWidgets(context.applicationContext) }
    }

    @Composable
    fun Toggle(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }

    SectionCard("Home screen widgets") {
        Text(
            "Long-press your home screen, choose Widgets, then Expense Tracker. Long-press the app icon for quick actions, or add the Quick Settings tile.",
            style = MaterialTheme.typography.bodySmall
        )
        Toggle("Hide balance", "Masks the balance and safe-to-spend amount.", hideBalance) {
            changed { hideBalance = it; settings.hideBalance = it }
        }
        Toggle("Hide income and spending", "Masks this month's income and spending.", hideFlows) {
            changed { hideFlows = it; settings.hideFlows = it }
        }
        Toggle("Ask for screen lock", "Amounts stay masked until you tap the widget and unlock. They hide again after 30 seconds.", requireAuth) {
            changed { requireAuth = it; settings.requireAuth = it; settings.revealUntil = 0 }
        }
        Text("Add to home screen", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "Overview" to fm.mrc.expensetracker.widget.OverviewReceiver::class.java,
                "Compact" to fm.mrc.expensetracker.widget.CompactReceiver::class.java,
                "Spending graph" to fm.mrc.expensetracker.widget.AnalyticsReceiver::class.java,
                "Quick actions" to fm.mrc.expensetracker.widget.ActionsReceiver::class.java
            ).forEach { (name, receiver) ->
                androidx.compose.material3.OutlinedButton(onClick = {
                    val manager = android.appwidget.AppWidgetManager.getInstance(context)
                    // Not every launcher can pin; the widget picker always works.
                    if (manager.isRequestPinAppWidgetSupported) {
                        manager.requestPinAppWidget(android.content.ComponentName(context, receiver), null, null)
                    } else {
                        android.widget.Toast.makeText(context, "Add it from your launcher's widget picker", android.widget.Toast.LENGTH_LONG).show()
                    }
                }) { Text(name) }
            }
        }
        Text("Space shown", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = space == WidgetSettings.FOLLOW_APP,
                onClick = { changed { space = WidgetSettings.FOLLOW_APP; settings.space = space } },
                label = { Text("Same as app") }
            )
            if (spaces.size > 1) FilterChip(
                selected = space == ALL_SPACES,
                onClick = { changed { space = ALL_SPACES; settings.space = space } },
                label = { Text("All Spaces") }
            )
            spaces.forEach { s ->
                FilterChip(
                    selected = space == s.id,
                    onClick = { changed { space = s.id; settings.space = space } },
                    label = { Text(s.name) }
                )
            }
        }
    }
}
