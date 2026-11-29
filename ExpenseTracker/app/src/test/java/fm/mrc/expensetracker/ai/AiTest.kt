package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.data.PendingPayment
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.localDateTime
import fm.mrc.expensetracker.domain.toEpochSecond
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class AiTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.of(2026, 11, 29, 21, 30)

    private fun models(vararg ids: String) = HttpResponse(
        200, """{"data":[${ids.joinToString(",") { "{\"id\":\"$it\"}" }}]}"""
    )

    private fun openAiReply(text: String) = HttpResponse(
        200, JSONObject.quote(text).let { """{"choices":[{"message":{"content":$it}}]}""" }
    )

    /** A fake provider: [chat] decides the answer for each model asked. */
    private fun fake(
        list: HttpResponse,
        tried: MutableList<String> = mutableListOf(),
        chat: (String) -> HttpResponse
    ) = Transport { url, _, body, _ ->
        if (url.contains("/models")) list
        else JSONObject(body!!).getString("model").let { tried += it; chat(it) }
    }

    private fun kindOf(block: () -> Unit): AiException.Kind =
        assertThrows(AiException::class.java) { block() }.kind

    @Test
    fun connectSkipsListedModelsThatDoNotAnswer() {
        val tried = mutableListOf<String>()
        val list = models(
            "nvidia/nemotron-3.5-lightning-30b-a3b", "nvidia/nemotron-3-ultra-550b-a55b",
            "nvidia/nemotron-3.5-embed-1b"
        )
        val client = AiClient(AiProvider.NVIDIA, "k", fake(list, tried) {
            if (it.contains("lightning")) HttpResponse(404, "gone") else openAiReply("OK")
        })
        val connection = client.connect()
        assertEquals("nvidia/nemotron-3-ultra-550b-a55b", connection.model)
        assertEquals(2, tried.size)
        assertFalse(connection.models.any { it.contains("embed") })
    }

    @Test
    fun connectFallsBackToABasicModelWhenTheListIsUnavailable() {
        val tried = mutableListOf<String>()
        val client = AiClient(
            AiProvider.OPENAI, "k", fake(HttpResponse(500, ""), tried) { openAiReply("OK") }
        )
        assertEquals("gpt-4o-mini", client.connect().model)
        assertEquals(listOf("gpt-4o-mini"), tried)
    }

    @Test
    fun aRejectedKeyStopsAtOnce() {
        val tried = mutableListOf<String>()
        val client = AiClient(
            AiProvider.NVIDIA, "k",
            fake(models("meta/llama-3.1-8b-instruct"), tried) { HttpResponse(401, "no") }
        )
        assertEquals(AiException.Kind.BAD_KEY, kindOf { client.connect() })
        assertEquals(1, tried.size)
        val gemini = AiClient(AiProvider.GEMINI, "k") { _, _, _, _ ->
            HttpResponse(400, "API key not valid. Please pass a valid API key.")
        }
        assertEquals(AiException.Kind.BAD_KEY, kindOf { gemini.connect() })
    }

    @Test
    fun errorsNeverRepeatTheKeyOrTheServerText() {
        val client = AiClient(AiProvider.GROQ, "secret-key-123") { _, _, _, _ ->
            HttpResponse(500, "echo secret-key-123")
        }
        val error = assertThrows(AiException::class.java) { client.connect() }
        assertTrue(error.message!!.contains("not working"))
        assertFalse(error.message!!.contains("secret-key-123"))
    }

    @Test
    fun noNetworkIsReportedAsSuch() {
        val client = AiClient(AiProvider.NVIDIA, "k") { _, _, _, _ -> throw IOException("down") }
        assertEquals(AiException.Kind.NETWORK, kindOf { client.connect() })
    }

    @Test
    fun claudeUsesItsOwnHeadersAndMessageShape() {
        var sentHeaders = emptyMap<String, String>()
        var sentUrl = ""
        var sent = JSONObject()
        val client = AiClient(AiProvider.ANTHROPIC, "k") { url, headers, body, _ ->
            sentUrl = url
            sentHeaders = headers
            sent = JSONObject(body!!)
            HttpResponse(
                200,
                """{"stop_reason":"end_turn","content":[
                    {"type":"thinking","thinking":""},{"type":"text","text":"Hello"}]}"""
            )
        }
        val answer = client.complete("claude-opus-5-5", "sys", listOf(ChatTurn(true, "hi")))
        assertEquals("Hello", answer)
        assertEquals("https://api.anthropic.com/v1/messages", sentUrl)
        assertEquals("k", sentHeaders["x-api-key"])
        assertEquals("2023-06-01", sentHeaders["anthropic-version"])
        assertNull(sentHeaders["Authorization"])
        assertEquals("sys", sent.getString("system"))
        assertEquals(1, sent.getJSONArray("messages").length())
        assertEquals("default", sent.getString("fallbacks"))
        assertFalse(sent.has("temperature"))
        client.complete("claude-haiku-5-5", "sys", listOf(ChatTurn(true, "hi")))
        assertFalse(sent.has("fallbacks"))
    }

    @Test
    fun inlineReasoningIsRemoved() {
        val client = AiClient(AiProvider.NVIDIA, "k") { _, _, _, _ ->
            openAiReply("<think>hmm {x}</think>Food")
        }
        assertEquals("Food", client.complete("m", "s", listOf(ChatTurn(true, "q"))))
    }

    @Test
    fun categoryMustBeExactlyOneKnownName() {
        assertEquals("Transport", readCategory("Transport.", false))
        assertEquals("Freelance", readCategory("freelance", true))
        assertNull(readCategory("Food or Transport", false))
        assertNull(readCategory("Groceries", false))
    }

    private fun past(note: String, category: String, date: Long, isIncome: Boolean = false) =
        Transaction(0, note, 100, isIncome, category, date)

    @Test
    fun historyUsesTheLatestChoiceForTheSameNote() {
        val all = listOf(past("Auto to office", "Other", 1), past("auto to office", "Transport", 2))
        assertEquals("Transport", categoryFromHistory(all, " AUTO TO OFFICE ", false))
        assertNull(categoryFromHistory(all, "Auto to office", true))
        assertNull(categoryFromHistory(all, "", false))
    }

    private fun record(
        amount: String = "\"450\"",
        type: String = "expense",
        date: String = "2026-11-28",
        category: String = "Food",
        time: String = "null"
    ) = """{"amount":$amount,"type":"$type","category":"$category","note":"Lunch {x}",
        "date":"$date","time":$time}"""

    private fun read(vararg records: String) = readChatReply(
        "Sure!\n```json\n{\"reply\":\"Added } it\",\"records\":[${records.joinToString(",")}]}\n```",
        now, zone
    )

    @Test
    fun chatRecordsAreReadFromFencedJson() {
        val result = read(record(), record(amount = "1200.5", date = "2026-11-29"))
        assertEquals("Added } it", result.reply)
        assertEquals(listOf(45000L, 120050L), result.records.map { it.amountMinor })
        assertEquals(LocalDateTime.of(2026, 11, 28, 12, 0), result.records[0].localDateTime(zone))
        assertEquals(now, result.records[1].localDateTime(zone))
        assertNull(result.problem)
    }

    @Test
    fun oneBadRecordMeansNothingIsSaved() {
        val bad = listOf(
            record(amount = "null"), record(amount = "\"\""), record(amount = "-5"),
            record(amount = "0"), record(amount = "10.555"), record(type = "maybe"),
            record(date = "2026-11-30"), record(date = "1999-01-01"), record(date = "yesterday")
        )
        bad.forEach {
            val result = read(record(), it)
            assertTrue(it, result.records.isEmpty())
            assertNotNull(it, result.problem)
        }
        assertTrue(read(*Array(21) { record() }).records.isEmpty())
    }

    @Test
    fun aQuestionOrPlainTextSavesNothing() {
        val question = readChatReply("""{"reply":"How much was it?","records":[]}""", now, zone)
        assertEquals("How much was it?", question.reply)
        assertTrue(question.records.isEmpty())
        val plain = readChatReply("How much was it?", now, zone)
        assertEquals("How much was it?", plain.reply)
        assertTrue(plain.records.isEmpty())
    }

    @Test
    fun unknownCategoriesBecomeOther() {
        assertEquals("Other", read(record(category = "Groceries")).records.single().category)
        assertEquals("Food", read(record(category = "food")).records.single().category)
    }

    @Test
    fun tipsSummaryLeavesOutNotesClientNamesAndOldFreeText() {
        val time = LocalDateTime.of(2026, 11, 5, 10, 0).toEpochSecond(zone)
        val summary = tipsSummary(
            all = listOf(
                past("PRIVATE-NOTE", "Food", time), past("x", "PRIVATE-CATEGORY", time)
            ),
            budgets = mapOf("Food" to 5000L, "PRIVATE-BUDGET" to 1L),
            recurring = emptyList(),
            pending = listOf(PendingPayment(1, "PRIVATE-CLIENT", 900, 1)),
            month = YearMonth.of(2026, 11),
            today = LocalDate.of(2026, 11, 29),
            zone = zone
        )
        assertFalse(summary, summary.contains("PRIVATE"))
        assertTrue(summary.contains("spent on Food"))
        assertTrue(summary.contains("Owed by clients"))
    }
}
