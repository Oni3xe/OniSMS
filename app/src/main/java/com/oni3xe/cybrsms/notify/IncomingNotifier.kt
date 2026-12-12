package com.oni3xe.cybrsms.notify

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import com.oni3xe.cybrsms.MainActivity
import com.oni3xe.cybrsms.R
import com.oni3xe.cybrsms.data.SmsRepository

/**
 * One MessagingStyle notification per conversation: sender + preview, tap opens the thread, and an
 * inline Reply (RemoteInput) that [QuickReplyReceiver] sends through the normal SMS path.
 */
object IncomingNotifier {
    const val CHANNEL_ID = "incoming_messages"
    const val ACTION_OPEN_THREAD = "com.oni3xe.cybrsms.action.OPEN_THREAD"
    const val ACTION_REPLY = "com.oni3xe.cybrsms.action.QUICK_REPLY"
    const val EXTRA_THREAD_ID = "thread_id"
    const val EXTRA_ADDRESS = "address"
    const val EXTRA_TITLE = "title"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
    const val KEY_REPLY = "reply_text"
    const val TAG = "thread"
    private val RED = com.oni3xe.cybrsms.chromekit.Tokens.Color.RED.toInt()

    /** A new incoming message. */
    @SuppressLint("MissingPermission")
    fun post(context: Context, address: String, body: String, hasImage: Boolean, threadId: Long, date: Long) {
        val app = context.applicationContext
        if (!NotifyPolicy.shouldNotify(ActiveConversation.snapshot(), threadId, address)) {
            // The user is looking at this conversation: no alert, and nothing left unread behind it.
            runCatching { SmsRepository(app).markThreadRead(threadId) }
            return
        }
        val manager = NotificationManagerCompat.from(app)
        if (!manager.areNotificationsEnabled()) return
        val name = runCatching { SmsRepository(app).resolveDisplayNames(listOf(address))[address] }.getOrNull()
        val title = NotifyPolicy.title(name, address)
        val id = NotifyPolicy.notificationId(threadId, address)
        val style = existingStyle(app, id) ?: newStyle(title)
        style.addMessage(NotifyPolicy.preview(body, hasImage), date, sender(title, address))
        notify(app, id, build(app, id, threadId, address, title, style, alert = true))
    }

    /** After a quick reply: the sent (or failed) reply is appended so the shade shows the exchange. */
    @SuppressLint("MissingPermission")
    fun showReply(context: Context, id: Int, threadId: Long, address: String, title: String, reply: String, sent: Boolean, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val style = existingStyle(app, id) ?: newStyle(title)
        style.addMessage(NotifyPolicy.replyLine(reply, sent), now, null as Person?)
        notify(app, id, build(app, id, threadId, address, title, style, alert = false))
    }

    fun cancel(context: Context, threadId: Long, address: String) {
        val manager = NotificationManagerCompat.from(context.applicationContext)
        if (threadId > 0L) manager.cancel(TAG, NotifyPolicy.notificationId(threadId, ""))
        if (address.isNotBlank()) manager.cancel(TAG, NotifyPolicy.notificationId(0L, address))
    }

    internal fun build(
        app: Context,
        id: Int,
        threadId: Long,
        address: String,
        title: String,
        style: NotificationCompat.MessagingStyle,
        alert: Boolean,
    ): android.app.Notification {
        ensureChannel(NotificationManagerCompat.from(app))
        val open = Intent(app, MainActivity::class.java)
            .setAction(ACTION_OPEN_THREAD)
            .putExtra(EXTRA_THREAD_ID, threadId)
            .putExtra(EXTRA_ADDRESS, address)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(app, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Lock screen shows only that something arrived; sender, text and Reply need an unlocked phone.
        val hidden = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(app.getString(R.string.notif_new_message))
            .setColor(RED)
            .build()
        val last = style.messages.lastOrNull()
        return NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(title)
            .setContentText(last?.text)
            .setStyle(style)
            .setColor(RED)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .setWhen(last?.timestamp ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setOnlyAlertOnce(!alert)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .addAction(replyAction(app, id, threadId, address, title))
            .build()
    }

    /** The only mutable PendingIntent in the app: RemoteInput must fill in the typed text. Explicit component, not exported. */
    private fun replyAction(app: Context, id: Int, threadId: Long, address: String, title: String): NotificationCompat.Action {
        val intent = Intent(app, QuickReplyReceiver::class.java)
            .setAction(ACTION_REPLY)
            .putExtra(EXTRA_THREAD_ID, threadId)
            .putExtra(EXTRA_ADDRESS, address)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_NOTIFICATION_ID, id)
        val pending = PendingIntent.getBroadcast(app, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or replyMutability())
        val input = RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build()
        return NotificationCompat.Action.Builder(R.drawable.ic_stat_message, "Reply", pending)
            .addRemoteInput(input)
            .setAllowGeneratedReplies(false)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }

    internal fun replyMutability(): Int = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0

    private val me = Person.Builder().setName("You").build()

    private fun newStyle(title: String) = NotificationCompat.MessagingStyle(me).setConversationTitle(null).also { it.isGroupConversation = false }

    private fun sender(title: String, address: String) = Person.Builder().setName(title).setKey(address).build()

    /** The conversation's notification still in the shade, so a new line keeps the earlier ones. */
    private fun existingStyle(app: Context, id: Int): NotificationCompat.MessagingStyle? = runCatching {
        val active = app.getSystemService(NotificationManager::class.java)?.activeNotifications ?: return null
        val sbn = active.firstOrNull { it.id == id && it.tag == TAG } ?: return null
        NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(sbn.notification)
    }.getOrNull()

    @SuppressLint("MissingPermission")
    private fun notify(app: Context, id: Int, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(app).notify(TAG, id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post: drop the alert, keep the message.
        }
    }

    private fun ensureChannel(manager: NotificationManagerCompat) {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName("Messages")
            .setDescription("New SMS and MMS")
            .build()
        manager.createNotificationChannel(channel)
    }
}
