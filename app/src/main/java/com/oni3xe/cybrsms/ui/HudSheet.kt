package com.oni3xe.cybrsms.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.oni3xe.chromekit.HudBackGuard
import com.oni3xe.chromekit.HudChamferButton
import com.oni3xe.chromekit.HudChamferIconButton
import com.oni3xe.chromekit.HudIcon
import com.oni3xe.chromekit.HudIcons
import com.oni3xe.chromekit.HudListRow
import com.oni3xe.chromekit.HudRule
import com.oni3xe.chromekit.hudPanel
import com.oni3xe.chromekit.theme.CybrTheme

/** One sheet row: an icon and a label. [danger] tints the icon red (delete). */
internal data class SheetItem(val label: String, val icon: ImageVector, val onClick: () -> Unit, val danger: Boolean = false)

/**
 * The one menu / dialog surface: a scrim (tap dismisses), a panel anchored to the bottom with a header
 * (title, optional subline, close icon), a rule, then [content]. System back dismisses too.
 * Generic on purpose, so it can move into the kit later.
 */
@Composable
internal fun HudSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    description: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val t = CybrTheme.tokens
    BackHandler(onBack = onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .testTag("menu")
            .background(t.colors.scrim)
            .pointerInput(title) { detectTapGestures { onDismiss() } },
    ) {
        Column(
            modifier
                .align(Alignment.BottomCenter)
                .padding(t.spacing.gutter)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .hudPanel()
                .pointerInput(title) { detectTapGestures { } }
                .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = t.spacing.l, end = t.spacing.s, top = t.spacing.s, bottom = t.spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(t.spacing.m),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = t.type.header, color = t.colors.red, maxLines = 2)
                    if (subtitle != null) Text(subtitle, style = t.type.data, color = t.colors.textMuted, maxLines = 1)
                }
                HudChamferIconButton(
                    contentDescription = "Close menu",
                    size = DpSize(40.dp, 40.dp),
                    onClick = onDismiss,
                    glyph = HudIcons.glyph(HudIcons.Close, inset = 11.dp),
                )
            }
            HudRule(color = t.colors.red)
            content()
        }
    }
}

/** A menu: full-width icon rows split by thin rules. */
@Composable
internal fun HudMenuSheet(
    title: String,
    items: List<SheetItem>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    description: String? = null,
) {
    val t = CybrTheme.tokens
    HudSheet(title, onDismiss, modifier, subtitle, description) {
        Column(Modifier.padding(vertical = com.oni3xe.chromekit.Tokens.Space.S4.dp)) {
            items.forEachIndexed { i, item ->
                if (i > 0) HudRule(Modifier.padding(start = 56.dp, end = t.spacing.l))
                HudListRow(
                    title = item.label,
                    modifier = Modifier.semantics { contentDescription = item.label },
                    leading = {
                        HudIcon(item.icon, null, tint = if (item.danger) t.colors.red else t.colors.cyan, size = 20.dp)
                    },
                    onClick = item.onClick,
                )
            }
        }
    }
}

/** A confirm: header, one line of body, then Dismiss and Confirm side by side (confirm filled, at the end). */
@Composable
internal fun HudConfirmSheet(
    title: String,
    body: String,
    confirm: String,
    dismiss: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = HudIcons.Warning,
) {
    val t = CybrTheme.tokens
    HudSheet(title, onDismiss, modifier) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = t.spacing.l, vertical = t.spacing.m),
            horizontalArrangement = Arrangement.spacedBy(t.spacing.m),
            verticalAlignment = Alignment.Top,
        ) {
            HudIcon(icon, null, tint = t.colors.gold, size = 20.dp)
            Text(body, style = t.type.caption, color = t.colors.textMuted, modifier = Modifier.weight(1f))
        }
        Row(
            Modifier.fillMaxWidth().padding(start = t.spacing.l, end = t.spacing.l, bottom = t.spacing.l),
            horizontalArrangement = Arrangement.spacedBy(t.spacing.m),
        ) {
            HudChamferButton(dismiss, Modifier.weight(1f), fillCell = true, onClick = onDismiss)
            HudChamferButton(confirm, Modifier.weight(1f), filled = true, fillCell = true, onClick = onConfirm)
        }
    }
}

/** The unsent-draft prompt for a [HudBackGuard], in the shared confirm layout. */
@Composable
internal fun DiscardConfirm(guard: HudBackGuard) {
    if (!guard.confirming) return
    HudConfirmSheet(
        title = "DISCARD CHANGES?",
        body = "The unsent message is dropped.",
        confirm = "Discard",
        dismiss = "Keep editing",
        onConfirm = guard::confirm,
        onDismiss = guard::dismiss,
        modifier = Modifier.testTag("discard-confirm"),
        icon = HudIcons.Delete,
    )
}
