package com.oni3xe.cybrsms.data

/**
 * Conversation list tabs. Pinned rows stay in All. Archived rows leave All and Favorites
 * until a new incoming message clears the archive flag.
 */
enum class InboxTab { Favorites, All, Archive }

data class ConversationMeta(
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val archivedAt: Long = 0L,
)

object InboxRules {
    fun visible(tab: InboxTab, pinned: Boolean, archived: Boolean): Boolean = when (tab) {
        InboxTab.Archive -> archived
        InboxTab.Favorites -> pinned && !archived
        InboxTab.All -> !archived
    }

    fun filter(
        conversations: List<Conversation>,
        tab: InboxTab,
        meta: Map<Long, ConversationMeta>,
    ): List<Conversation> = conversations.filter { row ->
        val flags = meta[row.threadId]
        visible(tab, flags?.pinned == true, flags?.archived == true)
    }

    /** A new incoming SMS or MMS clears archive and keeps pin. */
    fun onIncoming(meta: ConversationMeta): ConversationMeta =
        if (meta.archived) meta.copy(archived = false, archivedAt = 0L) else meta
}
