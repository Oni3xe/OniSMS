package com.oni3xe.cybrsms

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziActivity
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.oni3xe.chromekit.theme.ChromekitThemes
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.cybrsms.data.InboxTab
import com.oni3xe.cybrsms.data.MessageKind
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.TYPE_FAILED
import com.oni3xe.cybrsms.data.TYPE_INBOX
import com.oni3xe.cybrsms.data.TYPE_SENT
import com.oni3xe.cybrsms.ui.InboxContent
import com.oni3xe.cybrsms.ui.SmsScreen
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

/** Flat thread: one top bar (name, number, close), chat body, composer; no strip, breadcrumb, deck bar or nav bar. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w360dp-h780dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
open class ThreadTopBarTest {
    protected open val width = 360
    private val rule = createAndroidComposeRule<RoborazziActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterRoborazzi()).around(rule)

    private val now = 1_765_000_000_000L

    private fun messages() = listOf(
        SmsMessage(1L, 3L, "+15553330000", "See you at 7, bring the charger", now - 600_000L, TYPE_INBOX, true),
        SmsMessage(2L, 3L, "+15553330000", "On it", now - 500_000L, TYPE_SENT, true),
        SmsMessage(3L, 3L, "+15553330000", "", now - 400_000L, TYPE_SENT, true, kind = MessageKind.MMS),
        SmsMessage(-2L, 3L, "+15553330000", "No signal here", now, TYPE_FAILED, true, kind = MessageKind.SMS, clientKey = "p:-2"),
    )

    private fun thread(dirty: Boolean = false, body: String = "", onBack: () -> Unit = {}) {
        rule.setContent {
            CybrTheme(ChromekitThemes.byId("red").tokens) {
                ThreadScreen(
                    label = "Dana", address = "+15553330000", allowContacts = false, messages = messages(),
                    isDefault = true, error = null, dirty = dirty, onBack = onBack,
                    onDismissError = {}, onRequestDefault = {}, onOpen = {}, onLongPress = {}, onRetry = {},
                    loadPart = { null }, body = body, onBody = {}, onSend = {}, onAttach = {}, onClear = {},
                    sendEnabled = true, hasImage = false, preview = null,
                )
            }
        }
        rule.waitForIdle()
    }

    private fun systemBack() {
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun shoot(name: String) {
        val dir = File(System.getProperty("onisms.edgeShots") ?: "/workspace/onisms-shots/edge-r2")
        dir.mkdirs()
        val file = File(dir, "edge-r2-" + width + "-" + name)
        rule.onRoot().captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
        assertTrue(file.isFile && file.length() > 0L)
    }

    @Test fun threadHasOneHeaderWithNameNumberAndClose() {
        thread()
        rule.onAllNodesWithTag("thread-top-bar").assertCountEquals(1)
        rule.onNodeWithTag("thread-top-bar").assertExists()
        rule.onNodeWithText("DANA").assertIsDisplayed()
        rule.onNodeWithText("+15553330000").assertIsDisplayed()
        rule.onNodeWithContentDescription("Close").assertIsDisplayed()
        val top = rule.onNodeWithTag("thread-top-bar").fetchSemanticsNode().boundsInRoot
        val composer = rule.onNodeWithTag("composer").fetchSemanticsNode().boundsInRoot
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("top bar is at the top", top.top <= root.top + 2f)
        assertTrue("composer is the bottom element", composer.bottom >= root.bottom - 2f)
        shoot("thread.png")
    }

    @Test fun threadHasNoStripBreadcrumbOrDeckBar() {
        thread()
        rule.onAllNodesWithText("MESSAGES >", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("DEFAULT").assertCountEquals(0)
        for (seg in listOf("01 Chats", "02 Pinned", "03 Archive", "Active thread", "More", "Create")) {
            rule.onAllNodesWithContentDescription(seg).assertCountEquals(0)
        }
        rule.onAllNodesWithTag("panes").assertCountEquals(0)
        rule.onAllNodesWithTag("dock").assertCountEquals(0)
        rule.onNodeWithText("ATTACH", substring = true).assertIsDisplayed()
        rule.onNodeWithText("SEND", substring = true).assertIsDisplayed()
    }

    @Test fun closeButtonLeavesTheThread() {
        var left = 0
        thread(onBack = { left++ })
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitForIdle()
        assertEquals(1, left)
    }

    @Test fun closeButtonOnADirtyDraftAsksFirst() {
        var left = 0
        thread(dirty = true, body = "unsent", onBack = { left++ })
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("DISCARD CHANGES?").assertIsDisplayed()
        assertEquals(0, left)
        rule.onNodeWithText("DISCARD").performClick()
        rule.waitForIdle()
        assertEquals(1, left)
    }

    @Test fun systemBackLeavesTheThread() {
        var left = 0
        thread(onBack = { left++ })
        systemBack()
        assertEquals(1, left)
    }

    @Test fun systemBackOnADirtyDraftAsksFirst() {
        var left = 0
        thread(dirty = true, body = "unsent", onBack = { left++ })
        systemBack()
        rule.onNodeWithText("DISCARD CHANGES?").assertIsDisplayed()
        assertEquals(0, left)
    }

    /** Back from a thread opened on the Pinned pane returns to that pane, with the strip and deck bar again. */
    @Test fun closingTheThreadShowsItsPaneAgain() {
        var screen by mutableStateOf(SmsScreen.Thread)
        rule.setContent {
            CybrTheme(ChromekitThemes.byId("red").tokens) {
                if (screen == SmsScreen.Thread) {
                    ThreadScreen(
                        label = "Dana", address = "+15553330000", allowContacts = false, messages = messages(),
                        isDefault = true, error = null, dirty = false, onBack = { screen = SmsScreen.Inbox },
                        onDismissError = {}, onRequestDefault = {}, onOpen = {}, onLongPress = {}, onRetry = {},
                        loadPart = { null }, body = "", onBody = {}, onSend = {}, onAttach = {}, onClear = {},
                        sendEnabled = true, hasImage = false, preview = null,
                    )
                } else {
                    InboxContent(
                        ui = SmsUi(hasRead = true, hasSend = true, isDefault = true, tab = InboxTab.Favorites),
                        pinned = emptySet(), now = now, zone = ZoneId.of("UTC"),
                        onTab = {}, onQuery = {}, onOpen = {}, onLongPress = {}, onCreate = {}, onSettings = {},
                        onRequestPermissions = {}, onRequestDefault = {}, onRequestContacts = {}, onDismissContacts = {}, onDismissError = {},
                        settings = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Active thread").assertCountEquals(0)
        systemBack()
        assertEquals(SmsScreen.Inbox, screen)
        rule.onNodeWithContentDescription("02 Pinned").assertIsDisplayed()
        rule.onNodeWithContentDescription("Active thread").assertIsDisplayed()
        rule.onAllNodesWithTag("thread-top-bar").assertCountEquals(0)
    }
}

@Config(sdk = [33], qualifiers = "w411dp-h860dp-xhdpi")
class ThreadTopBar411 : ThreadTopBarTest() {
    override val width = 411
}
