package com.oni3xe.cybrsms.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.annotation.VisibleForTesting
import com.oni3xe.cybrsms.mms.MmsTransfer

/** Results for [android.telephony.SmsManager.sendMultimediaMessage] and downloadMultimediaMessage. */
class MmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // The result code must be read BEFORE goAsync(): goAsync() hands the PendingResult over, and
        // resultCode then reads 0 (RESULT_CANCELED). That turned every sent MMS into FAILED (#2) and
        // dropped every downloaded one.
        val code = resultCode
        val pending = goAsync()
        val app = context.applicationContext
        MmsWork.go(pending) { handler(app, intent, code) }
    }

    internal companion object {
        /** Seam for tests; production routes to [MmsTransfer]. */
        @VisibleForTesting
        @Volatile
        var handler: (Context, Intent, Int) -> Unit = ::route

        fun route(context: Context, intent: Intent, code: Int) {
            when (intent.action) {
                MmsTransfer.ACTION_DOWNLOADED -> MmsTransfer.onDownloaded(context, intent, code)
                MmsTransfer.ACTION_SENT -> MmsTransfer.onSent(context, intent, code)
            }
        }
    }
}
