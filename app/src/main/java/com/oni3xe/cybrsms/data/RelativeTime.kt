package com.oni3xe.cybrsms.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object RelativeTime {
    private val SAME_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")
    private val FULL: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun format(thenMillis: Long, nowMillis: Long, zone: ZoneId): String {
        if (thenMillis <= 0L) return ""
        val delta = nowMillis - thenMillis
        if (delta < 60_000L) return "NOW"
        if (delta < 60L * 60_000L) {
            val minutes = (delta / 60_000L).coerceAtLeast(1L)
            return "${minutes}M"
        }
        val then = Instant.ofEpochMilli(thenMillis).atZone(zone)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val thenDay: LocalDate = then.toLocalDate()
        val nowDay: LocalDate = now.toLocalDate()
        if (thenDay == nowDay) {
            val hours = (delta / (60L * 60_000L)).coerceAtLeast(1L)
            return "${hours}H"
        }
        if (thenDay == nowDay.minusDays(1)) return "YDAY"
        return if (thenDay.year == nowDay.year) thenDay.format(SAME_YEAR) else thenDay.format(FULL)
    }
}
