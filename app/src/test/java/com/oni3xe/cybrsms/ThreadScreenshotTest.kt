package com.oni3xe.cybrsms

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziActivity
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.oni3xe.chromekit.theme.ChromekitThemeInfo
import com.oni3xe.chromekit.theme.ChromekitThemes
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.cybrsms.data.BubbleColors
import com.oni3xe.cybrsms.data.MessageKind
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.TYPE_INBOX
import com.oni3xe.cybrsms.data.TYPE_SENT
import com.oni3xe.cybrsms.ui.AVATAR_MARK
import com.oni3xe.cybrsms.ui.ComposeBar
import com.oni3xe.cybrsms.ui.ThreadTranscript
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.test.ext.junit.runners.AndroidJUnit4

/**
 * Renders the thread column the app shows at runtime ([ThreadTranscript] → [com.oni3xe.cybrsms.ui.MessageBubble])
 * and checks the pixels. Earlier unit tests accepted a green sent colour that the device actually drew.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w400dp-h1400dp-mdpi")
@OptIn(ExperimentalRoborazziApi::class)
class ThreadScreenshotTest {
    private val rule = createAndroidComposeRule<RoborazziActivity>()

    @get:Rule
    val rules: TestRule = RuleChain
        .outerRule(RegisterRoborazzi())
        .around(rule)

    @Test
    fun defaultThemeThread() {
        shot(ChromekitThemes.default, "thread-default.png")
    }

    @Test
    fun icebreakerThemeThread() {
        shot(ChromekitThemes.byId("blue"), "thread-icebreaker.png")
    }

    private fun shot(theme: ChromekitThemeInfo, name: String) {
        val tokens = theme.tokens
        val colors = tokens.colors
        val messages = sampleMessages()
        rule.setContent {
            CybrTheme(tokens) {
                Box(Modifier.fillMaxSize().background(tokens.colors.bg)) {
                    ThreadTranscript(
                        label = "Case",
                        address = "+15551230000",
                        allowContacts = false,
                        messages = messages,
                        isDefault = true,
                        error = null,
                        onDismissError = {},
                        onRequestDefault = {},
                        onOpen = {},
                        onLongPress = {},
                        onRetry = {},
                        loadPart = { null },
                        bottom = {
                            ComposeBar(
                                body = "",
                                onBodyChange = {},
                                onSend = {},
                                onAttach = {},
                                onClear = {},
                                enabled = true,
                                hasImage = false,
                                preview = null,
                            )
                        },
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText(AVATAR_MARK).assertIsDisplayed()
        for (body in listOf("RECV ALPHA", "RECV BETA", "RECV GAMMA", "SENT ALPHA", "SENT BETA", "SENT GAMMA")) {
            rule.onNodeWithText(body).assertIsDisplayed()
        }
        val file = screenshotFile(name)
        rule.onRoot().captureRoboImage(
            file,
            RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
        assertTrue("screenshot missing: ${file.absolutePath}", file.isFile && file.length() > 0L)

        val accent = colors.red.pack()
        val received = colors.cyan.pack()
        val green = colors.green.pack()
        val bodyText = colors.text.pack()
        val sent = BubbleColors.sentChrome(colors.cyan.pack(), accent, received)
        assertTrue("${theme.id} sent resolved to received", BubbleColors.channelGap(sent, received) > 0)
        assertTrue("${theme.id} sent resolved to green", BubbleColors.channelGap(sent, green) > 32)
        assertTrue("${theme.id} sent resolved to body text", BubbleColors.channelGap(sent, bodyText) > 32)

        assertGlyph("${theme.id} sent text", rule.onNodeWithText("SENT ALPHA").captureToImage(), sent, listOf(green, bodyText, received))
        assertGlyph("${theme.id} sent text 2", rule.onNodeWithText("SENT BETA").captureToImage(), sent, listOf(green, bodyText, received))
        assertGlyph("${theme.id} sent text 3", rule.onNodeWithText("SENT GAMMA").captureToImage(), sent, listOf(green, bodyText, received))
        val receivedPaint = BubbleColors.received(
            colors.bg.pack(),
            colors.surface1.pack(),
            received,
            colors.cyanBright.pack(),
            bodyText,
            colors.gold.pack(),
        )
        assertGlyph("${theme.id} received text", rule.onNodeWithText("RECV ALPHA").captureToImage(), receivedPaint.text, listOf(green, sent))

        val shot = android.graphics.BitmapFactory.decodeFile(file.absolutePath).asArgb()
        assertDividers(theme.id, shot, accent, green, colors.cyanBright.pack())
        assertRegions(theme.id, shot, accent, received, green, bodyText)
        assertTail(theme.id, "received", shot, outerRight = false, chrome = receivedPaint.border)
        assertTail(theme.id, "sent", shot, outerRight = true, chrome = sent)
    }

    private fun sampleMessages(): List<SmsMessage> {
        val now = System.currentTimeMillis()
        fun row(id: Long, body: String, type: Int) = SmsMessage(
            id = id,
            threadId = 7L,
            address = "+15551230000",
            body = body,
            date = now - 5_000L,
            type = type,
            read = true,
            kind = MessageKind.SMS,
        )
        return listOf(
            row(1, "RECV ALPHA", TYPE_INBOX),
            row(2, "RECV BETA", TYPE_INBOX),
            row(3, "RECV GAMMA", TYPE_INBOX),
            row(4, "SENT ALPHA", TYPE_SENT),
            row(5, "SENT BETA", TYPE_SENT),
            row(6, "SENT GAMMA", TYPE_SENT),
        )
    }
}

private fun assertGlyph(label: String, image: ImageBitmap, expected: Long, forbidden: List<Long>) {
    val bitmap = image.asArgb()
    var hit = 0
    val bad = IntArray(forbidden.size)
    for (pixel in bitmap.pixels()) {
        val packed = straightColor(pixel) ?: continue
        if (BubbleColors.channelGap(packed, expected) <= 36) hit++
        forbidden.forEachIndexed { index, color ->
            if (BubbleColors.channelGap(packed, color) <= 28) bad[index]++
        }
    }
    assertTrue("$label pixels near expected=$hit size=${bitmap.width}x${bitmap.height}", hit >= 8)
    bad.forEachIndexed { index, count ->
        assertTrue("$label forbidden[$index]=$count expected=$hit", count * 3 < hit)
    }
}

/**
 * A bubble bottom is a wide ink run. The tail hangs under its outer end: a few rows later the ink
 * is still there on the outer side and gone on the inner side.
 */
private fun assertTail(theme: String, which: String, bitmap: Bitmap, outerRight: Boolean, chrome: Long) {
    val pixels = bitmap.pixels()
    val w = bitmap.width
    val edges = ArrayList<Int>()
    for (y in 0 until bitmap.height) {
        var n = 0
        for (x in 0 until w) {
            if (nearChrome(pixels[y * w + x], chrome)) n++
        }
        if (n > 40 && n < w * 70 / 100) edges += y
    }
    val bottoms = ArrayList<Int>()
    var i = 0
    while (i < edges.size) {
        val start = edges[i]
        var end = start
        while (i + 1 < edges.size && edges[i + 1] <= end + 2) {
            i++
            end = edges[i]
        }
        if (i + 1 < edges.size) {
            val next = edges[i + 1]
            // The lower edge of a bubble sits about 45–90px under its top edge. The tail is below that.
            if (next - end in 45..90) bottoms += next
        }
        i++
    }
    assertTrue("$theme $which found no bubble bottom in $edges", bottoms.isNotEmpty())
    val y = bottoms.first()
    var minX = w
    var maxX = 0
    for (x in 0 until w) {
        if (nearChrome(pixels[y * w + x], chrome)) {
            if (x < minX) minX = x
            if (x > maxX) maxX = x
        }
    }
    var outer = 0
    var inner = 0
    for (dy in 2..7) {
        val row = y + dy
        if (row >= bitmap.height) break
        val outerX = if (outerRight) maxX - 14 else minX
        val innerX = if (outerRight) minX else maxX - 14
        for (dx in 0..14) {
            if (nearChrome(pixels[row * w + (outerX + dx).coerceIn(0, w - 1)], chrome)) outer++
            if (nearChrome(pixels[row * w + (innerX + dx).coerceIn(0, w - 1)], chrome)) inner++
        }
    }
    assertTrue(
        "$theme $which tail outer=$outer inner=$inner at y=$y x=$minX..$maxX",
        outer > inner && outer >= 4,
    )
}

private fun nearChrome(pixel: Int, chrome: Long): Boolean {
    if (alpha(pixel) < 140) return false
    return BubbleColors.channelGap(pack(pixel), chrome) <= 48
}

private fun assertDividers(theme: String, bitmap: Bitmap, accent: Long, green: Long, glyph: Long) {
    val bands = dividerBands(bitmap, accent)
    assertTrue("$theme expected rules under the title, under the contact header and above the bar, saw ${bands.size}: $bands", bands.size >= 3)
    val pixels = bitmap.pixels()
    var greenHit = 0
    for (pixel in pixels) {
        if (alpha(pixel) < 180) continue
        if (BubbleColors.channelGap(pack(pixel), green) <= 24) greenHit++
    }
    assertTrue("$theme frame still has $greenHit green pixels", greenHit < 30)
    val top = bands[0].last + 1
    val bottom = bands[1].first - 1
    val w = bitmap.width
    var accentHit = 0
    var glyphHit = 0
    for (y in top..bottom) {
        for (x in 0 until w / 3) {
            val pixel = pixels[y * w + x]
            if (alpha(pixel) < 140) continue
            val packed = pack(pixel)
            if (BubbleColors.channelGap(packed, accent) <= 40) accentHit++
            if (BubbleColors.channelGap(packed, glyph) <= 28) glyphHit++
        }
    }
    assertTrue("$theme no-photo mark accent=$accentHit oldGlyph=$glyphHit", accentHit > 12 && glyphHit * 4 < accentHit)
}

private fun assertRegions(theme: String, bitmap: Bitmap, accent: Long, received: Long, green: Long, bodyText: Long) {
    val bands = dividerBands(bitmap, accent)
    val top = bands[bands.size - 2].last + 1
    val bottom = bands.last().first - 1
    assertTrue("$theme message band $top..$bottom", bottom > top + 20)
    val pixels = bitmap.pixels()
    val w = bitmap.width
    var sentAccent = 0
    var sentGreen = 0
    var sentGrey = 0
    var sentReceived = 0
    var recvAccent = 0
    var recvReceived = 0
    var recvGreen = 0
    for (y in top..bottom) {
        for (x in 0 until w) {
            val pixel = pixels[y * w + x]
            if (alpha(pixel) < 180) continue
            val packed = pack(pixel)
            val onSent = x > w * 55 / 100
            val onRecv = x < w * 45 / 100
            val nearAccent = BubbleColors.channelGap(packed, accent) <= 32
            val nearReceived = BubbleColors.channelGap(packed, received) <= 32
            val nearGreen = BubbleColors.channelGap(packed, green) <= 24
            val nearGrey = BubbleColors.channelGap(packed, bodyText) <= 20
            if (onSent && nearAccent) sentAccent++
            if (onSent && nearGreen) sentGreen++
            if (onSent && nearGrey) sentGrey++
            if (onSent && nearReceived) sentReceived++
            if (onRecv && nearAccent) recvAccent++
            if (onRecv && nearReceived) recvReceived++
            if (onRecv && nearGreen) recvGreen++
        }
    }
    assertTrue(
        "$theme sent side accent=$sentAccent green=$sentGreen grey=$sentGrey received=$sentReceived",
        sentAccent > 40 && sentGreen * 4 < sentAccent && sentGrey * 3 < sentAccent && sentReceived * 3 < sentAccent,
    )
    assertTrue(
        "$theme received side received=$recvReceived green=$recvGreen accent=$recvAccent",
        recvReceived > 40 && recvGreen * 4 < recvReceived,
    )
}

private fun dividerBands(bitmap: Bitmap, accent: Long): List<IntRange> {
    val w = bitmap.width
    val pixels = bitmap.pixels()
    val rows = ArrayList<Int>()
    for (y in 0 until bitmap.height) {
        var hit = 0
        for (x in 0 until w) {
            val pixel = pixels[y * w + x]
            if (alpha(pixel) > 180 && BubbleColors.channelGap(pack(pixel), accent) <= 28) hit++
        }
        if (hit > w * 65 / 100) rows += y
    }
    if (rows.isEmpty()) return emptyList()
    val bands = ArrayList<IntRange>()
    var start = rows[0]
    var prev = rows[0]
    for (index in 1 until rows.size) {
        val y = rows[index]
        if (y > prev + 2) {
            bands += start..prev
            start = y
        }
        prev = y
    }
    bands += start..prev
    return bands
}

private fun ImageBitmap.asArgb(): Bitmap = asAndroidBitmap().asArgb()

private fun Bitmap.asArgb(): Bitmap =
    if (config == Bitmap.Config.ARGB_8888) this else copy(Bitmap.Config.ARGB_8888, false)

private fun Bitmap.pixels(): IntArray {
    val argb = asArgb()
    val out = IntArray(argb.width * argb.height)
    argb.getPixels(out, 0, argb.width, 0, 0, argb.width, argb.height)
    return out
}

private fun alpha(pixel: Int): Int = (pixel ushr 24) and 255

/** Coverage-antialiased glyphs keep the ink colour in RGB. Undo premultiplication when present. */
private fun straightColor(pixel: Int): Long? {
    val a = alpha(pixel)
    if (a < 48) return null
    fun channel(shift: Int): Int {
        val raw = (pixel ushr shift) and 255
        val lifted = if (raw <= a) raw * 255 / a else raw
        return lifted.coerceIn(0, 255)
    }
    return (255L shl 24) or (channel(16).toLong() shl 16) or (channel(8).toLong() shl 8) or channel(0).toLong()
}

private fun pack(pixel: Int): Long = straightColor(pixel) ?: 0L

private fun androidx.compose.ui.graphics.Color.pack(): Long {
    fun channel(value: Float) = (value.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255).toLong()
    return (channel(alpha) shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)
}
