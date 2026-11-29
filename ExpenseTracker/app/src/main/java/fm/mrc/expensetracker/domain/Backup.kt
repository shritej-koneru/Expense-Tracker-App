package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.PendingPayment
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Transaction
import org.json.JSONArray
import org.json.JSONObject

data class BackupData(
    val transactions: List<Transaction>,
    val budgets: List<Budget>,
    val recurring: List<Recurring>,
    val pending: List<PendingPayment>,
    val taxPercent: Int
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
    })
    .put("budgets", data.budgets.toJsonArray {
        put("category", it.category).put("limitMinor", it.limitMinor)
    })
    .put("recurring", data.recurring.toJsonArray {
        put("id", it.id).put("name", it.name).put("amountMinor", it.amountMinor)
            .put("isIncome", it.isIncome).put("category", it.category)
            .put("dayOfMonth", it.dayOfMonth).put("nextDue", it.nextDue)
    })
    .put("pending", data.pending.toJsonArray {
        put("id", it.id).put("client", it.client).put("amountMinor", it.amountMinor)
            .put("dueDay", it.dueDay)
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
                date = whole("date", -MAX_SECONDS..MAX_SECONDS)
            )
        },
        budgets = root.list("budgets") { Budget(text("category"), whole("limitMinor", positive)) },
        recurring = root.list("recurring") {
            Recurring(
                id = whole("id", ids),
                name = text("name"),
                amountMinor = whole("amountMinor", positive),
                isIncome = flag("isIncome"),
                category = text("category"),
                dayOfMonth = whole("dayOfMonth", 1L..31L).toInt(),
                nextDue = whole("nextDue", -MAX_DAYS..MAX_DAYS)
            )
        },
        pending = root.list("pending") {
            PendingPayment(
                id = whole("id", ids),
                client = text("client"),
                amountMinor = whole("amountMinor", positive),
                dueDay = whole("dueDay", -MAX_DAYS..MAX_DAYS)
            )
        },
        taxPercent = root.whole("taxPercent", 0L..100L).toInt()
    )
    requireUnique(data.transactions.map { it.id })
    requireUnique(data.budgets.map { it.category })
    requireUnique(data.recurring.map { it.id })
    requireUnique(data.pending.map { it.id })
    return data
}
