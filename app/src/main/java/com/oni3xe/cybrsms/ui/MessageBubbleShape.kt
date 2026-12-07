package com.oni3xe.cybrsms.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.oni3xe.chromekit.Tokens
import kotlin.math.min

/** Right-isosceles tail legs, in dp. The tail hangs below the bubble’s outer bottom corner. */
const val BUBBLE_TAIL_DP = 10f

/**
 * Received, in LTR: 45° cuts on the top-left and bottom-right. The outer bottom corner (bottom-left)
 * stays square. From that corner a right-isosceles tail points down: the vertical leg continues the
 * outer edge, the horizontal leg lies along the bottom edge, and the hypotenuse runs from the tip
 * back up to the bottom edge. Sent is the horizontal mirror (top-right and bottom-left cuts, tail
 * under the bottom-right). RTL flips again so the tail stays on the screen-edge side. Fill and
 * border use this one path. The tail is inside the layout box, in the bottom [BUBBLE_TAIL_DP].
 */
class MessageBubbleShape(
    private val sent: Boolean,
    private val cut: Dp = (Tokens.Shape.CHAMFER_DP * 2f).dp,
    private val tail: Dp = BUBBLE_TAIL_DP.dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return Outline.Rectangle(Rect(0f, 0f, w, h))
        val tailPx = with(density) { tail.toPx() }
        val cutPx = with(density) { cut.toPx() }
        val mirror = sent xor (layoutDirection == LayoutDirection.Rtl)
        return Outline.Generic(bubblePath(bubbleOutline(w, h, cutPx, tailPx, mirror)))
    }
}

/**
 * Outline vertices, x/y pairs. [mirror] false is the received bubble. The body occupies the top
 * of the [w] x [h] box and the tail occupies the bottom [tail] px under the outer corner, so the
 * caller must leave that strip empty (bottom padding) or the tip is clipped.
 */
internal fun bubbleOutline(w: Float, h: Float, cut: Float, tail: Float, mirror: Boolean): FloatArray {
    val span = min(w, h)
    var t = tail.coerceIn(0f, span / 4f)
    var bodyBottom = h - t
    if (bodyBottom < 1f) {
        t = (h - 1f).coerceAtLeast(0f)
        bodyBottom = h - t
    }
    var c = cut.coerceIn(0f, min(w, bodyBottom) / 3f)
    val room = (w - 1f).coerceAtLeast(0f)
    if (t + c > room && t + c > 0f) {
        val fit = room / (t + c)
        t *= fit
        c *= fit
        bodyBottom = h - t
    }
    val received = floatArrayOf(
        c, 0f,
        w, 0f,
        w, bodyBottom - c,
        w - c, bodyBottom,
        t, bodyBottom,
        0f, h,
        0f, bodyBottom,
        0f, c,
    )
    if (!mirror) return received
    val mirrored = FloatArray(received.size)
    var i = 0
    while (i < received.size) {
        mirrored[i] = w - received[i]
        mirrored[i + 1] = received[i + 1]
        i += 2
    }
    return mirrored
}

internal fun bubblePath(points: FloatArray): Path = Path().apply {
    moveTo(points[0], points[1])
    var i = 2
    while (i < points.size) {
        lineTo(points[i], points[i + 1])
        i += 2
    }
    close()
}
