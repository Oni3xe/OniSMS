package com.oni3xe.cybrsms.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.oni3xe.chromekit.HudChamferButton
import com.oni3xe.chromekit.HudDeckAction
import com.oni3xe.chromekit.HudDeckBarState
import com.oni3xe.chromekit.HudMoreItem
import com.oni3xe.chromekit.HudPaneNav
import com.oni3xe.chromekit.HudStripItem
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.InboxTab

/**
 * The top level is three flat panes on the command strip, in strip and swipe order. Settings is NOT a
 * segment: it is the Chats pane's last sub-tab. Thread, New message and the image viewer are detail
 * pages above the panes (no strip, no deck bar).
 */
enum class SmsPane(val number: String, val label: String, val tab: InboxTab) {
    Chats("01", "Chats", InboxTab.All),
    Pinned("02", "Pinned", InboxTab.Favorites),
    Archive("03", "Archive", InboxTab.Archive);

    val strip: HudStripItem get() = HudStripItem(label, number)

    companion object {
        fun of(tab: InboxTab): SmsPane = entries.first { it.tab == tab }
        val strip: List<HudStripItem> = entries.map { it.strip }
    }
}

/** Pane-level routes. Detail pages are [SmsScreen.Thread] / [SmsScreen.Compose] and close first on Back. */
enum class SmsRoute { Chats, Settings, Pinned, Archive }

/** Back from the panes: from Settings or another pane go home (Chats), on Chats ask before leaving. */
internal object SmsNav {
    val nav = HudPaneNav<SmsRoute, SmsPane>(
        paneOf = {
            when (it) {
                SmsRoute.Chats, SmsRoute.Settings -> SmsPane.Chats
                SmsRoute.Pinned -> SmsPane.Pinned
                SmsRoute.Archive -> SmsPane.Archive
            }
        },
        rootOf = {
            when (it) {
                SmsPane.Chats -> SmsRoute.Chats
                SmsPane.Pinned -> SmsRoute.Pinned
                SmsPane.Archive -> SmsRoute.Archive
            }
        },
    )

    val HOME = SmsPane.Chats

    fun route(ui: SmsUi): SmsRoute = if (ui.settingsOpen) SmsRoute.Settings else nav.rootOf(SmsPane.of(ui.tab))

    fun back(ui: SmsUi): HudPaneNav.Back<SmsRoute> = nav.back(listOf(route(ui)), HOME)

    private fun HudPaneNav<SmsRoute, SmsPane>.rootOf(p: SmsPane): SmsRoute = select(emptyList(), p).single()
}

/** What the deck bar (the active-thread / compose bar) shows. Pure so it is tested without a screen. */
internal data class SmsDeck(val conversation: Conversation?, val eyebrow: String) {
    companion object {
        /** The last opened thread while it is listed, else the newest unread one, else the newest one; none = compose. */
        fun pick(conversations: List<Conversation>, lastThreadId: Long): SmsDeck {
            val last = conversations.firstOrNull { lastThreadId > 0L && it.threadId == lastThreadId }
            val unread = conversations.filter { it.unreadCount > 0 }.maxByOrNull { it.date }
            val newest = conversations.maxByOrNull { it.date }
            val pick = last ?: unread ?: newest ?: return SmsDeck(null, "NO ACTIVE THREAD")
            val eyebrow = when {
                pick.unreadCount > 0 -> "${pick.unreadCount} UNREAD"
                pick === last -> "LAST THREAD"
                else -> "LATEST"
            }
            return SmsDeck(pick, eyebrow)
        }
    }
}

@Composable
internal fun smsDeckState(
    deck: SmsDeck,
    label: String,
    allowContacts: Boolean,
    onCreate: () -> Unit,
    onMore: () -> Unit,
): HudDeckBarState {
    val conv = deck.conversation
    val actions = listOf(
        HudDeckAction("Create", onCreate, filled = true, glyph = { plusGlyph(it) }),
        HudDeckAction("More", onMore, glyph = { moreGlyph(it) }),
    )
    return HudDeckBarState(
        title = if (conv == null) "New message" else label,
        subtitle = conv?.snippet?.replace(Regex("\\s+"), " ")?.trim()?.ifBlank { null } ?: if (conv == null) "Tap to compose" else null,
        eyebrow = deck.eyebrow,
        hint = "^ OPEN",
        leading = conv?.let { c -> { HoloAvatar(c.address, allowContacts, edge = androidx.compose.ui.unit.Dp(74f)) } },
        actions = actions,
        contentDescription = "Active thread",
    )
}

private fun DrawScope.plusGlyph(c: Color) {
    val s = size.minDimension * 0.42f
    val w = size.minDimension * 0.09f
    val cx = size.width / 2
    val cy = size.height / 2
    drawRect(c, Offset(cx - s / 2, cy - w / 2), Size(s, w))
    drawRect(c, Offset(cx - w / 2, cy - s / 2), Size(w, s))
}

private fun DrawScope.moreGlyph(c: Color) {
    val s = size.minDimension * 0.42f
    val w = size.minDimension * 0.07f
    val cx = size.width / 2
    val cy = size.height / 2
    for (i in -1..1) drawRect(c, Offset(cx - s / 2, cy + i * w * 2.6f - w / 2), Size(s, w))
}

/** The overflow commands that used to sit behind the dock's More, now behind the deck bar's More. */
@Composable
internal fun PaneMoreMenu(items: List<HudMoreItem>, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    SmsMenuOverlay("more", onDismiss) {
        androidx.compose.foundation.layout.Column(
            Modifier.semantics { contentDescription = "More menu" },
            verticalArrangement = Arrangement.spacedBy(CybrTheme.tokens.spacing.m),
        ) {
            MenuLabel("// MORE")
            items.forEach { item ->
                HudChamferButton(item.label, Modifier.fillMaxWidth(), onClick = { onDismiss(); item.onClick() })
            }
            HudChamferButton("Back", Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}

/** System Back on the home pane: a HUD prompt before the app closes. Back on the prompt means Stay. */
@Composable
internal fun ExitConfirm(onStay: () -> Unit, onExit: () -> Unit) {
    val t = CybrTheme.tokens
    BackHandler(onBack = onStay)
    SmsMenuOverlay("exit", onStay) {
        androidx.compose.foundation.layout.Column(
            Modifier.testTag("exit-confirm"),
            verticalArrangement = Arrangement.spacedBy(t.spacing.m),
        ) {
            MenuLabel("// EXIT?")
            Text("Close OniSMS. Messages still arrive while it is closed.", style = t.type.caption, color = t.colors.textMuted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(t.spacing.m)) {
                HudChamferButton("Stay", Modifier.weight(1f), onClick = onStay)
                HudChamferButton("Exit", Modifier.weight(1f), filled = true, onClick = onExit)
            }
        }
    }
}
