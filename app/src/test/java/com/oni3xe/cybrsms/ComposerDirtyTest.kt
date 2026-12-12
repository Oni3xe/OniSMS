package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.ui.SmsScreen
import com.oni3xe.cybrsms.ui.SmsUi
import com.oni3xe.cybrsms.ui.composerDirty
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerDirtyTest {
    @Test fun searchTextIsNotAnEdit() {
        val ui = SmsUi(screen = SmsScreen.Inbox, query = "dana", draftBody = "")
        assertFalse(composerDirty(ui, hasImage = false))
    }

    @Test fun threadDraftAndAttachmentAreEdits() {
        assertFalse(composerDirty(SmsUi(screen = SmsScreen.Thread), false))
        assertTrue(composerDirty(SmsUi(screen = SmsScreen.Thread, draftBody = "hi"), false))
        assertTrue(composerDirty(SmsUi(screen = SmsScreen.Thread), true))
    }

    @Test fun composeDiffersFromWhatItLoaded() {
        val loaded = SmsUi(
            screen = SmsScreen.Compose,
            draftAddress = "+1555",
            draftBaselineAddress = "+1555",
            draftBody = "hello",
            draftBaselineBody = "hello",
        )
        assertFalse(composerDirty(loaded, false))
        assertTrue(composerDirty(loaded.copy(draftBody = "hello!"), false))
        assertTrue(composerDirty(loaded.copy(draftAddress = "+1666"), false))
        assertTrue(composerDirty(loaded, true))
    }

    @Test fun screensUseTheLayoutStandard() {
        val screens = File("src/main/java/com/oni3xe/cybrsms/ui/SmsScreens.kt").readText()
        assertFalse(screens.contains("HudNavTabs("))
        assertTrue(screens.contains("HudMenuSheet(") && screens.contains("HudConfirmSheet("))
        assertTrue(screens.contains("HudPaneScaffold("))
        assertTrue(screens.contains("scrollbar = true"))
        assertTrue(screens.contains("leading = {"))
        assertFalse(screens.contains("NO FURTHER ACTIONS"))
        assertFalse(screens.contains("MoreSheet"))
        assertTrue(screens.contains("HudList("))
        assertTrue(screens.contains("HudListRow("))
        assertTrue(screens.contains("HudForm("))
        assertTrue(screens.contains("HudFormRow("))
        assertTrue(screens.contains("HudChamferButton("))
        assertTrue(screens.contains("rememberHudBackGuard("))
        assertFalse(screens.contains("\"Cancel\""))
        assertFalse(screens.contains("HudBottomBar"))
        assertFalse(screens.contains("BigAction"))
        val chrome = File("src/main/java/com/oni3xe/cybrsms/ui/Chrome.kt").readText()
        assertTrue(chrome.contains("minLines = 1"))
        assertTrue(chrome.contains("maxLines = 4"))
        assertTrue(chrome.contains("ChromekitSettingsContent"))
        assertFalse(chrome.contains("fun SmsOptionsScreen"))
    }
}
