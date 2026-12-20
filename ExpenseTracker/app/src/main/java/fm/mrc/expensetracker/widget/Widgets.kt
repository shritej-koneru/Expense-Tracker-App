package fm.mrc.expensetracker.widget

import androidx.glance.appwidget.SizeMode
import androidx.glance.LocalSize
import androidx.glance.LocalContext
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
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
import androidx.glance.layout.size
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.layout.ContentScale
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import fm.mrc.expensetracker.ExpenseTrackerApp
import fm.mrc.expensetracker.MainActivity
import fm.mrc.expensetracker.QuickEntryActivity
import fm.mrc.expensetracker.R
import fm.mrc.expensetracker.domain.MonthTotal
import fm.mrc.expensetracker.domain.WidgetStats
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.widgetStats
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale

private const val MASK = "••••"

/** The app's theme, for everything one widget draws. */
private val Theme = compositionLocalOf<WidgetPalette> { error("No widget theme") }

private val INK @Composable get() = ColorProvider(Theme.current.ink)
private val MIST @Composable get() = ColorProvider(Theme.current.ink.copy(alpha = 0.78f))
private val MINT @Composable get() = ColorProvider(Theme.current.income)
private val ROSE @Composable get() = ColorProvider(Theme.current.expense)
private val TRACK @Composable get() = ColorProvider(Theme.current.ink.copy(alpha = 0.18f))

/** What a widget draws: the numbers, and which of them are masked right now. */
private class Shown(val stats: WidgetStats, val space: Long, val hideBalance: Boolean, val hideFlows: Boolean, val locked: Boolean) {
    fun balance(value: Long) = if (hideBalance) MASK else formatMoney(value)
    fun flow(value: Long) = if (hideFlows) MASK else formatMoney(value)
}

/** Whole rupees where there are no paise, so three columns fit side by side. */
private fun short(text: String) = text.removeSuffix(".00")

/** Changed on every refresh so a widget that is already showing redraws with fresh numbers. */
private val STAMP = longPreferencesKey("stamp")

/**
 * The numbers to draw. They are read again whenever the stamp changes, because Glance keeps a
 * widget's session alive for a while after a tap and would otherwise redraw the old numbers.
 */
@Composable
private fun rememberShown(context: Context, widget: Int): Shown? {
    val stamp = currentState<Preferences>()[STAMP] ?: 0L
    var shown by remember { mutableStateOf<Shown?>(null) }
    LaunchedEffect(stamp) { shown = load(context, widget) }
    return shown
}

private suspend fun load(context: Context, widget: Int): Shown {
    val settings = WidgetSettings(context)
    val dao = (context.applicationContext as ExpenseTrackerApp).database.transactionDao()
    val spaces = dao.getSpaces().first()
    val space = widgetSpace(context, widget, spaces.map { it.id })
    val stats = widgetStats(
        space, spaces, dao.getAllTransactions().first(), dao.getTransfers().first(),
        dao.getDebts().first(), dao.getRepayments().first(), dao.getGoals().first(), LocalDate.now()
    )
    val locked = settings.locked()
    return Shown(stats, space, settings.hideBalance || locked, settings.hideFlows || locked, locked)
}

private fun widgetSpace(context: Context, widget: Int, known: List<Long>): Long = WidgetSettings.resolve(
    WidgetSettings(context).spaceFor(widget),
    context.getSharedPreferences("settings", Context.MODE_PRIVATE).getLong("space", 1L),
    known
)

// Each Space gets its own data address: Android treats intents differing only in extras as the
// same one, and a button would then keep the Space it was first drawn with.
private fun launch(context: Context, target: Class<*>, action: String, space: Long) = actionStartActivity(
    Intent(context, target).setAction(action)
        .setData(Uri.parse("expensetracker://widget/$space/$action"))
        .putExtra(MainActivity.EXTRA_SPACE, space)
        // Each quick entry tap starts clean, not on top of one left unfinished.
        .addFlags(
            if (target == QuickEntryActivity::class.java) Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            else 0
        )
)

private fun quick(context: Context, action: String, space: Long) =
    launch(context, QuickEntryActivity::class.java, action, space)

private fun openApp(context: Context, space: Long, action: String = Intent.ACTION_MAIN) =
    launch(context, MainActivity::class.java, action, space)

/** Tapping a masked widget asks for the phone's lock; amounts then show for a short while. */
private fun unlock(context: Context) = actionStartActivity(Intent(context, UnlockActivity::class.java))

@Composable
private fun Label(text: String) = Text(text, style = TextStyle(color = MIST, fontSize = 12.sp), maxLines = 1)

@Composable
private fun Value(text: String, size: Int, color: ColorProvider = INK) =
    Text(text, style = TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight.Bold), maxLines = 1)

/** A round colour button with a white icon, the way One UI draws quick actions. */
@Composable
private fun Circle(circle: Int, icon: Int, description: String, action: Action, size: Int = 42) {
    val colour = when (circle) {
        R.drawable.widget_circle_income -> 0xFF2BC48A
        R.drawable.widget_circle_expense -> 0xFFF2617A
        R.drawable.widget_circle_planner -> 0xFF4C8DF6
        else -> 0xFF9B7BF2
    }
    val shape = if (!Theme.current.brutal) ImageProvider(circle)
    else ImageProvider(box(LocalContext.current, size.toFloat(), size.toFloat(), Color(colour), size / 2f, true))
    Box(
        GlanceModifier.size(size.dp).background(shape).clickable(action),
        contentAlignment = Alignment.Center
    ) { Image(ImageProvider(icon), description, GlanceModifier.size((size / 2).dp)) }
}

/** A circle with its name under it; the whole tile is the touch target. */
@Composable
private fun Shortcut(name: String, circle: Int, icon: Int, action: Action, modifier: GlanceModifier) =
    Column(
        modifier.clickable(action),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Circle(circle, icon, name, action, 40)
        Spacer(GlanceModifier.height(3.dp))
        Text(name, style = TextStyle(color = INK, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
    }

/** The themed panel behind a widget, read again whenever the widget is refreshed. */
@Composable
private fun Frame(onClick: Action, padding: Int = 16, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val palette = loadPalette(context)
    val size = LocalSize.current
    val panel = box(
        context, size.width.value, size.height.value, palette.panel, palette.corner,
        palette.brutal, palette.panelEnd, dots = palette.brutal
    )
    CompositionLocalProvider(Theme provides palette) {
        Box(GlanceModifier.fillMaxSize().clickable(onClick)) {
            Image(ImageProvider(panel), null, GlanceModifier.fillMaxSize(), ContentScale.FillBounds)
            Box(GlanceModifier.fillMaxSize().padding(padding.dp)) { content() }
        }
    }
}

/** Balance, this month's income and spending, and the two quick entry buttons. */
@Composable
private fun Overview(context: Context, d: Shown) {
    Frame(if (d.locked) unlock(context) else openApp(context, d.space)) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Label(if (d.locked) "Tap to unlock" else "${d.stats.spaceName} balance")
                    Value(d.balance(d.stats.balance), 28)
                }
                Circle(R.drawable.widget_circle_income, R.drawable.ic_widget_income, "Add income", quick(context, QuickEntryActivity.ADD_INCOME, d.space))
                Spacer(GlanceModifier.width(10.dp))
                Circle(R.drawable.widget_circle_expense, R.drawable.ic_widget_expense, "Add expense", quick(context, QuickEntryActivity.ADD_EXPENSE, d.space))
            }
            Spacer(GlanceModifier.defaultWeight())
            Row(
                GlanceModifier.fillMaxWidth().background(
                    ImageProvider(
                        box(
                            context, LocalSize.current.width.value - 32, 56f, Theme.current.card,
                            Theme.current.corner * 0.7f, Theme.current.brutal
                        )
                    )
                ).padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(GlanceModifier.defaultWeight()) {
                    Label("Income")
                    Value(short(d.flow(d.stats.income)), 15, MINT)
                }
                Column(GlanceModifier.defaultWeight()) {
                    Label("Spent")
                    Value(short(d.flow(d.stats.spent)), 15, ROSE)
                }
                Column(GlanceModifier.defaultWeight()) {
                    Label("Safe today")
                    Value(short(d.balance(d.stats.safeToday)), 15)
                }
            }
        }
    }
}

/** Safe-to-spend today and progress on the first active goal. */
@Composable
private fun Compact(context: Context, d: Shown) {
    Frame(if (d.locked) unlock(context) else openApp(context, d.space)) {
        Column(GlanceModifier.fillMaxSize()) {
            Label(if (d.locked) "Tap to unlock" else "Safe to spend today")
            Value(d.balance(d.stats.safeToday), 26)
            Label("Spent today ${short(d.flow(d.stats.spentToday))}")
            Spacer(GlanceModifier.defaultWeight())
            Label(d.stats.goalName ?: "No active goal")
            if (d.stats.goalName != null) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Value(if (d.hideBalance) MASK else "${d.stats.goalPercent}%", 16, MINT)
                    Spacer(GlanceModifier.width(6.dp))
                    Label("${short(d.balance(d.stats.goalLeft))} to go")
                }
                Spacer(GlanceModifier.height(4.dp))
                LinearProgressIndicator(
                    // An empty bar while masked, so the progress is not given away.
                    progress = if (d.hideBalance) 0f else d.stats.goalPercent / 100f,
                    modifier = GlanceModifier.fillMaxWidth().height(10.dp),
                    color = MINT,
                    backgroundColor = TRACK
                )
            }
        }
    }
}

/** Income and spending bars, one pair a month. Widgets cannot draw, so this paints a picture. */
private fun chart(months: List<MonthTotal>): Bitmap {
    val width = 720
    val height = 420
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val top = months.maxOf { maxOf(it.income, it.spent) }.coerceAtLeast(1)
    val slot = width / months.size.toFloat()
    val bar = slot * 0.24f
    fun draw(x: Float, value: Long, color: Long) {
        // A stub for an empty month, so the gap reads as zero rather than as missing.
        val tall = maxOf(height * (value.toFloat() / top), 8f)
        paint.color = color.toInt()
        canvas.drawRoundRect(x, height - tall, x + bar, height.toFloat(), bar / 4, bar / 4, paint)
    }
    months.forEachIndexed { i, m ->
        // Earlier months are faded so the current one stands out.
        val alpha = if (i == months.lastIndex) 0xFF000000L else 0x99000000L
        val start = i * slot + slot / 2 - bar - 3
        draw(start, m.income, alpha or 0x2BC48A)
        draw(start + bar + 6, m.spent, alpha or 0xF2617A)
    }
    return bitmap
}

private fun comparison(stats: WidgetStats): String {
    val before = stats.lastMonthSameDays
    if (before == 0L) return "Nothing to compare with last month yet"
    val change = ((stats.spent - before) * 100 / before).toInt()
    return when {
        change > 0 -> "$change% more than by this day last month"
        change < 0 -> "${-change}% less than by this day last month"
        else -> "Same as by this day last month"
    }
}

/** This month's spending, a six month graph of income and spending, and the top category. */
@Composable
private fun Graph(context: Context, d: Shown) {
    Frame(if (d.locked) unlock(context) else openApp(context, d.space)) {
        Column(GlanceModifier.fillMaxSize()) {
            Label(if (d.locked) "Tap to unlock" else "${d.stats.spaceName} · spent this month")
            Value(d.flow(d.stats.spent), 26)
            // The graph would give the amounts away, so it goes when they are hidden.
            if (d.hideFlows) {
                Spacer(GlanceModifier.defaultWeight())
                Label("Graph hidden with your amounts")
                Spacer(GlanceModifier.defaultWeight())
            } else {
                Label(comparison(d.stats))
                Spacer(GlanceModifier.height(8.dp))
                Image(
                    ImageProvider(chart(d.stats.months)),
                    contentDescription = "Income and spending for the last six months",
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    contentScale = ContentScale.FillBounds
                )
                Row(GlanceModifier.fillMaxWidth()) {
                    d.stats.months.forEach {
                        Text(
                            it.month.month.getDisplayName(DateStyle.SHORT, Locale.ENGLISH),
                            style = TextStyle(color = MIST, fontSize = 11.sp, textAlign = TextAlign.Center),
                            modifier = GlanceModifier.defaultWeight()
                        )
                    }
                }
                Spacer(GlanceModifier.height(6.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("● Income  ", style = TextStyle(color = MINT, fontSize = 11.sp))
                    Text("● Spent", style = TextStyle(color = ROSE, fontSize = 11.sp))
                    Spacer(GlanceModifier.defaultWeight())
                    d.stats.topCategory?.let { (name, total) -> Label("Top: $name ${short(formatMoney(total))}") }
                }
            }
        }
    }
}

/** Four shortcuts. It shows no money, so it never needs masking. */
@Composable
private fun Actions(context: Context, d: Shown) {
    Frame(openApp(context, d.space), padding = 10) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                val half = GlanceModifier.defaultWeight().fillMaxHeight()
                Shortcut("Expense", R.drawable.widget_circle_expense, R.drawable.ic_widget_expense, quick(context, QuickEntryActivity.ADD_EXPENSE, d.space), half)
                Shortcut("Income", R.drawable.widget_circle_income, R.drawable.ic_widget_income, quick(context, QuickEntryActivity.ADD_INCOME, d.space), half)
            }
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                val half = GlanceModifier.defaultWeight().fillMaxHeight()
                Shortcut("Planner", R.drawable.widget_circle_planner, R.drawable.ic_widget_planner, openApp(context, d.space, MainActivity.OPEN_PLANNER), half)
                Shortcut("Split bill", R.drawable.widget_circle_split, R.drawable.ic_widget_split, openApp(context, d.space, MainActivity.OPEN_SPLIT), half)
            }
        }
    }
}

/** A placed widget. [own] is what it was added as, until another kind is chosen in Settings. */
abstract class MoneyWidget(private val own: WidgetKind) : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widget = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val d = rememberShown(context, widget) ?: return@provideContent
            when (WidgetSettings(context).kind(widget) ?: own) {
                WidgetKind.OVERVIEW -> Overview(context, d)
                WidgetKind.COMPACT -> Compact(context, d)
                WidgetKind.GRAPH -> Graph(context, d)
                WidgetKind.ACTIONS -> Actions(context, d)
            }
        }
    }
}

class OverviewWidget : MoneyWidget(WidgetKind.OVERVIEW)
class CompactWidget : MoneyWidget(WidgetKind.COMPACT)
class AnalyticsWidget : MoneyWidget(WidgetKind.GRAPH)
class ActionsWidget : MoneyWidget(WidgetKind.ACTIONS)

abstract class MoneyReceiver(override val glanceAppWidget: GlanceAppWidget) : GlanceAppWidgetReceiver() {
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetSettings(context).forget(it) }
    }
}

class AnalyticsReceiver : MoneyReceiver(AnalyticsWidget())
class OverviewReceiver : MoneyReceiver(OverviewWidget())
class CompactReceiver : MoneyReceiver(CompactWidget())
class ActionsReceiver : MoneyReceiver(ActionsWidget())

/** Redraws every widget, after the data or the theme changes. */
suspend fun refreshWidgets(context: Context) {
    val manager = GlanceAppWidgetManager(context)
    for (widget in listOf(OverviewWidget(), CompactWidget(), AnalyticsWidget(), ActionsWidget())) {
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
