package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.RelativeTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class RelativeTimeTest {
    private val zone = ZoneOffset.UTC
    private val now = LocalDateTime.of(2026, 11, 26, 15, 30).toInstant(zone).toEpochMilli()

    @Test
    fun nowAndMinutesAndHours() {
        assertEquals("NOW", RelativeTime.format(now - 15_000L, now, zone))
        assertEquals("1M", RelativeTime.format(now - 60_000L, now, zone))
        assertEquals("12M", RelativeTime.format(now - 12 * 60_000L, now, zone))
        assertEquals("3H", RelativeTime.format(now - 3 * 60 * 60_000L, now, zone))
    }

    @Test
    fun yesterdayAndCalendarDates() {
        val yesterday = LocalDateTime.of(2026, 11, 25, 23, 0).toInstant(zone).toEpochMilli()
        assertEquals("YDAY", RelativeTime.format(yesterday, now, zone))
        val earlierThisYear = LocalDateTime.of(2026, 1, 2, 0, 0).toInstant(zone).toEpochMilli()
        assertEquals("01-02", RelativeTime.format(earlierThisYear, now, zone))
        val lastYear = LocalDateTime.of(2025, 12, 31, 12, 0).toInstant(zone).toEpochMilli()
        assertEquals("2025-12-31", RelativeTime.format(lastYear, now, zone))
    }

    @Test
    fun missingTimestampIsEmpty() {
        assertEquals("", RelativeTime.format(0L, now, zone))
        assertEquals("", RelativeTime.format(-1L, now, zone))
    }
}
