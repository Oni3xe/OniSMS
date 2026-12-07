package com.oni3xe.cybrsms.ui

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.oni3xe.chromekit.theme.CybrTheme

/**
 * Contact photo, aspect-filled by the caller’s frame. A theme red tint and scanlines are
 * drawn on top. The bitmap is not recoloured, posterized, or otherwise rewritten.
 */
@Composable
internal fun ContactPhoto(bitmap: ImageBitmap, modifier: Modifier = Modifier) {
    val tint = CybrTheme.tokens.colors.red
    val scan = CybrTheme.tokens.colors.bg
    Image(
        bitmap,
        contentDescription = null,
        modifier = modifier.drawWithContent {
            drawContent()
            val step = 3.dp.toPx()
            val thickness = 1.dp.toPx()
            var y = 0f
            while (y < size.height) {
                drawRect(scan.copy(alpha = 0.55f), Offset(0f, y), Size(size.width, thickness))
                y += step
            }
        },
        contentScale = ContentScale.Crop,
        colorFilter = ColorFilter.tint(tint.copy(alpha = 0.45f), BlendMode.SrcAtop),
    )
}
