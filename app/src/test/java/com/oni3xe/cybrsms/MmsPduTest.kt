package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.MmsPdu
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsPduTest {
    @Test
    fun sendRequestRoundTripsTextAndImage() {
        val image = byteArrayOf(1, 2, 3, 4, 5, 9, 8, 7)
        val pdu = MmsPdu.composeSend(
            to = "+15551212",
            transactionId = "ab",
            dateSeconds = 1_700_000_000L,
            text = "hello",
            image = image,
        )
        assertEquals(0x8C, pdu[0].toInt() and 255)
        assertEquals(MmsPdu.SEND_REQ, pdu[1].toInt() and 255)
        val parsed = MmsPdu.parse(pdu)
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.isSendReq)
        assertEquals(listOf("+15551212"), parsed.to)
        assertEquals("hello", parsed.text)
        assertArrayEquals(image, parsed.image?.data)
        assertEquals("image/jpeg", parsed.image?.contentType)
    }

    @Test
    fun notificationIndExposesContentLocationAndFrom() {
        val raw = notification(from = "+15551212", location = "mmsc/msg/1")
        val parsed = MmsPdu.parse(raw)
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.isNotification)
        assertEquals("+15551212", parsed.from)
        assertEquals("mmsc/msg/1", parsed.contentLocation)
        assertEquals("ab", parsed.transactionId)
    }

    @Test
    fun locateSkipsALeadingWrapper() {
        val body = notification(from = "+1", location = "mmsc/x")
        val wrapped = byteArrayOf(0x01, 0x06, 0x00) + body
        val parsed = MmsPdu.parse(wrapped)
        assertEquals("mmsc/x", parsed?.contentLocation)
        assertEquals("+1", parsed?.from)
    }

    private fun notification(from: String, location: String): ByteArray {
        val out = ByteArrayOutputStream()
        fun u(v: Int) = out.write(v)
        fun text(value: String) {
            out.write(value.toByteArray())
            out.write(0)
        }
        u(0x8C)
        u(0x82)
        u(0x98)
        text("ab")
        u(0x8D)
        u(0x90)
        val addr = from.toByteArray()
        u(0x89)
        u(1 + addr.size + 1)
        u(0x80)
        out.write(addr)
        out.write(0)
        u(0x83)
        text(location)
        return out.toByteArray()
    }
}
