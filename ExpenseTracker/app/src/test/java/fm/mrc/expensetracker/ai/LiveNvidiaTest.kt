package fm.mrc.expensetracker.ai

import fm.mrc.expensetracker.domain.localDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Talks to the real NVIDIA service. Skipped unless the NVIDIA_API_KEY environment variable
 * is set. Never write a key into this file.
 */
class LiveNvidiaTest {
    private val key = System.getenv("NVIDIA_API_KEY").orEmpty()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.of(2026, 11, 29, 21, 30)

    private fun client(): Pair<AiClient, String> {
        assumeTrue("NVIDIA_API_KEY is not set", key.isNotBlank())
        val client = AiClient(AiProvider.NVIDIA, key)
        val connection = client.connect()
        println("LIVE model: ${connection.model} of ${connection.models.size} chat models")
        return client to connection.model
    }

    @Test
    fun aWrongKeyIsRejected() {
        assumeTrue("NVIDIA_API_KEY is not set", key.isNotBlank())
        val error = assertThrows(AiException::class.java) {
            AiClient(AiProvider.NVIDIA, "not-a-real-key").connect()
        }
        println("LIVE wrong key: ${error.kind}: ${error.message}")
        assertTrue(error.kind in setOf(AiException.Kind.BAD_KEY, AiException.Kind.FORBIDDEN))
    }

    @Test
    fun categorisesTypicalNotes() {
        val (client, model) = client()
        val cases = listOf(
            "Auto ride to the client office" to "Transport",
            "Dinner with friends at a restaurant" to "Food",
            "Electricity bill for October" to "Bills",
            "Figma monthly subscription" to "Software",
            "Medicines from the pharmacy" to "Health"
        )
        var right = 0
        cases.forEach { (note, expected) ->
            val reply = client.complete(
                model, categoryPrompt(false), listOf(ChatTurn(true, categoryQuestion(note, 50000)))
            )
            val got = readCategory(reply, false)
            println("LIVE category: $note -> $got (expected $expected)")
            if (got == expected) right++
        }
        assertTrue("only $right of ${cases.size} correct", right >= 4)
    }

    private fun say(client: AiClient, model: String, turns: List<ChatTurn>): ChatReply {
        val raw = client.complete(model, chatPrompt(LocalDate.of(2026, 11, 29)), turns)
        println("LIVE chat: ${turns.last().text}\n  -> ${raw.replace("\n", " ")}")
        return readChatReply(raw, now, zone)
    }

    @Test
    fun recordsSeveralEntriesFromOneMessage() {
        val (client, model) = client()
        val result = say(
            client, model, listOf(
                ChatTurn(
                    true,
                    "Yesterday I paid 250 for lunch and 1,200 for the electricity bill. " +
                        "Today a client paid me 15000 for a logo design."
                )
            )
        )
        assertEquals(setOf(25000L, 120000L, 1500000L), result.records.map { it.amountMinor }.toSet())
        assertEquals(1, result.records.count { it.isIncome })
        assertEquals(
            2, result.records.count { it.localDateTime(zone).toLocalDate() == LocalDate.of(2026, 11, 28) }
        )
    }

    @Test
    fun asksForAMissingAmountThenRecordsOnlyThatEntry() {
        val (client, model) = client()
        val first = ChatTurn(true, "I bought groceries today")
        val question = say(client, model, listOf(first))
        assertTrue("saved without an amount", question.records.isEmpty())
        val answer = say(
            client, model, listOf(
                first,
                ChatTurn(false, """{"reply":"${question.reply.replace("\"", "'")}","records":[]}"""),
                ChatTurn(true, "it was 640 rupees")
            )
        )
        assertEquals(listOf(64000L), answer.records.map { it.amountMinor })
    }

    @Test
    fun givesTipsFromTotals() {
        val (client, model) = client()
        val tips = client.complete(
            model, TIPS_PROMPT, listOf(
                ChatTurn(
                    true,
                    "Today: 2026-11-29\n2026-11: income ₹60,000.00, spent ₹42,000.00\n" +
                        "  spent on Food: ₹14,000.00\nMonthly budget for Food: ₹10,000.00"
                )
            )
        )
        println("LIVE tips:\n$tips")
        assertTrue(tips.length > 80)
    }
}
