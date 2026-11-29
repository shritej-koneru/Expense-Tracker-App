package fm.mrc.expensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.byCategory
import fm.mrc.expensetracker.domain.dailyAverage
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.inMonth
import fm.mrc.expensetracker.domain.previousSpend
import fm.mrc.expensetracker.domain.totals
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
fun InsightsScreen(
    all: List<Transaction>,
    recurring: List<Recurring>,
    taxPercent: Int,
    onTaxPercentChange: (Int) -> Unit,
    aiCard: @Composable () -> Unit,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = all.inMonth(month)
    val totals = rows.totals()
    val today = LocalDate.now()

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MonthSelector(month, onMonthChange)

        SectionCard("Where you stand") {
            LabelledAmount("Income", formatMoney(totals.income), incomeColor())
            LabelledAmount("Spent", formatMoney(totals.expense), expenseColor())
            LabelledAmount(
                if (totals.net >= 0) "Saved" else "Overspent by",
                formatMoney(abs(totals.net)),
                if (totals.net >= 0) incomeColor() else expenseColor()
            )
            totals.savingsRate?.let { LabelledAmount("Savings rate", "$it%") }
        }

        if (month == YearMonth.from(today)) SafeToSpendCard(all, recurring, today)
        aiCard()

        if (totals.expense > 0) {
            SectionCard("Spending habits") {
                val previous = previousSpend(all, month, today)
                val period = if (month == YearMonth.from(today)) {
                    "the same days last month"
                } else {
                    "the month before"
                }
                val change = totals.expense - previous
                Text(
                    when {
                        previous == 0L -> "No spending in $period to compare with."
                        change == 0L -> "You spent the same as in $period."
                        else -> "You spent ${formatMoney(abs(change))} " +
                            (if (change > 0) "more" else "less") + " than in $period."
                    },
                    Modifier.padding(bottom = 8.dp)
                )
                if (month <= YearMonth.from(today)) {
                    LabelledAmount(
                        "Average per day",
                        formatMoney(dailyAverage(totals.expense, month, today))
                    )
                }
                rows.filter { !it.isIncome }.maxByOrNull { it.amountMinor }?.let {
                    LabelledAmount(
                        "Biggest expense: " + it.description.ifBlank { it.category },
                        formatMoney(it.amountMinor)
                    )
                }
            }
        }

        WhatChangedCard(all, month, today)
        CategoryBreakdown("Spending by category", rows.byCategory(isIncome = false), isIncome = false)
        CategoryBreakdown("Income by category", rows.byCategory(isIncome = true), isIncome = true)
        SixMonthTrend(all, month)
        CushionCard(all, today)
        TaxCard(all, month, taxPercent, onTaxPercentChange)
    }
}

@Composable
private fun CategoryBreakdown(title: String, data: List<Pair<String, Long>>, isIncome: Boolean) {
    SectionCard(title) {
        if (data.isEmpty()) Text("Nothing recorded this month.")
        val total = data.sumOf { it.second }
        val color = if (isIncome) incomeColor() else expenseColor()
        data.forEach { (category, value) ->
            // total is above zero here unless old data holds zero or negative amounts.
            val share = if (total > 0) " (${value * 100 / total}%)" else ""
            LabelledAmount(category + share, formatMoney(value))
            AmountBar(value, total, color)
        }
    }
}

@Composable
private fun SixMonthTrend(all: List<Transaction>, month: YearMonth) {
    val months = (5L downTo 0L).map { month.minusMonths(it) }
    val totals = months.map { all.inMonth(it).totals() }
    val max = totals.maxOf { maxOf(it.income, it.expense) }

    SectionCard("Last 6 months") {
        months.zip(totals).forEach { (each, sum) ->
            Text(
                each.format(DateTimeFormatter.ofPattern("MMM yyyy")),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 8.dp)
            )
            LabelledAmount("Income", formatMoney(sum.income), incomeColor())
            AmountBar(sum.income, max, incomeColor())
            LabelledAmount("Spent", formatMoney(sum.expense), expenseColor())
            AmountBar(sum.expense, max, expenseColor())
        }
    }
}
