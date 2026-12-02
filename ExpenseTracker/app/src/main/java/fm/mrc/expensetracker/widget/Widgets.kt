package fm.mrc.expensetracker.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import fm.mrc.expensetracker.ExpenseTrackerApp
import fm.mrc.expensetracker.MainActivity
import fm.mrc.expensetracker.QuickEntryActivity
import fm.mrc.expensetracker.domain.WidgetStats
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.widgetStats
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val MASK = "••••"

/** What a widget draws: the numbers, and which of them are masked right now. */
private class Shown(val stats: WidgetStats, val hideBalance: Boolean, val hideFlows: Boolean, val locked: Boolean) {
    fun balance(value: Long) = if (hideBalance) MASK else formatMoney(value)
    fun flow(value: Long) = if (hideFlows) MASK else formatMoney(value)
}

/** Changed on every refresh so a widget that is already showing redraws with fresh numbers. */
private val STAMP = longPreferencesKey("stamp")

/**
 * The numbers to draw. They are read again whenever the stamp changes, because Glance keeps a
 * widget's session alive for a while after a tap and would otherwise redraw the old numbers.
 */
@Composable
private fun rememberShown(context: Context): Shown? {
    val stamp = currentState<Preferences>()[STAMP] ?: 0L
    var shown by remember { mutableStateOf<Shown?>(null) }
    LaunchedEffect(stamp) { shown = load(context) }
    return shown
}

private suspend fun load(context: Context): Shown {
    val settings = WidgetSettings(context)
    val dao = (context.applicationContext as ExpenseTrackerApp).database.transactionDao()
    val app = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val space = settings.space.takeIf { it != WidgetSettings.FOLLOW_APP } ?: app.getLong("space", 1L)
    val stats = widgetStats(
        space, dao.getSpaces().first(), dao.getAllTransactions().first(), dao.getTransfers().first(),
        dao.getDebts().first(), dao.getRepayments().first(), dao.getGoals().first(), LocalDate.now()
    )
    val locked = settings.locked()
    return Shown(stats, settings.hideBalance || locked, settings.hideFlows || locked, locked)
}

private fun quick(context: Context, action: String) =
    actionStartActivity(Intent(context, QuickEntryActivity::class.java).setAction(action))

private fun openApp(context: Context, action: String = Intent.ACTION_MAIN) =
    actionStartActivity(Intent(context, MainActivity::class.java).setAction(action))

/** Tapping a masked widget asks for the phone's lock; amounts then show for a short while. */
private fun unlock(context: Context) = actionStartActivity(Intent(context, UnlockActivity::class.java))

@Composable
private fun Label(text: String) =
    Text(text, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))

@Composable
private fun Big(text: String, size: Int = 28) =
    Text(text, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = size.sp, fontWeight = FontWeight.Bold))

@Composable
private fun Chip(text: String, tint: ColorProvider, action: Action, modifier: GlanceModifier = GlanceModifier) =
    Box(
        modifier.background(tint).cornerRadius(18.dp).padding(horizontal = 12.dp, vertical = 8.dp).clickable(action),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        )
    }

@Composable
private fun Frame(onClick: Action, content: @Composable () -> Unit) =
    Box(
        GlanceModifier.fillMaxSize().background(GlanceTheme.colors.surface).cornerRadius(24.dp)
            .padding(14.dp).clickable(onClick)
    ) { content() }

/** Balance, this month's income and spending, and the two quick entry buttons. */
class OverviewWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val d = rememberShown(context) ?: return@provideContent
            GlanceTheme {
                Frame(if (d.locked) unlock(context) else openApp(context)) {
                    Column(GlanceModifier.fillMaxSize()) {
                        Label(if (d.locked) "Tap to unlock" else "Available balance")
                        Big(d.balance(d.stats.balance))
                        Spacer(GlanceModifier.height(6.dp))
                        Row(GlanceModifier.fillMaxWidth()) {
                            Column(GlanceModifier.defaultWeight()) {
                                Label("Income this month")
                                Text(
                                    d.flow(d.stats.income),
                                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                            Column(GlanceModifier.defaultWeight()) {
                                Label("Spent this month")
                                Text(
                                    d.flow(d.stats.spent),
                                    style = TextStyle(color = GlanceTheme.colors.error, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                        Spacer(GlanceModifier.defaultWeight())
                        Row(GlanceModifier.fillMaxWidth()) {
                            Chip("+ Income", GlanceTheme.colors.primary, quick(context, QuickEntryActivity.ADD_INCOME), GlanceModifier.defaultWeight())
                            Spacer(GlanceModifier.width(8.dp))
                            Chip("- Expense", GlanceTheme.colors.error, quick(context, QuickEntryActivity.ADD_EXPENSE), GlanceModifier.defaultWeight())
                        }
                    }
                }
            }
        }
    }
}

/** Safe-to-spend today and progress on the first active goal. */
class CompactWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val d = rememberShown(context) ?: return@provideContent
            GlanceTheme {
                Frame(if (d.locked) unlock(context) else openApp(context)) {
                    Column(GlanceModifier.fillMaxSize()) {
                        Label(if (d.locked) "Tap to unlock" else "Safe to spend today")
                        Big(d.balance(d.stats.safeToday), 26)
                        Spacer(GlanceModifier.defaultWeight())
                        Label(d.stats.goalName ?: "No active goal")
                        if (d.stats.goalName != null) {
                            Text(
                                if (d.hideBalance) MASK else "${d.stats.goalPercent}%",
                                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Four shortcuts. It shows no money, so it never needs masking. */
class ActionsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme {
                Frame(openApp(context)) {
                    Column(GlanceModifier.fillMaxSize()) {
                        Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                            Chip("Expense", GlanceTheme.colors.error, quick(context, QuickEntryActivity.ADD_EXPENSE), GlanceModifier.defaultWeight().fillMaxHeight())
                            Spacer(GlanceModifier.width(8.dp))
                            Chip("Income", GlanceTheme.colors.primary, quick(context, QuickEntryActivity.ADD_INCOME), GlanceModifier.defaultWeight().fillMaxHeight())
                        }
                        Spacer(GlanceModifier.height(8.dp))
                        Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                            Chip("Planner", GlanceTheme.colors.secondary, openApp(context, MainActivity.OPEN_TOOLS), GlanceModifier.defaultWeight().fillMaxHeight())
                            Spacer(GlanceModifier.width(8.dp))
                            Chip("Split bill", GlanceTheme.colors.secondary, openApp(context, MainActivity.OPEN_TOOLS), GlanceModifier.defaultWeight().fillMaxHeight())
                        }
                    }
                }
            }
        }
    }
}

class OverviewReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = OverviewWidget()
}

class CompactReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = CompactWidget()
}

class ActionsReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ActionsWidget()
}

/** Redraws the widgets that show money. The actions widget shows none. */
suspend fun refreshWidgets(context: Context) {
    val manager = GlanceAppWidgetManager(context)
    for (widget in listOf(OverviewWidget(), CompactWidget())) {
        manager.getGlanceIds(widget.javaClass).forEach { id ->
            updateAppWidgetState(context, id) { it[STAMP] = System.nanoTime() }
            widget.update(context, id)
        }
    }
}

/** Fired by the alarm that hides amounts again once an unlock window ends. */
class MaskReceiver : BroadcastReceiver() {
    @OptIn(DelicateCoroutinesApi::class)
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        GlobalScope.launch {
            try {
                refreshWidgets(context)
            } finally {
                pending.finish()
            }
        }
    }
}

fun scheduleMask(context: Context, at: Long) {
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = PendingIntent.getBroadcast(
        context, 0, Intent(context, MaskReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    // An exact alarm hides the amounts on time. Where Android does not allow one, an inexact
    // alarm is the fallback, and the amounts are still masked the next time a widget redraws.
    val exact = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()
    if (exact) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC, at, intent)
    else alarm.setAndAllowWhileIdle(AlarmManager.RTC, at, intent)
}
