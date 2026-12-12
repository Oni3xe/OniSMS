package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.SmsCounter
import com.oni3xe.cybrsms.data.SmsSegments
import org.junit.Assert.assertEquals
import org.junit.Test

/** Composer counter: GSM-7 vs UCS-2 segment maths and the label it shows. */
class SmsCounterTest {
    @Test fun emptyIsZeroOfOneGsmSegment() {
        assertEquals("0/160", SmsCounter.label("", mms = false))
    }

    @Test fun gsmSingleThenMultipart() {
        assertEquals("160/160", SmsCounter.label("a".repeat(160), mms = false))
        val two = SmsCounter.count("a".repeat(161))
        assertEquals(2, two.segments)
        assertEquals(306, two.capacity)
        assertEquals("161/306 · 2 SMS", SmsCounter.label("a".repeat(161), mms = false))
        assertEquals(3, SmsCounter.count("a".repeat(307)).segments)
    }

    @Test fun gsmExtensionCharactersCostTwoSeptets() {
        val c = SmsCounter.count("[]")
        assertEquals(SmsSegments.Encoding.GSM7, c.encoding)
        assertEquals(4, c.units)
        assertEquals(2, SmsCounter.count("€".repeat(81)).segments)
    }

    @Test fun anyNonGsmCharacterSwitchesToUcs2() {
        val c = SmsCounter.count("Hi ✓")
        assertEquals(SmsSegments.Encoding.UCS2, c.encoding)
        assertEquals("4/70 · UCS-2", SmsCounter.label("Hi ✓", mms = false))
        assertEquals("71/134 · UCS-2 · 2 SMS", SmsCounter.label("ж".repeat(71), mms = false))
    }

    @Test fun emojiCountsBothUtf16Units() {
        assertEquals(2, SmsCounter.count("\uD83D\uDE00").units)
        assertEquals(1, SmsCounter.count("\uD83D\uDE00".repeat(35)).segments)
        assertEquals(2, SmsCounter.count("\uD83D\uDE00".repeat(36)).segments)
    }

    @Test fun anImageMakesItMms() {
        assertEquals("MMS", SmsCounter.label("hello", mms = true))
    }
}
