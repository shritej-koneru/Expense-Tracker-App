package fm.mrc.expensetracker.ai

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class MemoryType(val label: String, val word: String) {
    RULE("Financial rule", "rule"),
    PREFERENCE("Preference", "preference"),
    LIFESTYLE("Lifestyle", "lifestyle"),
    SPACE("Space preference", "space"),
    AI("AI preference", "ai"),
    TRANSACTION("Transaction preference", "transaction");

    companion object {
        fun fromWord(word: String?) = values().firstOrNull { it.word.equals(word?.trim(), true) } ?: PREFERENCE
    }
}

/** Something the user wants the assistant to remember. [spaceId] 0 means every Space. */
data class Memory(
    val id: Long,
    val text: String,
    val type: MemoryType,
    val spaceId: Long = 0,
    val createdAt: Long = 0
)

/** A memory the model suggests. It is only saved after the user taps Save. */
data class MemorySuggestion(val text: String, val type: MemoryType, val spaceName: String?)

const val MAX_MEMORY_CHARS = 200
private const val MAX_RELEVANT = 5

private val SECRET = Regex(
    """pass\s*word|passcode|\bpin\b|\botp\b|\bcvv\b|\bcvc\b|one[- ]time|api[- ]?key|secret|token|""" +
        """credential|login|net\s*banking|\bnvapi-|\bsk-[a-z0-9]|\d(?:[\s-]?\d){11,}""",
    RegexOption.IGNORE_CASE
)

/** True for text that looks like a password, PIN, OTP, key or account/card number. Never stored. */
fun looksSecret(text: String) = SECRET.containsMatchIn(text)

/** True for a figure that changes, such as a balance, which is read from the app each time. */
private val LIVE = Regex("""\b(balance|i have|i've got|left in|remaining)\b.*\d""", RegexOption.IGNORE_CASE)

/** Why [text] cannot be a memory, or null when it can. */
fun memoryProblem(text: String): String? {
    val clean = text.trim()
    return when {
        clean.length < 4 -> "Write a little more."
        clean.length > MAX_MEMORY_CHARS -> "Keep it under $MAX_MEMORY_CHARS characters."
        looksSecret(clean) -> "Passwords, PINs, codes, keys and account numbers are never saved."
        LIVE.containsMatchIn(clean) -> "Balances change, so the app reads them fresh. Save a preference instead."
        else -> null
    }
}

private val STOP = setOf(
    "the", "and", "for", "you", "your", "with", "that", "this", "are", "was", "from", "have", "has", "how",
    "what", "when", "can", "not", "but", "all", "any", "into", "about", "much", "many", "does", "did", "will",
    "should", "would", "could", "please", "tell", "give", "show", "make", "want", "need", "like", "get", "got"
)

/** Lower-case words of three or more letters, without filler words. These act as the memory's tags. */
fun keywords(text: String): Set<String> = Regex("""[\p{L}\p{N}]{3,}""").findAll(text.lowercase(Locale.US))
    .map { it.value.removeSuffix("s") }.filter { it !in STOP }.toSet()

/** The memories worth sending for [question]: same Space or all Spaces, and sharing a word with it. */
fun relevantMemories(all: List<Memory>, question: String, selectedSpace: Long): List<Memory> {
    val asked = keywords(question)
    return all.filter { selectedSpace == 0L || it.spaceId == 0L || it.spaceId == selectedSpace }
        .map { it to (keywords(it.text) intersect asked).size }
        // How the user wants answers worded applies to every question, a few of them at most.
        .filter { (m, score) -> score > 0 || m.type == MemoryType.AI }
        .sortedWith(compareByDescending<Pair<Memory, Int>> { it.second }.thenByDescending { it.first.createdAt })
        .take(MAX_RELEVANT).map { it.first }
}

/** Added to the system prompt. Empty when nothing is relevant. */
fun memoryBlock(memories: List<Memory>): String =
    if (memories.isEmpty()) "" else "\n\nThings the user asked you to remember (preferences only; figures from tools always win):\n" +
        memories.joinToString("\n") { "- ${it.text}" }

/** Tells the model how to suggest a memory. Left out of private chats. */
val MEMORY_SUGGESTION_RULES = """

Remembering: when the user states a lasting preference, rule or habit worth keeping ("I never want to
spend over 5000 on food", "reply in short sentences"), add to your final answer
"remember": {"text": "short sentence about the user", "type": "rule|preference|lifestyle|space|ai|transaction", "space": null}.
It is only a suggestion; the user decides. Never suggest anything for a one-off request, a balance or
other figure, a password, PIN, OTP, bank detail or key. Leave "remember" out otherwise.""".trimIndent()

/** The suggestion in a model's answer, if it is acceptable and not already saved. */
fun readSuggestion(answer: String, existing: List<Memory>): MemorySuggestion? {
    val json = firstJsonObject(answer)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
    val item = json.optJSONObject("remember") ?: return null
    val text = item.optString("text").trim()
    if (memoryProblem(text) != null) return null
    if (existing.any { it.text.equals(text, true) }) return null
    val space = if (item.isNull("space")) null else item.optString("space").trim().ifEmpty { null }
    return MemorySuggestion(text, MemoryType.fromWord(item.optString("type")), space)
}

fun encodeMemories(list: List<Memory>): String = JSONArray(list.map {
    JSONObject().put("id", it.id).put("text", it.text).put("type", it.type.name)
        .put("space", it.spaceId).put("at", it.createdAt)
}).toString()

fun decodeMemories(raw: String?): List<Memory> = runCatching {
    val array = JSONArray(raw ?: return emptyList())
    List(array.length()) {
        val o = array.getJSONObject(it)
        Memory(
            o.getLong("id"), o.getString("text"),
            MemoryType.values().firstOrNull { t -> t.name == o.optString("type") } ?: MemoryType.PREFERENCE,
            o.optLong("space", 0), o.optLong("at", 0)
        )
    }
}.getOrDefault(emptyList())

/** Memories matching [query] in their text or type; everything when it is blank. */
fun searchMemories(all: List<Memory>, query: String): List<Memory> {
    val q = query.trim().lowercase(Locale.US)
    return if (q.isEmpty()) all else all.filter { it.text.lowercase(Locale.US).contains(q) || it.type.label.lowercase(Locale.US).contains(q) }
}
