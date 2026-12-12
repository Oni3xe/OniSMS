package com.oni3xe.cybrsms.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.oni3xe.chromekit.ChamferShape
import com.oni3xe.chromekit.HudChamferIconButton
import com.oni3xe.chromekit.HudIcon
import com.oni3xe.chromekit.HudIcons
import com.oni3xe.chromekit.PressPhase
import com.oni3xe.chromekit.Tokens
import com.oni3xe.chromekit.hudChamferFrame
import com.oni3xe.chromekit.hudPress
import com.oni3xe.chromekit.rememberHudPress
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.cybrsms.data.SmsCounter

/**
 * A chamfer input frame shared by the composer and search: red.dim at rest, a 2dp cyan frame when
 * focused, dashed when disabled. Generic, for later promotion to the kit.
 */
@Composable
internal fun HudInputFrame(
    focused: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val t = CybrTheme.tokens
    val frame = when {
        !enabled -> t.colors.disabled
        focused -> t.colors.cyanBright
        else -> t.colors.redDim
    }
    Row(
        modifier
            .heightIn(min = Tokens.Layout.BUTTON_TOUCH_HEIGHT_DP.dp)
            .hudChamferFrame(
                frame = frame,
                fill = t.colors.surface1,
                dashed = !enabled,
                stroke = if (focused) Tokens.Shape.FOCUS_RING_DP.dp else 1.dp,
            )
            .padding(start = t.spacing.m, end = com.oni3xe.chromekit.Tokens.Space.S4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(t.spacing.s),
        content = content,
    )
}

/** The bare text inside a [HudInputFrame]: theme body type, cyan caret, muted placeholder. */
@Composable
internal fun HudInputText(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    description: String,
    onFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val t = CybrTheme.tokens
    // Cyan handles and selection, so the system teardrop at least wears the theme.
    val selection = TextSelectionColors(handleColor = t.colors.cyan, backgroundColor = t.colors.cyan.copy(alpha = 0.3f))
    CompositionLocalProvider(LocalTextSelectionColors provides selection) { BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        maxLines = maxLines,
        textStyle = t.type.body.copy(color = t.colors.text),
        cursorBrush = SolidColor(t.colors.cyan),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = modifier.onFocusChanged { onFocus(it.isFocused) }.semantics { contentDescription = description },
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().padding(vertical = Tokens.Space.S12.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = t.type.body, color = t.colors.textMuted, maxLines = 1)
                inner()
            }
        },
    ) }
}

/** A small icon-only touch target (48dp) for use inside a frame, with the shared press latch. */
@Composable
internal fun HudInlineIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = CybrTheme.tokens
    val press = rememberHudPress()
    val tint = if (press.phase == PressPhase.Pressed) t.colors.red else t.colors.textMuted
    Box(
        modifier
            .size(Tokens.Layout.BUTTON_TOUCH_HEIGHT_DP.dp)
            .hudPress(press, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) { HudIcon(icon, null, tint = tint, size = 18.dp) }
}

/** Inbox search: search icon, focus frame, clear (x) once there is text. */
@Composable
internal fun SmsSearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    val t = CybrTheme.tokens
    var focused by remember { mutableStateOf(false) }
    HudInputFrame(focused, modifier.testTag("search")) {
        HudIcon(HudIcons.Search, null, tint = if (focused) t.colors.cyan else t.colors.textMuted, size = 20.dp)
        HudInputText(
            value = query,
            onValueChange = onQuery,
            placeholder = "Search names, numbers, text",
            description = "Search",
            onFocus = { focused = it },
            modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        if (query.isNotEmpty()) HudInlineIconButton(HudIcons.Close, "Clear search", onClick = { onQuery("") })
    }
}

/**
 * The composer: optional attachment chip, then attach / message frame / send, then the counter line.
 * Send is a filled red icon only when it can send; otherwise it is the dashed disabled frame.
 */
@Composable
internal fun ComposeBar(
    body: String,
    onBodyChange: (String) -> Unit,
    onSend: () -> Unit,
    onAttach: () -> Unit,
    onClear: () -> Unit,
    enabled: Boolean,
    hasImage: Boolean,
    preview: ImageBitmap?,
) {
    val t = CybrTheme.tokens
    var focused by remember { mutableStateOf(false) }
    val canSend = enabled && (body.isNotBlank() || hasImage)
    val button = DpSize(Tokens.Layout.BUTTON_TOUCH_HEIGHT_DP.dp, Tokens.Layout.BUTTON_TOUCH_HEIGHT_DP.dp)
    Column(verticalArrangement = Arrangement.spacedBy(t.spacing.s)) {
        if (hasImage || preview != null) AttachmentChip(preview, onRemove = onClear)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(t.spacing.s),
            verticalAlignment = Alignment.Bottom,
        ) {
            HudChamferIconButton(
                contentDescription = "Attach",
                size = button,
                onClick = onAttach,
                glyph = HudIcons.glyph(HudIcons.Attach, inset = 13.dp),
            )
            HudInputFrame(focused, Modifier.weight(1f).testTag("composer-field")) {
                HudInputText(
                    value = body,
                    onValueChange = onBodyChange,
                    placeholder = "Message",
                    description = "Message",
                    onFocus = { focused = it },
                    modifier = Modifier.weight(1f).padding(end = t.spacing.s),
                    singleLine = false,
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
            HudChamferIconButton(
                contentDescription = "Send",
                size = button,
                filled = canSend,
                enabled = canSend,
                onClick = onSend,
                glyph = HudIcons.glyph(HudIcons.Send, inset = 12.dp),
            )
        }
        val c = SmsCounter.count(body)
        Text(
            SmsCounter.label(body, mms = hasImage),
            style = t.type.data,
            color = if (!hasImage && c.segments > 1) t.colors.gold else t.colors.textMuted,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 56.dp).testTag("composer-counter"),
        )
    }
}

/** The picked image: thumbnail, what it sends as, and a remove control. */
@Composable
internal fun AttachmentChip(preview: ImageBitmap?, onRemove: () -> Unit) {
    val t = CybrTheme.tokens
    Row(
        Modifier
            .testTag("attachment")
            .hudChamferFrame(frame = t.colors.cyanDim, fill = t.colors.surface1)
            .padding(start = t.spacing.s, top = com.oni3xe.chromekit.Tokens.Space.S4.dp, bottom = com.oni3xe.chromekit.Tokens.Space.S4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(t.spacing.m),
    ) {
        Box(Modifier.size(40.dp).clip(ChamferShape()), contentAlignment = Alignment.Center) {
            if (preview != null) {
                Image(preview, contentDescription = "Attachment", modifier = Modifier.size(40.dp), contentScale = ContentScale.Crop)
            } else {
                HudIcon(HudIcons.Image, "Attachment", tint = t.colors.cyan, size = 24.dp)
            }
        }
        Column {
            Text("IMAGE", style = t.type.label, color = t.colors.cyan, maxLines = 1)
            Text("Sends as MMS", style = t.type.caption, color = t.colors.textMuted, maxLines = 1)
        }
        HudInlineIconButton(HudIcons.Close, "Remove attachment", onClick = onRemove)
    }
}
