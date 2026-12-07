package com.oni3xe.cybrsms.ui

/** Size of a picture inside a chat bubble: the image's own aspect ratio, capped, never stretched. */
internal object PhotoSize {
    const val MAX_WIDTH_DP = 240f
    const val MAX_HEIGHT_DP = 300f

    data class Box(val widthDp: Float, val heightDp: Float)

    /** Scales [width] x [height] (pixels) to fit inside [maxWidthDp] x [maxHeightDp], keeping the ratio. */
    fun fit(
        width: Int,
        height: Int,
        maxWidthDp: Float = MAX_WIDTH_DP,
        maxHeightDp: Float = MAX_HEIGHT_DP,
    ): Box {
        if (width <= 0 || height <= 0) return Box(maxWidthDp, maxWidthDp)
        val scale = minOf(maxWidthDp / width, maxHeightDp / height)
        return Box(width * scale, height * scale)
    }
}
