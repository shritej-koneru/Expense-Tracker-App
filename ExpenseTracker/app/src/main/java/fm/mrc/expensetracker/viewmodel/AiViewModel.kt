package fm.mrc.expensetracker.viewmodel

import android.app.Application
import android.content.Context
import fm.mrc.expensetracker.domain.targetSpace
import kotlinx.coroutines.flow.first
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fm.mrc.expensetracker.ExpenseTrackerApp
import fm.mrc.expensetracker.ai.AiClient
import fm.mrc.expensetracker.ai.AiException
import fm.mrc.expensetracker.ai.AiProvider
import fm.mrc.expensetracker.ai.AiStore
import fm.mrc.expensetracker.ai.ChatTurn
import fm.mrc.expensetracker.ai.Connection
import fm.mrc.expensetracker.ai.TIPS_PROMPT
import fm.mrc.expensetracker.ai.categoryPrompt
import fm.mrc.expensetracker.ai.categoryQuestion
import fm.mrc.expensetracker.ai.ActionKind
import fm.mrc.expensetracker.ai.Draft
import fm.mrc.expensetracker.ai.SavedChat
import fm.mrc.expensetracker.ai.SavedLine
import fm.mrc.expensetracker.ai.chatTitle
import fm.mrc.expensetracker.ai.withChat
import fm.mrc.expensetracker.ai.MEMORY_SUGGESTION_RULES
import fm.mrc.expensetracker.ai.Memory
import fm.mrc.expensetracker.ai.MemorySuggestion
import fm.mrc.expensetracker.ai.MemoryType
import fm.mrc.expensetracker.ai.ProcessingMode
import fm.mrc.expensetracker.ai.Route
import fm.mrc.expensetracker.ai.localAnswer
import fm.mrc.expensetracker.ai.memoryBlock
import fm.mrc.expensetracker.ai.memoryProblem
import fm.mrc.expensetracker.ai.parseQuickEntries
import fm.mrc.expensetracker.ai.readSuggestion
import fm.mrc.expensetracker.ai.relevantMemories
import fm.mrc.expensetracker.ai.route
import fm.mrc.expensetracker.ai.makeDrafts
import fm.mrc.expensetracker.ai.CopilotAction
import fm.mrc.expensetracker.ai.CopilotData
import fm.mrc.expensetracker.ai.MAX_TOOL_STEPS
import fm.mrc.expensetracker.ai.checkClaim
import fm.mrc.expensetracker.ai.copilotPrompt
import fm.mrc.expensetracker.ai.readToolCall
import fm.mrc.expensetracker.ai.runTool
import fm.mrc.expensetracker.data.Budget
import fm.mrc.expensetracker.data.Goal
import fm.mrc.expensetracker.domain.reservedForGoals
import fm.mrc.expensetracker.domain.summarize
import fm.mrc.expensetracker.ai.readCategory
import fm.mrc.expensetracker.ai.readChatReply
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.localDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class ProviderState(
    val connected: Boolean = false,
    val model: String? = null,
    val models: List<String> = emptyList(),
    val testing: Boolean = false,
    val message: String? = null,
    val failed: Boolean = false
)

data class AiState(
    val providers: Map<AiProvider, ProviderState> = emptyMap(),
    val active: AiProvider? = null,
    val autoCategorise: Boolean = true,
    val mode: ProcessingMode = ProcessingMode.HYBRID,
    val askBeforeCloud: Boolean = false,
    val localRequests: Int = 0,
    val cloudRequests: Int = 0
) {
    val ready: Boolean get() = active != null && providers[active]?.connected == true
}

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    /** Entries this reply added, with their database ids. */
    val saved: List<Transaction> = emptyList(),
    val undone: Boolean = false,
    /** A problem to show. Such a message is not sent back to the model. */
    val isError: Boolean = false,
    /** Changes the Copilot proposed. Nothing in them has happened until the user confirms. */
    val actions: List<CopilotAction> = emptyList(),
    /** What became of each action, by position: done, dismissed, or why it failed. */
    val resolved: Map<Int, String> = emptyMap(),
    /** Entries found in the message, waiting for review. Nothing in them is saved yet. */
    val drafts: List<Draft> = emptyList(),
    val draftState: DraftState = DraftState.NONE,
    /** Something the AI suggests remembering. Saved only after the user taps Save. */
    val memory: MemorySuggestion? = null,
    val memoryDone: String? = null,
    /** The request that needs the cloud AI, waiting for the user's yes. */
    val cloudAsk: String? = null,
    val cloudDone: String? = null
)

enum class DraftState { NONE, PENDING, SAVING, SAVED, DISCARDED }

data class Tips(val loading: Boolean = false, val text: String? = null, val error: String? = null)

private const val HISTORY = 12

class AiViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = (application as ExpenseTrackerApp).database.transactionDao()
    private val store = AiStore(application)

    private val _state = MutableStateFlow(load())
    val state = _state.asStateFlow()

    private val _chat = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chat = _chat.asStateFlow()

    private val _sending = MutableStateFlow(false)
    val sending = _sending.asStateFlow()

    /** Tips for each month asked about, kept while the app is open. */
    private val _tips = MutableStateFlow<Map<String, Tips>>(emptyMap())
    val tips = _tips.asStateFlow()

    private val _memories = MutableStateFlow(store.memories)
    val memories = _memories.asStateFlow()

    /** In a private chat memories are neither used nor suggested. */
    private val _private = MutableStateFlow(false)
    val privateChat = _private.asStateFlow()

    private var nextId = 0L

    private val _history = MutableStateFlow(store.chats)
    val chatHistory = _history.asStateFlow()
    private var chatId = System.currentTimeMillis()

    init {
        // Every change to the chat is kept, except in a private chat.
        viewModelScope.launch {
            _chat.collect { messages ->
                val lines = messages.filter { it.text.isNotBlank() && it.cloudAsk == null }
                    .map { SavedLine(it.fromUser, it.text, it.isError) }
                if (_private.value || lines.none { it.fromUser }) return@collect
                val next = withChat(_history.value, SavedChat(chatId, chatTitle(lines), System.currentTimeMillis(), lines))
                _history.value = next
                store.chats = next
            }
        }
    }

    /** Opens a kept chat so it can be read and continued. Review cards from it are not restored. */
    fun openChat(id: Long) {
        if (_sending.value) return
        val chat = _history.value.firstOrNull { it.id == id } ?: return
        _private.value = false
        chatId = id
        nextId = 0
        _chat.value = chat.lines.map { ChatMessage(nextId++, it.fromUser, it.text, isError = it.isError) }
    }

    fun deleteChat(id: Long) {
        val next = _history.value.filterNot { it.id == id }
        _history.value = next
        store.chats = next
        if (id == chatId) newChat()
    }

    fun clearHistory() {
        _history.value = emptyList()
        store.chats = emptyList()
        newChat()
    }

    private fun newChat() {
        chatId = System.currentTimeMillis()
        _chat.value = emptyList()
    }

    private fun load() = AiState(
        providers = AiProvider.values().associateWith {
            val connected = store.apiKey(it) != null
            ProviderState(connected, store.model(it).takeIf { connected }, store.models(it))
        },
        active = store.active,
        autoCategorise = store.autoCategorise, mode = store.mode, askBeforeCloud = store.askBeforeCloud,
        localRequests = store.localRequests, cloudRequests = store.cloudRequests
    )

    private fun change(provider: AiProvider, edit: (ProviderState) -> ProviderState) {
        _state.update { it.copy(providers = it.providers + (provider to edit(it.providers.getValue(provider)))) }
    }

    /** Network work, off the main thread. Throws [AiException] with a message to show. */
    private suspend fun <T> network(block: () -> T): T = runInterruptible(Dispatchers.IO) { block() }

    private fun explain(error: Throwable): String {
        if (error is CancellationException) throw error
        return (error as? AiException)?.message ?: "Something went wrong. Please try again."
    }

    /** Tests [apiKey] and saves it only if a model answers. */
    fun connect(provider: AiProvider, apiKey: String) {
        val key = apiKey.trim()
        if (key.isEmpty() || _state.value.providers.getValue(provider).testing) return
        change(provider) { it.copy(testing = true, message = null, failed = false) }
        viewModelScope.launch {
            try {
                val connection: Connection = network { AiClient(provider, key).connect() }
                store.save(provider, key, connection)
                if (!_state.value.ready) store.active = provider
                _state.update { it.copy(active = store.active) }
                change(provider) {
                    ProviderState(
                        connected = true, model = connection.model, models = connection.models,
                        message = "The key works. Using ${connection.model}."
                    )
                }
            } catch (e: Exception) {
                val reason = explain(e)
                change(provider) {
                    val kept = if (it.connected) " Your earlier saved key is unchanged." else ""
                    it.copy(testing = false, failed = true, message = reason + kept)
                }
            }
        }
    }

    /** Switches model after checking that it answers. */
    fun chooseModel(provider: AiProvider, model: String) {
        val key = store.apiKey(provider) ?: return
        change(provider) { it.copy(testing = true, message = null, failed = false) }
        viewModelScope.launch {
            try {
                network { AiClient(provider, key).test(model) }
                store.setModel(provider, model)
                change(provider) {
                    it.copy(testing = false, model = model, message = "Now using $model.")
                }
            } catch (e: Exception) {
                val reason = explain(e)
                change(provider) {
                    it.copy(testing = false, failed = true, message = "$model did not work. $reason")
                }
            }
        }
    }

    fun remove(provider: AiProvider) {
        store.remove(provider)
        if (store.active == provider) {
            store.active = AiProvider.values().firstOrNull { store.apiKey(it) != null }
        }
        _state.update { it.copy(active = store.active) }
        change(provider) { ProviderState() }
    }

    fun activate(provider: AiProvider) {
        store.active = provider
        _state.update { it.copy(active = provider) }
    }

    fun setAutoCategorise(on: Boolean) {
        store.autoCategorise = on
        _state.update { it.copy(autoCategorise = on) }
    }

    fun setMode(mode: ProcessingMode) {
        store.mode = mode
        _state.update { it.copy(mode = mode) }
    }

    fun setAskBeforeCloud(on: Boolean) {
        store.askBeforeCloud = on
        _state.update { it.copy(askBeforeCloud = on) }
    }

    private fun countLocal() {
        store.localRequests += 1
        _state.update { it.copy(localRequests = store.localRequests) }
    }

    // ----- Memory -----

    private fun saveMemories(list: List<Memory>) {
        store.memories = list
        _memories.value = list
    }

    /** Adds or edits a memory. Returns why it was refused, or null when saved. */
    fun saveMemory(id: Long?, text: String, type: MemoryType, spaceId: Long): String? {
        val clean = text.trim()
        memoryProblem(clean)?.let { return it }
        val list = _memories.value
        saveMemories(
            if (id == null) list + Memory(System.currentTimeMillis(), clean, type, spaceId, System.currentTimeMillis() / 1000)
            else list.map { if (it.id == id) it.copy(text = clean, type = type, spaceId = spaceId) else it }
        )
        return null
    }

    fun deleteMemory(id: Long) = saveMemories(_memories.value.filterNot { it.id == id })

    fun acceptMemory(messageId: Long) {
        val message = _chat.value.firstOrNull { it.id == messageId } ?: return
        val suggestion = message.memory ?: return
        if (message.memoryDone != null) return
        viewModelScope.launch {
            val spaceId = dao.getSpaces().first().firstOrNull { it.name.equals(suggestion.spaceName, true) }?.id ?: 0L
            val problem = saveMemory(null, suggestion.text, suggestion.type, spaceId)
            editMessage(messageId) { it.copy(memoryDone = problem ?: "Saved to Memory") }
        }
    }

    fun dismissMemory(messageId: Long) = editMessage(messageId) { if (it.memoryDone == null) it.copy(memoryDone = "Not saved") else it }

    /** Switching starts a fresh chat, so nothing said under one setting carries into the other. */
    fun setPrivate(on: Boolean) {
        if (_sending.value || _private.value == on) return
        _private.value = on
        newChat()
    }

    private fun ask(system: String, turns: List<ChatTurn>): () -> String {
        if (store.mode == ProcessingMode.LOCAL_ONLY) {
            throw AiException(AiException.Kind.FORBIDDEN, "Local only mode is on, so nothing is sent to an AI provider.")
        }
        val provider = store.active
        val key = provider?.let { store.apiKey(it) }
        val model = provider?.let { store.model(it) }
        if (provider == null || key == null || model == null) {
            throw AiException(AiException.Kind.BAD_KEY, "Add an AI key in Settings first.")
        }
        store.cloudRequests += 1
        _state.update { it.copy(cloudRequests = store.cloudRequests) }
        return { AiClient(provider, key).complete(model, system, turns) }
    }

    /** Null if AI is off, unsure or unavailable. Suggestions fail silently by design. */
    suspend fun suggestCategory(note: String, isIncome: Boolean, amountMinor: Long?): String? {
        if (!_state.value.ready || !_state.value.autoCategorise) return null
        return try {
            val call = ask(
                categoryPrompt(isIncome),
                listOf(ChatTurn(true, categoryQuestion(note, amountMinor)))
            )
            readCategory(network(call), isIncome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun describe(t: Transaction) =
        "${formatMoney(t.amountMinor)} ${if (t.isIncome) "income" else "expense"}, " +
            "${t.category}, ${t.localDateTime().toLocalDate()}, ${t.description}"

    /** Earlier turns in the form the model wrote them, noting what was really saved. */
    private fun history(): List<ChatTurn> = _chat.value
        .filterNot { it.isError || it.cloudAsk != null }
        .takeLast(HISTORY)
        .dropWhile { !it.fromUser }
        .map { message ->
            if (message.fromUser) return@map ChatTurn(true, message.text)
            var reply = message.text
            if (message.saved.isNotEmpty()) {
                reply += " [Already saved: " + message.saved.joinToString("; ", transform = ::describe) + "]"
                if (message.undone) reply += " [The user then removed these.]"
            }
            if (message.drafts.isNotEmpty() && message.draftState != DraftState.SAVED) {
                reply += " [Preview of " + message.drafts.joinToString("; ") { describe(it.transaction) } + "; " +
                    (if (message.draftState == DraftState.DISCARDED) "the user discarded it" else "not saved yet, waiting for the user to review") + "]"
            }
            message.actions.forEachIndexed { i, action ->
                reply += " [Proposed: ${action.summary}; " + (message.resolved[i] ?: "waiting for the user to confirm") + "]"
            }
            ChatTurn(false, JSONObject().put("reply", reply).put("records", JSONArray()).toString())
        }
        // A request waiting for the user's yes can leave two messages from one side in a row.
        .fold(emptyList<ChatTurn>()) { out, turn ->
            if (out.lastOrNull()?.fromUser == true && turn.fromUser) out.dropLast(1) + ChatTurn(true, out.last().text + "\n" + turn.text)
            else out + turn
        }

    /** The Space chat entries are filed into: the selected one, else the last one used. */
    private suspend fun space(): Long {
        val prefs = getApplication<Application>().getSharedPreferences("settings", Context.MODE_PRIVATE)
        return targetSpace(
            prefs.getLong("space", 1L), prefs.getLong("lastSpace", 1L), dao.getSpaces().first().map { it.id }
        )
    }

    private fun add(message: ChatMessage) = _chat.update { it + message }

    /** A fresh read of the data the Copilot tools can see. */
    private suspend fun snapshot(): CopilotData {
        val prefs = getApplication<Application>().getSharedPreferences("settings", Context.MODE_PRIVATE)
        return CopilotData(
            spaces = dao.getSpaces().first(), transactions = dao.getAllTransactions().first(),
            transfers = dao.getTransfers().first(), budgets = dao.getBudgets().first(),
            goals = dao.getGoals().first(), debts = dao.getDebts().first(),
            repayments = dao.getRepayments().first(), projects = dao.getProjects().first(),
            recurring = dao.getRecurring().first(), today = LocalDate.now(),
            selected = prefs.getLong("space", 1L)
        )
    }

    private fun editMessage(id: Long, change: (ChatMessage) -> ChatMessage) {
        _chat.update { list -> list.map { if (it.id == id) change(it) else it } }
    }

    fun toggleDraft(messageId: Long, draftId: Int) = editMessage(messageId) { m ->
        if (m.draftState != DraftState.PENDING) m
        else m.copy(drafts = m.drafts.map { if (it.id == draftId) it.copy(selected = !it.selected) else it })
    }

    fun editDraft(messageId: Long, edited: Draft) = editMessage(messageId) { m ->
        if (m.draftState != DraftState.PENDING) m
        else m.copy(drafts = m.drafts.map { if (it.id == edited.id) edited else it })
    }

    fun discardDrafts(messageId: Long) = editMessage(messageId) {
        if (it.draftState == DraftState.PENDING) it.copy(draftState = DraftState.DISCARDED) else it
    }

    /** Saves the ticked entries together, or none of them. A second tap while saving does nothing. */
    fun confirmDrafts(messageId: Long) {
        val message = _chat.value.firstOrNull { it.id == messageId } ?: return
        if (message.draftState != DraftState.PENDING) return
        val chosen = message.drafts.filter { it.selected }
        if (chosen.isEmpty()) return
        editMessage(messageId) { it.copy(draftState = DraftState.SAVING) }
        viewModelScope.launch {
            try {
                val ids = dao.saveAll(chosen.map { it.transaction })
                val saved = chosen.zip(ids) { draft, id -> draft.transaction.copy(id = id) }
                editMessage(messageId) { it.copy(draftState = DraftState.SAVED, saved = saved) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                editMessage(messageId) { it.copy(draftState = DraftState.PENDING) }
                add(ChatMessage(nextId++, fromUser = false, text = "Could not save. Nothing was saved.", isError = true))
            }
        }
    }

    private fun resolve(messageId: Long, index: Int, outcome: String) {
        _chat.update { list ->
            list.map { if (it.id == messageId) it.copy(resolved = it.resolved + (index to outcome)) else it }
        }
    }

    fun dismiss(messageId: Long, index: Int) {
        val message = _chat.value.firstOrNull { it.id == messageId } ?: return
        if (index !in message.actions.indices || index in message.resolved) return
        resolve(messageId, index, "dismissed by the user")
    }

    /** Applies one proposed change after the user's tap, re-checking it against current data. */
    fun confirm(messageId: Long, index: Int) {
        val message = _chat.value.firstOrNull { it.id == messageId } ?: return
        val action = message.actions.getOrNull(index) ?: return
        if (index in message.resolved) return
        resolve(messageId, index, "applying")
        viewModelScope.launch {
            val outcome = try {
                apply(action) ?: "confirmed and done"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "failed: could not save"
            }
            resolve(messageId, index, outcome)
        }
    }

    /** Null when done, else why it could not be done. */
    private suspend fun apply(action: CopilotAction): String? {
        when (action.kind) {
            ActionKind.SET_BUDGET -> dao.saveBudget(Budget(action.text, action.amountMinor, space()))
            ActionKind.CREATE_GOAL -> dao.saveGoal(
                Goal(
                    name = action.text, color = 0xFF0B6E4FL, targetMinor = action.amountMinor,
                    deadlineDay = action.deadlineDay, spaceId = space()
                )
            )
            ActionKind.ADD_TO_GOAL -> {
                val data = snapshot()
                val goal = data.goals.firstOrNull { it.id == action.targetId && !it.completed }
                    ?: return "failed: the goal no longer exists"
                val debts = data.debts.filter { it.spaceId == goal.spaceId }
                val balance = summarize(
                    data.spaces.filter { it.id == goal.spaceId }, data.transactions, data.transfers, debts,
                    data.repayments.filter { r -> debts.any { it.id == r.debtId } }
                ).sumOf { it.balanceMinor }
                if (action.amountMinor > balance - reservedForGoals(data.goals, goal.spaceId)) {
                    return "failed: not enough free money now"
                }
                dao.saveGoal(goal.copy(savedMinor = goal.savedMinor + action.amountMinor))
            }
            ActionKind.PROJECT_PAYMENT -> {
                val project = snapshot().projects.firstOrNull { it.id == action.targetId && !it.completed }
                    ?: return "failed: the project no longer exists"
                dao.saveTransaction(
                    Transaction(
                        description = "Payment: ${project.name}", amountMinor = action.amountMinor,
                        isIncome = true, category = "Freelance", date = java.time.Instant.now().epochSecond,
                        spaceId = project.spaceId, projectId = project.id
                    )
                )
            }
        }
        return null
    }

    fun send(text: String) {
        val words = text.trim()
        if (words.isEmpty() || _sending.value) return
        _sending.value = true
        val mine = ChatMessage(nextId++, fromUser = true, text = words)
        add(mine)
        viewModelScope.launch {
            try {
                val data = snapshot()
                val now = LocalDateTime.now()
                val zone = ZoneId.systemDefault()
                val quick = parseQuickEntries(words, now, zone, data.transactions)
                val answer = if (quick == null) localAnswer(words, data) else null
                when (route(_state.value.mode, quick != null || answer != null, _state.value.ready, _state.value.askBeforeCloud)) {
                    Route.LOCAL -> {
                        countLocal()
                        if (quick != null) {
                            val drafts = makeDrafts(quick, List(quick.size) { null }, data.spaces, space(), data.transactions)
                            add(
                                ChatMessage(
                                    nextId++, fromUser = false, text = "Found ${drafts.size} on this phone. Please review below.",
                                    drafts = drafts, draftState = DraftState.PENDING
                                )
                            )
                        } else add(ChatMessage(nextId++, fromUser = false, text = answer.orEmpty()))
                    }
                    Route.ASK_CLOUD -> add(
                        ChatMessage(
                            nextId++, fromUser = false,
                            text = "This needs your AI provider, which would receive what you typed. Send it?", cloudAsk = words
                        )
                    )
                    Route.NEEDS_KEY -> blocked(mine.id, "I can't do that on this phone. Add an AI key in Settings to ask this.")
                    Route.LOCAL_ONLY_BLOCKED -> blocked(
                        mine.id,
                        "I can't do that on this phone, and Local only mode is on. Try a short entry like \"Lunch 80, bus 30\", or ask how much you spent today."
                    )
                    Route.CLOUD -> cloud(mine.id, words)
                }
            } catch (e: Exception) {
                failed(mine.id, e)
            } finally {
                _sending.value = false
            }
        }
    }

    private fun blocked(mineId: Long, text: String) {
        _chat.update { list -> list.map { if (it.id == mineId) it.copy(isError = true) else it } }
        add(ChatMessage(nextId++, fromUser = false, text = text, isError = true))
    }

    private fun failed(mineId: Long, e: Throwable) {
        val reason = explain(e)
        // Leave the failed message out of later requests, so turns still alternate.
        _chat.update { list -> list.map { if (it.id == mineId) it.copy(isError = true) else it } }
        add(ChatMessage(nextId++, fromUser = false, text = "$reason Nothing was saved.", isError = true))
    }

    /** The user agreed to send a request to the AI provider. */
    fun sendToCloud(messageId: Long) {
        val message = _chat.value.firstOrNull { it.id == messageId } ?: return
        val request = message.cloudAsk ?: return
        if (message.cloudDone != null || _sending.value) return
        editMessage(messageId) { it.copy(cloudDone = "Sent to the AI provider") }
        _sending.value = true
        val mineId = _chat.value.lastOrNull { it.fromUser && it.text == request }?.id ?: return
        viewModelScope.launch {
            try {
                cloud(mineId, request)
            } catch (e: Exception) {
                failed(mineId, e)
            } finally {
                _sending.value = false
            }
        }
    }

    fun keepLocal(messageId: Long) {
        val request = _chat.value.firstOrNull { it.id == messageId }?.takeIf { it.cloudDone == null }?.cloudAsk ?: return
        editMessage(messageId) { it.copy(cloudDone = "Not sent") }
        _chat.update { list -> list.map { if (it.fromUser && it.text == request && !it.isError) it.copy(isError = true) else it } }
    }

    private suspend fun cloud(mineId: Long, words: String) {
        val turns = history().toMutableList()
        val data0 = snapshot()
        val spaceNames = data0.spaces.map { it.name }
        val useMemory = !_private.value
        val topic = _chat.value.filter { it.fromUser }.takeLast(2).joinToString(" ") { it.text }
        val system = copilotPrompt(LocalDate.now(), spaceNames) +
            (if (useMemory) memoryBlock(relevantMemories(_memories.value, topic, data0.selected)) + "\n\n" + MEMORY_SUGGESTION_RULES else "")
        val proposed = mutableListOf<CopilotAction>()
        var answer: String
        var steps = 0
        var nudged = false
        while (true) {
            answer = network(ask(system, turns))
            val tool = readToolCall(answer)
            if (tool == null && !nudged && proposed.isEmpty() && fm.mrc.expensetracker.ai.claimsProposal(answer)) {
                // It says it proposed something but called no tool, so no Confirm button exists. Ask once more.
                nudged = true
                turns += ChatTurn(false, answer)
                turns += ChatTurn(true, "No propose_ tool was called, so nothing exists to confirm. Call the right propose_ tool now, as only the tool-call JSON.")
                continue
            }
            if (tool == null || steps >= MAX_TOOL_STEPS) break
            steps++
            // The figures come from this phone; the model only reads them.
            val outcome = runTool(tool.name, tool.args, snapshot())
            outcome.action?.let { proposed += it }
            turns += ChatTurn(false, answer)
            turns += ChatTurn(true, "Tool result for ${tool.name}: ${outcome.result}")
        }
        if (readToolCall(answer) != null) {
            throw AiException(AiException.Kind.BAD_REPLY, "The assistant could not finish. Please try again.")
        }
        val result = readChatReply(answer, LocalDateTime.now(), ZoneId.systemDefault())
        val drafts = if (result.records.isEmpty()) emptyList() else {
            val data = snapshot()
            makeDrafts(result.records, result.spaceNames, data.spaces, space(), data.transactions)
        }
        val suggestion = if (useMemory) readSuggestion(answer, _memories.value) else null
        val problem = result.problem
        if (problem != null) {
            // The model's own words may claim it saved, so only the truth is shown.
            _chat.update { list -> list.map { if (it.id == mineId) it.copy(isError = true) else it } }
            add(ChatMessage(nextId++, fromUser = false, text = problem, isError = true))
        } else {
            add(
                ChatMessage(
                    nextId++, fromUser = false,
                    text = checkClaim(result.reply, proposed.isNotEmpty(), drafts.isNotEmpty()).ifBlank {
                        if (drafts.isEmpty() && proposed.isEmpty()) "Nothing to record."
                        else if (drafts.isNotEmpty()) "Please review below." else "Please confirm below."
                    },
                    actions = proposed, drafts = drafts, memory = suggestion,
                    draftState = if (drafts.isEmpty()) DraftState.NONE else DraftState.PENDING
                )
            )
        }
    }

    fun undo(messageId: Long) {
        val message = _chat.value.firstOrNull { it.id == messageId } ?: return
        if (message.undone) return
        _chat.update { list -> list.map { if (it.id == messageId) it.copy(undone = true) else it } }
        viewModelScope.launch { message.saved.forEach { dao.deleteTransaction(it) } }
    }

    fun clearChat() {
        if (!_sending.value) newChat()
    }

    fun getTips(month: String, summary: String) {
        if (_tips.value[month]?.loading == true) return
        _tips.update { it + (month to Tips(loading = true)) }
        viewModelScope.launch {
            val result = try {
                val call = ask(TIPS_PROMPT, listOf(ChatTurn(true, summary)))
                Tips(text = network(call).replace("**", "").take(4000))
            } catch (e: Exception) {
                Tips(error = explain(e))
            }
            _tips.update { it + (month to result) }
        }
    }
}
