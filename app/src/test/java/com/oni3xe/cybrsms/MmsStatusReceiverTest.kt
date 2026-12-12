package com.oni3xe.cybrsms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oni3xe.cybrsms.mms.MmsTransfer
import com.oni3xe.cybrsms.sms.MmsStatusReceiver
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Issue #2: the sent callback's result code. The platform delivers it as the broadcast's initial
 * result code; reading it after goAsync() returns 0 (RESULT_CANCELED), so every MMS looked failed.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class MmsStatusReceiverTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After fun reset() {
        MmsStatusReceiver.handler = MmsStatusReceiver::route
    }

    private fun deliver(receiver: BroadcastReceiver, code: Int, action: String = "test.mms.result") {
        context.sendOrderedBroadcast(Intent(action), null, receiver, null, code, null, null)
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun received(code: Int, action: String = MmsTransfer.ACTION_SENT): Pair<Int, String?> {
        val seen = AtomicInteger(Int.MIN_VALUE)
        var seenAction: String? = null
        val done = CountDownLatch(1)
        MmsStatusReceiver.handler = { _, intent, c -> seen.set(c); seenAction = intent.action; done.countDown() }
        context.sendOrderedBroadcast(Intent(action), null, MmsStatusReceiver(), null, code, null, null)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue("handler ran", done.await(5, TimeUnit.SECONDS))
        return seen.get() to seenAction
    }

    @Test fun frameworkResultCodeIsGoneAfterGoAsync() {
        // The original bug, reproduced with the real BroadcastReceiver: read after goAsync() is always 0.
        val before = AtomicInteger(Int.MIN_VALUE)
        val after = AtomicInteger(Int.MIN_VALUE)
        deliver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                before.set(resultCode)
                val p = goAsync()
                after.set(resultCode)
                p.finish()
            }
        }, Activity.RESULT_OK)
        assertEquals(Activity.RESULT_OK, before.get())
        assertEquals(Activity.RESULT_CANCELED, after.get())
    }

    @Test fun receiverPassesResultOkThrough() {
        assertEquals(Activity.RESULT_OK to MmsTransfer.ACTION_SENT, received(Activity.RESULT_OK))
    }

    @Test fun receiverPassesErrorCodesThrough() {
        assertEquals(SmsManager.MMS_ERROR_HTTP_FAILURE, received(SmsManager.MMS_ERROR_HTTP_FAILURE).first)
    }

    @Test fun downloadResultIsPassedThroughToo() {
        assertEquals(Activity.RESULT_OK to MmsTransfer.ACTION_DOWNLOADED, received(Activity.RESULT_OK, MmsTransfer.ACTION_DOWNLOADED))
    }

    @Test fun okMapsToSent() {
        assertEquals(android.provider.Telephony.Mms.MESSAGE_BOX_SENT, MmsTransfer.sentBox(received(Activity.RESULT_OK).first))
    }

    @Test fun errorMapsToFailed() {
        assertEquals(android.provider.Telephony.Mms.MESSAGE_BOX_FAILED, MmsTransfer.sentBox(received(SmsManager.MMS_ERROR_IO_ERROR).first))
    }
}
