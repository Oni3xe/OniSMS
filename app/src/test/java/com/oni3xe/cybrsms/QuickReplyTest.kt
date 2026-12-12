package com.oni3xe.cybrsms

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oni3xe.cybrsms.notify.ActiveConversation
import com.oni3xe.cybrsms.notify.ActiveView
import com.oni3xe.cybrsms.notify.IncomingNotifier
import com.oni3xe.cybrsms.notify.NotifyPolicy
import com.oni3xe.cybrsms.notify.QuickReplyReceiver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** New-message notification (MessagingStyle, tap, Reply) and the quick-reply round trip. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class QuickReplyTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val nm get() = context.getSystemService(NotificationManager::class.java)
    private val address = "+15550100001"
    private val thread = 42L
    private val id = NotifyPolicy.notificationId(thread, address)
    private val sent = ArrayList<Pair<String, String>>()

    @Before fun setUp() {
        ActiveConversation.set(ActiveView.NONE)
        QuickReplyReceiver.sender = { _, a, t -> sent += a to t; Result.success(Unit) }
    }

    @After fun tearDown() {
        QuickReplyReceiver.sender = { c, a, t -> com.oni3xe.cybrsms.data.SmsRepository(c).send(a, t) }
    }

    private fun posted() = nm.activeNotifications.single { it.id == id && it.tag == IncomingNotifier.TAG }.notification

    private fun messages() = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(posted())!!.messages

    private fun reply(text: String) {
        val action = NotificationCompat.getAction(posted(), 0)!!
        val fill = Intent()
        RemoteInput.addResultsToIntent(action.remoteInputs!!, fill, Bundle().apply { putCharSequence(IncomingNotifier.KEY_REPLY, text) })
        val target = shadowOf(action.actionIntent!!).savedIntent
        val intent = Intent(target).putExtras(fill)
        intent.clipData = fill.clipData
        context.sendBroadcast(intent)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        waitForWorker()
    }

    private fun waitForWorker() {
        val latch = java.util.concurrent.CountDownLatch(1)
        com.oni3xe.cybrsms.sms.MmsWork.executor.execute { latch.countDown() }
        latch.await(5, java.util.concurrent.TimeUnit.SECONDS)
    }

    @Test fun newMessageShowsSenderPreviewAndOpensTheThread() {
        IncomingNotifier.post(context, address, "see you at 8", hasImage = false, threadId = thread, date = 1000L)
        val n = posted()
        assertEquals(IncomingNotifier.CHANNEL_ID, n.channelId)
        val m = messages()
        assertEquals(1, m.size)
        assertEquals("see you at 8", m[0].text.toString())
        assertEquals(address, m[0].person!!.name.toString())
        val open = shadowOf(n.contentIntent).savedIntent
        assertEquals(IncomingNotifier.ACTION_OPEN_THREAD, open.action)
        assertEquals(thread, open.getLongExtra(IncomingNotifier.EXTRA_THREAD_ID, 0L))
        assertTrue("tap intent is immutable", n.contentIntent.isImmutable)
        assertNotNull(n.publicVersion)
    }

    @Test fun replyActionIsTheOnlyMutableIntentAndTargetsTheReceiver() {
        IncomingNotifier.post(context, address, "hi", hasImage = false, threadId = thread, date = 1000L)
        val action = NotificationCompat.getAction(posted(), 0)!!
        assertEquals(NotificationCompat.Action.SEMANTIC_ACTION_REPLY, action.semanticAction)
        assertEquals(IncomingNotifier.KEY_REPLY, action.remoteInputs!!.single().resultKey)
        assertFalse(action.actionIntent!!.isImmutable)
        val target = shadowOf(action.actionIntent!!).savedIntent
        assertEquals(QuickReplyReceiver::class.java.name, target.component!!.className)
        assertEquals(address, target.getStringExtra(IncomingNotifier.EXTRA_ADDRESS))
    }

    @Test fun quickReplySendsThroughTheSendPathAndShowsTheReply() {
        IncomingNotifier.post(context, address, "hi", hasImage = false, threadId = thread, date = 1000L)
        reply("on my way")
        assertEquals(listOf(address to "on my way"), sent)
        val m = messages()
        assertEquals(2, m.size)
        assertEquals("on my way", m[1].text.toString())
        assertEquals(null, m[1].person) // null person = the user
        assertNotNull("Reply stays for another message", NotificationCompat.getAction(posted(), 0))
    }

    @Test fun failedReplyIsMarkedAndCanBeRetried() {
        QuickReplyReceiver.sender = { _, _, _ -> Result.failure(SecurityException("SEND_SMS is not granted")) }
        IncomingNotifier.post(context, address, "hi", hasImage = false, threadId = thread, date = 1000L)
        reply("on my way")
        assertEquals(NotifyPolicy.REPLY_FAILED + ": on my way", messages().last().text.toString())
        assertNotNull(NotificationCompat.getAction(posted(), 0))
    }

    @Test fun senderThatThrowsIsAFailureNotACrash() {
        QuickReplyReceiver.sender = { _, _, _ -> throw IllegalStateException("radio off") }
        IncomingNotifier.post(context, address, "hi", hasImage = false, threadId = thread, date = 1000L)
        reply("x")
        assertTrue(messages().last().text.toString().startsWith(NotifyPolicy.REPLY_FAILED))
    }

    @Test fun emptyReplyIsNotSent() {
        IncomingNotifier.post(context, address, "hi", hasImage = false, threadId = thread, date = 1000L)
        reply("   ")
        assertTrue(sent.isEmpty())
    }

    @Test fun noAlertForTheConversationOnScreen() {
        ActiveConversation.set(ActiveView(appVisible = true, threadId = thread, address = address))
        IncomingNotifier.post(context, address, "hi", hasImage = false, threadId = thread, date = 1000L)
        assertTrue(nm.activeNotifications.none { it.id == id })
    }

    @Test fun replyLines() {
        assertEquals("ok", NotifyPolicy.replyLine("ok", sent = true))
        assertEquals("!! NOT SENT: ok", NotifyPolicy.replyLine("ok", sent = false))
        assertEquals(NotifyPolicy.REPLY_EMPTY, NotifyPolicy.replyLine(" ", sent = true))
    }

    @Suppress("unused") private val flagsDocumented = PendingIntent.FLAG_MUTABLE
}
