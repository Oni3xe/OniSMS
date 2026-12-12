package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.notify.ActiveView
import com.oni3xe.cybrsms.notify.NotifyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifyPolicyTest {
    private val open = ActiveView(appVisible = true, threadId = 7L, address = "+1 (555) 010-0001")

    @Test
    fun notifiesWhenAppIsNotVisible() {
        assertTrue(NotifyPolicy.shouldNotify(ActiveView.NONE, 7L, "+15550100001"))
        assertTrue(NotifyPolicy.shouldNotify(open.copy(appVisible = false), 7L, "+15550100001"))
    }

    @Test
    fun staysQuietForTheOpenConversation() {
        assertFalse(NotifyPolicy.shouldNotify(open, 7L, "+15550100001"))
        assertFalse(NotifyPolicy.shouldNotify(open, 0L, "+15550100001"))
        assertFalse(NotifyPolicy.shouldNotify(open, 7L, ""))
    }

    @Test
    fun notifiesForAnotherConversationWhileAppIsOpen() {
        assertTrue(NotifyPolicy.shouldNotify(open, 8L, "+15550100002"))
    }

    @Test
    fun inboxScreenIsNotAConversation() {
        val inbox = ActiveView(appVisible = true, threadId = 0L, address = "")
        assertTrue(NotifyPolicy.shouldNotify(inbox, 7L, "+15550100001"))
        assertTrue(NotifyPolicy.shouldNotify(inbox, 0L, ""))
    }

    @Test
    fun titleIsContactNameElseNumber() {
        assertEquals("Ada", NotifyPolicy.title("Ada", "+15550100001"))
        assertEquals("+15550100001", NotifyPolicy.title(null, " +15550100001 "))
        assertEquals("+15550100001", NotifyPolicy.title("  ", "+15550100001"))
        assertEquals(NotifyPolicy.UNKNOWN_SENDER, NotifyPolicy.title(null, " "))
    }

    @Test
    fun previewCollapsesWhitespaceAndTruncates() {
        assertEquals("hello there", NotifyPolicy.preview("  hello \n there ", false))
        val long = "x".repeat(300)
        val cut = NotifyPolicy.preview(long, false)
        assertEquals(NotifyPolicy.PREVIEW_MAX + 1, cut.length)
        assertTrue(cut.endsWith("\u2026"))
    }

    @Test
    fun previewMarksImages() {
        assertEquals(NotifyPolicy.IMAGE_PREVIEW, NotifyPolicy.preview("", true))
        assertEquals("[ IMAGE ] look", NotifyPolicy.preview("look", true))
        assertEquals(NotifyPolicy.EMPTY_PREVIEW, NotifyPolicy.preview("  ", false))
    }

    @Test
    fun oneNotificationIdPerConversation() {
        assertEquals(7, NotifyPolicy.notificationId(7L, "a"))
        assertEquals(7, NotifyPolicy.notificationId(7L, "b"))
        assertEquals(NotifyPolicy.notificationId(0L, "+1 555 010 0001"), NotifyPolicy.notificationId(0L, "+15550100001"))
        assertNotEquals(NotifyPolicy.notificationId(0L, "+15550100001"), NotifyPolicy.notificationId(0L, "+15550100002"))
    }

    @Test
    fun permissionPromptIsOnceAndOnlyOnAndroid13WithTheRole() {
        assertTrue(NotifyPolicy.shouldPromptPermission(33, granted = false, askedBefore = false, roleHeld = true))
        assertFalse(NotifyPolicy.shouldPromptPermission(32, false, false, true))
        assertFalse(NotifyPolicy.shouldPromptPermission(34, true, false, true))
        assertFalse(NotifyPolicy.shouldPromptPermission(34, false, true, true))
        assertFalse(NotifyPolicy.shouldPromptPermission(34, false, false, false))
    }
}
