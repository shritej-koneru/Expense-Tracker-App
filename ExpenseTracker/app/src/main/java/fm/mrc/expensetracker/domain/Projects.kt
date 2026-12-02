package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Client
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Money figures for one project, in paise. Tax is not taken off: this is profit before tax. */
data class ProjectStats(
    val received: Long,
    val expenses: Long,
    val profit: Long,
    /** Agreed amount not yet received; never negative, and 0 when no amount was agreed. */
    val outstanding: Long,
    /** Profit as a share of what was received, or null before anything is received. */
    val marginPercent: Double?,
    val overdue: Boolean
)

fun projectStats(project: Project, transactions: List<Transaction>, today: LocalDate): ProjectStats {
    val own = transactions.filter { it.projectId == project.id }
    val received = own.filter { it.isIncome }.sumOf { it.amountMinor }
    val expenses = own.filterNot { it.isIncome }.sumOf { it.amountMinor }
    val outstanding = maxOf(project.agreedMinor - received, 0)
    return ProjectStats(
        received = received,
        expenses = expenses,
        profit = received - expenses,
        outstanding = outstanding,
        marginPercent = if (received > 0) (received - expenses) * 100.0 / received else null,
        overdue = outstanding > 0 && project.dueDay != 0L && project.dueDay < today.toEpochDay()
    )
}

/** Totals over the projects given (usually the unarchived ones). */
data class ProjectTotals(val received: Long, val expenses: Long, val profit: Long, val pending: Long)

fun projectTotals(projects: List<Project>, transactions: List<Transaction>, today: LocalDate): ProjectTotals {
    val all = projects.map { projectStats(it, transactions, today) }
    val received = all.sumOf { it.received }
    val expenses = all.sumOf { it.expenses }
    return ProjectTotals(received, expenses, received - expenses, all.sumOf { it.outstanding })
}

/** Projects with money overdue, for the reminder on Home. */
fun overdueProjects(projects: List<Project>, transactions: List<Transaction>, today: LocalDate): Int =
    projects.count { !it.archived && projectStats(it, transactions, today).overdue }

/** A plain text summary of one project that can be shared or pasted into a message. */
fun projectReport(
    project: Project,
    client: Client?,
    transactions: List<Transaction>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): String {
    val stats = projectStats(project, transactions, today)
    val day = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    fun line(t: Transaction) = "  " + Instant.ofEpochSecond(t.date).atZone(zone).toLocalDate().format(day) + "  " +
        t.description.ifBlank { t.category } + "  " + formatMoney(t.amountMinor)
    val own = transactions.filter { it.projectId == project.id }.sortedBy { it.date }
    return buildString {
        appendLine(project.name + if (project.completed) " (completed)" else "")
        if (client != null) appendLine("Client: ${client.name}")
        if (project.agreedMinor > 0) appendLine("Agreed amount: ${formatMoney(project.agreedMinor)}")
        appendLine("Received: ${formatMoney(stats.received)}")
        if (project.agreedMinor > 0) appendLine("Outstanding: ${formatMoney(stats.outstanding)}")
        appendLine("Expenses: ${formatMoney(stats.expenses)}")
        if (project.budgetMinor > 0) appendLine("Expense budget: ${formatMoney(project.budgetMinor)}")
        appendLine("Profit before tax: ${formatMoney(stats.profit)}")
        stats.marginPercent?.let { appendLine("Profit margin: ${"%.1f".format(it)}%") }
        val income = own.filter { it.isIncome }
        val costs = own.filterNot { it.isIncome }
        if (income.isNotEmpty()) {
            appendLine()
            appendLine("Payments received")
            income.forEach { appendLine(line(it)) }
        }
        if (costs.isNotEmpty()) {
            appendLine()
            appendLine("Expenses")
            costs.forEach { appendLine(line(it)) }
        }
    }.trimEnd()
}
