package fm.mrc.expensetracker.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.INCOME_CATEGORIES
import fm.mrc.expensetracker.domain.MonthTotals
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.percentLabel
import java.time.YearMonth
import java.time.format.DateTimeFormatter

// Charts are drawn with Compose itself, so no chart library is needed.

private val isDarkChart: Boolean
    @Composable get() = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f

// Checked for colour-blind separation on this app's card colours. Text still uses
// incomeColor()/expenseColor(), and every mark has a written label as well.
@Composable
fun chartIncome(): Color = if (isDarkChart) Color(0xFF1BAF7A) else Color(0xFF199E70)

@Composable
fun chartSpend(): Color = if (isDarkChart) Color(0xFFD03B3B) else Color(0xFFB3261E)

private val SLOTS_LIGHT = listOf(
    0xFF2A78D6, 0xFFEB6834, 0xFF1BAF7A, 0xFFEDA100, 0xFFE87BA4, 0xFF008300, 0xFF6250D6
)
private val SLOTS_DARK = listOf(
    0xFF3987E5, 0xFFD95926, 0xFF199E70, 0xFFC98500, 0xFFD55181, 0xFF0CA30C, 0xFF9085E9
)

/** A category keeps its colour whatever its size or the period shown. "Other" is grey. */
@Composable
internal fun categoryColor(category: String, isIncome: Boolean): Color {
    val slot = if (isIncome) {
        // Salary, Freelance, Investment
        listOf(0, 2, 6).getOrNull(INCOME_CATEGORIES.indexOf(category))
    } else {
        EXPENSE_CATEGORIES.indexOf(category).takeIf { it in SLOTS_LIGHT.indices && category != "Other" }
    } ?: return Color(0xFF898781)
    return Color(if (isDarkChart) SLOTS_DARK[slot] else SLOTS_LIGHT[slot])
}

/**
 * A donut with a legend. Tapping a legend row shows that category in the middle.
 * [data] is largest first; the ring is drawn in a fixed order so neighbours stay distinct.
 */
@Composable
fun CategoryDonut(data: List<Pair<String, Long>>, isIncome: Boolean) {
    val shown = data.filter { it.second > 0 }
    val total = shown.sumOf { it.second }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = shown.firstOrNull { it.first == picked }
    val amountColor = if (isIncome) incomeColor() else expenseColor()
    val order = if (isIncome) INCOME_CATEGORIES else EXPENSE_CATEGORIES
    val ring = shown.sortedBy { order.indexOf(it.first).let { i -> if (i < 0) order.size else i } }
    val colors = ring.map { categoryColor(it.first, isIncome) }
    val summary = shown.joinToString { "${it.first} ${percentLabel(it.second, total)}" }
    val tapHaptic = rememberTapHaptic()

    val sweepProgress = remember(shown) { Animatable(0f) }
    LaunchedEffect(shown) {
        sweepProgress.snapTo(0f)
        sweepProgress.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
    }

    val sliceWidths = ring.map { (category, _) ->
        val chosen = category == selected?.first
        val widthFactor by animateFloatAsState(
            targetValue = if (chosen) 1f else 0f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "sliceWidth_$category"
        )
        widthFactor
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.size(200.dp).semantics { contentDescription = "Pie chart: $summary" }
            ) {
                val width = 30.dp.toPx()
                val inset = width / 2 + 3.dp.toPx()
                val arc = Size(size.width - inset * 2, size.height - inset * 2)
                var start = -90f
                ring.forEachIndexed { index, (_, value) ->
                    val sweep = 360f * value / total * sweepProgress.value
                    // A small gap separates neighbouring slices without relying on colour.
                    val gap = if (ring.size > 1) minOf(2f, sweep / 2) else 0f
                    val extraWidth = 6.dp.toPx() * sliceWidths[index]
                    if (sweep > gap) {
                        drawArc(
                            color = colors[index],
                            startAngle = start + gap / 2,
                            sweepAngle = sweep - gap,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arc,
                            style = Stroke(width = width + extraWidth)
                        )
                    }
                    start += sweep
                }
            }
            AnimatedContent(
                targetState = selected,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "donutCenter"
            ) { sel ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        sel?.first ?: "Total",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AnimatedMoneyText(
                        amountMinor = sel?.second ?: total,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = amountColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(120.dp)
                    )
                    sel?.let {
                        Text(percentLabel(it.second, total), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        shown.forEach { (category, value) ->
            val isRowSelected = category == picked
            val rowBg by animateColorAsState(
                targetValue = if (isRowSelected) MaterialTheme.colorScheme.surfaceContainerHigh
                else Color.Transparent,
                animationSpec = tween(180),
                label = "legendRowBg"
            )
            val rowInteraction = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressScale(rowInteraction, pressedScale = 0.98f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(rowBg)
                    .clickable(
                        interactionSource = rowInteraction,
                        indication = null
                    ) {
                        tapHaptic()
                        picked = if (isRowSelected) null else category
                    }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(categoryColor(category, isIncome)))
                Spacer(Modifier.width(10.dp))
                Text(category, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(
                    percentLabel(value, total),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    formatMoney(value),
                    style = MaterialTheme.typography.titleSmall,
                    color = amountColor
                )
            }
        }
    }
}

/** A ring filled to the savings rate, or fully red when spending is more than income. */
@Composable
fun SavingsRing(savingsRate: Int?) {
    val over = savingsRate != null && savingsRate < 0
    val fill = if (over) chartSpend() else chartIncome()
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val label = when {
        savingsRate == null -> "No income"
        over -> "Over"
        else -> "$savingsRate%"
    }
    val targetSweep = if (over) 360f else 360f * (savingsRate ?: 0).coerceIn(0, 100) / 100f
    val animatedSweep by animateFloatAsState(
        targetValue = targetSweep,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "savingsRingSweep"
    )
    val animatedFill by animateColorAsState(
        targetValue = fill,
        animationSpec = tween(250),
        label = "savingsRingColor"
    )

    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.size(104.dp).semantics {
                contentDescription = if (savingsRate == null) "No income to compare"
                else if (over) "Spent more than earned" else "Saved $savingsRate percent of income"
            }
        ) {
            val width = 12.dp.toPx()
            val arc = Size(size.width - width, size.height - width)
            val corner = Offset(width / 2, width / 2)
            drawArc(track, 0f, 360f, false, corner, arc, style = Stroke(width))
            if (animatedSweep > 0f) {
                drawArc(
                    animatedFill,
                    -90f,
                    animatedSweep,
                    false,
                    corner,
                    arc,
                    style = Stroke(width, cap = StrokeCap.Round)
                )
            }
        }
        AnimatedContent(
            targetState = label,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "savingsLabel"
        ) { currentLabel ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    currentLabel,
                    style = if (savingsRate == null) MaterialTheme.typography.labelSmall
                    else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (savingsRate != null && !over) {
                    Text("saved", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/** Income beside spending for each month. Tap a month to read its figures. */
@Composable
fun MonthlyBars(months: List<MonthTotals>) {
    if (months.isEmpty()) return
    var picked by rememberSaveable(months.first().month.toString(), months.size) {
        mutableStateOf(months.last().month.toString())
    }
    val selected = months.firstOrNull { it.month.toString() == picked } ?: months.last()
    val max = months.maxOf { maxOf(it.totals.income, it.totals.expense) }.coerceAtLeast(1)
    val income = chartIncome()
    val spend = chartSpend()
    val scroll = rememberScrollState()
    val tapHaptic = rememberTapHaptic()

    val barProgress = remember(months) { Animatable(0f) }
    LaunchedEffect(months) {
        barProgress.snapTo(0f)
        barProgress.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
    }

    // The newest months are on the right, so start there.
    LaunchedEffect(months.size, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot("Income", income)
            LegendDot("Spent", spend)
        }
        Text(
            "Highest bar: ${formatMoney(months.maxOf { maxOf(it.totals.income, it.totals.expense) })}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            months.forEach { each ->
                val chosen = each.month == selected.month
                val colBg by animateColorAsState(
                    targetValue = if (chosen) MaterialTheme.colorScheme.surfaceContainerHigh
                    else Color.Transparent,
                    animationSpec = tween(180),
                    label = "monthBarBg"
                )
                val colInteraction = remember { MutableInteractionSource() }
                Column(
                    Modifier
                        .width(46.dp)
                        .pressScale(colInteraction, pressedScale = 0.94f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colBg)
                        .clickable(
                            interactionSource = colInteraction,
                            indication = null
                        ) {
                            tapHaptic()
                            picked = each.month.toString()
                        }
                        .semantics {
                            contentDescription = "${each.month}: income " +
                                "${formatMoney(each.totals.income)}, spent " +
                                formatMoney(each.totals.expense)
                        }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Canvas(Modifier.width(34.dp).height(130.dp)) {
                        val bar = 15.dp.toPx()
                        val round = CornerRadius(4.dp.toPx())
                        listOf(each.totals.income to income, each.totals.expense to spend)
                            .forEachIndexed { index, (value, color) ->
                                // A non-zero amount always shows at least a sliver.
                                val targetTall = if (value <= 0) 0f
                                else maxOf(3.dp.toPx(), size.height * value / max)
                                val tall = targetTall * barProgress.value
                                val x = index * (bar + 3.dp.toPx())
                                if (tall > 0f) {
                                    drawRoundRect(color, Offset(x, size.height - tall), Size(bar, tall), round)
                                }
                            }
                        drawLine(
                            Color(0xFF898781),
                            Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()
                        )
                    }
                    Text(
                        each.month.format(DateTimeFormatter.ofPattern("MMM")),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal
                    )
                    Text(
                        each.month.format(DateTimeFormatter.ofPattern("yy")),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            selected.month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Income",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AnimatedMoneyText(
                amountMinor = selected.totals.income,
                color = incomeColor(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Spent",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AnimatedMoneyText(
                amountMinor = selected.totals.expense,
                color = expenseColor(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** Spending on each day of one month. Tap or drag-free tap a bar to read that day. */
@Composable
fun DailyBars(month: YearMonth, days: List<Long>) {
    val busiest = days.indices.maxByOrNull { days[it] } ?: 0
    var picked by rememberSaveable(month.toString()) { mutableIntStateOf(-1) }
    val selected = if (picked in days.indices) picked else busiest
    val max = days.maxOrNull()?.coerceAtLeast(1) ?: 1
    val spend = chartSpend()
    val highlight = MaterialTheme.colorScheme.surfaceContainerHigh
    val dayName = DateTimeFormatter.ofPattern("d MMM")
    val tapHaptic = rememberTapHaptic()

    val barProgress = remember(month, days) { Animatable(0f) }
    LaunchedEffect(month, days) {
        barProgress.snapTo(0f)
        barProgress.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
    }
    val animatedSelected by animateFloatAsState(
        targetValue = selected.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dailySelected"
    )

    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                month.atDay(selected + 1).format(dayName),
                style = MaterialTheme.typography.titleSmall
            )
            AnimatedMoneyText(
                amountMinor = days[selected],
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = expenseColor()
            )
        }
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .pointerInput(month, days.size) {
                    detectTapGestures { tap ->
                        tapHaptic()
                        picked = (tap.x / size.width * days.size).toInt().coerceIn(0, days.size - 1)
                    }
                }
                .semantics {
                    contentDescription = "Daily spending. Highest on " +
                        "${month.atDay(busiest + 1).format(dayName)}: ${formatMoney(days[busiest])}"
                }
        ) {
            val slot = size.width / days.size
            drawRect(highlight, Offset(slot * animatedSelected, 0f), Size(slot, size.height))
            days.forEachIndexed { index, value ->
                if (value > 0) {
                    val tall = maxOf(3.dp.toPx(), size.height * value / max) * barProgress.value
                    drawRoundRect(
                        spend,
                        Offset(slot * index + slot * 0.15f, size.height - tall),
                        Size(slot * 0.7f, tall),
                        CornerRadius(3.dp.toPx())
                    )
                }
            }
            drawLine(
                Color(0xFF898781),
                Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(1, (days.size + 1) / 2, days.size).forEach {
                Text("$it", style = MaterialTheme.typography.labelSmall)
            }
        }
        Text(
            "Tap a bar to see that day.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** The balance at the end of each month as a line. Tap near a point to read it. */
@Composable
fun BalanceLine(months: List<YearMonth>, balances: List<Long>) {
    if (months.size < 2) return
    var picked by rememberSaveable(months.first().toString(), months.size) {
        mutableIntStateOf(months.lastIndex)
    }
    val selected = picked.coerceIn(months.indices)
    val low = minOf(0L, balances.min())
    val high = maxOf(0L, balances.max())
    val span = (high - low).coerceAtLeast(1)
    val line = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val monthName = DateTimeFormatter.ofPattern("MMM yyyy")
    val tapHaptic = rememberTapHaptic()

    val lineProgress = remember(months, balances) { Animatable(0f) }
    LaunchedEffect(months, balances) {
        lineProgress.snapTo(0f)
        lineProgress.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
    }

    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("End of ${months[selected].format(monthName)}", style = MaterialTheme.typography.titleSmall)
            AnimatedMoneyText(
                amountMinor = balances[selected],
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (balances[selected] < 0) expenseColor() else incomeColor()
            )
        }
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(130.dp)
                .pointerInput(months) {
                    detectTapGestures { tap ->
                        tapHaptic()
                        val step = size.width.toFloat() / (months.size - 1)
                        picked = (tap.x / step + 0.5f).toInt().coerceIn(months.indices)
                    }
                }
                .semantics {
                    contentDescription = "Balance over time, from ${formatMoney(balances.first())} " +
                        "to ${formatMoney(balances.last())}"
                }
        ) {
            val pad = 7.dp.toPx()
            val step = (size.width - pad * 2) / (months.size - 1)
            fun point(index: Int) = Offset(
                pad + step * index,
                pad + (size.height - pad * 2) * (high - balances[index]) / span
            )
            val zero = pad + (size.height - pad * 2) * high / span
            drawLine(Color(0xFF898781), Offset(0f, zero), Offset(size.width, zero), 1.dp.toPx())
            val fullPath = Path().apply {
                moveTo(point(0).x, point(0).y)
                for (i in 1..months.lastIndex) lineTo(point(i).x, point(i).y)
            }
            val drawnPath = Path()
            val measure = PathMeasure()
            measure.setPath(fullPath, false)
            measure.getSegment(0f, measure.length * lineProgress.value, drawnPath, true)
            drawPath(drawnPath, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            // Dots are drawn only while there is room for them.
            val marked = if (months.size <= 24) months.indices.toList() else listOf(selected)
            marked.forEach {
                val threshold = it.toFloat() / months.lastIndex.coerceAtLeast(1)
                if (lineProgress.value >= threshold) {
                    drawCircle(surface, 6.dp.toPx(), point(it))
                    drawCircle(line, if (it == selected) 6.dp.toPx() else 4.dp.toPx(), point(it))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(months.first().format(monthName), style = MaterialTheme.typography.labelSmall)
            Text(months.last().format(monthName), style = MaterialTheme.typography.labelSmall)
        }
    }
}
