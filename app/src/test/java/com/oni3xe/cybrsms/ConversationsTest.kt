package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.Conversations
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.TYPE_INBOX
import com.oni3xe.cybrsms.data.TYPE_SENT
import com.oni3xe.cybrsms.data.isIncoming
import com.oni3xe.cybrsms.data.isOutgoing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationsTest {
    private fun msg(
        id: Long,
        thread: Long,
        address: String,
        body: String,
        date: Long,
        type: Int = TYPE_INBOX,
        read: Boolean = true,
    ) = SmsMessage(id, thread, address, body, date, type, read)

    @Test
    fun groupsByThreadNewestFirst() {
        val messages = listOf(
            msg(1, 10, "5551111", "old A", 100),
            msg(2, 20, "5552222", "mid B", 200),
            msg(3, 10, "5551111", "new A", 300, TYPE_SENT),
            msg(4, 30, "5553333", "newest C", 400),
        )
        val grouped = Conversations.group(messages)
        assertEquals(listOf(30L, 10L, 20L), grouped.map { it.threadId })
        assertEquals("new A", grouped[1].snippet)
        assertEquals("5551111", grouped[1].address)
        assertEquals(2, grouped[1].messageCount)
        assertEquals(400L, grouped[0].date)
    }

    @Test
    fun unreadCountsOnlyIncomingUnread() {
        val messages = listOf(
            msg(1, 1, "555", "hi", 1, TYPE_INBOX, read = false),
            msg(2, 1, "555", "again", 2, TYPE_INBOX, read = false),
            msg(3, 1, "555", "out", 3, TYPE_SENT, read = false),
            msg(4, 1, "555", "seen", 4, TYPE_INBOX, read = true),
        )
        val row = Conversations.group(messages).single()
        assertEquals(2, row.unreadCount)
        assertEquals("seen", row.snippet)
    }

    @Test
    fun emptyGroupIsEmpty() {
        assertTrue(Conversations.group(emptyList()).isEmpty())
    }

    @Test
    fun sortThreadIsChronologicalAndStableById() {
        val messages = listOf(
            msg(4, 1, "A", "d", 20),
            msg(2, 1, "A", "b", 10),
            msg(3, 1, "A", "c", 20),
            msg(1, 1, "A", "a", 10),
        )
        assertEquals(listOf(1L, 2L, 3L, 4L), Conversations.sortThread(messages).map { it.id })
    }

    @Test
    fun searchMatchesAddressNameSnippetAndDigits() {
        val rows = listOf(
            Conversation(1, "+1 (555) 123-4567", "meet at noon", 1, 0, 1),
            Conversation(2, "8005550000", "shipping update", 2, 0, 1),
        )
        val names = mapOf("+15551234567" to "Ada")
        assertEquals(listOf(1L), Conversations.filter(rows, "ada", names).map { it.threadId })
        assertEquals(listOf(1L), Conversations.filter(rows, "555-123", names).map { it.threadId })
        assertEquals(listOf(2L), Conversations.filter(rows, "SHIPPING", names).map { it.threadId })
        assertEquals(listOf(1L, 2L), Conversations.filter(rows, "  ", names).map { it.threadId })
        assertTrue(Conversations.filter(rows, "zzz", names).isEmpty())
    }

    @Test
    fun displayLabelFallsBackToAddressOrUnknown() {
        val names = mapOf("5551234567" to "Ada")
        assertEquals("Ada", Conversations.displayLabel("(555) 123-4567", names))
        assertEquals("8001112222", Conversations.displayLabel("8001112222", emptyMap()))
        assertEquals("UNKNOWN", Conversations.displayLabel("  ", emptyMap()))
    }

    @Test
    fun snippetCollapsesAndCaps() {
        assertEquals("a b c", Conversations.snippet("a\n\n b\tc"))
        assertEquals("", Conversations.snippet("  \n"))
        val long = "word ".repeat(40)
        val snippet = Conversations.snippet(long)
        assertTrue(snippet.length <= Conversations.SNIPPET_MAX)
        assertFalse(snippet.contains('\n'))
    }

    @Test
    fun incomingOutgoingFlags() {
        assertTrue(msg(1, 1, "A", "", 1, TYPE_INBOX).isIncoming())
        assertFalse(msg(1, 1, "A", "", 1, TYPE_INBOX).isOutgoing())
        assertTrue(msg(1, 1, "A", "", 1, TYPE_SENT).isOutgoing())
        assertFalse(msg(1, 1, "A", "", 1, TYPE_SENT).isIncoming())
    }
}
