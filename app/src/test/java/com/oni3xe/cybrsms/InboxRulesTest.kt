package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.ConversationMeta
import com.oni3xe.cybrsms.data.InboxRules
import com.oni3xe.cybrsms.data.InboxTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxRulesTest {
    private val rows = listOf(
        Conversation(1, "111", "a", 3, 0, 1),
        Conversation(2, "222", "b", 2, 0, 1),
        Conversation(3, "333", "c", 1, 0, 1),
    )

    private val meta = mapOf(
        1L to ConversationMeta(pinned = true, archived = false),
        3L to ConversationMeta(pinned = true, archived = true, archivedAt = 50L),
    )

    @Test
    fun pinnedShowsInFavoritesAndAll() {
        val favorites = InboxRules.filter(rows, InboxTab.Favorites, meta).map { it.threadId }
        val all = InboxRules.filter(rows, InboxTab.All, meta).map { it.threadId }
        assertEquals(listOf(1L), favorites)
        assertEquals(listOf(1L, 2L), all)
        assertTrue(all.contains(1L))
    }

    @Test
    fun archivedShowsOnlyInArchive() {
        val archive = InboxRules.filter(rows, InboxTab.Archive, meta).map { it.threadId }
        assertEquals(listOf(3L), archive)
        assertFalse(InboxRules.visible(InboxTab.All, pinned = true, archived = true))
        assertFalse(InboxRules.visible(InboxTab.Favorites, pinned = true, archived = true))
        assertTrue(InboxRules.visible(InboxTab.Archive, pinned = false, archived = true))
    }

    @Test
    fun unarchiveOnIncomingKeepsPin() {
        val archived = ConversationMeta(pinned = true, archived = true, archivedAt = 50L)
        val next = InboxRules.onIncoming(archived)
        assertFalse(next.archived)
        assertEquals(0L, next.archivedAt)
        assertTrue(next.pinned)
        val plain = ConversationMeta(pinned = false, archived = false)
        assertEquals(plain, InboxRules.onIncoming(plain))
        val visible = InboxRules.filter(
            rows,
            InboxTab.Favorites,
            meta + (3L to next),
        ).map { it.threadId }
        assertEquals(listOf(1L, 3L), visible)
    }
}
