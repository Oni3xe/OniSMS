package com.oni3xe.cybrsms.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.oni3xe.chromekit.hudPanel
import com.oni3xe.chromekit.theme.CybrTheme

@Composable
fun SmsMenuOverlay(key: Any, onDismiss: () -> Unit, actions: @Composable () -> Unit) {
    val t = CybrTheme.tokens
    Box(
        Modifier
            .fillMaxSize()
            .testTag("menu")
            .background(t.colors.scrim)
            .pointerInput(key) { detectTapGestures { onDismiss() } },
    ) {
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(t.spacing.gutter)
                .widthIn(min = 200.dp, max = 360.dp)
                .hudPanel()
                .pointerInput(key) { detectTapGestures { } }
                .padding(t.spacing.l),
            verticalArrangement = Arrangement.spacedBy(t.spacing.m),
        ) {
            actions()
        }
    }
}

@Composable
fun ImageViewer(bitmap: ImageBitmap, onBack: () -> Unit, onSave: () -> Unit) {
    val t = CybrTheme.tokens
    Column(Modifier.fillMaxSize().background(t.colors.bg)) {
        GlitchHeader("// IMAGE")
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(t.spacing.m),
            contentAlignment = Alignment.Center,
        ) {
            MmsPhoto(bitmap, Modifier.fillMaxSize(), "Image")
        }
        SaveBackDock(onSave, onBack)
    }
}

/** Decoded MMS bitmap, aspect-fit, drawn as received: no tint, overlay or scanlines. */
@Composable
fun MmsPhoto(bitmap: ImageBitmap, modifier: Modifier, description: String) {
    Image(
        bitmap,
        contentDescription = description,
        modifier = modifier,
        contentScale = ContentScale.Fit,
    )
}

@Composable
fun MenuLabel(text: String) {
    val t = CybrTheme.tokens
    Text(text, style = t.type.header, color = t.colors.red, maxLines = 2)
}
