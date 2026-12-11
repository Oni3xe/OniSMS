package com.oni3xe.cybrsms.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.oni3xe.cybrsms.data.ConversationMetas
import com.oni3xe.cybrsms.data.SmsInboxEvents
import com.oni3xe.cybrsms.data.SmsRepository
import com.oni3xe.cybrsms.notify.IncomingNotifier

/** Default-SMS inbox hook: persist incoming SMS and notify the open UI. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Telephony.Sms.Intents.SMS_DELIVER_ACTION != intent.action) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return
        val body = messages.joinToString(separator = "") { it.displayMessageBody.orEmpty() }
        val address = messages.first().displayOriginatingAddress.orEmpty()
        if (address.isBlank() && body.isBlank()) return
        val dateSent = messages.first().timestampMillis.let { if (it > 0L) it else System.currentTimeMillis() }
        val date = System.currentTimeMillis()
        val app = context.applicationContext
        val repo = SmsRepository(app)
        val thread = repo.threadIdFor(address)
        if (thread > 0L) ConversationMetas.get(app).unarchiveBlocking(thread)
        repo.insertInbox(address, body, date, dateSent)
        SmsInboxEvents.notifyChanged()
        runCatching { IncomingNotifier.post(app, address, body, hasImage = false, threadId = thread, date = date) }
    }
}
