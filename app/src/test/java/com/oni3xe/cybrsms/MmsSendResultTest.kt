package com.oni3xe.cybrsms

import android.app.Activity
import android.provider.Telephony
import android.telephony.SmsManager
import com.oni3xe.cybrsms.data.MmsSendResult
import com.oni3xe.cybrsms.mms.MmsTransfer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsSendResultTest {
    /** m-send.conf: type, transaction id "t1", version 1.2, response-status [status], message id "m1". */
    private fun conf(status: Int): ByteArray = byteArrayOf(
        0x8C.toByte(), 0x81.toByte(),
        0x98.toByte(), 't'.code.toByte(), '1'.code.toByte(), 0,
        0x8D.toByte(), 0x92.toByte(),
        0x92.toByte(), status.toByte(),
        0x8B.toByte(), 'm'.code.toByte(), '1'.code.toByte(), 0,
    )

    @Test
    fun resultOkIsSentWithoutAResponse() {
        assertTrue(MmsSendResult.isSent(Activity.RESULT_OK, null))
        assertEquals(Telephony.Mms.MESSAGE_BOX_SENT, MmsTransfer.sentBox(Activity.RESULT_OK))
    }

    @Test
    fun errorCodeWithoutAResponseIsFailed() {
        assertFalse(MmsSendResult.isSent(SmsManager.MMS_ERROR_UNSPECIFIED, null))
        assertEquals(Telephony.Mms.MESSAGE_BOX_FAILED, MmsTransfer.sentBox(SmsManager.MMS_ERROR_HTTP_FAILURE))
    }

    @Test
    fun errorCodeWithCarrierOkIsSent() {
        val ok = conf(0x80)
        assertEquals(0x80, MmsSendResult.confStatus(ok))
        assertTrue(MmsSendResult.isSent(SmsManager.MMS_ERROR_UNSPECIFIED, ok))
        assertEquals(Telephony.Mms.MESSAGE_BOX_SENT, MmsTransfer.sentBox(SmsManager.MMS_ERROR_HTTP_FAILURE, ok))
    }

    @Test
    fun errorCodeWithCarrierRejectionIsFailed() {
        val rejected = conf(0x81)
        assertEquals(0x81, MmsSendResult.confStatus(rejected))
        assertFalse(MmsSendResult.isSent(SmsManager.MMS_ERROR_UNSPECIFIED, rejected))
    }

    @Test
    fun resultOkStaysSentEvenIfTheConfIsMissingOrJunk() {
        assertTrue(MmsSendResult.isSent(Activity.RESULT_OK, byteArrayOf(1, 2, 3)))
        assertTrue(MmsSendResult.isSent(Activity.RESULT_OK, ByteArray(0)))
    }

    @Test
    fun notAConfIsIgnored() {
        assertNull(MmsSendResult.confStatus(null))
        assertNull(MmsSendResult.confStatus(ByteArray(0)))
        assertNull(MmsSendResult.confStatus(byteArrayOf(1, 2, 3, 4)))
        // m-retrieve.conf (0x84) is not a send confirmation.
        assertNull(MmsSendResult.confStatus(byteArrayOf(0x8C.toByte(), 0x84.toByte(), 0x92.toByte(), 0x80.toByte())))
        assertFalse(MmsSendResult.isSent(SmsManager.MMS_ERROR_IO_ERROR, byteArrayOf(0x8C.toByte(), 0x84.toByte(), 0x92.toByte(), 0x80.toByte())))
    }

    @Test
    fun truncatedConfDoesNotThrow() {
        assertNull(MmsSendResult.confStatus(byteArrayOf(0x8C.toByte(), 0x81.toByte(), 0x98.toByte(), 't'.code.toByte())))
        assertNull(MmsSendResult.confStatus(byteArrayOf(0x8C.toByte(), 0x81.toByte(), 0x92.toByte())))
    }
}
