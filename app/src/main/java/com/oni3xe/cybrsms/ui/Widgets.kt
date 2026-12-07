package com.oni3xe.cybrsms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.oni3xe.chromekit.theme.CybrTheme

/**
 * Notice slot: scrim fill, red.dim frame and an accent bar on the start edge, like the slots in
 * OniFit and OniShell. Used for permission prompts and errors.
 */
@Composable
internal fun NoticeSlot(
    accent: Color,
    modifier: Modifier = Modifier,
    end: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val t = CybrTheme.tokens
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 56.dp)
            .background(t.colors.scrim)
            .border(1.dp, t.colors.redDim),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(accent))
        Column(
            Modifier.weight(1f).padding(horizontal = t.spacing.l, vertical = t.spacing.s),
            verticalArrangement = Arrangement.spacedBy(t.spacing.s),
        ) { content() }
        Box(Modifier.padding(end = t.spacing.s)) { end() }
    }
}

/** Labelled readout: muted caps label over a data value (OniShell's readout). */
@Composable
internal fun Readout(label: String, value: String, color: Color? = null) {
    val t = CybrTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label.uppercase(), style = t.type.label, color = t.colors.textMuted)
        Text(value, style = t.type.data, color = color ?: t.colors.cyan)
    }
}
