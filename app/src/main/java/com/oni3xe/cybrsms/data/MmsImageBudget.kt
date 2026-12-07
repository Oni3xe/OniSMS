package com.oni3xe.cybrsms.data

/**
 * Plans a JPEG that fits the carrier MMS size limit. The estimate is a stand-in for the
 * encoder: the Android compressor starts from [fit] and then measures real bytes.
 */
object MmsImageBudget {
    const val FALLBACK_BYTES = 300 * 1024
    const val OVERHEAD_BYTES = 12 * 1024
    const val MIN_EDGE = 160
    const val MAX_QUALITY = 85
    const val MIN_QUALITY = 40

    data class Fit(val width: Int, val height: Int, val quality: Int)

    fun carrierLimit(reported: Int): Int = if (reported > 0) reported else FALLBACK_BYTES

    fun imageBudget(reportedCarrierMax: Int, extraBytes: Int = 0): Int {
        val room = carrierLimit(reportedCarrierMax) - OVERHEAD_BYTES - extraBytes.coerceAtLeast(0)
        return room.coerceAtLeast(8 * 1024)
    }

    /** Integer JPEG size model: about 0.15 bytes/pixel at q=0 rising to 0.60 at q=100. */
    fun estimate(width: Int, height: Int, quality: Int): Int {
        val q = quality.coerceIn(1, 100)
        val factor = 15L + q.toLong() * 45L / 100L
        val pixels = width.toLong().coerceAtLeast(1L) * height.toLong().coerceAtLeast(1L)
        return (pixels * factor / 100L).coerceAtLeast(1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun fit(srcW: Int, srcH: Int, budget: Int): Fit {
        val w0 = srcW.coerceAtLeast(1)
        val h0 = srcH.coerceAtLeast(1)
        val target = budget.coerceAtLeast(1)
        if (estimate(w0, h0, MAX_QUALITY) <= target) return Fit(w0, h0, MAX_QUALITY)
        var edge = maxOf(w0, h0)
        var w = w0
        var h = h0
        while (estimate(w, h, MIN_QUALITY) > target && edge > MIN_EDGE) {
            edge = (edge * 0.8f).toInt().coerceAtLeast(MIN_EDGE)
            val scale = edge.toFloat() / maxOf(w0, h0).toFloat()
            w = (w0 * scale).toInt().coerceAtLeast(1)
            h = (h0 * scale).toInt().coerceAtLeast(1)
        }
        var quality = MAX_QUALITY
        while (quality > MIN_QUALITY && estimate(w, h, quality) > target) quality -= 5
        while (estimate(w, h, quality) > target && (w > 1 || h > 1)) {
            w = (w * 0.8f).toInt().coerceAtLeast(1)
            h = (h * 0.8f).toInt().coerceAtLeast(1)
        }
        return Fit(w, h, quality)
    }
}
