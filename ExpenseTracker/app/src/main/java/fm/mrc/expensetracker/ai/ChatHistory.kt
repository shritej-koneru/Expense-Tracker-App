package fm.mrc.expensetracker.ai

import org.json.JSONArray
import org.json.JSONObject

/** One line of a kept chat. Review cards and Confirm buttons are not kept, only the words. */
data class SavedLine(val fromUser: Boolean, val text: String, val isError: Boolean = false)

data class SavedChat(val id: Long, val title: String, val updated: Long, val lines: List<SavedLine>)

const val MAX_CHATS = 30
const val MAX_LINES = 100

fun chatTitle(lines: List<SavedLine>): String =
    lines.firstOrNull { it.fromUser }?.text?.trim()?.replace(Regex("""\s+"""), " ")?.take(60)?.ifEmpty { null } ?: "Chat"

/** Adds or replaces [chat] and keeps only the newest [MAX_CHATS], newest first. */
fun withChat(all: List<SavedChat>, chat: SavedChat): List<SavedChat> =
    (listOf(chat) + all.filter { it.id != chat.id }).sortedByDescending { it.updated }.take(MAX_CHATS)

fun encodeChats(list: List<SavedChat>): String = JSONArray(list.map { c ->
    JSONObject().put("id", c.id).put("title", c.title).put("at", c.updated).put(
        "lines", JSONArray(c.lines.takeLast(MAX_LINES).map {
            JSONObject().put("u", it.fromUser).put("t", it.text).put("e", it.isError)
        })
    )
}).toString()

fun decodeChats(raw: String?): List<SavedChat> = runCatching {
    val array = JSONArray(raw ?: return emptyList())
    List(array.length()) { i ->
        val o = array.getJSONObject(i)
        val lines = o.getJSONArray("lines")
        SavedChat(
            o.getLong("id"), o.getString("title"), o.getLong("at"),
            List(lines.length()) { j ->
                val l = lines.getJSONObject(j)
                SavedLine(l.getBoolean("u"), l.getString("t"), l.optBoolean("e"))
            }
        )
    }
}.getOrDefault(emptyList())
