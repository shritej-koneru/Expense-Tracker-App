package fm.mrc.expensetracker.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.categoryChanges
import fm.mrc.expensetracker.domain.cushion
import fm.mrc.expensetracker.domain.financialYearStart
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.freelanceIncome
import fm.mrc.expensetracker.domain.percentOf
import fm.mrc.expensetracker.domain.spendingPlan
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
fun SafeToSpendCard(all: List<Transaction>, recurring: List<Recurring>, today: LocalDate) {
    val plan = spendingPlan(all, recurring, today)
    SectionCard("Safe to spend") {
        if (plan.available > 0) {
            AnimatedMoneyText(
                amountMinor = plan.perDay,
                style = MaterialTheme.typography.headlineSmall,
                color = incomeColor()
            )
            LabelledAmount("Per day for the next ${plan.daysLeft} day(s)", formatMoney(plan.available))
        } else {
            Text(
                "Nothing spare from this month's income.",
                color = expenseColor(),
                style = MaterialTheme.typography.titleMedium
            )
            if (plan.available < 0) LabelledAmount("Short by", formatMoney(-plan.available))
        }
        LabelledAmount("Recurring still to pay", formatMoney(plan.stillToPay), expenseColor())
        LabelledAmount(
            "Month-end spending at this pace",
            formatMoney(plan.projectedSpend),
            expenseColor()
        )
        Hint(
            "Uses income received this month, less what you spent and recurring expenses still " +
                "due. Earlier savings are not counted. The pace estimate swings early in the " +
                "month or after a large bill."
        )
    }
}

@Composable
fun WhatChangedCard(all: List<Transaction>, month: YearMonth, today: LocalDate) {
    val changes = categoryChanges(all, month, today).take(5)
    if (changes.isEmpty()) return
    val running = month == YearMonth.from(today)
    val before = if (running) "Same days last month" else "Month before"
    val now = if (running) "This month" else "This period"
    // One scale for every row, so bar lengths can be compared with each other.
    val max = changes.maxOf { maxOf(it.now, it.before) }
    SectionCard("What changed in spending") {
        changes.forEach {
            Column(Modifier.padding(bottom = 12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(it.category, style = MaterialTheme.typography.titleSmall)
                    Text(
                        (if (it.difference > 0) "\u25b2 " else "\u25bc ") +
                            formatMoney(abs(it.difference)) +
                            if (it.difference > 0) " more" else " less",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                // Every figure here is money spent, so each one is shown in the spending colour.
                LabelledAmount(now, formatMoney(it.now), expenseColor())
                AmountBar(it.now, max, chartSpend())
                LabelledAmount(before, formatMoney(it.before), expenseColor())
                AmountBar(it.before, max, chartSpend().copy(alpha = 0.45f))
            }
        }
    }
}

@Composable
fun CushionCard(all: List<Transaction>, today: LocalDate) {
    val result = cushion(all, today)
    SectionCard("Freelance cushion") {
        if (result == null) {
            Text("This appears once you have records from a finished month in the last six.")
            return@SectionCard
        }
        LabelledAmount("Average income a month", formatMoney(result.averageIncome), incomeColor())
        LabelledAmount("Average spending a month", formatMoney(result.averageSpend), expenseColor())
        LabelledAmount("Balance today", formatMoney(result.balance))
        result.monthsCovered?.let {
            Text(
                "Your balance covers about ${String.format(Locale.US, "%.1f", it)} months " +
                    "of spending with no new income.",
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Hint(
            "Based on ${result.months} finished month(s). The balance only includes what you " +
                "have recorded in this app."
        )
    }
}

@Composable
fun TaxCard(
    all: List<Transaction>,
    month: YearMonth,
    percent: Int,
    onPercentChange: (Int) -> Unit
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    SectionCard("Tax set-aside", modifier = Modifier.animateContentSize()) {
        if (percent == 0) {
            Text("Choose a share of your freelance income to keep aside.")
        } else {
            val yearStart = financialYearStart(month)
            val thisMonth = all.freelanceIncome(month, month)
            val thisYear = all.freelanceIncome(yearStart, month)
            LabelledAmount("This month ($percent%)", formatMoney(percentOf(thisMonth, percent)))
            LabelledAmount(
                "Since April ${yearStart.year}",
                formatMoney(percentOf(thisYear, percent))
            )
            Hint("Your own rule applied to Freelance income. It is not a tax calculation.")
        }
        TextButton(onClick = { editing = true }) {
            Text(if (percent == 0) "Set percentage" else "Change percentage")
        }
    }

    if (editing) {
        var text by rememberSaveable { mutableStateOf(if (percent == 0) "" else "$percent") }
        val value = text.toIntOrNull()?.takeIf { it in 0..100 }
        val focus = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Set-aside percentage") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(3) },
                    label = { Text("0 to 100. Zero turns it off") },
                    isError = text.isNotEmpty() && value == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.focusRequester(focus)
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onPercentChange(value ?: 0)
                        editing = false
                    },
                    enabled = value != null
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } }
        )
    }
}
