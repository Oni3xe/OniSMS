package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.SmsUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsUriTest {
    @Test
    fun smsSchemeWithNumber() {
        val parsed = SmsUri.parse("sms:+15551212")
        assertEquals(listOf("+15551212"), parsed.addresses)
        assertEquals("+15551212", parsed.address)
        assertEquals("", parsed.body)
        assertTrue(parsed.hasTarget)
    }

    @Test
    fun smstoWithBodyQuery() {
        val parsed = SmsUri.parse("smsto:+15551212?body=hello%20world")
        assertEquals(listOf("+15551212"), parsed.addresses)
        assertEquals("hello world", parsed.body)
    }

    @Test
    fun smsBodyExtraWinsOverQueryAndText() {
        val parsed = SmsUri.parse(
            uri = "sms:5551234?body=from-uri",
            smsBody = "from-extra",
            text = "from-share",
        )
        assertEquals("5551234", parsed.address)
        assertEquals("from-extra", parsed.body)
    }

    @Test
    fun queryBodyUsedWhenNoSmsBodyExtra() {
        val parsed = SmsUri.parse("sms:5551234?body=from-uri", text = "from-share")
        assertEquals("from-uri", parsed.body)
    }

    @Test
    fun textExtraUsedWhenNoOtherBody() {
        val parsed = SmsUri.parse("smsto:5551234", text = "shared text")
        assertEquals("shared text", parsed.body)
    }

    @Test
    fun multipleRecipientsSplitOnCommaOrSemicolon() {
        val parsed = SmsUri.parse("sms:+1555,+1444;+1333?body=hi")
        assertEquals(listOf("+1555", "+1444", "+1333"), parsed.addresses)
        assertEquals("+1555,+1444,+1333", parsed.address)
        assertEquals("hi", parsed.body)
    }

    @Test
    fun doubleSlashAndEmptyAddress() {
        val slashed = SmsUri.parse("sms://+18005551212")
        assertEquals(listOf("+18005551212"), slashed.addresses)
        val empty = SmsUri.parse("sms:?body=just%20body")
        assertTrue(empty.addresses.isEmpty())
        assertEquals("just body", empty.body)
        assertTrue(empty.hasTarget)
    }

    @Test
    fun mmsSchemesAreAcceptedForHooks() {
        val mms = SmsUri.parse("mms:5551111?body=x")
        val mmsto = SmsUri.parse("mmsto:5551111")
        assertEquals(listOf("5551111"), mms.addresses)
        assertEquals(listOf("5551111"), mmsto.addresses)
    }

    @Test
    fun unknownSchemeIsIgnoredButExtrasRemain() {
        val parsed = SmsUri.parse("mailto:a@b.c?body=nope", smsBody = "kept")
        assertTrue(parsed.addresses.isEmpty())
        assertEquals("kept", parsed.body)
    }

    @Test
    fun nullAndBlankAreEmpty() {
        assertFalse(SmsUri.parse(null).hasTarget)
        assertFalse(SmsUri.parse("   ").hasTarget)
        assertFalse(SmsUri.parse("").hasTarget)
    }

    @Test
    fun percentDecodePlusAndUtf8() {
        val parsed = SmsUri.parse("sms:555?body=a+b%2Fc%20d")
        assertEquals("a b/c d", parsed.body)
        assertEquals("hello world", SmsUri.percentDecode("hello+world", plusAsSpace = true))
        assertEquals("100%", SmsUri.percentDecode("100%"))
        assertEquals("é", SmsUri.percentDecode("%C3%A9"))
    }

    @Test
    fun extraQueryParametersDoNotBreakBody() {
        val parsed = SmsUri.parse("sms:123?foo=1&body=ok&bar=2")
        assertEquals("ok", parsed.body)
    }
}
