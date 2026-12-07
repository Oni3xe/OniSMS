package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.SmsSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsSegmentsTest {
    @Test
    fun emptyIsZeroGsmSegments() {
        val plan = SmsSegments.plan("")
        assertEquals(SmsSegments.Encoding.GSM7, plan.encoding)
        assertEquals(0, plan.segments)
        assertTrue(SmsSegments.parts("").isEmpty())
        assertFalse(SmsSegments.needsMultipart(""))
    }

    @Test
    fun gsmSingleAndMultipartLimits() {
        val one = "A".repeat(160)
        assertEquals(1, SmsSegments.segmentCount(one))
        assertEquals(listOf(one), SmsSegments.parts(one))
        assertFalse(SmsSegments.needsMultipart(one))

        val two = "A".repeat(161)
        assertEquals(2, SmsSegments.segmentCount(two))
        assertTrue(SmsSegments.needsMultipart(two))
        val parts = SmsSegments.parts(two)
        assertEquals(2, parts.size)
        assertEquals(153, parts[0].length)
        assertEquals(8, parts[1].length)
        assertEquals(two, parts.joinToString(""))
    }

    @Test
    fun gsmExtendedCharactersCostTwoSeptets() {
        assertTrue(SmsSegments.isGsm("hello € world"))
        // hello(5) + spaces(2) + euro(2) + world(5) = 14 septets, still one segment.
        assertEquals(14, SmsSegments.plan("hello € world").units)
        val almost = "A".repeat(159) + "€"
        // 159 + 2 = 161 septets -> two segments
        assertEquals(2, SmsSegments.segmentCount(almost))
        val parts = SmsSegments.parts(almost)
        assertEquals(2, parts.size)
        assertFalse(parts[0].endsWith("€") && parts[0].length == 160)
        assertEquals(almost, parts.joinToString(""))
    }

    @Test
    fun nonGsmUsesUcs2Limits() {
        val hello = "hello ☃"
        assertFalse(SmsSegments.isGsm(hello))
        assertEquals(SmsSegments.Encoding.UCS2, SmsSegments.plan(hello).encoding)
        val one = "你".repeat(70)
        assertEquals(1, SmsSegments.segmentCount(one))
        val two = "你".repeat(71)
        assertEquals(2, SmsSegments.segmentCount(two))
        val parts = SmsSegments.parts(two)
        assertEquals(67, parts[0].length)
        assertEquals(4, parts[1].length)
        assertEquals(two, parts.joinToString(""))
    }

    @Test
    fun emojiCountsAsTwoUtf16Units() {
        val smile = "😊" // one code point, two UTF-16 units
        assertEquals(2, smile.length)
        assertFalse(SmsSegments.isGsm(smile))
        assertEquals(2, SmsSegments.plan(smile).units)
        val many = smile.repeat(36) // 72 units -> 2 segments (67 + 5)
        assertEquals(2, SmsSegments.segmentCount(many))
        val parts = SmsSegments.parts(many)
        assertEquals(many, parts.joinToString(""))
        // Must not split a surrogate pair.
        for (part in parts) {
            assertFalse(part.isNotEmpty() && Character.isHighSurrogate(part.last()) && part.length == 1)
            assertEquals(part.codePointCount(0, part.length) * 2, part.length)
        }
    }

    @Test
    fun basicLatinAndCommonGsmPunctuationStayGsm() {
        assertTrue(SmsSegments.isGsm("Hello, world! 123 Åå Éé"))
        assertTrue(SmsSegments.isGsm("[]{}\\~^|€"))
        assertFalse(SmsSegments.isGsm("hello — emdash"))
        assertFalse(SmsSegments.isGsm("смарт"))
    }
}
