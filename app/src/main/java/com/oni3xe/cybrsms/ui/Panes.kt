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
import com.oni3xe.chromekit.HudIcons
import com.oni3xe.chromekit.drawHudIcon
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
        HudDeckAction("Create", onCreate, filled = true, glyph = { drawHudIcon(HudIcons.Plus, it, size.minDimension * 0.2f) }),
        HudDeckAction("More", onMore, glyph = { drawHudIcon(HudIcons.Menu, it, size.minDimension * 0.2f) }),
    )
    return HudDeckBarState(
        title = if (conv == null) "New message" else label,
        subtitle = conv?.snippet?.replace(Regex("\\s+"), " ")?.trim()?.ifBlank { null } ?: if (conv == null) "Tap to compose" else null,
        eyebrow = deck.eyebrow,
        hint = "^ OPEN",
        leading = conv?.let { c -> { HoloAvatar(c.address, allowContacts, label = label, edge = androidx.compose.ui.unit.Dp(74f)) } },
        actions = actions,
        contentDescription = "Active thread",
    )
}

/** The deck bar's menu (More): Settings plus the setup commands, as one HUD sheet. */
@Composable
internal fun PaneMoreMenu(items: List<SheetItem>, onDismiss: () -> Unit) {
    HudMenuSheet(
        title = "MENU",
        items = items.map { item -> item.copy(onClick = { onDismiss(); item.onClick() }) },
        onDismiss = onDismiss,
        description = "More menu",
    )
}

/** System Back on the home pane: a HUD prompt before the app closes. Back on the prompt means Stay. */
@Composable
internal fun ExitConfirm(onStay: () -> Unit, onExit: () -> Unit) {
    HudConfirmSheet(
        title = "EXIT ONISMS?",
        body = "Messages still arrive while it is closed.",
        confirm = "Exit",
        dismiss = "Stay",
        onConfirm = onExit,
        onDismiss = onStay,
        modifier = Modifier.testTag("exit-confirm"),
        icon = HudIcons.Exit,
    )
}
