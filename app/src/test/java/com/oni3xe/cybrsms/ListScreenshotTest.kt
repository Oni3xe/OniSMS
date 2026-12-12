package com.oni3xe.cybrsms

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziActivity
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.oni3xe.chromekit.theme.ChromekitThemes
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.MessageKind
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.TYPE_FAILED
import com.oni3xe.cybrsms.data.TYPE_INBOX
import com.oni3xe.cybrsms.data.TYPE_OUTBOX
import com.oni3xe.cybrsms.ui.ConversationList
import com.oni3xe.cybrsms.ui.ThreadTranscript
import com.oni3xe.cybrsms.ui.bubbleStatus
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
import androidx.test.ext.junit.runners.AndroidJUnit4

/** KATANA conversation list (one-line rows, frame dividers) and a thread with sending and failed bubbles. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w400dp-h800dp-mdpi")
@OptIn(ExperimentalRoborazziApi::class)
class ListScreenshotTest {
    private val rule = createAndroidComposeRule<RoborazziActivity>()

    @get:Rule
    val rules: TestRule = RuleChain
        .outerRule(RegisterRoborazzi())
        .around(rule)

    @Test
    fun katanaConversationListIsFlatAndEven() {
        val theme = ChromekitThemes.byId("red")
        assertEquals("KATANA", theme.label)
        val now = System.currentTimeMillis()
        val short = Conversation(1L, "+15551110000", "Hi", now, unreadCount = 0, messageCount = 1)
        val long = Conversation(
            2L,
            "+15552220000",
            "This preview is much longer than one row and must stay on a single line with an ellipsis",
            now - 60_000L,
            unreadCount = 2,
            messageCount = 4,
        )
        rule.setContent {
            CybrTheme(theme.tokens) {
                Box(Modifier.fillMaxSize().background(theme.tokens.colors.bg)) {
                    ConversationList(
                        rows = listOf(short, long),
                        names = emptyMap(),
                        pinned = setOf(1L),
                        allowContacts = false,
                        now = now,
                        zone = ZoneId.of("UTC"),
                        onOpen = { _ -> },
                        onLongPress = { _ -> },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Hi").assertIsDisplayed()
        rule.onNodeWithContentDescription("Pinned").assertIsDisplayed()
        val shortHeight = rule.onNodeWithTag("conversation-1").fetchSemanticsNode().boundsInRoot.height
        val longHeight = rule.onNodeWithTag("conversation-2").fetchSemanticsNode().boundsInRoot.height
        assertEquals(shortHeight, longHeight)
        val file = screenshotFile("inbox-katana.png")
        rule.onRoot().captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
        assertTrue(file.isFile && file.length() > 0L)
    }

    @Test
    fun threadShowsSendingAndFailed() {
        val theme = ChromekitThemes.byId("red")
        val now = System.currentTimeMillis()
        val messages = listOf(
            SmsMessage(1L, 7L, "+15551230000", "HELLO", now - 5_000L, TYPE_INBOX, true),
            SmsMessage(
                id = -1L,
                threadId = 7L,
                address = "+15551230000",
                body = "ON THE WAY",
                date = now,
                type = TYPE_OUTBOX,
                read = true,
                clientKey = "p:-1",
            ),
            SmsMessage(
                id = -2L,
                threadId = 7L,
                address = "+15551230000",
                body = "DID NOT SEND",
                date = now,
                type = TYPE_FAILED,
                read = true,
                kind = MessageKind.SMS,
                clientKey = "p:-2",
            ),
        )
        assertEquals("SENDING", bubbleStatus(TYPE_OUTBOX, "NOW"))
        assertEquals("!! FAILED", bubbleStatus(TYPE_FAILED, "NOW"))
        rule.setContent {
            CybrTheme(theme.tokens) {
                Box(Modifier.fillMaxSize().background(theme.tokens.colors.bg)) {
                    ThreadTranscript(
                        label = "Case",
                        address = "+15551230000",
                        allowContacts = false,
                        messages = messages,
                        isDefault = true,
                        error = null,
                        onDismissError = {},
                        onRequestDefault = {},
                        onOpen = { _ -> },
                        onLongPress = { _ -> },
                        onRetry = { _ -> },
                        loadPart = { null },
                        bottom = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("SENDING").assertIsDisplayed()
        rule.onNodeWithText("!! FAILED").assertIsDisplayed()
        rule.onNodeWithText("ON THE WAY").assertIsDisplayed()
        rule.onNodeWithText("DID NOT SEND").assertIsDisplayed()
        val file = screenshotFile("thread-send-status.png")
        rule.onRoot().captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
        assertTrue(file.isFile && file.length() > 0L)
    }
}

