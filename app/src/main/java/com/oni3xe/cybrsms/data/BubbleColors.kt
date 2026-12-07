package com.oni3xe.cybrsms.data

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round

/**
 * Bubble colours derived from the current theme tokens.
 * Fill is [surface] at [FILL_ALPHA] over the backdrop. Received text and border start from
 * the theme's secondary accent. Sent border, message text, timestamp and tail are one colour
 * from [sentChrome]: the secondary accent, or the primary accent when secondary is already the
 * received colour. Nothing walks the palette and nothing falls back to green. Received text is
 * lifted toward lighter theme tokens only when that is what it takes to clear WCAG AA 4.5:1.
 * Sent text is not lifted. The bright backdrop is the contrast floor for a light wallpaper
 * behind the translucent fill; it is not a drawn colour.
 */
object BubbleColors {
    const val FILL_ALPHA = 0.88f
    const val MIN_CONTRAST = 4.5

    data class Paint(
        val text: Long,
        val border: Long,
        val overTheme: Long,
        val overBright: Long,
    )

    fun received(
        bg: Long,
        surface: Long,
        cyan: Long,
        cyanBright: Long,
        text: Long,
        gold: Long,
    ): Paint = paint(
        bg = bg,
        surface = surface,
        preferred = cyan,
        lifts = listOf(cyanBright, gold, text),
        border = null,
    )

    /**
     * Sent-bubble chrome: border, message text, timestamp and tail.
     *
     * Chromekit maps Material `secondary` to the secondary accent and Material `primary` to the
     * primary accent (`red` in the token names). Received bubbles use the secondary accent.
     * Prefer [secondary]. When it is the received colour, use [accent] so the two sides differ.
     */
    fun sentChrome(secondary: Long, accent: Long, received: Long): Long =
        opaque(if (channelGap(secondary, received) == 0) accent else secondary)

    /** Sent text and border are both [chrome]. No contrast lift, so the body cannot turn grey. */
    fun sent(bg: Long, surface: Long, chrome: Long): Paint {
        val color = opaque(chrome)
        return Paint(
            text = color,
            border = color,
            overTheme = effective(surface, bg),
            overBright = effective(surface, brightBackdrop()),
        )
    }

    internal fun channelGap(a: Long, b: Long): Int {
        fun channel(color: Long, shift: Int) = ((color shr shift) and 255L).toInt()
        return maxOf(
            abs(channel(a, 16) - channel(b, 16)),
            abs(channel(a, 8) - channel(b, 8)),
            abs(channel(a, 0) - channel(b, 0)),
        )
    }

    fun contrast(foreground: Long, background: Long): Double {
        val lighter = maxOf(luminance(foreground), luminance(background))
        val darker = minOf(luminance(foreground), luminance(background))
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun effective(surface: Long, behind: Long): Long = composite(rgb(surface), FILL_ALPHA, rgb(behind))

    /** Worst-case backdrop used only to prove the translucent fill stays readable. */
    fun brightBackdrop(): Long {
        val channel = 255L
        return (channel shl 24) or (channel shl 16) or (channel shl 8) or channel
    }

    private fun paint(bg: Long, surface: Long, preferred: Long, lifts: List<Long>, border: Long?): Paint {
        val overTheme = effective(surface, bg)
        val overBright = effective(surface, brightBackdrop())
        val chosen = choose(preferred, lifts, listOf(overTheme, overBright))
        return Paint(
            text = opaque(chosen),
            border = opaque(border ?: chosen),
            overTheme = overTheme,
            overBright = overBright,
        )
    }

    private fun choose(preferred: Long, lifts: List<Long>, backgrounds: List<Long>): Long {
        if (ok(preferred, backgrounds)) return preferred
        var best = preferred
        for (target in lifts) {
            if (!ok(target, backgrounds)) {
                if (minContrast(target, backgrounds) > minContrast(best, backgrounds)) best = target
                continue
            }
            var lo = 0.0
            var hi = 1.0
            var chosen = target
            repeat(12) {
                val mid = (lo + hi) / 2.0
                val mixed = mix(preferred, target, mid)
                if (ok(mixed, backgrounds)) {
                    chosen = mixed
                    hi = mid
                } else {
                    lo = mid
                }
            }
            if (ok(chosen, backgrounds)) return chosen
        }
        return best
    }

    private fun ok(color: Long, backgrounds: List<Long>): Boolean =
        backgrounds.all { contrast(color, it) >= MIN_CONTRAST }

    private fun minContrast(color: Long, backgrounds: List<Long>): Double =
        backgrounds.minOf { contrast(color, it) }

    internal fun composite(fg: Long, alpha: Float, bg: Long): Long {
        fun channel(shift: Int): Long {
            val front = ((fg shr shift) and 255L).toFloat()
            val back = ((bg shr shift) and 255L).toFloat()
            return round(front * alpha + back * (1f - alpha)).toLong().coerceIn(0L, 255L)
        }
        return (255L shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    internal fun mix(a: Long, b: Long, t: Double): Long {
        fun channel(shift: Int): Long {
            val av = ((a shr shift) and 255L).toDouble()
            val bv = ((b shr shift) and 255L).toDouble()
            return round(av + (bv - av) * t).toLong().coerceIn(0L, 255L)
        }
        return (255L shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val s = ((argb shr shift) and 255L).toDouble() / 255.0
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun rgb(argb: Long): Long {
        val mask = (255L shl 16) or (255L shl 8) or 255L
        return argb and mask
    }

    private fun opaque(argb: Long): Long = (255L shl 24) or rgb(argb)
}
