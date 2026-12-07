package com.oni3xe.cybrsms

import android.app.Activity
import android.provider.Telephony
import android.telephony.SmsManager
import com.oni3xe.cybrsms.data.SmsSegments
import com.oni3xe.cybrsms.mms.MmsTransfer
import org.junit.Assert.assertEquals
import org.junit.Test

/** Send status comes from the real outcome, not from unrelated metadata lookups. */
class SmsSendStatusTest {
    private val french = "Je t'ai partagé un lien avec les applications, c'est un dossier que je garde " +
        "dans un serveur. Il y a un dossier à l'intérieur (Beta) pour les applications qui sont " +
        "encore en développement."

    @Test
    fun splitFallsBackWhenPlatformSplitterNeedsPhoneState() {
        val parts = SmsSegments.split(french) { throw SecurityException("getGroupIdLevel1") }
        assertEquals(SmsSegments.parts(french), parts)
        assertEquals(french, parts.joinToString(""))
        assertEquals(SmsSegments.segmentCount(french), parts.size)
    }

    @Test
    fun splitUsesPlatformPartsWhenAvailable() {
        val platform = arrayListOf("a", "b")
        assertEquals(platform, SmsSegments.split(french) { platform })
    }

    @Test
    fun splitFallsBackOnEmptyPlatformResult() {
        assertEquals(SmsSegments.parts(french), SmsSegments.split(french) { null })
        assertEquals(SmsSegments.parts(french), SmsSegments.split(french) { emptyList() })
    }

    @Test(expected = IllegalStateException::class)
    fun otherSplitterErrorsAreNotHidden() {
        SmsSegments.split(french) { throw IllegalStateException("radio off") }
    }

    @Test
    fun mmsSentResultOkIsSent() {
        assertEquals(Telephony.Mms.MESSAGE_BOX_SENT, MmsTransfer.sentBox(Activity.RESULT_OK))
    }

    @Test
    fun mmsErrorCodesAreFailed() {
        val errors = listOf(
            SmsManager.MMS_ERROR_UNSPECIFIED,
            SmsManager.MMS_ERROR_INVALID_APN,
            SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS,
            SmsManager.MMS_ERROR_HTTP_FAILURE,
            SmsManager.MMS_ERROR_IO_ERROR,
            SmsManager.MMS_ERROR_RETRY,
            SmsManager.MMS_ERROR_CONFIGURATION_ERROR,
            SmsManager.MMS_ERROR_NO_DATA_NETWORK,
            Activity.RESULT_CANCELED,
        )
        for (code in errors) {
            assertEquals("code $code", Telephony.Mms.MESSAGE_BOX_FAILED, MmsTransfer.sentBox(code))
        }
    }
}
