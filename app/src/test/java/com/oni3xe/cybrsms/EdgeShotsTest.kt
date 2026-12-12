package com.oni3xe.cybrsms

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziActivity
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.oni3xe.chromekit.HudWindow
import com.oni3xe.chromekit.theme.ChromekitTheme
import com.oni3xe.chromekit.theme.ChromekitThemes
import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.ConversationMeta
import com.oni3xe.cybrsms.data.InboxTab
import com.oni3xe.cybrsms.data.MessageKind
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.TYPE_FAILED
import com.oni3xe.cybrsms.data.TYPE_INBOX
import com.oni3xe.cybrsms.data.TYPE_SENT
import com.oni3xe.cybrsms.ui.ComposeBar
import com.oni3xe.cybrsms.ui.ExitConfirm
import com.oni3xe.cybrsms.ui.InboxContent
import com.oni3xe.cybrsms.ui.SmsSettingsPage
import com.oni3xe.cybrsms.ui.SmsUi
import com.oni3xe.cybrsms.ui.ThreadTranscript
import com.oni3xe.cybrsms.ui.Wallpapers
import com.oni3xe.cybrsms.ui.rememberSmsTheme
import com.oni3xe.cybrsms.ui.rememberWallpaper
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

/** Edge navigation renders at 360dp (this class) and 411dp (subclass): panes, deck bar, thread, settings, exit confirm. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w360dp-h780dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
open class EdgeShotsTest {
    protected open val width = 360
    private val rule = createAndroidComposeRule<RoborazziActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterRoborazzi()).around(rule)

    private val now = 1_765_000_000_000L
    private val zone = ZoneId.of("UTC")

    private fun rows() = listOf(
        Conversation(1L, "+15551110000", "Hi", now - 20_000L, unreadCount = 0, messageCount = 1),
        Conversation(2L, "+15552220000", "Running ten minutes late, save me a seat near the front", now - 60_000L, unreadCount = 2, messageCount = 4),
        Conversation(3L, "+15553330000", "See you at 7, bring the charger", now - 3_600_000L, unreadCount = 0, messageCount = 9),
        Conversation(4L, "+15554440000", "Your code is 482913", now - 86_400_000L, unreadCount = 0, messageCount = 3),
    )

    private val meta = mapOf(3L to ConversationMeta(pinned = true), 4L to ConversationMeta(archived = true))

    private fun ui(tab: InboxTab = InboxTab.All, settings: Boolean = false, visible: List<Conversation>? = null) = SmsUi(
        hasRead = true, hasSend = true, isDefault = true, tab = tab, settingsOpen = settings,
        conversations = rows(), meta = meta, names = mapOf("+15553330000" to "Dana"), lastThreadId = 3L,
        visible = visible ?: when (tab) {
            InboxTab.All -> rows().filter { it.threadId != 4L }
            InboxTab.Favorites -> rows().filter { it.threadId == 3L }
            InboxTab.Archive -> rows().filter { it.threadId == 4L }
        },
    )

    private fun out(name: String): File {
        val dir = File(System.getProperty("onisms.edgeShots") ?: "/workspace/onisms-shots/edge")
        dir.mkdirs()
        return File(dir, "edge-" + width + "-" + name)
    }

    private fun shoot(name: String) {
        val file = out(name)
        rule.onRoot().captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
        assertTrue(file.isFile && file.length() > 0L)
    }

    @androidx.compose.runtime.Composable
    private fun Window(content: @androidx.compose.runtime.Composable () -> Unit) {
        val state = rememberSmsTheme()
        ChromekitTheme(state) {
            val theme = ChromekitThemes.byId("red")
            val wp by rememberWallpaper(Wallpapers.forTheme(theme, false))
            HudWindow(
                modifier = Modifier.padding(8.dp),
                backdrop = {
                    val image = wp
                    if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(Modifier.fillMaxSize().background(theme.tokens.colors.bg))
                },
            ) { content() }
        }
    }

    private fun inbox(state: SmsUi, onTab: (InboxTab) -> Unit = {}, onOpen: (Conversation) -> Unit = {}, onCreate: () -> Unit = {}) {
        rule.setContent {
            val theme = rememberSmsTheme()
            Window {
                InboxContent(
                    ui = state, pinned = setOf(3L), now = now, zone = zone,
                    onTab = onTab, onQuery = {}, onOpen = onOpen, onLongPress = {}, onCreate = onCreate, onSettings = {},
                    onRequestPermissions = {}, onRequestDefault = {}, onRequestContacts = {}, onDismissContacts = {}, onDismissError = {},
                    settings = { SmsSettingsPage(theme, Modifier.fillMaxSize(), alertsOn = false) },
                )
            }
        }
        rule.waitForIdle()
    }

    @Test fun chatsPaneWithDeckBar() {
        var opened = 0L
        inbox(ui(), onOpen = { opened = it.threadId })
        rule.onNodeWithContentDescription("Active thread").assertExists()
        rule.onAllNodesWithText("Dana").assertCountEquals(2) // list row + deck bar
        shoot("01-chats.png")
        rule.onNodeWithContentDescription("Active thread").performClick()
        assertEquals("deck bar opens the active thread", 3L, opened)
    }

    @Test fun pinnedPane() {
        inbox(ui(InboxTab.Favorites))
        shoot("02-pinned.png")
    }

    @Test fun archivePane() {
        inbox(ui(InboxTab.Archive))
        shoot("03-archive.png")
    }

    @Test fun settingsSubTab() {
        inbox(ui(settings = true))
        rule.onNodeWithText("ALERTS").assertExists()
        shoot("04-settings.png")
    }

    @Test fun emptyInboxDeckIsCompose() {
        var created = 0
        inbox(SmsUi(hasRead = true, hasSend = true, isDefault = true), onCreate = { created++ })
        rule.onNodeWithText("New message").assertExists()
        shoot("05-deck-compose.png")
        rule.onNodeWithContentDescription("Active thread").performClick()
        assertEquals(1, created)
    }

    @Test fun stripTapSelectsAPane() {
        var picked: InboxTab? = null
        inbox(ui(), onTab = { picked = it })
        rule.onNodeWithContentDescription("03 Archive").performClick()
        assertEquals(InboxTab.Archive, picked)
    }

    @Test fun thread() {
        val messages = listOf(
            SmsMessage(1L, 3L, "+15553330000", "See you at 7, bring the charger", now - 600_000L, TYPE_INBOX, true),
            SmsMessage(2L, 3L, "+15553330000", "On it", now - 500_000L, TYPE_SENT, true),
            SmsMessage(3L, 3L, "+15553330000", "", now - 400_000L, TYPE_SENT, true, kind = MessageKind.MMS),
            SmsMessage(-2L, 3L, "+15553330000", "No signal here", now, TYPE_FAILED, true, kind = MessageKind.SMS, clientKey = "p:-2"),
        )
        rule.setContent {
            Window {
                ThreadTranscript(
                    label = "Dana", address = "+15553330000", allowContacts = false, messages = messages,
                    isDefault = true, error = null, onDismissError = {}, onRequestDefault = {},
                    onOpen = {}, onLongPress = {}, onRetry = {}, loadPart = { null },
                    bottom = { ComposeBar("", {}, {}, {}, {}, enabled = true, hasImage = false, preview = null) },
                )
            }
        }
        rule.waitForIdle()
        shoot("06-thread.png")
    }

    @Test fun exitConfirmStayAndExit() {
        var stay by mutableStateOf(0)
        var exit = 0
        rule.setContent {
            Window {
                Box(Modifier.fillMaxSize()) {
                    ExitConfirm(onStay = { stay++ }, onExit = { exit++ })
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("exit-confirm").assertExists()
        shoot("07-exit-confirm.png")
        rule.onNodeWithContentDescription("Stay").performClick()
        rule.onNodeWithContentDescription("Exit").performClick()
        assertEquals(1, stay)
        assertEquals(1, exit)
    }
}

@Config(sdk = [33], qualifiers = "w411dp-h860dp-xhdpi")
class EdgeShots411 : EdgeShotsTest() {
    override val width = 411
}
