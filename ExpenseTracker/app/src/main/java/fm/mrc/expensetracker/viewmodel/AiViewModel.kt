package fm.mrc.expensetracker.viewmodel

import android.app.Application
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
import fm.mrc.expensetracker.ai.chatPrompt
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
    val autoCategorise: Boolean = true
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
    val isError: Boolean = false
)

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

    private var nextId = 0L

    private fun load() = AiState(
        providers = AiProvider.values().associateWith {
            val connected = store.apiKey(it) != null
            ProviderState(connected, store.model(it).takeIf { connected }, store.models(it))
        },
        active = store.active,
        autoCategorise = store.autoCategorise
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

    private fun ask(system: String, turns: List<ChatTurn>): () -> String {
        val provider = store.active
        val key = provider?.let { store.apiKey(it) }
        val model = provider?.let { store.model(it) }
        if (provider == null || key == null || model == null) {
            throw AiException(AiException.Kind.BAD_KEY, "Add an AI key in Settings first.")
        }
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
        .filterNot { it.isError }
        .takeLast(HISTORY)
        .dropWhile { !it.fromUser }
        .map { message ->
            if (message.fromUser) return@map ChatTurn(true, message.text)
            var reply = message.text
            if (message.saved.isNotEmpty()) {
                reply += " [Already saved: " + message.saved.joinToString("; ", transform = ::describe) + "]"
                if (message.undone) reply += " [The user then removed these.]"
            }
            ChatTurn(false, JSONObject().put("reply", reply).put("records", JSONArray()).toString())
        }

    private fun add(message: ChatMessage) = _chat.update { it + message }

    fun send(text: String) {
        val words = text.trim()
        if (words.isEmpty() || _sending.value) return
        _sending.value = true
        val mine = ChatMessage(nextId++, fromUser = true, text = words)
        add(mine)
        viewModelScope.launch {
            try {
                val call = ask(chatPrompt(LocalDate.now()), history())
                val answer = network(call)
                val result = readChatReply(answer, LocalDateTime.now(), ZoneId.systemDefault())
                val ids = if (result.records.isEmpty()) emptyList() else dao.saveAll(result.records)
                val saved = result.records.zip(ids) { record, id -> record.copy(id = id) }
                val problem = result.problem
                if (problem != null) {
                    // The model's own words may claim it saved, so only the truth is shown.
                    _chat.update { list -> list.map { if (it.id == mine.id) it.copy(isError = true) else it } }
                    add(ChatMessage(nextId++, fromUser = false, text = problem, isError = true))
                } else {
                    add(
                        ChatMessage(
                            nextId++, fromUser = false,
                            text = result.reply.ifBlank {
                                if (saved.isEmpty()) "Nothing to record." else "Done."
                            },
                            saved = saved
                        )
                    )
                }
            } catch (e: Exception) {
                val reason = explain(e)
                // Leave the failed message out of later requests, so turns still alternate.
                _chat.update { list -> list.map { if (it.id == mine.id) it.copy(isError = true) else it } }
                add(ChatMessage(nextId++, fromUser = false, text = "$reason Nothing was saved.", isError = true))
            } finally {
                _sending.value = false
            }
        }
    }

    fun undo(messageId: Long) {
        val message = _chat.value.firstOrNull { it.id == messageId } ?: return
        if (message.undone) return
        _chat.update { list -> list.map { if (it.id == messageId) it.copy(undone = true) else it } }
        viewModelScope.launch { message.saved.forEach { dao.deleteTransaction(it) } }
    }

    fun clearChat() {
        if (!_sending.value) _chat.value = emptyList()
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
