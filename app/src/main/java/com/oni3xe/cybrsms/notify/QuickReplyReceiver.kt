package com.oni3xe.cybrsms.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.annotation.VisibleForTesting
import androidx.core.app.RemoteInput
import com.oni3xe.cybrsms.data.SmsInboxEvents
import com.oni3xe.cybrsms.data.SmsRepository
import com.oni3xe.cybrsms.sms.MmsWork

/** Inline Reply from a message notification: send through [SmsRepository.send], then show the outcome in the notification. */
class QuickReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != IncomingNotifier.ACTION_REPLY) return
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(IncomingNotifier.KEY_REPLY)?.toString().orEmpty()
        val address = intent.getStringExtra(IncomingNotifier.EXTRA_ADDRESS).orEmpty()
        val threadId = intent.getLongExtra(IncomingNotifier.EXTRA_THREAD_ID, 0L)
        val title = intent.getStringExtra(IncomingNotifier.EXTRA_TITLE).orEmpty().ifBlank { address }
        val id = intent.getIntExtra(IncomingNotifier.EXTRA_NOTIFICATION_ID, NotifyPolicy.notificationId(threadId, address))
        val app = context.applicationContext
        val pending = goAsync()
        MmsWork.go(pending) {
            val reply = text.trim()
            if (reply.isEmpty() || address.isBlank()) {
                // Nothing to send: re-post so the shade stops showing the reply spinner.
                IncomingNotifier.showReply(app, id, threadId, address, title, "", sent = false)
                return@go
            }
            val sent = runCatching { sender(app, address, reply) }.getOrElse { Result.failure(it) }.isSuccess
            if (sent) {
                runCatching { SmsRepository(app).markThreadRead(threadId) }
                SmsInboxEvents.notifyChanged()
            }
            IncomingNotifier.showReply(app, id, threadId, address, title, reply, sent)
        }
    }

    internal companion object {
        /** Seam for tests; production uses the app's normal SMS send path. */
        @VisibleForTesting
        @Volatile
        var sender: (Context, String, String) -> Result<Unit> = { c, a, t -> SmsRepository(c).send(a, t) }
    }
}
