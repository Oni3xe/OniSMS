package com.oni3xe.cybrsms.data

/**
 * Composer counter: units used against the capacity of the current segment count, from [SmsSegments]
 * (GSM-7 septets, extension characters cost 2; anything outside GSM-7 switches the whole text to UCS-2).
 */
object SmsCounter {
    data class Count(val units: Int, val capacity: Int, val segments: Int, val encoding: SmsSegments.Encoding)

    fun count(text: String): Count {
        val p = SmsSegments.plan(text)
        val capacity = if (p.segments <= 1) p.singleLimit else p.segments * p.multiLimit
        return Count(p.units, capacity, p.segments, p.encoding)
    }

    /** "42/160", "12/70 · UCS-2", "200/306 · 2 SMS"; "MMS" when an image rides along. */
    fun label(text: String, mms: Boolean): String {
        if (mms) return "MMS"
        val c = count(text)
        val out = StringBuilder().append(c.units).append('/').append(c.capacity)
        if (c.encoding == SmsSegments.Encoding.UCS2) out.append(" · UCS-2")
        if (c.segments > 1) out.append(" · ").append(c.segments).append(" SMS")
        return out.toString()
    }
}
