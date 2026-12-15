package com.oni3xe.cybrsms

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
import com.oni3xe.cybrsms.data.InboxTab
import com.oni3xe.cybrsms.data.MessageKind
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.TYPE_FAILED
import com.oni3xe.cybrsms.data.TYPE_INBOX
import com.oni3xe.cybrsms.data.TYPE_SENT
import com.oni3xe.cybrsms.ui.*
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

private const val DIR = "/workspace/onisms-shots/r3/after"

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w360dp-h780dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
/** Round-3 detail pass: list, search, settings, composer states, every menu and dialog, at 360 and 411dp. */
open class R3Shots {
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
        Conversation(5L, "+15555550000", "Thanks!", now - 3 * 86_400_000L, unreadCount = 0, messageCount = 2),
    )
    private val names = mapOf("+15553330000" to "Dana Reyes", "+15555550000" to "Mom")
    private fun ui(query: String = "", settings: Boolean = false) = SmsUi(
        hasRead = true, hasSend = true, isDefault = false, tab = InboxTab.All, query = query, settingsOpen = settings,
        conversations = rows(), names = names, lastThreadId = 3L,
        visible = if (query.isBlank()) rows() else rows().filter { it.snippet.contains(query, true) },
    )
    private fun messages() = listOf(
        SmsMessage(1L, 3L, "+15553330000", "See you at 7, bring the charger", now - 600_000L, TYPE_INBOX, true),
        SmsMessage(2L, 3L, "+15553330000", "On it", now - 500_000L, TYPE_SENT, true),
        SmsMessage(-2L, 3L, "+15553330000", "No signal here", now, TYPE_FAILED, true, kind = MessageKind.SMS, clientKey = "p:-2"),
    )
    private fun out(name: String): File {
        val dir = File(DIR); dir.mkdirs(); return File(dir, "r3-" + width + "-" + name)
    }
    private fun shoot(name: String) {
        val f = out(name)
        rule.onRoot().captureRoboImage(f, RoborazziOptions(taskType = RoborazziTaskType.Record))
        assertTrue(f.isFile)
    }
    @androidx.compose.runtime.Composable
    private fun Window(content: @androidx.compose.runtime.Composable () -> Unit) {
        val state = rememberSmsTheme()
        ChromekitTheme(state) {
            val theme = ChromekitThemes.byId("red")
            val wp by rememberWallpaper(Wallpapers.forTheme(theme, false))
            HudWindow(modifier = Modifier.padding(8.dp), backdrop = {
                val image = wp
                if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize().background(theme.tokens.colors.bg))
            }) { content() }
        }
    }

    private fun inbox(state: SmsUi) {
        rule.setContent {
            val theme = rememberSmsTheme()
            Window {
                InboxContent(ui = state, pinned = setOf(3L), now = now, zone = zone,
                    onTab = {}, onQuery = {}, onOpen = {}, onLongPress = {}, onCreate = {}, onSettings = {},
                    onRequestPermissions = {}, onRequestDefault = {}, onRequestContacts = {}, onDismissContacts = {}, onDismissError = {},
                    settings = { SmsSettingsPage(theme, Modifier.fillMaxSize(), alertsOn = true) })
            }
        }
        rule.waitForIdle()
    }
    private fun thread(body: String, dirty: Boolean = false, image: Boolean = false) {
        rule.setContent {
            Window {
                ThreadScreen(label = "Dana Reyes", address = "+15553330000", allowContacts = false, messages = messages(),
                    isDefault = true, error = null, dirty = dirty, onBack = {}, onDismissError = {}, onRequestDefault = {},
                    onOpen = {}, onLongPress = {}, onRetry = {}, loadPart = { null }, body = body, onBody = {}, onSend = {},
                    onAttach = {}, onClear = {}, sendEnabled = true, hasImage = image, preview = null)
            }
        }
        rule.waitForIdle()
    }
    private fun sheet(content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { Window { Box(Modifier.fillMaxSize()) { content() } } }
        rule.waitForIdle()
    }
    @Test fun list() { inbox(ui()); shoot("01-list.png") }
    @Test fun search() {
        inbox(ui(query = "charger"))
        rule.onNodeWithContentDescription("Search").performClick()
        rule.waitForIdle(); shoot("02-search.png")
    }
    @Test fun settings() { inbox(ui(settings = true)); shoot("03-settings.png") }
    @Test fun composerEmpty() { thread(""); shoot("04-composer-empty.png") }
    @Test fun composerText() { thread("Leaving now, see you at seven at the usual place"); shoot("05-composer-text.png") }
    @Test fun more() { inbox(ui()); rule.onNodeWithContentDescription("More").performClick(); rule.waitForIdle(); shoot("06-menu-more.png") }
    @Test fun discard() {
        thread("unsent", dirty = true)
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithText("DISCARD CHANGES?").assertExists()
        shoot("07-dialog-discard.png")
    }
    @Test fun exit() { sheet { ExitConfirm({}, {}) }; rule.onNodeWithTag("exit-confirm").assertExists(); shoot("08-dialog-exit.png") }
    @Test fun conversationMenu() {
        sheet {
            HudMenuSheet("DANA REYES", subtitle = "THREAD", onDismiss = {}, items = listOf(
                SheetItem("Unpin", com.oni3xe.chromekit.HudIcons.Unpin, {}),
                SheetItem("Archive", com.oni3xe.chromekit.HudIcons.Archive, {}),
                SheetItem("Delete", com.oni3xe.chromekit.HudIcons.Delete, {}, danger = true),
            ))
        }
        shoot("09-menu-conversation.png")
    }
    @Test fun messageMenu() {
        sheet {
            HudMenuSheet("MESSAGE", subtitle = "+15553330000", onDismiss = {}, items = listOf(
                SheetItem("Copy", com.oni3xe.chromekit.HudIcons.Copy, {}),
                SheetItem("Delete", com.oni3xe.chromekit.HudIcons.Delete, {}, danger = true),
            ))
        }
        shoot("10-menu-message.png")
    }
    @Test fun deleteConfirm() {
        sheet {
            HudConfirmSheet("DELETE THREAD?", "Remove Dana Reyes from this device. This cannot be undone.", confirm = "Delete", dismiss = "Keep",
                onConfirm = {}, onDismiss = {}, icon = com.oni3xe.chromekit.HudIcons.Delete)
        }
        shoot("11-dialog-delete.png")
    }
    @Test fun composerLong() { thread("Ünïcødé ✓ ".repeat(9)); shoot("12-composer-ucs2-2sms.png") }
    @Test fun composerImage() { thread("Look at this", image = true); shoot("13-composer-attachment.png") }
    @Test fun composerDisabled() {
        rule.setContent { Window { Box(Modifier.fillMaxSize().padding(16.dp)) { ComposeBar("", {}, {}, {}, {}, enabled = false, hasImage = false, preview = null) } } }
        rule.waitForIdle(); shoot("14-composer-disabled.png")
    }
    @Test fun newMessage() {
        rule.setContent {
            Window {
                NewMessageContent(ui = ui().copy(draftAddress = "+1555", draftBody = "Hey"), hasImage = false, preview = null, dirty = true,
                    onAddress = {}, onBody = {}, onSend = {}, onAttach = {}, onClear = {}, onBack = {}, onDismissError = {}, onRequestDefault = {})
            }
        }
        rule.waitForIdle(); shoot("16-new-message.png")
    }
    @Test fun emptyThreads() { inbox(ui().copy(conversations = emptyList(), visible = emptyList(), loaded = true)); shoot("15-empty.png") }
}

@Config(sdk = [33], qualifiers = "w411dp-h860dp-xhdpi")
class R3Shots411 : R3Shots() { override val width = 411 }
