package com.oni3xe.cybrsms.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.oni3xe.cybrsms.mms.MmsTransfer

/** Results for [android.telephony.SmsManager.sendMultimediaMessage] and downloadMultimediaMessage. */
class MmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        val code = resultCode
        MmsWork.go(pending) {
            when (intent.action) {
                MmsTransfer.ACTION_DOWNLOADED -> MmsTransfer.onDownloaded(app, intent, code)
                MmsTransfer.ACTION_SENT -> MmsTransfer.onSent(app, intent, code)
            }
        }
    }
}
