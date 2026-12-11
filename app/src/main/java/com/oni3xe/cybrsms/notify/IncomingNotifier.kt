package com.oni3xe.cybrsms.notify

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.oni3xe.cybrsms.MainActivity
import com.oni3xe.cybrsms.R
import com.oni3xe.cybrsms.data.SmsRepository

/** Posts one notification per conversation for a message that was just stored. */
object IncomingNotifier {
    const val CHANNEL_ID = "incoming_messages"
    const val ACTION_OPEN_THREAD = "com.oni3xe.cybrsms.action.OPEN_THREAD"
    const val EXTRA_THREAD_ID = "thread_id"
    const val EXTRA_ADDRESS = "address"
    private const val TAG = "thread"
    private const val RED = 0xFFFF646D.toInt()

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
        ensureChannel(manager)
        val name = runCatching { SmsRepository(app).resolveDisplayNames(listOf(address))[address] }.getOrNull()
        val title = NotifyPolicy.title(name, address)
        val text = NotifyPolicy.preview(body, hasImage)
        val id = NotifyPolicy.notificationId(threadId, address)
        val open = Intent(app, MainActivity::class.java)
            .setAction(ACTION_OPEN_THREAD)
            .putExtra(EXTRA_THREAD_ID, threadId)
            .putExtra(EXTRA_ADDRESS, address)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(app, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Lock screen shows only that something arrived; sender and text need an unlocked phone.
        val hidden = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(app.getString(R.string.notif_new_message))
            .setColor(RED)
            .build()
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(RED)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .setWhen(date)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .build()
        try {
            manager.notify(TAG, id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post: drop the alert, keep the message.
        }
    }

    fun cancel(context: Context, threadId: Long, address: String) {
        val manager = NotificationManagerCompat.from(context.applicationContext)
        if (threadId > 0L) manager.cancel(TAG, NotifyPolicy.notificationId(threadId, ""))
        if (address.isNotBlank()) manager.cancel(TAG, NotifyPolicy.notificationId(0L, address))
    }

    private fun ensureChannel(manager: NotificationManagerCompat) {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName("Messages")
            .setDescription("New SMS and MMS")
            .build()
        manager.createNotificationChannel(channel)
    }
}
