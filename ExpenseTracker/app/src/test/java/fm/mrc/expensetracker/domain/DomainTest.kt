package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.PendingPayment
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Transaction
import org.junit.Assert.assertEquals
import fm.mrc.expensetracker.domain.DEFAULT_SPACE
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class DomainTest {
    private val india = ZoneId.of("Asia/Kolkata")

    private fun tx(
        amountMinor: Long,
        isIncome: Boolean = false,
        at: LocalDateTime = LocalDateTime.of(2026, 11, 10, 12, 0),
        category: String = "Food",
        description: String = ""
    ) = Transaction(0, description, amountMinor, isIncome, category, at.toEpochSecond(india))

    @Test
    fun parsesNormalAndGroupedAmounts() {
        assertEquals(150000L, parseAmount("1500"))
        assertEquals(150000L, parseAmount("1,500"))
        assertEquals(10000000L, parseAmount("1,00,000"))
        assertEquals(1999L, parseAmount(" 19.99 "))
        assertEquals(29L, parseAmount("0.29"))
        assertEquals(50L, parseAmount(".5"))
    }

    @Test
    fun rejectsBadAmounts() {
        val bad = listOf(
            "", " ", ".", ",", "0", "0.00", "-5", "NaN", "Infinity", "1e9", "1.234",
            "12,50", "1,5000", "abc", "1.2.3", "9999999999999999999999"
        )
        bad.forEach { assertNull("expected '$it' to be rejected", parseAmount(it)) }
    }

    @Test
    fun amountRoundTripsThroughTheInputField() {
        listOf(1L, 29L, 100L, 150055L, 4500000L).forEach {
            assertEquals(it, parseAmount(amountToInput(it)))
        }
    }

    @Test
    fun moneyIsShownInRupeesWhateverThePhoneRegionIs() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            val shown = formatMoney(150055)
            assertEquals(shown, "₹", shown.take(1))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun pickedDateKeepsTheDayAndTimeOnBothSidesOfUtc() {
        val current = LocalDateTime.of(2026, 11, 29, 21, 45)
        val pickerMillis = LocalDate.of(2026, 11, 16)
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val expected = LocalDateTime.of(2026, 11, 16, 21, 45)
        assertEquals(expected, withPickedDate(current, pickerMillis))
        // The saved instant reads back as the same day in a zone behind UTC too.
        val newYork = ZoneId.of("America/New_York")
        val saved = withPickedDate(current, pickerMillis).toEpochSecond(newYork)
        assertEquals(expected, tx(1).copy(date = saved).localDateTime(newYork))
    }

    @Test
    fun monthBoundariesFollowTheLocalZone() {
        val rows = listOf(
            tx(1, at = LocalDateTime.of(2026, 10, 31, 23, 59)),
            tx(2, at = LocalDateTime.of(2026, 11, 1, 0, 0))
        )
        assertEquals(listOf(2L), rows.inMonth(YearMonth.of(2026, 11), india).map { it.amountMinor })
    }

    @Test
    fun totalsAndSavingsRateShowOverspending() {
        val totals = listOf(tx(10000, isIncome = true), tx(15000)).totals()
        assertEquals(-5000L, totals.net)
        assertEquals(-50, totals.savingsRate)
        assertNull(listOf(tx(5)).totals().savingsRate)
    }

    @Test
    fun categoriesAreSummedLargestFirstPerType() {
        val rows = listOf(
            tx(100), tx(500, category = "Bills"), tx(250),
            tx(999, isIncome = true, category = "Salary")
        )
        assertEquals(listOf("Bills" to 500L, "Food" to 350L), rows.byCategory(isIncome = false))
    }

    @Test
    fun runningMonthIsComparedWithTheSameDaysOnly() {
        val rows = listOf(
            tx(100, at = LocalDateTime.of(2026, 10, 5, 9, 0)),
            tx(900, at = LocalDateTime.of(2026, 10, 25, 9, 0))
        )
        val november = YearMonth.of(2026, 11)
        assertEquals(100L, previousSpend(rows, november, LocalDate.of(2026, 11, 10), india))
        assertEquals(1000L, previousSpend(rows, november, LocalDate.of(2026, 12, 3), india))
    }

    @Test
    fun dailyAverageUsesElapsedDaysForTheRunningMonth() {
        val november = YearMonth.of(2026, 11)
        assertEquals(100L, dailyAverage(1000, november, LocalDate.of(2026, 11, 10)))
        assertEquals(100L, dailyAverage(3000, november, LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun searchMatchesNoteOrCategory() {
        val rows = listOf(tx(1, description = "Team lunch"), tx(2, category = "Software"))
        assertEquals(listOf(1L), rows.matching("LUNCH").map { it.amountMinor })
        assertEquals(listOf(2L), rows.matching(" soft ").map { it.amountMinor })
    }

    @Test
    fun csvQuotesTextAndBlocksSpreadsheetFormulas() {
        val rows = listOf(tx(150055, description = "=HYPERLINK(\"x\"), a"))
        assertEquals(
            "Date,Space,Type,Category,Description,Amount\r\n" +
                "2026-11-10 12:00,\"Main\",Expense,\"Food\",\"'=HYPERLINK(\"\"x\"\"), a\",1500.55\r\n",
            toCsv(rows, india, listOf(DEFAULT_SPACE))
        )
    }

    @Test
    fun sumsFollowOperatorOrder() {
        assertEquals(16500L, calculateAmount("120+45"))
        assertEquals(70000L, calculateAmount("250×3−50"))
        assertEquals(1100L, calculateAmount("5+2*3"))
        assertEquals(3333L, calculateAmount("100÷3"))
        assertEquals(150000L, calculateAmount("1,000+500"))
        assertEquals(500L, calculateAmount("5+0"))
        assertEquals(150000L, calculateAmount("1,500"))
        listOf("120+", "-5", "5−10", "5÷0", "5++2", "abc+1", "5-5").forEach {
            assertNull("expected '$it' to be rejected", calculateAmount(it))
        }
    }

    private fun rent(due: LocalDate, day: Int = due.dayOfMonth, amount: Long = 1000) =
        Recurring(1, "Rent", amount, false, "Bills", day, due.toEpochDay())

    @Test
    fun monthlyDueDateKeepsTheIntendedDay() {
        val january = LocalDate.of(2027, 1, 31)
        val february = followingDue(january, 31)
        assertEquals(LocalDate.of(2027, 2, 28), february)
        assertEquals(LocalDate.of(2027, 3, 31), followingDue(february, 31))
    }

    @Test
    fun unpaidRecurringCountsEveryMissedMonth() {
        val items = listOf(rent(LocalDate.of(2026, 9, 5)))
        assertEquals(3000L, unpaidRecurring(items, LocalDate.of(2026, 11, 30)))
        assertEquals(0L, unpaidRecurring(items, LocalDate.of(2026, 9, 4)))
    }

    @Test
    fun safeToSpendSetsAsideUnpaidBills() {
        val rows = listOf(
            tx(30000, isIncome = true, at = LocalDateTime.of(2026, 11, 1, 9, 0)),
            tx(5000, at = LocalDateTime.of(2026, 11, 5, 9, 0))
        )
        val plan = spendingPlan(
            rows, listOf(rent(LocalDate.of(2026, 11, 28), amount = 4000)),
            LocalDate.of(2026, 11, 21), india
        )
        assertEquals(21000L, plan.available)
        assertEquals(10, plan.daysLeft)
        assertEquals(2100L, plan.perDay)
        assertEquals(5000L * 30 / 21, plan.projectedSpend)
    }

    @Test
    fun categoryChangesAreSortedBySizeAndIncludeVanishedOnes() {
        val rows = listOf(
            tx(100, at = LocalDateTime.of(2026, 10, 3, 9, 0), category = "Food"),
            tx(900, at = LocalDateTime.of(2026, 10, 4, 9, 0), category = "Bills"),
            tx(400, at = LocalDateTime.of(2026, 11, 3, 9, 0), category = "Food")
        )
        val changes = categoryChanges(
            rows, YearMonth.of(2026, 11), LocalDate.of(2026, 11, 10), india
        )
        assertEquals(listOf("Bills" to -900L, "Food" to 300L),
            changes.map { it.category to it.difference })
    }

    @Test
    fun cushionAveragesFinishedMonthsIncludingEmptyOnes() {
        val rows = listOf(
            tx(9000, isIncome = true, at = LocalDateTime.of(2026, 9, 2, 9, 0)),
            tx(3000, at = LocalDateTime.of(2026, 9, 3, 9, 0))
        )
        val result = cushion(rows, LocalDate.of(2026, 11, 20), india)!!
        assertEquals(2, result.months)
        assertEquals(4500L, result.averageIncome)
        assertEquals(1500L, result.averageSpend)
        assertEquals(4.0, result.monthsCovered!!, 0.001)
        assertNull(cushion(rows, LocalDate.of(2026, 9, 20), india))
    }

    @Test
    fun cushionIgnoresABreakFromBeforeTheLastSixMonths() {
        val old = tx(9999, isIncome = true, at = LocalDateTime.of(2024, 11, 2, 9, 0))
        val today = LocalDate.of(2026, 11, 20)
        assertNull(cushion(listOf(old), today, india))
        val recent = tx(3000, at = LocalDateTime.of(2026, 10, 3, 9, 0))
        val result = cushion(listOf(old, recent), today, india)!!
        assertEquals(1, result.months)
        assertEquals(3000L, result.averageSpend)
    }

    @Test
    fun taxSetAsideUsesFreelanceIncomeFromApril() {
        val rows = listOf(
            tx(1000, true, LocalDateTime.of(2026, 3, 31, 9, 0), "Freelance"),
            tx(2000, true, LocalDateTime.of(2026, 4, 1, 9, 0), "Freelance"),
            tx(5000, true, LocalDateTime.of(2026, 11, 1, 9, 0), "Salary")
        )
        val march = YearMonth.of(2027, 3)
        assertEquals(YearMonth.of(2026, 4), financialYearStart(march))
        assertEquals(2000L, rows.freelanceIncome(financialYearStart(march), march, india))
        assertEquals(200L, percentOf(2000, 10))
    }

    private val backup = BackupData(
        transactions = listOf(
            Transaction(1, "Quote \" and ₹\nnew line", 150055, false, "Food", 1795000000),
            Transaction(7, "", -500, true, "Other", 1731715200)
        ),
        budgets = listOf(Budget("Food", 500000)),
        recurring = listOf(Recurring(2, "Rent", 1000000, false, "Bills", 31, 20700)),
        pending = listOf(PendingPayment(3, "Client", 4500000, 20750)),
        taxPercent = 10
    )

    @Test
    fun backupRestoresExactlyWhatWasSaved() {
        assertEquals(backup, parseBackup(toBackupJson(backup)))
    }

    @Test
    fun damagedOrForeignBackupsAreRejected() {
        val good = toBackupJson(backup)
        val bad = listOf(
            "", "not json", "{}", good.dropLast(20),
            good.replace("manual-expense-tracker", "another-app"),
            good.replace("\"format\": 1", "\"format\": 2"),
            good.replace("150055", "1500.55"),
            good.replace("150055", "\"150055\""),
            good.replace("\"id\": 7", "\"id\": 1"),
            good.replace("\"dayOfMonth\": 31", "\"dayOfMonth\": 32"),
            good.replace("\"taxPercent\": 10", "\"taxPercent\": 101"),
            good.replace("\"pending\"", "\"missing\"")
        )
        bad.forEach {
            assertThrows(Exception::class.java) { parseBackup(it) }
        }
    }

    @Test
    fun countingAnimationEndsOnTheExactAmount() {
        // 19331417 paise cannot be held by a Float, which showed it as ..16.
        listOf(19331417L, 16777217L, 99_999_999_999L, -19331417L, 0L).forEach {
            assertEquals(it, rollingAmount(0, it, 1f))
            assertEquals(it, rollingAmount(it, it, 0.37f))
        }
        assertEquals(100L, rollingAmount(100, 200, 0f))
        assertEquals(150L, rollingAmount(100, 200, 0.5f))
        assertEquals(99_999_999_999L, rollingAmount(99_999_999_999L, 5, 0f))
    }
}
