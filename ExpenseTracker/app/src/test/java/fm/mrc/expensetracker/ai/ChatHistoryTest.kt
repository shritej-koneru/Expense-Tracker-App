package fm.mrc.expensetracker.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatHistoryTest {
    private val lines = listOf(SavedLine(true, "  How much   did I spend today? "), SavedLine(false, "You spent 800", false))

    @Test
    fun titleIsTheFirstThingYouSaid() {
        assertEquals("How much did I spend today?", chatTitle(lines))
        assertEquals("Chat", chatTitle(listOf(SavedLine(false, "hi"))))
        assertEquals(60, chatTitle(listOf(SavedLine(true, "x".repeat(200)))).length)
    }

    @Test
    fun chatsSurviveSavingAndStayNewestFirstAndCapped() {
        val one = SavedChat(1, "a", 10, lines)
        assertEquals(listOf(one), decodeChats(encodeChats(listOf(one))))
        assertEquals(emptyList<SavedChat>(), decodeChats("broken"))
        var all = emptyList<SavedChat>()
        for (i in 1..MAX_CHATS + 5) all = withChat(all, SavedChat(i.toLong(), "c$i", i.toLong(), lines))
        assertEquals(MAX_CHATS, all.size)
        assertEquals((MAX_CHATS + 5).toLong(), all.first().id)
        // Updating a chat replaces it instead of adding a second copy, and moves it to the top.
        all = withChat(all, SavedChat(10, "renamed", 999, lines))
        assertEquals(listOf(10L), all.take(1).map { it.id })
        assertEquals(1, all.count { it.id == 10L })
    }
}
