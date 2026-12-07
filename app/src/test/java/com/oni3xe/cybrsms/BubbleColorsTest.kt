package com.oni3xe.cybrsms

import androidx.compose.ui.graphics.Color
import com.oni3xe.chromekit.theme.ChromekitThemes
import com.oni3xe.chromekit.theme.CybrColors
import com.oni3xe.cybrsms.data.BubbleColors
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleColorsTest {
    @Test
    fun bubblesPassWcagOnTheThemeBackdrop() {
        for (theme in ChromekitThemes.all) {
            for (glass in listOf(false, true)) {
                val colors = theme.tokens(glass).colors
                val received = BubbleColors.received(
                    colors.bg.pack(),
                    colors.surface1.pack(),
                    colors.cyan.pack(),
                    colors.cyanBright.pack(),
                    colors.text.pack(),
                    colors.gold.pack(),
                )
                assertContrast(theme.id, glass, "received theme", received.text, received.overTheme)
                assertContrast(theme.id, glass, "received bright", received.text, received.overBright)
                val chrome = sentChrome(colors)
                val sent = BubbleColors.sent(colors.bg.pack(), colors.surface1.pack(), chrome)
                assertEquals(chrome, sent.text)
                assertEquals(chrome, sent.border)
                assertNotEquals(colors.text.pack(), sent.text)
            }
        }
    }

    @Test
    fun defaultThemeSentTextClearsWcagOnTheThemeBackdrop() {
        val colors = ChromekitThemes.default.tokens.colors
        val sent = BubbleColors.sent(colors.bg.pack(), colors.surface1.pack(), sentChrome(colors))
        assertContrast("red", false, "sent theme", sent.text, sent.overTheme)
    }

    @Test
    fun sentChromeUsesAccentWhenSecondaryIsTheReceivedColor() {
        for (theme in ChromekitThemes.all) {
            for (glass in listOf(false, true)) {
                val colors = theme.tokens(glass).colors
                val received = colors.cyan.pack()
                val secondary = colors.cyan.pack()
                val accent = colors.red.pack()
                val sent = BubbleColors.sentChrome(secondary, accent, received)
                assertEquals("${theme.id} glass=$glass", accent, sent)
                assertNotEquals("${theme.id} glass=$glass sent==received", received, sent)
                val paint = BubbleColors.sent(colors.bg.pack(), colors.surface1.pack(), sent)
                assertEquals(sent, paint.text)
                assertEquals(sent, paint.border)
                assertNotEquals(colors.text.pack(), paint.text)
            }
        }
    }

    @Test
    fun defaultThemeSentChromeIsTheAccentNotGreenOrBodyText() {
        val colors = ChromekitThemes.default.tokens.colors
        val sent = sentChrome(colors)
        assertEquals(colors.red.pack(), sent)
        assertNotEquals(colors.green.pack(), sent)
        assertNotEquals(colors.text.pack(), sent)
        assertNotEquals(colors.cyan.pack(), sent)
        val paint = BubbleColors.sent(colors.bg.pack(), colors.surface1.pack(), sent)
        assertEquals(colors.red.pack(), paint.text)
        assertEquals(colors.red.pack(), paint.border)
    }

    @Test
    fun sentChromeKeepsSecondaryWhenItIsNotTheReceivedColor() {
        val colors = ChromekitThemes.default.tokens.colors
        val picked = BubbleColors.sentChrome(
            secondary = colors.gold.pack(),
            accent = colors.red.pack(),
            received = colors.cyan.pack(),
        )
        assertEquals(colors.gold.pack(), picked)
    }

    private fun sentChrome(colors: CybrColors): Long = BubbleColors.sentChrome(
        colors.cyan.pack(),
        colors.red.pack(),
        colors.cyan.pack(),
    )

    private fun assertContrast(theme: String, glass: Boolean, which: String, text: Long, fill: Long) {
        val ratio = BubbleColors.contrast(text, fill)
        assertTrue("$theme glass=$glass $which contrast $ratio", ratio >= BubbleColors.MIN_CONTRAST)
    }
}

private fun Color.pack(): Long {
    fun channel(value: Float) = (value.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255).toLong()
    return (channel(alpha) shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)
}
