package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Debt
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.data.Project
import fm.mrc.expensetracker.data.Recurring
import fm.mrc.expensetracker.data.Repayment
import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.data.Transfer
import fm.mrc.expensetracker.domain.EXPENSE_CATEGORIES
import fm.mrc.expensetracker.domain.ReportKind
import fm.mrc.expensetracker.domain.byCategory
import fm.mrc.expensetracker.domain.combinedBalance
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.goalNeed
import fm.mrc.expensetracker.domain.goalPercent
import fm.mrc.expensetracker.domain.inMonth
import fm.mrc.expensetracker.domain.inSpace
import fm.mrc.expensetracker.domain.localDateTime
import fm.mrc.expensetracker.domain.outstanding
import fm.mrc.expensetracker.domain.owed
import fm.mrc.expensetracker.domain.parseAmount
import fm.mrc.expensetracker.domain.projectStats
import fm.mrc.expensetracker.domain.purchasePlan
import fm.mrc.expensetracker.domain.reportStats
import fm.mrc.expensetracker.domain.reservedForGoals
import fm.mrc.expensetracker.domain.spendingPlan
import fm.mrc.expensetracker.domain.summarize
import fm.mrc.expensetracker.domain.totals
import fm.mrc.expensetracker.domain.unpaidRecurring
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/*
 * The Copilot lets the model ask questions of the user's data through named tools. Every figure
 * is worked out here, on the phone; the model only picks a tool and explains what came back.
 * Results hold amounts, categories and names of goals, projects and Spaces, never entry notes,
 * client names or the people behind loans. Tools that would change data do nothing by
 * themselves: they return a CopilotAction that the user must confirm.
 */

/** A snapshot of everything the tools can see. [selected] is the chosen Space, 0 for all. */
data class CopilotData(
    val spaces: List<Space>,
    val transactions: List<Transaction>,
    val transfers: List<Transfer>,
    val budgets: List<Budget>,
    val goals: List<Goal>,
    val debts: List<Debt>,
    val repayments: List<Repayment>,
    val projects: List<Project>,
    val recurring: List<Recurring>,
    val today: LocalDate,
    val selected: Long,
    val zone: ZoneId = ZoneId.systemDefault(),
    val pending: List<fm.mrc.expensetracker.data.PendingPayment> = emptyList()
)

enum class ActionKind { SET_BUDGET, CREATE_GOAL, ADD_TO_GOAL, PROJECT_PAYMENT }

/** A change waiting for the user's tap. [targetId] is a goal or project; [text] a category or name. */
data class CopilotAction(
    val kind: ActionKind,
    val summary: String,
    val amountMinor: Long,
    val text: String = "",
    val targetId: Long = 0,
    val deadlineDay: Long = 0
)

data class ToolOutcome(val result: JSONObject, val action: CopilotAction? = null)

data class ToolCall(val name: String, val args: JSONObject)

/** The tool the model asked for, or null when its answer is a normal chat reply. */
fun readToolCall(text: String): ToolCall? {
    val json = firstJsonObject(text)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
    val name = json.optString("tool").takeIf { it.isNotBlank() && !json.has("reply") } ?: return null
    return ToolCall(name, json.optJSONObject("args") ?: JSONObject())
}

const val MAX_TOOL_STEPS = 4

private val CLAIM = Regex(
    "\\b(i'?ve|i have|i)\\s+(set|created|added|updated|changed|recorded|saved|moved)\\b|\\btap confirm\\b|\\bproposing\\b|\\bproposed\\b",
    RegexOption.IGNORE_CASE
)

private val PROPOSAL = Regex("\\btap confirm\\b|\\bproposing\\b|\\bproposed\\b|\\bconfirm to save\\b", RegexOption.IGNORE_CASE)

/** True when a reply says a change was proposed, which is only real if a propose_ tool ran. */
fun claimsProposal(reply: String) = PROPOSAL.containsMatchIn(reply)

/** The app's own notes in square brackets. A model sometimes copies them into its reply, wrongly. */
private val NOTE = Regex("\\s*\\[(Proposed|Already saved|Preview|The user)[^\\]]*]",RegexOption.IGNORE_CASE)

/** Only the app changes data, so a reply that says it did, when nothing was saved or proposed, is corrected. */
fun checkClaim(rawReply: String, savedOrProposed: Boolean, previewed: Boolean = false): String {
    val reply = rawReply.replace(NOTE, "").trim()
    return when {
        !CLAIM.containsMatchIn(reply) || savedOrProposed -> reply
        previewed -> "$reply\n\nThese are not saved yet. Review them below."
        else -> "$reply\n\nNothing was changed and there is no Confirm button. Ask again if you want this done."
    }
}

fun copilotPrompt(today: LocalDate, spaces: List<String> = emptyList()): String = chatPrompt(today, spaces) + """

You are also a financial copilot with tools that read the user's own data. All amounts are
worked out by the app, never by you. To use a tool, answer with only this JSON and nothing else:
{"tool": "name", "args": {...}}
The app runs it and sends you the result; then answer or call another tool (at most $MAX_TOOL_STEPS
calls). Never state a figure that did not come from a tool result or from the user. Amounts in
results and args are rupees. "month" is "YYYY-MM" and defaults to this month.

Read tools:
- get_overview {} : balance, money set aside for goals, free money, what is owed, this month.
- get_report {"period": "month" or "year", "month": "YYYY-MM"} : income, spending, savings rate, top categories, budgets, comparison.
- spending_by_category {"month"} : spending per category.
- largest_expenses {"month", "limit"} : biggest expenses without notes.
- budgets_status {"month"} : each budget against what was spent.
- plan_purchase {"price", "days"} : what a purchase leaves free to spend; days until next income, default 30.
- list_goals {} : goals with progress and what to save each month.
- settlements_summary {} : totals owed to and by the user, counts only.
- list_projects {} : projects with received, expenses, profit and what is still unpaid.

Action tools only propose a change; the user must tap Confirm and nothing happens before that.
Tell the user what you proposed:
- propose_set_budget {"category", "limit"} : monthly budget for an expense category.
- propose_create_goal {"name", "target", "deadline": "YYYY-MM-DD" or null}
- propose_add_to_goal {"goal": id, "amount"} : set money aside; it stays in the balance.
- propose_project_payment {"project": id, "amount"} : record a payment received for a project.

IMPORTANT: a question about the user's balance, spending, budgets, goals, projects, debts or a
purchase can only be answered after a tool result. Your first answer to such a question must be
the tool-call JSON itself, for example {"tool": "get_overview", "args": {}}. Never answer with
"checking", "let me look" or a promise: the app cannot continue until you call the tool.
To add to a goal or record a project payment you need its id: call list_goals or list_projects first,
never say a goal or project does not exist without checking them.
You cannot change budgets, goals or projects yourself. To set or change one, your first answer
must be a propose_ tool call, for example {"tool": "propose_set_budget", "args": {"category": "Food", "limit": "3000"}}.
Never say you set, created, added or changed anything: say you are proposing it for confirmation.
For "can I afford X" call plan_purchase. Questions about money, plans or advice use tools. Recording a plain expense or income still uses
"records" as above. You are not a licensed adviser: no investment, tax or legal advice.
""".trimIndent()

private fun rupees(minor: Long): Double = minor / 100.0

private fun money(args: JSONObject, key: String): Long? =
    if (!args.has(key) || args.isNull(key)) null else parseAmount(args.get(key).toString())

private fun month(args: JSONObject, today: LocalDate): YearMonth =
    runCatching { YearMonth.parse(args.optString("month")) }.getOrNull()
        ?.takeIf { it <= YearMonth.from(today) && it >= YearMonth.from(today).minusYears(10) }
        ?: YearMonth.from(today)

private fun error(message: String) = ToolOutcome(JSONObject().put("error", message))

internal class Scope(d: CopilotData) {
    val spaces = d.spaces.filter { d.selected == 0L || it.id == d.selected }
    val transactions = d.transactions.inSpace(d.selected) { it.spaceId }
    val transfers = d.transfers.inSpace(d.selected)
    val goals = d.goals.inSpace(d.selected) { it.spaceId }
    val debts = d.debts.inSpace(d.selected) { it.spaceId }
    val repayments = d.repayments.filter { r -> debts.any { it.id == r.debtId } }
    val projects = d.projects.inSpace(d.selected) { it.spaceId }.filter { !it.archived }
    val budgets = d.budgets.inSpace(d.selected) { it.spaceId }
    val recurring = d.recurring.inSpace(d.selected) { it.spaceId }
    val balance = summarize(spaces, transactions, transfers, debts, repayments).combinedBalance()
    val reserved = reservedForGoals(goals)
    val pending = d.pending.inSpace(d.selected) { it.spaceId }
}

fun runTool(name: String, args: JSONObject, d: CopilotData): ToolOutcome {
    val s = Scope(d)
    return try {
        when (name) {
            "get_overview" -> overview(d, s)
            "get_report" -> report(args, d, s)
            "spending_by_category" -> {
                val m = month(args, d.today)
                val rows = s.transactions.inMonth(m, d.zone)
                ToolOutcome(
                    JSONObject().put("month", m.toString()).put("spent", rupees(rows.totals().expense))
                        .put("categories", JSONArray(rows.byCategory(isIncome = false).map { (c, v) ->
                            JSONObject().put("category", c.takeIf { it in EXPENSE_CATEGORIES } ?: "Other")
                                .put("amount", rupees(v))
                        }))
                )
            }
            "largest_expenses" -> {
                val m = month(args, d.today)
                val limit = args.optInt("limit", 5).coerceIn(1, 10)
                val rows = s.transactions.inMonth(m, d.zone).filterNot { it.isIncome }
                    .sortedByDescending { it.amountMinor }.take(limit)
                ToolOutcome(
                    JSONObject().put("month", m.toString()).put("expenses", JSONArray(rows.map {
                        JSONObject().put("amount", rupees(it.amountMinor))
                            .put("category", it.category.takeIf { c -> c in EXPENSE_CATEGORIES } ?: "Other")
                            .put("date", it.localDateTime(d.zone).toLocalDate().toString())
                    }))
                )
            }
            "budgets_status" -> {
                val m = month(args, d.today)
                val spent = s.transactions.inMonth(m, d.zone).byCategory(isIncome = false).toMap()
                ToolOutcome(
                    JSONObject().put("month", m.toString()).put("budgets", JSONArray(
                        s.budgets.filter { it.category in EXPENSE_CATEGORIES }.map {
                            val used = spent[it.category] ?: 0L
                            JSONObject().put("category", it.category).put("limit", rupees(it.limitMinor))
                                .put("spent", rupees(used)).put("left", rupees(it.limitMinor - used))
                                .put("over", used > it.limitMinor)
                        }
                    ))
                )
            }
            "plan_purchase" -> {
                val price = money(args, "price") ?: return error("price must be a positive amount")
                val days = args.optInt("days", 30).coerceIn(1, 365)
                val payable = owed(s.debts, s.repayments).payable
                val upcoming = unpaidRecurring(s.recurring, YearMonth.from(d.today).atEndOfMonth()) + payable
                val plan = purchasePlan(s.balance, upcoming, s.reserved, price, days)
                ToolOutcome(
                    JSONObject().put("price", rupees(price)).put("days", days)
                        .put("balance", rupees(s.balance)).put("setAsideForGoals", rupees(s.reserved))
                        .put("billsAndDebtsStillToPay", rupees(upcoming))
                        .put("freeBefore", rupees(plan.before)).put("freeAfter", rupees(plan.after))
                        .put("perDayBefore", rupees(plan.perDayBefore)).put("perDayAfter", rupees(plan.perDayAfter))
                        .put("affordable", plan.after >= 0)
                )
            }
            "list_goals" -> ToolOutcome(
                JSONObject().put("goals", JSONArray(s.goals.filter { !it.completed }.map {
                    val need = goalNeed(it, d.today)
                    JSONObject().put("id", it.id).put("name", it.name.take(40))
                        .put("target", rupees(it.targetMinor)).put("saved", rupees(it.savedMinor))
                        .put("percent", goalPercent(it)).put("remaining", rupees(need.remaining))
                        .put("paused", it.paused)
                        .put("perMonthNeeded", need.perMonth?.let(::rupees) ?: JSONObject.NULL)
                        .put("deadline", if (it.deadlineDay == 0L) JSONObject.NULL else LocalDate.ofEpochDay(it.deadlineDay).toString())
                }))
            )
            "settlements_summary" -> {
                val o = owed(s.debts, s.repayments)
                val open = s.debts.filter { it.outstanding(s.repayments) > 0 }
                ToolOutcome(
                    JSONObject().put("owedToUser", rupees(o.receivable)).put("userOwes", rupees(o.payable))
                        .put("openCount", open.size)
                )
            }
            "list_projects" -> ToolOutcome(
                JSONObject().put("projects", JSONArray(s.projects.filter { !it.completed }.map {
                    val st = projectStats(it, s.transactions, d.today)
                    JSONObject().put("id", it.id).put("name", it.name.take(40))
                        .put("received", rupees(st.received)).put("expenses", rupees(st.expenses))
                        .put("profit", rupees(st.profit)).put("unpaid", rupees(st.outstanding))
                        .put("overdue", st.overdue)
                }))
            )
            "propose_set_budget" -> proposeBudget(args)
            "propose_create_goal" -> proposeGoal(args, d)
            "propose_add_to_goal" -> proposeSaving(args, s)
            "propose_project_payment" -> proposePayment(args, s)
            else -> error("unknown tool")
        }
    } catch (e: Exception) {
        error("the tool could not run")
    }
}

private fun overview(d: CopilotData, s: Scope): ToolOutcome {
    val m = YearMonth.from(d.today)
    val now = s.transactions.inMonth(m, d.zone).totals()
    val o = owed(s.debts, s.repayments)
    val plan = spendingPlan(s.transactions, s.recurring, d.today, d.zone)
    return ToolOutcome(
        JSONObject().put("view", if (d.selected == 0L) "all spaces" else "one space")
            .put("balance", rupees(s.balance)).put("setAsideForGoals", rupees(s.reserved))
            .put("freeToSpend", rupees(s.balance - s.reserved))
            .put("owedToUser", rupees(o.receivable)).put("userOwes", rupees(o.payable))
            .put("thisMonth", JSONObject().put("income", rupees(now.income)).put("spent", rupees(now.expense))
                .put("recurringStillToPay", rupees(plan.stillToPay)).put("daysLeft", plan.daysLeft)
                .put("safeSpendPerDay", rupees(plan.perDay)))
            .put("spaces", JSONArray(summarize(s.spaces, s.transactions, s.transfers, s.debts, s.repayments).map {
                JSONObject().put("name", it.space.name.take(30)).put("balance", rupees(it.balanceMinor))
            }))
    )
}

private fun report(args: JSONObject, d: CopilotData, s: Scope): ToolOutcome {
    val kind = if (args.optString("period").equals("year", true)) ReportKind.YEAR else ReportKind.MONTH
    val m = month(args, d.today)
    val r = reportStats(kind, m.atDay(1), s.transactions, s.budgets, s.debts, s.repayments, s.goals, s.projects, d.today, d.zone)
    return ToolOutcome(
        JSONObject().put("period", if (kind == ReportKind.YEAR) m.year.toString() else m.toString())
            .put("income", rupees(r.income)).put("spent", rupees(r.expenses)).put("kept", rupees(r.retained))
            .put("savingsRatePercent", r.savingsRate?.let { Math.round(it * 10) / 10.0 } ?: JSONObject.NULL)
            .put("spendingChangePercent", r.expenseChangePercent?.let { Math.round(it) } ?: JSONObject.NULL)
            .put("transactions", r.transactionCount).put("noSpendDays", r.noSpendDays)
            .put("budgetsWithin", r.budgetsWithin).put("budgetsOver", r.budgetsOver)
            .put("topCategories", JSONArray(r.topCategories.take(3).map {
                JSONObject().put("category", it.category).put("amount", rupees(it.amount))
                    .put("percent", Math.round(it.percent))
            }))
    )
}

private val WAITING = JSONObject().put("status", "Shown to the user as a card. Nothing changes until they tap Confirm.")

private fun proposeBudget(args: JSONObject): ToolOutcome {
    val category = EXPENSE_CATEGORIES.firstOrNull { it.equals(args.optString("category"), true) }
        ?: return error("category must be one of ${EXPENSE_CATEGORIES.joinToString()}")
    val limit = money(args, "limit") ?: return error("limit must be a positive amount")
    return ToolOutcome(
        WAITING,
        CopilotAction(ActionKind.SET_BUDGET, "Set the monthly $category budget to ${formatMoney(limit)}", limit, category)
    )
}

private fun proposeGoal(args: JSONObject, d: CopilotData): ToolOutcome {
    val name = args.optString("name").trim().take(40).ifBlank { return error("name is needed") }
    val target = money(args, "target") ?: return error("target must be a positive amount")
    val deadline = if (args.isNull("deadline")) null else runCatching { LocalDate.parse(args.optString("deadline")) }.getOrNull()
    if (deadline != null && deadline <= d.today) return error("deadline must be in the future")
    val by = deadline?.let { " by $it" } ?: ""
    return ToolOutcome(
        WAITING,
        CopilotAction(ActionKind.CREATE_GOAL, "Create goal \"$name\" for ${formatMoney(target)}$by", target, name, 0, deadline?.toEpochDay() ?: 0)
    )
}

private fun proposeSaving(args: JSONObject, s: Scope): ToolOutcome {
    val goal = s.goals.firstOrNull { it.id == args.optLong("goal", -1) && !it.completed }
        ?: return error("no open goal with that id")
    val amount = money(args, "amount") ?: return error("amount must be a positive amount")
    if (amount > s.balance - s.reserved) return error("that is more than the free money available")
    return ToolOutcome(
        WAITING,
        CopilotAction(ActionKind.ADD_TO_GOAL, "Set aside ${formatMoney(amount)} for \"${goal.name}\"", amount, goal.name, goal.id)
    )
}

private fun proposePayment(args: JSONObject, s: Scope): ToolOutcome {
    val project = s.projects.firstOrNull { it.id == args.optLong("project", -1) && !it.completed }
        ?: return error("no open project with that id")
    val amount = money(args, "amount") ?: return error("amount must be a positive amount")
    return ToolOutcome(
        WAITING,
        CopilotAction(ActionKind.PROJECT_PAYMENT, "Record ${formatMoney(amount)} received for \"${project.name}\"", amount, project.name, project.id)
    )
}
