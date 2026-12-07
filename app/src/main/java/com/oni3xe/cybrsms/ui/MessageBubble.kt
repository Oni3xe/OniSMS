package com.oni3xe.cybrsms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oni3xe.chromekit.HudWindowButton
import kotlin.math.roundToInt
import com.oni3xe.chromekit.Tokens
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.cybrsms.data.BubbleColors
import com.oni3xe.cybrsms.data.MessageKind
import com.oni3xe.cybrsms.data.MmsBitmap
import com.oni3xe.cybrsms.data.RelativeTime
import com.oni3xe.cybrsms.data.TYPE_FAILED
import com.oni3xe.cybrsms.data.TYPE_OUTBOX
import com.oni3xe.cybrsms.data.TYPE_QUEUED
import com.oni3xe.cybrsms.data.isIncoming
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MessageBubble(
    message: com.oni3xe.cybrsms.data.SmsMessage,
    now: Long,
    onOpen: (com.oni3xe.cybrsms.data.SmsMessage) -> Unit,
    onLongPress: (com.oni3xe.cybrsms.data.SmsMessage) -> Unit,
    onRetry: (com.oni3xe.cybrsms.data.SmsMessage) -> Unit,
    loadPart: suspend (Long) -> ByteArray?,
) {
    val colors = CybrTheme.tokens.colors
    val incoming = message.isIncoming()
    // CybrTheme maps Material secondary to the secondary accent and primary to the accent.
    // Received bubbles use that secondary accent, so sent chrome resolves to the accent.
    val scheme = MaterialTheme.colorScheme
    val secondary = scheme.secondary
    val primary = scheme.primary
    val paint = remember(incoming, colors, secondary, primary) {
        if (incoming) {
            BubbleColors.received(
                colors.bg.pack(),
                colors.surface1.pack(),
                colors.cyan.pack(),
                colors.cyanBright.pack(),
                colors.text.pack(),
                colors.gold.pack(),
            )
        } else {
            BubbleColors.sent(
                colors.bg.pack(),
                colors.surface1.pack(),
                BubbleColors.sentChrome(secondary.pack(), primary.pack(), colors.cyan.pack()),
            )
        }
    }
    val shape = remember(incoming) { MessageBubbleShape(sent = !incoming) }
    val tail = BUBBLE_TAIL_DP.dp
    val cut = (Tokens.Shape.CHAMFER_DP * 2f).dp
    val gutter = CybrTheme.tokens.spacing.m
    val edge = if (gutter > cut) gutter else cut
    val zone = remember { ZoneId.systemDefault() }
    val stamp = remember(message.date, now, zone) { RelativeTime.format(message.date, now, zone) }
    val status = remember(message.type, stamp) { bubbleStatus(message.type, stamp) }
    val failed = message.type == TYPE_FAILED
    val ink = Color(paint.text)
    val statusColor = when (message.type) {
        TYPE_FAILED -> colors.error
        TYPE_OUTBOX, TYPE_QUEUED -> colors.cyan
        else -> ink
    }
    var preview by remember(message.stableKey) {
        mutableStateOf<ImageBitmap?>(if (message.hasImage()) PreviewCache.get(message.partId) else null)
    }
    LaunchedEffect(message.stableKey, message.partId, message.mime) {
        if (!message.hasImage()) {
            preview = null
            return@LaunchedEffect
        }
        // A bubble scrolling back into view reuses the decoded picture instead of loading it again.
        PreviewCache.get(message.partId)?.let { preview = it; return@LaunchedEffect }
        val bytes = loadPart(message.partId) ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) {
            MmsBitmap.decodeUntouched(bytes)?.asImageBitmap()
        }
        if (decoded != null) {
            PreviewCache.put(message.partId, decoded)
            preview = decoded
        }
    }
    Row(Modifier.fillMaxWidth()) {
        if (!incoming) Spacer(Modifier.weight(1f))
        Column(
            Modifier
                .widthIn(max = 320.dp)
                .border(Tokens.Shape.BORDER_DP.dp, Color(paint.border), shape)
                .clip(shape)
                .background(colors.surface1.copy(alpha = BubbleColors.FILL_ALPHA))
                .padding(
                    start = edge,
                    end = edge,
                    top = edge,
                    bottom = edge + tail,
                )
                .pointerInput(message.stableKey, failed, message.partId) {
                    detectTapGestures(
                        onTap = {
                            if (failed) onRetry(message) else if (message.hasImage()) onOpen(message)
                        },
                        onLongPress = { onLongPress(message) },
                    )
                },
            verticalArrangement = Arrangement.spacedBy(CybrTheme.tokens.spacing.s),
            horizontalAlignment = if (incoming) Alignment.Start else Alignment.End,
        ) {
            val image = preview
            if (image != null) {
                val box = remember(image) { PhotoSize.fit(image.width, image.height) }
                MmsPhoto(image, Modifier.size(box.widthDp.dp, box.heightDp.dp), "Image")
            }
            if (message.body.isNotEmpty()) {
                Text(message.body, style = CybrTheme.tokens.type.body, color = ink)
            }
            Text(
                status,
                style = CybrTheme.tokens.type.data,
                color = statusColor,
                maxLines = 1,
                softWrap = false,
                modifier = if (failed) Modifier.semantics { contentDescription = "Retry send" } else Modifier,
            )
            if (message.kind == MessageKind.MMS && failed) {
                HudWindowButton("Retry", onClick = { onRetry(message) })
            }
        }
        if (incoming) Spacer(Modifier.weight(1f))
    }
}

internal fun bubbleStatus(type: Int, stamp: String): String = when (type) {
    TYPE_OUTBOX, TYPE_QUEUED -> "SENDING"
    TYPE_FAILED -> "!! FAILED"
    else -> stamp
}

internal fun Color.pack(): Long {
    fun channel(value: Float) = (value.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255).toLong()
    return (channel(alpha) shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)
}

/** Decoded MMS pictures by part id, capped by size, so scrolling a thread does not decode them again. */
private object PreviewCache {
    private const val MAX_BYTES = 24 * 1024 * 1024
    private val cache = object : android.util.LruCache<Long, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: Long, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    fun get(partId: Long): ImageBitmap? = cache.get(partId)

    fun put(partId: Long, image: ImageBitmap) {
        cache.put(partId, image)
    }
}
