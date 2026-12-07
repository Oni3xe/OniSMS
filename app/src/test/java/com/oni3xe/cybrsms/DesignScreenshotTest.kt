package com.oni3xe.cybrsms

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziActivity
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.oni3xe.chromekit.HudWindow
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
import com.oni3xe.cybrsms.ui.ComposeBar
import com.oni3xe.cybrsms.ui.InboxContent
import com.oni3xe.cybrsms.ui.SmsSettingsPage
import com.oni3xe.cybrsms.ui.SmsUi
import com.oni3xe.cybrsms.ui.ThreadTranscript
import com.oni3xe.cybrsms.ui.Wallpapers
import com.oni3xe.cybrsms.ui.rememberWallpaper
import java.io.File
import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Whole-window renders: per-theme wallpaper, header, tabs, flat list, big action, thread. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w400dp-h800dp-mdpi")
@OptIn(ExperimentalRoborazziApi::class)
class DesignScreenshotTest {
    private val rule = createAndroidComposeRule<RoborazziActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterRoborazzi()).around(rule)

    private val now = System.currentTimeMillis()

    private fun conversations() = listOf(
        Conversation(1L, "+15551110000", "Hi", now - 20_000L, unreadCount = 0, messageCount = 1),
        Conversation(2L, "+15552220000", "This preview is much longer than one row and must stay on a single line with an ellipsis", now - 60_000L, unreadCount = 2, messageCount = 4),
        Conversation(3L, "+15553330000", "See you at 7, bring the charger", now - 3_600_000L, unreadCount = 0, messageCount = 9),
        Conversation(4L, "+15554440000", "Your code is 482913", now - 86_400_000L, unreadCount = 12, messageCount = 3),
        Conversation(5L, "+15555550000", "Thanks!", now - 3 * 86_400_000L, unreadCount = 0, messageCount = 2),
        Conversation(6L, "+15556660000", "lol ok", now - 9 * 86_400_000L, unreadCount = 0, messageCount = 5),
    )

    private fun names() = mapOf("+15553330000" to "Dana", "+15555550000" to "Mom")

    private fun inbox(themeId: String, glass: Boolean, name: String, hasRead: Boolean = true, isDefault: Boolean = true) {
        val theme = ChromekitThemes.byId(themeId)
        val ui = SmsUi(
            hasRead = hasRead, hasSend = true, isDefault = isDefault, tab = InboxTab.All,
            conversations = conversations(), visible = if (hasRead) conversations() else emptyList(), names = names(),
        )
        rule.setContent {
            CybrTheme(theme.tokens(glass)) {
                Window(theme.id, glass) {
                    InboxContent(
                        ui = ui, pinned = setOf(1L), now = now, zone = ZoneId.of("UTC"),
                        onTab = {}, onQuery = {}, onOpen = {}, onLongPress = {}, onCreate = {},
                        onSettings = {},
                        onRequestPermissions = {}, onRequestDefault = {}, onRequestContacts = {},
                        onDismissContacts = {}, onDismissError = {},
                        settings = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        if (hasRead) rule.onNodeWithText("Hi").assertIsDisplayed()
        shoot(name)
    }

    @androidx.compose.runtime.Composable
    private fun Window(themeId: String, glass: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
        val theme = ChromekitThemes.byId(themeId)
        val wp by rememberWallpaper(Wallpapers.forTheme(theme, glass))
        HudWindow(
            modifier = Modifier.padding(8.dp),
            backdrop = {
                val image = wp
                if (image != null) {
                    Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize().background(theme.tokens.colors.bg))
                }
            },
        ) { content() }
    }

    @Test fun inboxKatana() = inbox("red", glass = false, name = "inbox-katana.png")

    @Test fun inboxIcebreakerGlass() = inbox("blue", glass = true, name = "inbox-icebreaker-glass.png")

    @Test fun inboxLocked() = inbox("red", glass = false, name = "inbox-locked.png", hasRead = false, isDefault = false)

    @Test fun threadSakura() {
        val theme = ChromekitThemes.byId("pink")
        val messages = listOf(
            SmsMessage(1L, 7L, "+15553330000", "RECV ALPHA", now - 600_000L, TYPE_INBOX, true),
            SmsMessage(2L, 7L, "+15553330000", "SENT ALPHA", now - 500_000L, TYPE_SENT, true),
            SmsMessage(3L, 7L, "+15553330000", "RECV BETA", now - 400_000L, TYPE_INBOX, true),
            SmsMessage(-1L, 7L, "+15553330000", "ON THE WAY", now, TYPE_OUTBOX, true, clientKey = "p:-1"),
            SmsMessage(-2L, 7L, "+15553330000", "DID NOT SEND", now, TYPE_FAILED, true, kind = MessageKind.SMS, clientKey = "p:-2"),
        )
        rule.setContent {
            CybrTheme(theme.tokens) {
                Window(theme.id, false) {
                    ThreadTranscript(
                        label = "Dana", address = "+15553330000", allowContacts = false, messages = messages,
                        isDefault = true, error = null, onDismissError = {}, onRequestDefault = {},
                        onOpen = {}, onLongPress = {}, onRetry = {}, loadPart = { null },
                        bottom = {
                            ComposeBar("", {}, {}, {}, {}, enabled = true, hasImage = false, preview = null)
                        },
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("RECV ALPHA").assertIsDisplayed()
        shoot("thread-sakura.png")
    }

    @Test fun settingsTab() {
        val theme = ChromekitThemes.byId("red")
        val ui = SmsUi(hasRead = true, hasSend = true, isDefault = true, settingsOpen = true)
        rule.setContent {
            val state = com.oni3xe.cybrsms.ui.rememberSmsTheme()
            com.oni3xe.chromekit.theme.ChromekitTheme(state) {
                Window(theme.id, false) {
                    InboxContent(
                        ui = ui, pinned = emptySet(), now = now, zone = ZoneId.of("UTC"),
                        onTab = {}, onQuery = {}, onOpen = {}, onLongPress = {}, onCreate = {},
                        onSettings = {},
                        onRequestPermissions = {}, onRequestDefault = {}, onRequestContacts = {},
                        onDismissContacts = {}, onDismissError = {},
                        settings = { SmsSettingsPage(state, Modifier.fillMaxSize()) },
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("SETTINGS").assertIsDisplayed()
        rule.onNodeWithText("THEME").assertIsDisplayed()
        shoot("settings.png")
    }

    private fun shoot(name: String) {
        val file = designShot(name)
        rule.onRoot().captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
        assertTrue(file.isFile && file.length() > 0L)
    }
}

private fun designShot(name: String): File = screenshotFile("design-$name")
