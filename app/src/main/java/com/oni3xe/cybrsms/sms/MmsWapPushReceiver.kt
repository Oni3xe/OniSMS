package com.oni3xe.cybrsms.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.oni3xe.cybrsms.mms.MmsTransfer

/** Default-SMS hook for incoming MMS notification pushes. 1:1 download only. */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION != intent.action) return
        val pending = goAsync()
        val app = context.applicationContext
        MmsWork.go(pending) { MmsTransfer.handlePush(app, intent) }
    }
}
