@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.domain.StyledComponent
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.Totals
import fm.mrc.expensetracker.domain.allMonths
import fm.mrc.expensetracker.domain.byCategory
import fm.mrc.expensetracker.domain.dailyAverage
import fm.mrc.expensetracker.domain.dailySpend
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.inMonth
import fm.mrc.expensetracker.domain.monthlyTotals
import fm.mrc.expensetracker.domain.previousSpend
import fm.mrc.expensetracker.domain.runningBalance
import fm.mrc.expensetracker.domain.totals
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Analytics for one month, or for everything from the first record to now. */
@Composable
fun InsightsScreen(
    all: List<Transaction>,
    recurring: List<Recurring>,
    taxPercent: Int,
    onTaxPercentChange: (Int) -> Unit,
    aiCard: @Composable () -> Unit,
    allTime: Boolean,
    onAllTimeChange: (Boolean) -> Unit,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    onOpenReports: () -> Unit,
    insightsCard: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val today = LocalDate.now()
    val rows = remember(all, allTime, month) { if (allTime) all else all.inMonth(month) }
    val totals = rows.totals()
    val everyMonth = remember(all) { allMonths(all, today) }
    val trendMonths = if (allTime) everyMonth else (5L downTo 0L).map { month.minusMonths(it) }
    val trend = remember(all, trendMonths) { monthlyTotals(all, trendMonths) }
    // A line from before the first record would only be a flat run of zeros.
    val balanceMonths = trendMonths.filter { it >= everyMonth.first() }
    val balances = remember(all, balanceMonths) { runningBalance(all, balanceMonths) }
    val monthName = DateTimeFormatter.ofPattern("MMM yyyy")
    val tapHaptic = rememberTapHaptic()

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .animateContentSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy((LocalCustomization.current.layout.density.gap + 2).dp)
    ) {
        insightsCard()
        SectionCard("Money Wrapped and reports") {
            Text("Monthly and yearly summaries, a spending heatmap, and sharing as image, PDF or CSV.")
            androidx.compose.material3.Button(onClick = onOpenReports, modifier = Modifier.fillMaxWidth()) {
                Text("Open reports")
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false to "By month", true to "All time").forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = allTime == value,
                    onClick = {
                        tapHaptic()
                        onAllTimeChange(value)
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, 2)
                ) { Text(label) }
            }
        }
        if (allTime) {
            Text(
                "${everyMonth.first().format(monthName)} to ${everyMonth.last().format(monthName)} · " +
                    "${all.size} transactions",
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            MonthSelector(month, onMonthChange)
        }

        OverviewCard(totals)

        SectionCard("Spending by category", component = StyledComponent.CHARTS) {
            val data = rows.byCategory(isIncome = false)
            if (data.none { it.second > 0 }) Text("No spending in this period.")
            else CategoryDonut(data, isIncome = false)
        }
        if (!allTime && totals.expense > 0) {
            SectionCard("Daily spending", component = StyledComponent.CHARTS) { DailyBars(month, dailySpend(all, month)) }
        }
        SectionCard("Income by category", component = StyledComponent.CHARTS) {
            val data = rows.byCategory(isIncome = true)
            if (data.none { it.second > 0 }) Text("No income in this period.")
            else CategoryDonut(data, isIncome = true)
        }
        SectionCard(
            if (allTime) "Month by month" else "Last 6 months",
            component = StyledComponent.CHARTS
        ) { MonthlyBars(trend) }
        if (balanceMonths.size >= 2) {
            SectionCard("Balance over time", component = StyledComponent.CHARTS) { BalanceLine(balanceMonths, balances) }
        }

        if (totals.expense > 0) {
            SectionCard("Spending habits") {
                val biggest = rows.filter { !it.isIncome }.maxByOrNull { it.amountMinor }
                if (allTime) {
                    LabelledAmount(
                        "Average per month",
                        formatMoney(totals.expense / everyMonth.size),
                        expenseColor()
                    )
                } else {
                    if (month <= YearMonth.from(today)) {
                        LabelledAmount(
                            "Average per day",
                            formatMoney(dailyAverage(totals.expense, month, today)),
                            expenseColor()
                        )
                    }
                    val previous = previousSpend(all, month, today)
                    if (previous > 0) {
                        LabelledAmount(
                            if (month == YearMonth.from(today)) "Same days last month"
                            else "The month before",
                            formatMoney(previous),
                            expenseColor()
                        )
                    }
                }
                biggest?.let {
                    LabelledAmount(
                        "Biggest: " + it.description.ifBlank { it.category },
                        formatMoney(it.amountMinor),
                        expenseColor()
                    )
                }
            }
        }

        // These look at a single month, or at today, so they stay out of the all-time view.
        if (!allTime) {
            WhatChangedCard(all, month, today)
            if (month == YearMonth.from(today)) SafeToSpendCard(all, recurring, today)
            aiCard()
        }
        CushionCard(all, today)
        if (!allTime) TaxCard(all, month, taxPercent, onTaxPercentChange)
    }
}

@Composable
private fun OverviewCard(totals: Totals) {
    SectionCard("Where you stand") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SavingsRing(totals.savingsRate)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Figure("Income", totals.income, true)
                Figure("Spent", totals.expense, false)
                Figure(
                    if (totals.net >= 0) "Saved" else "Overspent by",
                    abs(totals.net),
                    totals.net >= 0
                )
            }
        }
    }
}

@Composable
private fun Figure(label: String, amount: Long, good: Boolean) {
    Column(Modifier.padding(vertical = 3.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        AnimatedMoneyText(
            amountMinor = amount,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (good) incomeColor() else expenseColor()
        )
    }
}
