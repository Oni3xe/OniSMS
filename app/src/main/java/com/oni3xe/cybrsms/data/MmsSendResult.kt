package com.oni3xe.cybrsms.data

/**
 * Decides whether an outgoing MMS went out, from what the platform reports on the sent callback.
 * Pure on purpose: the receiver reads the callback, this only maps it.
 */
object MmsSendResult {
    /** Extra the platform fills in with the carrier's m-send.conf bytes (SmsManager.EXTRA_MMS_DATA). */
    const val EXTRA_MMS_DATA = "android.telephony.extra.MMS_DATA"

    private const val RESULT_OK = -1 // Activity.RESULT_OK
    private const val H_MESSAGE_TYPE = 0x8C
    private const val H_VERSION = 0x8D
    private const val H_MESSAGE_ID = 0x8B
    private const val H_TRANSACTION_ID = 0x98
    private const val H_RESPONSE_STATUS = 0x92
    private const val M_SEND_CONF = 0x81

    /** X-Mms-Response-Status "Ok" in an m-send.conf. */
    const val RESPONSE_OK = 0x80

    /**
     * Sent when the platform reports RESULT_OK. A non-OK code still counts as sent when the carrier's
     * own m-send.conf says Ok: the message was accepted and the code only reflects the platform's
     * bookkeeping. Anything else is failed.
     */
    fun isSent(code: Int, response: ByteArray?): Boolean {
        if (code == RESULT_OK) return true
        return confStatus(response) == RESPONSE_OK
    }

    /** The X-Mms-Response-Status of an m-send.conf, or null when [pdu] is missing or not one. */
    fun confStatus(pdu: ByteArray?): Int? {
        if (pdu == null || pdu.size < 3) return null
        val data = MmsPdu.locate(pdu)
        if (data.size < 3 || u8(data, 0) != H_MESSAGE_TYPE || u8(data, 1) != M_SEND_CONF) return null
        var i = 2
        while (i < data.size) {
            when (u8(data, i)) {
                H_RESPONSE_STATUS -> return if (i + 1 < data.size) u8(data, i + 1) else null
                H_VERSION -> i += 2
                H_MESSAGE_TYPE -> i += 2
                H_TRANSACTION_ID, H_MESSAGE_ID -> {
                    i++
                    while (i < data.size && data[i].toInt() != 0) i++
                    i++
                }
                else -> return null
            }
        }
        return null
    }

    private fun u8(data: ByteArray, at: Int): Int = data[at].toInt() and 255
}
