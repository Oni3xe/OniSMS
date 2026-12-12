package com.oni3xe.cybrsms

import com.oni3xe.chromekit.HudPaneNav
import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.InboxTab
import com.oni3xe.cybrsms.ui.SmsDeck
import com.oni3xe.cybrsms.ui.SmsNav
import com.oni3xe.cybrsms.ui.SmsPane
import com.oni3xe.cybrsms.ui.SmsRoute
import com.oni3xe.cybrsms.ui.SmsUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** Pane routes, system Back from the panes, and which thread the deck bar shows. */
class PaneNavTest {
    @Test fun stripIsThreePanesAndSettingsIsNotASegment() {
        assertEquals(listOf("Chats", "Pinned", "Archive"), SmsPane.strip.map { it.label })
        assertEquals(listOf("01 Chats", "02 Pinned", "03 Archive"), SmsPane.strip.map { it.contentDescription })
        assertFalse(SmsPane.strip.any { it.label.contains("Settings", ignoreCase = true) })
    }

    @Test fun tabsMapToPanes() {
        assertEquals(SmsPane.Chats, SmsPane.of(InboxTab.All))
        assertEquals(SmsPane.Pinned, SmsPane.of(InboxTab.Favorites))
        assertEquals(SmsPane.Archive, SmsPane.of(InboxTab.Archive))
    }

    @Test fun routes() {
        assertEquals(SmsRoute.Chats, SmsNav.route(SmsUi()))
        assertEquals(SmsRoute.Settings, SmsNav.route(SmsUi(settingsOpen = true)))
        assertEquals(SmsRoute.Archive, SmsNav.route(SmsUi(tab = InboxTab.Archive)))
    }

    @Test fun backFromSettingsOrAnotherPaneGoesHomeThenAsksBeforeExit() {
        assertEquals(HudPaneNav.Back.To(listOf(SmsRoute.Chats)), SmsNav.back(SmsUi(settingsOpen = true)))
        assertEquals(HudPaneNav.Back.To(listOf(SmsRoute.Chats)), SmsNav.back(SmsUi(tab = InboxTab.Favorites)))
        assertEquals(HudPaneNav.Back.To(listOf(SmsRoute.Chats)), SmsNav.back(SmsUi(tab = InboxTab.Archive)))
        assertEquals(HudPaneNav.Back.ConfirmExit, SmsNav.back(SmsUi()))
    }

    private fun c(id: Long, date: Long, unread: Int = 0) = Conversation(id, "+1555000000$id", "msg $id", date, unreadCount = unread, messageCount = 1)

    @Test fun deckShowsTheLastOpenedThread() {
        val d = SmsDeck.pick(listOf(c(1, 300, unread = 2), c(2, 200)), lastThreadId = 2)
        assertEquals(2L, d.conversation?.threadId)
        assertEquals("LAST THREAD", d.eyebrow)
    }

    @Test fun deckFallsBackToNewestUnreadThenNewest() {
        assertEquals(3L, SmsDeck.pick(listOf(c(1, 500), c(3, 300, unread = 4)), lastThreadId = 9).conversation?.threadId)
        assertEquals("4 UNREAD", SmsDeck.pick(listOf(c(1, 500), c(3, 300, unread = 4)), 0).eyebrow)
        assertEquals(1L, SmsDeck.pick(listOf(c(2, 100), c(1, 500)), 0).conversation?.threadId)
    }

    @Test fun emptyInboxDeckIsTheComposeBar() {
        val d = SmsDeck.pick(emptyList(), 0)
        assertNull(d.conversation)
        assertEquals("NO ACTIVE THREAD", d.eyebrow)
    }
}
