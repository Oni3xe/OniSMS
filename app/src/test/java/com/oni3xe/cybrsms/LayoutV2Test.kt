package com.oni3xe.cybrsms

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziActivity
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.oni3xe.chromekit.HudWindowButton
import com.oni3xe.chromekit.Tokens
import com.oni3xe.chromekit.theme.ChromekitThemes
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.InboxTab
import com.oni3xe.cybrsms.data.MessageKind
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.TYPE_FAILED
import com.oni3xe.cybrsms.data.TYPE_INBOX
import com.oni3xe.cybrsms.data.TYPE_OUTBOX
import com.oni3xe.cybrsms.data.TYPE_SENT
import com.oni3xe.cybrsms.ui.ConversationList
import com.oni3xe.cybrsms.ui.ImageViewer
import com.oni3xe.cybrsms.ui.InboxContent
import com.oni3xe.cybrsms.ui.NewMessageContent
import com.oni3xe.cybrsms.ui.SmsMenu
import com.oni3xe.cybrsms.ui.SmsMenuOverlay
import com.oni3xe.cybrsms.ui.SmsSettingsPage
import com.oni3xe.cybrsms.ui.SmsUi
import com.oni3xe.cybrsms.ui.ThreadScreen
import java.io.File
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Dock slots, Settings tab, Back guard, form column, and separator list. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w360dp-h760dp-mdpi")
@OptIn(ExperimentalRoborazziApi::class)
open class LayoutV2Test {
    private val rule = createAndroidComposeRule<RoborazziActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterRoborazzi()).around(rule)

    private val now = 1_700_000_000_000L
    private val zone = ZoneId.of("UTC")
    private val longPreview =
        "This preview is much longer than one row and must stay on a single line with an ellipsis"

    private fun rows() = listOf(
        Conversation(1L, "+15551110000", "Hi", now - 20_000L, unreadCount = 0, messageCount = 1),
        Conversation(2L, "+15552220000", longPreview, now - 60_000L, unreadCount = 2, messageCount = 4),
        Conversation(3L, "+15553330000", "See you at 7", now - 3_600_000L, unreadCount = 0, messageCount = 2),
    )

    private fun inboxUi(
        tab: InboxTab = InboxTab.All,
        visible: List<Conversation> = rows(),
        hasRead: Boolean = true,
        isDefault: Boolean = true,
        settingsOpen: Boolean = false,
        hasContacts: Boolean = false,
        askContacts: Boolean = false,
        query: String = "",
    ) = SmsUi(
        hasRead = hasRead,
        hasSend = true,
        isDefault = isDefault,
        tab = tab,
        query = query,
        conversations = rows(),
        visible = visible,
        names = mapOf("+15553330000" to "Dana"),
        settingsOpen = settingsOpen,
        hasContacts = hasContacts,
        askContacts = askContacts,
    )

    private fun showInbox(ui: SmsUi, settings: @androidx.compose.runtime.Composable () -> Unit = {}) {
        val theme = ChromekitThemes.byId("red")
        rule.setContent {
            CybrTheme(theme.tokens) {
                InboxContent(
                    ui = ui,
                    pinned = setOf(1L),
                    now = now,
                    zone = zone,
                    onTab = {},
                    onQuery = {},
                    onOpen = {},
                    onLongPress = {},
                    onCreate = {},
                    onSettings = {},
                    onRequestPermissions = {},
                    onRequestDefault = {},
                    onRequestContacts = {},
                    onDismissContacts = {},
                    onDismissError = {},
                    settings = settings,
                )
            }
        }
        rule.waitForIdle()
    }

    /** Edge layout: command strip panes, Settings as the Chats sub-tab at the far right, deck bar with Create then More. */
    @Test fun inboxIsStripPanesDeckBarWithoutSubTabs() {
        showInbox(inboxUi())
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val chats = rule.onNodeWithContentDescription("01 Chats").fetchSemanticsNode().boundsInRoot
        val pinned = rule.onNodeWithContentDescription("02 Pinned").fetchSemanticsNode().boundsInRoot
        val archive = rule.onNodeWithContentDescription("03 Archive").fetchSemanticsNode().boundsInRoot
        assertTrue(chats.left < pinned.left && pinned.left < archive.left)
        rule.onAllNodesWithContentDescription("04 Settings").assertCountEquals(0)
        rule.onAllNodesWithText("SETTINGS").assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Settings").assertCountEquals(0)
        rule.onAllNodesWithTag("tabs").assertCountEquals(0)
        val search = rule.onNodeWithTag("search").fetchSemanticsNode().boundsInRoot
        assertTrue("Chats goes straight to search + list", search.top >= chats.bottom && search.right <= root.right)
        assertDeck()
        val create = rule.onNodeWithContentDescription("Create").fetchSemanticsNode().boundsInRoot
        val more = rule.onNodeWithContentDescription("More").fetchSemanticsNode().boundsInRoot
        assertTrue(create.left < more.left)
        shoot("after-inbox.png")
    }

    private fun assertDeck() {
        rule.onNodeWithContentDescription("Active thread").assertIsDisplayed()
        rule.onNodeWithContentDescription("Create").assertExists()
        rule.onNodeWithContentDescription("More").assertExists()
    }

    @Test fun settingsTabKeepsTheMainDock() {
        rule.setContent {
            val state = com.oni3xe.cybrsms.ui.rememberSmsTheme()
            com.oni3xe.chromekit.theme.ChromekitTheme(state) {
                InboxContent(
                    ui = inboxUi(settingsOpen = true),
                    pinned = emptySet(),
                    now = now,
                    zone = zone,
                    onTab = {}, onQuery = {}, onOpen = {}, onLongPress = {}, onCreate = {},
                    onSettings = {},
                    onRequestPermissions = {}, onRequestDefault = {}, onRequestContacts = {},
                    onDismissContacts = {}, onDismissError = {},
                    settings = { SmsSettingsPage(state, Modifier.fillMaxSize()) },
                )
            }
        }
        rule.waitForIdle()
        assertDeck()
        rule.onNodeWithText("SETTINGS").assertIsDisplayed()
        rule.onNodeWithText("THEME").assertIsDisplayed()
        shoot("after-settings.png")
        rule.onNodeWithText("ABOUT").performScrollTo().assertIsDisplayed()
    }

    @Test fun emptyFavoritesKeepTheSameDock() {
        showInbox(inboxUi(tab = InboxTab.Favorites, visible = emptyList()))
        shoot("after-inbox-favorites.png")
        rule.onNodeWithText("NO FAVORITES", substring = true).assertIsDisplayed()
        assertDeck()
    }

    @Test fun archiveTabKeepsTheSameDock() {
        showInbox(inboxUi(tab = InboxTab.Archive, visible = listOf(rows()[2])))
        rule.onNodeWithText("Dana").assertIsDisplayed()
        assertDeck()
        shoot("after-inbox-archive.png")
    }

    @Test fun lockedInboxKeepsTheSameDock() {
        showInbox(inboxUi(hasRead = false, isDefault = false, visible = emptyList()))
        rule.onNodeWithText("READ_SMS REQUIRED").assertIsDisplayed()
        rule.onNodeWithText("LOCKED").assertIsDisplayed()
        assertDeck()
        shoot("after-inbox-locked.png")
    }

    @Test fun moreMenuHoldsTheLiveOverflowCommands() {
        showInbox(inboxUi(hasRead = false, isDefault = false, hasContacts = false, askContacts = true))
        rule.onNodeWithContentDescription("More").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("More menu").assertIsDisplayed()
        rule.onNode(hasContentDescription("Settings") and hasAnyAncestor(hasContentDescription("More menu"))).assertIsDisplayed()
        rule.onNode(hasContentDescription("Grant") and hasAnyAncestor(hasContentDescription("More menu"))).assertIsDisplayed()
        rule.onNode(hasContentDescription("Set default") and hasAnyAncestor(hasContentDescription("More menu"))).assertIsDisplayed()
        rule.onNode(hasContentDescription("Contact photos") and hasAnyAncestor(hasContentDescription("More menu"))).assertIsDisplayed()
        rule.onNode(hasContentDescription("Not now") and hasAnyAncestor(hasContentDescription("More menu"))).assertIsDisplayed()
        shoot("after-more.png")
    }

    @Test fun readyInboxMoreKeepsSettings() {
        val items = com.oni3xe.cybrsms.ui.inboxMoreItems(
            SmsUi(hasRead = true, isDefault = true, hasContacts = true),
            onSettings = {},
            onGrant = {},
            onSetDefault = {},
            onContacts = {},
            onDismissContacts = {},
        )
        assertEquals(listOf("Settings"), items.map { it.label })
        val pending = com.oni3xe.cybrsms.ui.inboxMoreItems(
            SmsUi(hasRead = false, isDefault = false, hasContacts = false, askContacts = true),
            onSettings = {},
            onGrant = {},
            onSetDefault = {},
            onContacts = {},
            onDismissContacts = {},
        )
        assertEquals(listOf("Settings", "Grant", "Set default", "Contact photos", "Not now"), pending.map { it.label })
    }

    @Test fun threadHasNoBackDock() {
        var left = 0
        showThread(dirty = false, onBack = { left++ })
        rule.onNodeWithTag("dock").assertDoesNotExist()
        rule.onNodeWithContentDescription("Back").assertDoesNotExist()
        shoot("after-thread.png")
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(1, left)
    }

    @Test fun dirtySystemBackAsks() {
        var left = 0
        showThread(dirty = true, onBack = { left++ }, body = "unsent")
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithText("DISCARD CHANGES?").assertIsDisplayed()
        shoot("after-thread-discard.png")
        rule.onNodeWithText("DISCARD").performClick()
        rule.waitForIdle()
        assertEquals(1, left)
    }

    @Test fun cleanSystemBackLeaves() {
        var left = 0
        showThread(dirty = false, onBack = { left++ })
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(1, left)
    }

    @Test fun composeFormLinesUpAndCleanBackLeaves() {
        var left = 0
        val loaded = SmsUi(
            screen = com.oni3xe.cybrsms.ui.SmsScreen.Compose,
            hasSend = true,
            isDefault = true,
            draftAddress = "+15553330000",
            draftBaselineAddress = "+15553330000",
            draftBody = "Hello",
            draftBaselineBody = "Hello",
        )
        rule.setContent {
            CybrTheme(ChromekitThemes.byId("red").tokens) {
                NewMessageContent(
                    ui = loaded,
                    hasImage = false,
                    preview = null,
                    dirty = false,
                    onAddress = {},
                    onBody = {},
                    onSend = {},
                    onAttach = {},
                    onClear = {},
                    onBack = { left++ },
                    onDismissError = {},
                    onRequestDefault = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("dock").assertDoesNotExist()
        rule.onNodeWithContentDescription("Close").assertIsDisplayed()
        val label = rule.onNodeWithText("TO").fetchSemanticsNode().boundsInRoot.left
        val field = rule.onNodeWithTag("field-to").fetchSemanticsNode().boundsInRoot.left
        val column = with(rule.density) { (Tokens.Layout.ACTION_SLOT_DP + Tokens.Layout.ACTION_GAP_DP).dp.toPx() }
        assertEquals(label + column, field, 2f)
        rule.onNodeWithContentDescription("Attach").assertIsDisplayed()
        rule.onNodeWithContentDescription("Send").assertIsDisplayed()
        shoot("after-compose.png")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitForIdle()
        assertEquals(1, left)
    }

    @Test fun dirtyComposeBackAsks() {
        var left = 0
        val loaded = SmsUi(
            screen = com.oni3xe.cybrsms.ui.SmsScreen.Compose,
            hasSend = true,
            isDefault = true,
            draftAddress = "+15553330000",
            draftBaselineAddress = "+15553330000",
            draftBody = "Hello",
            draftBaselineBody = "Hello",
        )
        rule.setContent {
            CybrTheme(ChromekitThemes.byId("red").tokens) {
                NewMessageContent(
                    ui = loaded.copy(draftBody = "Hello there"),
                    hasImage = false,
                    preview = null,
                    dirty = true,
                    onAddress = {},
                    onBody = {},
                    onSend = {},
                    onAttach = {},
                    onClear = {},
                    onBack = { left++ },
                    onDismissError = {},
                    onRequestDefault = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("DISCARD CHANGES?").assertIsDisplayed()
        assertEquals(0, left)
        shoot("after-compose-discard.png")
    }

    @Test fun longInboxDrawsTheKitScrollbar() {
        val theme = ChromekitThemes.byId("red")
        val many = List(24) { i ->
            Conversation(i.toLong() + 1L, "+1555000${i.toString().padStart(4, '0')}", "Hi", now - i * 1000L, unreadCount = 0, messageCount = 1)
        }
        rule.setContent {
            CybrTheme(theme.tokens) {
                Box(Modifier.fillMaxSize().background(theme.tokens.colors.bg)) {
                    ConversationList(
                        rows = many,
                        names = emptyMap(),
                        pinned = emptySet(),
                        allowContacts = false,
                        now = now,
                        zone = zone,
                        onOpen = {},
                        onLongPress = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        rule.waitForIdle()
        val image = rule.onNodeWithTag("conversation-list").captureToImage().asAndroidBitmap()
        val redDim = theme.tokens.colors.redDim.toArgb()
        val x = image.width - 2
        var hits = 0
        for (y in 0 until image.height) if (same(image.getPixel(x, y), redDim)) hits++
        assertTrue("scrollbar thumb pixels=$hits", hits > 8)
    }

    @Test fun inboxRowsAreASeparatorListWithAOneLineEllipsis() {
        val theme = ChromekitThemes.byId("red")
        var opened = 0
        var held = 0
        rule.setContent {
            CybrTheme(theme.tokens) {
                Box(Modifier.fillMaxSize().background(theme.tokens.colors.bg)) {
                    ConversationList(
                        rows = rows().take(2),
                        names = emptyMap(),
                        pinned = setOf(1L),
                        allowContacts = false,
                        now = now,
                        zone = zone,
                        onOpen = { opened++ },
                        onLongPress = { held++ },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Hi").assertIsDisplayed()
        rule.onNodeWithContentDescription("Pinned").assertIsDisplayed()
        rule.onNodeWithText(longPreview, substring = true).assertIsDisplayed()
        val short = rule.onNodeWithTag("conversation-1").fetchSemanticsNode().boundsInRoot
        val long = rule.onNodeWithTag("conversation-2").fetchSemanticsNode().boundsInRoot
        assertEquals(short.height, long.height, 1f)
        assertTrue(short.height >= 64f)
        assertEquals(1f, long.top - short.bottom, 2f)
        val image = rule.onNodeWithTag("conversation-list").captureToImage().asAndroidBitmap()
        val redDeep = theme.tokens.colors.redDeep.toArgb()
        var edgeToEdge = 0
        for (y in 0 until image.height) {
            val left = image.getPixel(0, y)
            val right = image.getPixel(image.width - 1, y)
            if (!same(left, redDeep) || !same(right, redDeep)) continue
            var hits = 0
            for (x in 0 until image.width) if (same(image.getPixel(x, y), redDeep)) hits++
            if (hits > image.width * 9 / 10) edgeToEdge++
        }
        assertTrue("separator should span the list", edgeToEdge >= 1)
        rule.onNodeWithTag("conversation-1").performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals(1, held)
        assertEquals(0, opened)
        rule.onNodeWithText("Hi").performClick()
        rule.waitForIdle()
        assertEquals(1, opened)
    }

    @Test fun viewerDockIsSaveThenBack() {
        val bitmap = Bitmap.createBitmap(24, 32, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLACK)
        }
        rule.setContent {
            CybrTheme(ChromekitThemes.byId("red").tokens) {
                ImageViewer(bitmap.asImageBitmap(), onBack = {}, onSave = {})
            }
        }
        rule.waitForIdle()
        val dock = dockActions("viewer-dock")
        assertEquals(listOf("Save", "Back"), dock.map { it.first })
        assertTrue(dock[0].second.left < dock[1].second.left)
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(dock[1].second.right > root.right - 24f)
        shoot("after-viewer.png")
    }

    @Test fun conversationMenuReplacesCancelWithBack() {
        val menu = SmsMenu.Conversation(1L, "+15551110000", pinned = true, archived = false)
        rule.setContent {
            CybrTheme(ChromekitThemes.byId("red").tokens) {
                SmsMenuOverlay(menu, onDismiss = {}) {
                    com.oni3xe.cybrsms.ui.MenuLabel("THREAD")
                    HudWindowButton("Unpin", onClick = {})
                    HudWindowButton("Archive", onClick = {})
                    HudWindowButton("Delete", onClick = {})
                    HudWindowButton("Back", onClick = {})
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("UNPIN", substring = true).assertIsDisplayed()
        rule.onNodeWithText("DELETE", substring = true).assertIsDisplayed()
        rule.onNodeWithText("BACK", substring = true).assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithText("CANCEL", substring = true).fetchSemanticsNodes().size)
        shoot("after-menu.png")
    }

    private fun showThread(dirty: Boolean, onBack: () -> Unit, body: String = "") {
        val messages = listOf(
            SmsMessage(1L, 7L, "+15553330000", "RECV ALPHA", now - 600_000L, TYPE_INBOX, true),
            SmsMessage(2L, 7L, "+15553330000", "SENT ALPHA", now - 500_000L, TYPE_SENT, true),
            SmsMessage(-1L, 7L, "+15553330000", "ON THE WAY", now, TYPE_OUTBOX, true, clientKey = "p:-1"),
            SmsMessage(-2L, 7L, "+15553330000", "DID NOT SEND", now, TYPE_FAILED, true, kind = MessageKind.SMS, clientKey = "p:-2"),
        )
        rule.setContent {
            CybrTheme(ChromekitThemes.byId("red").tokens) {
                ThreadScreen(
                    label = "Dana",
                    address = "+15553330000",
                    allowContacts = false,
                    messages = messages,
                    isDefault = true,
                    error = null,
                    dirty = dirty,
                    onBack = onBack,
                    onDismissError = {},
                    onRequestDefault = {},
                    onOpen = {},
                    onLongPress = {},
                    onRetry = {},
                    loadPart = { null },
                    body = body,
                    onBody = {},
                    onSend = {},
                    onAttach = {},
                    onClear = {},
                    sendEnabled = true,
                    hasImage = false,
                    preview = null,
                )
            }
        }
        rule.waitForIdle()
    }

    private fun dockActions(tag: String): List<Pair<String, androidx.compose.ui.geometry.Rect>> {
        val root = rule.onNodeWithTag(tag).fetchSemanticsNode()
        val found = mutableListOf<Pair<String, androidx.compose.ui.geometry.Rect>>()
        fun walk(node: androidx.compose.ui.semantics.SemanticsNode) {
            val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            if (desc == "Create" || desc == "More" || desc == "Back" || desc == "Save") {
                found += desc to node.boundsInRoot
            }
            node.children.forEach { walk(it) }
        }
        walk(root)
        return found.sortedBy { it.second.left }
    }

    private fun same(pixel: Int, argb: Int): Boolean {
        fun channel(value: Int, shift: Int) = (value ushr shift) and 255
        return channel(pixel, 16) == channel(argb, 16) &&
            channel(pixel, 8) == channel(argb, 8) &&
            channel(pixel, 0) == channel(argb, 0)
    }

    private fun shoot(name: String) {
        val width = rule.activity.resources.configuration.screenWidthDp
        val file = screenshotFile("${name.removeSuffix(".png")}-$width.png")
        rule.onRoot().captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
        assertTrue(file.isFile && file.length() > 0L)
    }
}

/** Same screens at 411dp. Robolectric uses this class's qualifiers. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h760dp-mdpi")
@OptIn(ExperimentalRoborazziApi::class)
class LayoutV2Shots411 : LayoutV2Test()
