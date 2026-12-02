@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package fm.mrc.expensetracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.ReportKind
import fm.mrc.expensetracker.domain.ReportStats
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.periodEnd
import fm.mrc.expensetracker.domain.reportStats
import fm.mrc.expensetracker.domain.reportTitle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Reports for any month or year: numbers, a spending heatmap, a Wrapped slideshow and sharing. */
@Composable
fun ReportsScreen(
    all: List<Transaction>,
    budgets: List<Budget>,
    debts: List<Debt>,
    repayments: List<Repayment>,
    goals: List<Goal>,
    projects: List<Project>,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val today = LocalDate.now()
    var kindName by rememberSaveable { mutableStateOf(ReportKind.MONTH.name) }
    var anchorDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var wrapped by rememberSaveable { mutableStateOf(false) }
    var hideAmounts by rememberSaveable { mutableStateOf(false) }
    var pickedDay by rememberSaveable { mutableLongStateOf(-1L) }
    val kind = ReportKind.valueOf(kindName)
    val anchor = LocalDate.ofEpochDay(anchorDay)
    val stats = remember(kind, anchorDay, all, budgets, debts, repayments, goals, projects) {
        reportStats(kind, anchor, all, budgets, debts, repayments, goals, projects, today)
    }
    fun step(direction: Long) {
        val next = if (kind == ReportKind.MONTH) stats.start.plusMonths(direction) else stats.start.plusYears(direction)
        anchorDay = next.toEpochDay()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reports") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = kind == ReportKind.MONTH, onClick = { kindName = ReportKind.MONTH.name }, label = { Text("Monthly") })
                FilterChip(selected = kind == ReportKind.YEAR, onClick = { kindName = ReportKind.YEAR.name }, label = { Text("Yearly") })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { step(-1) }) { Text("Previous") }
                Text(reportTitle(kind, stats.start), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(enabled = !stats.endExclusive.isAfter(today), onClick = { step(1) }) { Text("Next") }
            }
            Button(onClick = { wrapped = true }, enabled = stats.transactionCount > 0, modifier = Modifier.fillMaxWidth()) {
                Text(if (kind == ReportKind.MONTH) "Play ${reportTitle(kind, stats.start)} Wrapped" else "Play your year in money")
            }
            if (stats.transactionCount == 0) {
                Text("Nothing was recorded in this period, so there is not enough to report.", style = MaterialTheme.typography.bodySmall)
            }

            SectionCard("Overview") {
                LabelledAmount("Total income", formatMoney(stats.income), incomeColor())
                LabelledAmount("Total expenses", formatMoney(stats.expenses), expenseColor())
                LabelledAmount("Kept", formatMoney(stats.retained))
                stats.savingsRate?.let { LabelledAmount("Savings rate", "%.1f%%".format(it)) }
                LabelledAmount("Transactions", stats.transactionCount.toString())
                LabelledAmount("Days without recorded spending", "${stats.noSpendDays} of ${stats.daysCounted}")
                if (stats.longestNoSpendStreak > 1) LabelledAmount("Longest quiet run", "${stats.longestNoSpendStreak} days")
                LabelledAmount("Average daily spending", formatMoney(stats.avgDaily))
                stats.biggest?.let { LabelledAmount("Biggest purchase", formatMoney(it.amountMinor)) }
                if (stats.smallCount > 0) LabelledAmount("Purchases under Rs 100", "${stats.smallCount} · ${formatMoney(stats.smallTotal)}")
                if (stats.weekdayPerDay > 0 || stats.weekendPerDay > 0) {
                    LabelledAmount("Per day, weekdays", formatMoney(stats.weekdayPerDay))
                    LabelledAmount("Per day, weekends", formatMoney(stats.weekendPerDay))
                }
                stats.expenseChangePercent?.let {
                    LabelledAmount(
                        "Against the period before",
                        (if (it <= 0) "%.0f%% less" else "%.0f%% more").format(kotlin.math.abs(it)),
                        if (it <= 0) incomeColor() else expenseColor()
                    )
                }
            }

            if (stats.topCategories.isNotEmpty()) {
                SectionCard("Top spending categories") {
                    stats.topCategories.forEach {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(it.category, fontWeight = FontWeight.SemiBold)
                            Text("${formatMoney(it.amount)} · %.1f%%".format(it.percent))
                        }
                        LinearProgressIndicator(progress = { (it.percent / 100).toFloat() }, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
                    }
                }
            }

            if (kind == ReportKind.MONTH) {
                SectionCard("Spending activity") {
                    Heatmap(stats, today) { pickedDay = it.toEpochDay() }
                    Text("Tap a day to see what was spent.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                SectionCard("Monthly spending") { MonthBars(stats.monthlyExpenses) }
            }

            val extras = stats.budgetsWithin + stats.budgetsOver > 0 || stats.settlementsReceived > 0 || stats.settlementsRepaid > 0 ||
                stats.projectRevenue > 0 || stats.projectExpenses > 0
            if (extras) {
                SectionCard("Budgets, settlements and projects") {
                    if (stats.budgetsWithin + stats.budgetsOver > 0) {
                        LabelledAmount("Budgets within limit", stats.budgetsWithin.toString())
                        LabelledAmount("Budgets exceeded", stats.budgetsOver.toString(), if (stats.budgetsOver > 0) expenseColor() else MaterialTheme.colorScheme.onSurface)
                    }
                    if (stats.settlementsReceived > 0) LabelledAmount("Received back from others", formatMoney(stats.settlementsReceived))
                    if (stats.settlementsRepaid > 0) LabelledAmount("You repaid", formatMoney(stats.settlementsRepaid))
                    if (stats.projectRevenue > 0 || stats.projectExpenses > 0) {
                        LabelledAmount("Project revenue", formatMoney(stats.projectRevenue))
                        LabelledAmount("Project expenses", formatMoney(stats.projectExpenses))
                        LabelledAmount("Project profit", formatMoney(stats.projectRevenue - stats.projectExpenses))
                    }
                    Text("Loan repayments are shown here only. They are never counted as income or spending.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (kind == ReportKind.YEAR) {
                SectionCard("Year at a glance") {
                    LabelledAmount("Goals completed so far", stats.goalsCompleted.toString())
                    LabelledAmount("Projects completed so far", stats.projectsCompleted.toString())
                }
            }
            if (stats.milestones.isNotEmpty()) {
                SectionCard("Milestones") { stats.milestones.forEach { Text(it, Modifier.padding(vertical = 2.dp)) } }
            }

            SectionCard("Share") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Hide amounts", fontWeight = FontWeight.SemiBold)
                        Text("Share percentages and counts only. Applies to the image, PDF and text.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = hideAmounts, onCheckedChange = { hideAmounts = it })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { shareReportImage(context, stats, hideAmounts) }) { Text("Image") }
                    OutlinedButton(onClick = { shareReportPdf(context, stats, hideAmounts) }) { Text("PDF") }
                    OutlinedButton(onClick = { shareReportText(context, stats, hideAmounts) }) { Text("Text") }
                    OutlinedButton(onClick = { shareReportCsv(context, stats) }) { Text("CSV (amounts)") }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (pickedDay >= 0) {
        val day = LocalDate.ofEpochDay(pickedDay)
        val rows = all.filter {
            !it.isIncome && Instant.ofEpochSecond(it.date).atZone(ZoneId.systemDefault()).toLocalDate() == day
        }
        AlertDialog(
            onDismissRequest = { pickedDay = -1L },
            title = { Text(day.toString()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (rows.isEmpty()) Text("No recorded spending on this day.")
                    rows.forEach {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(it.description.ifBlank { it.category }, Modifier.weight(1f))
                            Text(formatMoney(it.amountMinor), color = expenseColor())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickedDay = -1L }) { Text("Close") } }
        )
    }
    if (wrapped) WrappedDialog(stats) { wrapped = false }
}

/** One square per day, darker for heavier spending. Weeks run Monday to Sunday. */
@Composable
private fun Heatmap(stats: ReportStats, today: LocalDate, onDay: (LocalDate) -> Unit) {
    val first = stats.start
    val days = (stats.endExclusive.toEpochDay() - first.toEpochDay()).toInt()
    val lead = first.dayOfWeek.value - 1
    val peak = stats.dailyExpenses.values.maxOrNull() ?: 0L
    val base = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
            }
        }
        val cells = lead + days
        for (week in 0 until (cells + 6) / 7) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (column in 0 until 7) {
                    val index = week * 7 + column - lead
                    if (index !in 0 until days) {
                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val date = first.plusDays(index.toLong())
                        val spent = stats.dailyExpenses[date] ?: 0L
                        val future = date.isAfter(today)
                        val shade = if (spent > 0 && peak > 0) 0.25f + 0.75f * (spent.toFloat() / peak) else 0f
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (spent > 0) base.copy(alpha = shade)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (future) 0.3f else 0.8f)
                                )
                                .clickable(enabled = !future) { onDay(date) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                (index + 1).toString(), fontSize = 10.sp,
                                color = if (spent > 0 && shade > 0.55f) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("No spending", style = MaterialTheme.typography.labelSmall)
            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(base.copy(alpha = it))) }
            Text("High spending", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MonthBars(values: List<Long>) {
    val peak = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val names = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Box(
                    Modifier.fillMaxWidth().height((100 * v.toFloat() / peak).dp.coerceAtLeast(2.dp))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(MaterialTheme.colorScheme.primary)
                )
                Text(names[i], fontSize = 9.sp)
            }
        }
    }
}

private class Slide(val kicker: String, val headline: String, val value: (Float) -> String, val detail: String)

private fun slides(s: ReportStats): List<Slide> = buildList {
    val title = reportTitle(s.kind, s.start)
    val rate = s.savingsRate
    add(
        Slide(
            "YOUR MONEY · YOUR STORY", if (s.kind == ReportKind.MONTH) "$title Wrapped" else "$title: your year in money",
            { formatMoney((s.retained * it).toLong()) },
            (if (s.retained >= 0) "You kept this much of your income" else "You spent this much more than you earned") +
                ". Income ${formatMoney(s.income)}, expenses ${formatMoney(s.expenses)}, ${s.transactionCount} transactions."
        )
    )
    s.topCategories.firstOrNull()?.let {
        add(Slide("YOUR TOP CATEGORY", it.category, { f -> formatMoney((it.amount * f).toLong()) }, "%.1f%% of your total expenses went here.".format(it.percent)))
    }
    s.expenseChangePercent?.let { change ->
        val gap = kotlin.math.abs(s.expenses - (s.previousExpenses ?: 0L))
        add(
            Slide(
                if (change <= 0) "PERIOD IMPROVEMENT" else "SPENDING WENT UP",
                "%.0f%% ".format(kotlin.math.abs(change)) + if (change <= 0) "less spending" else "more spending",
                { f -> formatMoney((gap * f).toLong()) },
                (if (change <= 0) "You spent this much less" else "You spent this much more") + " than the period before."
            )
        )
    }
    add(
        Slide(
            "QUIET DAYS", "${s.noSpendDays} days", { f -> "${(s.noSpendDays * f).toInt()} of ${s.daysCounted}" },
            "Days with no recorded spending." + if (s.longestNoSpendStreak > 1) " Longest run: ${s.longestNoSpendStreak} days." else ""
        )
    )
    if (s.smallCount > 0) {
        add(Slide("SMALL PURCHASES ADD UP", "${s.smallCount} purchases", { f -> formatMoney((s.smallTotal * f).toLong()) }, "Spent on individual purchases below Rs 100."))
    }
    s.biggest?.let {
        add(Slide("BIGGEST PURCHASE", it.description.ifBlank { it.category }, { f -> formatMoney((it.amountMinor * f).toLong()) }, "Your single largest expense."))
    }
    val more = buildList {
        if (s.settlementsReceived > 0) add("${formatMoney(s.settlementsReceived)} came back from others.")
        if (s.settlementsRepaid > 0) add("You repaid ${formatMoney(s.settlementsRepaid)}.")
        if (s.projectRevenue > 0) add("Projects earned ${formatMoney(s.projectRevenue - s.projectExpenses)} profit.")
        addAll(s.milestones)
    }
    if (more.isNotEmpty() || rate != null) {
        add(
            Slide(
                "MILESTONES", rate?.let { "%.0f%% kept".format(it) } ?: "Highlights",
                { f -> if (rate != null) "%.0f%%".format(rate * f) else "" }, more.joinToString("\n")
            )
        )
    }
}

@Composable
private fun WrappedDialog(stats: ReportStats, onClose: () -> Unit) {
    val pages = remember(stats) { slides(stats) }
    val pager = rememberPagerState { pages.size }
    val colors = listOf(Color(0xFF0B6E4F), Color(0xFF1565C0), Color(0xFF8E24AA), Color(0xFFE65100), Color(0xFF00838F), Color(0xFF455A64))
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { index ->
                val slide = pages[index]
                val progress by animateFloatAsState(if (pager.currentPage == index) 1f else 0f, tween(900), label = "count")
                val shade = colors[index % colors.size]
                Column(
                    Modifier.fillMaxSize().background(Color.Black)
                        .background(Brush.verticalGradient(listOf(shade, androidx.compose.ui.graphics.lerp(shade, Color.Black, 0.45f), Color.Black)))
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(slide.kicker, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(16.dp))
                    Text(slide.headline, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold, lineHeight = 46.sp)
                    Spacer(Modifier.height(20.dp))
                    Text(slide.value(progress), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(16.dp))
                    Text(slide.detail, color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp, lineHeight = 26.sp)
                }
            }
            Text(
                "${pager.currentPage + 1} / ${pages.size}",
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp)
            )
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp)) {
                Text("Close", color = Color.White)
            }
        }
    }
}
