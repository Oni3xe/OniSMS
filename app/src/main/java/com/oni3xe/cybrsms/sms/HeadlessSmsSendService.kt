package com.oni3xe.cybrsms.sms

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.oni3xe.cybrsms.data.SmsRepository
import com.oni3xe.cybrsms.data.SmsUri

/**
 * Quick-reply hook for the default SMS role (`RESPOND_VIA_MESSAGE`).
 * Handles `sms` / `smsto` text via SmsManager. `mms` / `mmsto` are accepted
 * for eligibility; image MMS is sent from the composer, not this headless path.
 */
class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null) {
            val scheme = intent.data?.scheme?.lowercase()
            if (scheme == null || scheme == "sms" || scheme == "smsto") {
                val target = SmsUri.parse(
                    uri = intent.dataString,
                    smsBody = intent.getStringExtra("sms_body"),
                    text = intent.getStringExtra(Intent.EXTRA_TEXT),
                )
                val address = target.addresses.firstOrNull().orEmpty()
                val body = target.body
                if (address.isNotBlank() && body.isNotBlank()) {
                    SmsRepository(applicationContext).send(address, body)
                }
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
