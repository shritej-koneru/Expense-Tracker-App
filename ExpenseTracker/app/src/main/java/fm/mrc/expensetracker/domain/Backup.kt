package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Client
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.PendingPayment
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.data.Transfer
import org.json.JSONArray
import org.json.JSONObject

data class BackupData(
    val transactions: List<Transaction>,
    val budgets: List<Budget>,
    val recurring: List<Recurring>,
    val pending: List<PendingPayment>,
    val taxPercent: Int,
    val spaces: List<Space> = listOf(DEFAULT_SPACE),
    val transfers: List<Transfer> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val debts: List<Debt> = emptyList(),
    val repayments: List<Repayment> = emptyList(),
    val clients: List<Client> = emptyList(),
    val projects: List<Project> = emptyList()
)

private const val APP = "manual-expense-tracker"
private const val FORMAT = 1
private const val MAX_SECONDS = 100_000_000_000L // far future, still a valid date
private const val MAX_DAYS = 1_000_000L

private fun <T> List<T>.toJsonArray(write: JSONObject.(T) -> Unit): JSONArray {
    val array = JSONArray()
    forEach { item -> array.put(JSONObject().also { it.write(item) }) }
    return array
}

fun toBackupJson(data: BackupData): String = JSONObject()
    .put("app", APP)
    .put("format", FORMAT)
    .put("taxPercent", data.taxPercent)
    .put("transactions", data.transactions.toJsonArray {
        put("id", it.id).put("description", it.description).put("amountMinor", it.amountMinor)
            .put("isIncome", it.isIncome).put("category", it.category).put("date", it.date)
            .put("spaceId", it.spaceId).put("projectId", it.projectId)
    })
    .put("budgets", data.budgets.toJsonArray {
        put("category", it.category).put("limitMinor", it.limitMinor).put("spaceId", it.spaceId)
    })
    .put("recurring", data.recurring.toJsonArray {
        put("id", it.id).put("name", it.name).put("amountMinor", it.amountMinor)
            .put("isIncome", it.isIncome).put("category", it.category)
            .put("dayOfMonth", it.dayOfMonth).put("nextDue", it.nextDue).put("spaceId", it.spaceId)
    })
    .put("pending", data.pending.toJsonArray {
        put("id", it.id).put("client", it.client).put("amountMinor", it.amountMinor)
            .put("dueDay", it.dueDay).put("spaceId", it.spaceId)
    })
    .put("spaces", data.spaces.toJsonArray {
        put("id", it.id).put("name", it.name).put("color", it.color)
            .put("openingMinor", it.openingMinor).put("goalMinor", it.goalMinor)
    })
    .put("transfers", data.transfers.toJsonArray {
        put("id", it.id).put("fromSpace", it.fromSpace).put("toSpace", it.toSpace)
            .put("amountMinor", it.amountMinor).put("date", it.date).put("note", it.note)
    })
    .put("goals", data.goals.toJsonArray {
        put("id", it.id).put("name", it.name).put("color", it.color).put("targetMinor", it.targetMinor)
            .put("savedMinor", it.savedMinor).put("deadlineDay", it.deadlineDay).put("priority", it.priority)
            .put("paused", it.paused).put("completed", it.completed).put("spaceId", it.spaceId)
    })
    .put("debts", data.debts.toJsonArray {
        put("id", it.id).put("person", it.person).put("amountMinor", it.amountMinor).put("lent", it.lent)
            .put("note", it.note).put("date", it.date).put("dueDay", it.dueDay).put("spaceId", it.spaceId)
    })
    .put("clients", data.clients.toJsonArray {
        put("id", it.id).put("name", it.name).put("contact", it.contact).put("spaceId", it.spaceId)
    })
    .put("projects", data.projects.toJsonArray {
        put("id", it.id).put("name", it.name).put("clientId", it.clientId).put("agreedMinor", it.agreedMinor)
            .put("budgetMinor", it.budgetMinor).put("dueDay", it.dueDay).put("completed", it.completed)
            .put("archived", it.archived).put("spaceId", it.spaceId)
    })
    .put("repayments", data.repayments.toJsonArray {
        put("id", it.id).put("debtId", it.debtId).put("amountMinor", it.amountMinor).put("date", it.date)
    })
    .toString(2)

/** A whole number. org.json would otherwise silently cut decimals off. */
private fun JSONObject.whole(key: String, range: LongRange): Long {
    val value = get(key)
    require(value is Int || value is Long) { "$key is not a whole number" }
    val number = (value as Number).toLong()
    require(number in range) { "$key is out of range" }
    return number
}

/** Files from before Spaces have no space id: everything in them belongs to Space 1. */
private fun JSONObject.spaceId(key: String = "spaceId"): Long =
    if (has(key)) whole(key, 1L..Long.MAX_VALUE) else 1L

private fun JSONObject.text(key: String): String =
    requireNotNull(get(key) as? String) { "$key is not text" }

private fun JSONObject.flag(key: String): Boolean =
    requireNotNull(get(key) as? Boolean) { "$key is not true or false" }

private fun <T> JSONObject.list(key: String, read: JSONObject.() -> T): List<T> {
    val array = getJSONArray(key)
    return List(array.length()) { array.getJSONObject(it).read() }
}

private fun requireUnique(keys: List<Any>) =
    require(keys.size == keys.toSet().size) { "The file repeats a record" }

/** Checks the whole file before anything is replaced. Throws if any part of it is wrong. */
fun parseBackup(json: String): BackupData {
    val root = JSONObject(json)
    require(root.optString("app") == APP) { "Not an Expense Tracker backup" }
    require(root.optInt("format") == FORMAT) { "Made by a different app version" }

    val ids = 1L..Long.MAX_VALUE
    val positive = 1L..Long.MAX_VALUE / 1000
    // Version 1 accepted zero and negative amounts, so transactions must allow them.
    val anyAmount = -Long.MAX_VALUE / 1000..Long.MAX_VALUE / 1000

    val data = BackupData(
        transactions = root.list("transactions") {
            Transaction(
                id = whole("id", ids),
                description = text("description"),
                amountMinor = whole("amountMinor", anyAmount),
                isIncome = flag("isIncome"),
                category = text("category"),
                date = whole("date", -MAX_SECONDS..MAX_SECONDS),
                spaceId = spaceId(),
                projectId = if (has("projectId")) whole("projectId", 0L..Long.MAX_VALUE) else 0L
            )
        },
        budgets = root.list("budgets") { Budget(text("category"), whole("limitMinor", positive), spaceId()) },
        recurring = root.list("recurring") {
            Recurring(
                id = whole("id", ids),
                name = text("name"),
                amountMinor = whole("amountMinor", positive),
                isIncome = flag("isIncome"),
                category = text("category"),
                dayOfMonth = whole("dayOfMonth", 1L..31L).toInt(),
                nextDue = whole("nextDue", -MAX_DAYS..MAX_DAYS),
                spaceId = spaceId()
            )
        },
        pending = root.list("pending") {
            PendingPayment(
                id = whole("id", ids),
                client = text("client"),
                amountMinor = whole("amountMinor", positive),
                dueDay = whole("dueDay", -MAX_DAYS..MAX_DAYS),
                spaceId = spaceId()
            )
        },
        taxPercent = root.whole("taxPercent", 0L..100L).toInt(),
        spaces = if (!root.has("spaces")) listOf(DEFAULT_SPACE) else root.list("spaces") {
            Space(
                id = whole("id", ids),
                name = text("name"),
                color = whole("color", 0L..0xFFFFFFFFL),
                openingMinor = whole("openingMinor", anyAmount),
                goalMinor = whole("goalMinor", 0L..Long.MAX_VALUE / 1000)
            )
        },
        transfers = if (!root.has("transfers")) emptyList() else root.list("transfers") {
            Transfer(
                id = whole("id", ids),
                fromSpace = whole("fromSpace", ids),
                toSpace = whole("toSpace", ids),
                amountMinor = whole("amountMinor", positive),
                date = whole("date", -MAX_SECONDS..MAX_SECONDS),
                note = text("note")
            )
        },
        goals = if (!root.has("goals")) emptyList() else root.list("goals") {
            Goal(
                id = whole("id", ids),
                name = text("name"),
                color = whole("color", 0L..0xFFFFFFFFL),
                targetMinor = whole("targetMinor", positive),
                savedMinor = whole("savedMinor", 0L..Long.MAX_VALUE / 1000),
                deadlineDay = whole("deadlineDay", 0L..MAX_DAYS),
                priority = whole("priority", 0L..2L).toInt(),
                paused = flag("paused"),
                completed = flag("completed"),
                spaceId = spaceId()
            )
        },
        debts = if (!root.has("debts")) emptyList() else root.list("debts") {
            Debt(
                id = whole("id", ids),
                person = text("person"),
                amountMinor = whole("amountMinor", positive),
                lent = flag("lent"),
                note = text("note"),
                date = whole("date", -MAX_SECONDS..MAX_SECONDS),
                dueDay = whole("dueDay", 0L..MAX_DAYS),
                spaceId = spaceId()
            )
        },
        clients = if (!root.has("clients")) emptyList() else root.list("clients") {
            Client(id = whole("id", ids), name = text("name"), contact = text("contact"), spaceId = spaceId())
        },
        projects = if (!root.has("projects")) emptyList() else root.list("projects") {
            Project(
                id = whole("id", ids),
                name = text("name"),
                clientId = whole("clientId", 0L..Long.MAX_VALUE),
                agreedMinor = whole("agreedMinor", 0L..Long.MAX_VALUE / 1000),
                budgetMinor = whole("budgetMinor", 0L..Long.MAX_VALUE / 1000),
                dueDay = whole("dueDay", 0L..MAX_DAYS),
                completed = flag("completed"),
                archived = flag("archived"),
                spaceId = spaceId()
            )
        },
        repayments = if (!root.has("repayments")) emptyList() else root.list("repayments") {
            Repayment(
                id = whole("id", ids),
                debtId = whole("debtId", ids),
                amountMinor = whole("amountMinor", positive),
                date = whole("date", -MAX_SECONDS..MAX_SECONDS)
            )
        }
    )
    requireUnique(data.goals.map { it.id })
    requireUnique(data.debts.map { it.id })
    requireUnique(data.repayments.map { it.id })
    // A repayment needs its debt, and a debt cannot be repaid more than it was.
    require(data.repayments.all { r -> data.debts.any { it.id == r.debtId } }) { "A repayment has no debt" }
    require(data.debts.all { it.outstanding(data.repayments) >= 0 }) { "A debt is repaid more than it was" }
    require(data.debts.all { it.spaceId in data.spaces.map { s -> s.id } }) { "A debt is in an unknown Space" }
    requireUnique(data.transactions.map { it.id })
    requireUnique(data.budgets.map { it.spaceId to it.category })
    requireUnique(data.recurring.map { it.id })
    requireUnique(data.pending.map { it.id })
    requireUnique(data.transfers.map { it.id })
    requireUnique(data.spaces.map { it.id })
    require(data.spaces.isNotEmpty()) { "The file has no Spaces" }
    val known = data.spaces.map { it.id }.toSet()
    require(data.transactions.all { it.spaceId in known }) { "A transaction is in an unknown Space" }
    require(data.recurring.all { it.spaceId in known }) { "A recurring payment is in an unknown Space" }
    require(data.pending.all { it.spaceId in known }) { "A pending payment is in an unknown Space" }
    require(data.budgets.all { it.spaceId in known }) { "A budget is in an unknown Space" }
    require(data.goals.all { it.spaceId in known }) { "A goal is in an unknown Space" }
    require(data.transfers.all { it.fromSpace in known && it.toSpace in known && it.fromSpace != it.toSpace }) {
        "A transfer uses an unknown Space"
    }
    requireUnique(data.clients.map { it.id })
    requireUnique(data.projects.map { it.id })
    require(data.clients.all { it.spaceId in known }) { "A client is in an unknown Space" }
    require(data.projects.all { it.spaceId in known }) { "A project is in an unknown Space" }
    val clientIds = data.clients.map { it.id }.toSet()
    val projectIds = data.projects.map { it.id }.toSet()
    require(data.projects.all { it.clientId == 0L || it.clientId in clientIds }) { "A project has an unknown client" }
    require(data.transactions.all { it.projectId == 0L || it.projectId in projectIds }) {
        "A transaction belongs to an unknown project"
    }
    return data
}
