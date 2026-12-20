@file:OptIn(ExperimentalLayoutApi::class)

package fm.mrc.expensetracker.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import fm.mrc.expensetracker.ExpenseTrackerApp
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.domain.ALL_SPACES
import fm.mrc.expensetracker.widget.ActionsReceiver
import fm.mrc.expensetracker.widget.AnalyticsReceiver
import fm.mrc.expensetracker.widget.CompactReceiver
import fm.mrc.expensetracker.widget.OverviewReceiver
import fm.mrc.expensetracker.widget.WidgetKind
import fm.mrc.expensetracker.widget.WidgetSettings
import kotlinx.coroutines.flow.first

private class Placed(val id: Int, val addedAs: WidgetKind)

private fun placedWidgets(context: Context): List<Placed> {
    val manager = AppWidgetManager.getInstance(context)
    return listOf(
        WidgetKind.OVERVIEW to OverviewReceiver::class.java,
        WidgetKind.COMPACT to CompactReceiver::class.java,
        WidgetKind.GRAPH to AnalyticsReceiver::class.java,
        WidgetKind.ACTIONS to ActionsReceiver::class.java
    ).flatMap { (kind, receiver) ->
        manager.getAppWidgetIds(ComponentName(context, receiver)).map { Placed(it, kind) }
    }
}

/** Every widget on the home screen. Tapping one edits what it shows and for which Space. */
@Composable
fun PlacedWidgets(settings: WidgetSettings, onChanged: () -> Unit) {
    val context = LocalContext.current
    var widgets by remember { mutableStateOf(placedWidgets(context)) }
    var open by rememberSaveable { mutableIntStateOf(0) }
    // Choices live in preferences, so count changes to draw them again.
    var version by remember { mutableIntStateOf(0) }
    val spaces by produceState(emptyList<Space>()) {
        value = (context.applicationContext as ExpenseTrackerApp).database.transactionDao().getSpaces().first()
    }
    // A widget may have been added or removed while the app was in the background.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) widgets = placedWidgets(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    fun change(apply: () -> Unit) {
        apply()
        version++
        onChanged()
    }

    SectionCard("Your widgets") {
        if (widgets.isEmpty()) {
            Text("No widgets on your home screen yet. Add one below.", style = MaterialTheme.typography.bodyMedium)
            return@SectionCard
        }
        widgets.forEachIndexed { index, widget ->
            @Suppress("UNUSED_EXPRESSION") version
            val kind = settings.kind(widget.id) ?: widget.addedAs
            val space = settings.spaceFor(widget.id)
            val follows = space != ALL_SPACES && spaces.none { it.id == space }
            val spaceName = when {
                follows -> "Switches with the app"
                space == ALL_SPACES -> "All Spaces"
                else -> spaces.first { it.id == space }.name
            }
            if (index > 0) HorizontalDivider()
            Column(
                Modifier.fillMaxWidth().clickable { open = if (open == widget.id) 0 else widget.id }
                    .padding(vertical = 10.dp)
            ) {
                Text("Widget ${index + 1}: ${kind.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    if (open == widget.id) spaceName else "$spaceName. Tap to edit",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (open != widget.id) return@forEachIndexed
            Text("Shows", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WidgetKind.values().forEach { option ->
                    FilterChip(
                        selected = kind == option,
                        onClick = { change { settings.setKind(widget.id, option) } },
                        label = { Text(option.title) }
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Switch with the app", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Shows whichever Space is open in the app. Turn off to keep one Space here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = follows,
                    onCheckedChange = { on ->
                        // Turning it off starts from the Space open now.
                        val current = context.getSharedPreferences("settings", Context.MODE_PRIVATE).getLong("space", 1L)
                        change { settings.setSpace(widget.id, if (on) WidgetSettings.FOLLOW_APP else current) }
                    }
                )
            }
            if (!follows) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = space == ALL_SPACES,
                    onClick = { change { settings.setSpace(widget.id, ALL_SPACES) } },
                    label = { Text("All Spaces") }
                )
                spaces.forEach { s ->
                    FilterChip(
                        selected = space == s.id,
                        onClick = { change { settings.setSpace(widget.id, s.id) } },
                        label = { Text(s.name) }
                    )
                }
            }
            Text(
                "If the content looks cut off, resize the widget on your home screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
