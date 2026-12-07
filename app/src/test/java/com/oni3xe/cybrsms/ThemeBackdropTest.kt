package com.oni3xe.cybrsms

import com.oni3xe.chromekit.theme.BackgroundMode
import com.oni3xe.chromekit.theme.LauncherThemeContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ThemeBackdropTest {
    private val shared =
        "content://${LauncherThemeContract.AUTHORITY}/${LauncherThemeContract.WALLPAPER_PATH}/red"

    @Test
    fun defaultWithSharedUriDrawsAsImport() {
        assertEquals(
            BackgroundMode.IMPORT,
            LauncherThemeContract.effectiveBackground(BackgroundMode.DEFAULT, shared),
        )
    }

    @Test
    fun defaultWithoutUriStaysDefault() {
        assertEquals(
            BackgroundMode.DEFAULT,
            LauncherThemeContract.effectiveBackground(BackgroundMode.DEFAULT, null),
        )
    }

    @Test
    fun themeAndNoneAreUnchanged() {
        assertEquals(
            BackgroundMode.THEME,
            LauncherThemeContract.effectiveBackground(BackgroundMode.THEME, shared),
        )
        assertEquals(
            BackgroundMode.NONE,
            LauncherThemeContract.effectiveBackground(BackgroundMode.NONE, shared),
        )
    }

    @Test
    fun importStaysImport() {
        assertEquals(
            BackgroundMode.IMPORT,
            LauncherThemeContract.effectiveBackground(BackgroundMode.IMPORT, shared),
        )
    }

    @Test
    fun themeBackdropUsesEffectiveBackgroundAndFollowFlag() {
        val text = File("src/main/java/com/oni3xe/cybrsms/ui/Chrome.kt").readText()
        assertTrue(text.contains("LauncherThemeContract.effectiveBackground"))
        assertTrue(text.contains("followingLauncher"))
        assertTrue(text.contains("openSharedWallpaper()"))
        assertTrue(text.contains("chromekitGlassBackground"))
        assertTrue(text.contains("BackgroundMode.IMPORT"))
    }

    @Test
    fun screensDoNotFillOverTheBackdrop() {
        val root = File("src/main/java/com/oni3xe/cybrsms/ui/SmsScreens.kt").readText()
        assertFalse(root.contains("fillMaxSize().background(CybrTheme.tokens.colors.bg)"))
        assertFalse(root.contains("ChromekitCustomizationScreen"))
        assertTrue(root.contains("ThemeBackdrop(theme)"))
        assertTrue(root.contains("SmsSettingsPage"))
        val chrome = File("src/main/java/com/oni3xe/cybrsms/ui/Chrome.kt").readText()
        assertTrue(chrome.contains("fun SmsSettingsPage"))
        assertTrue(chrome.contains("ChromekitSettingsContent"))
        val customize = chrome.substring(chrome.indexOf("fun SmsSettingsPage"))
        val block = customize.substring(0, customize.indexOf("fun ThreadRule"))
        assertFalse(block.contains("background(t.colors.bg)"))
        assertFalse(block.contains("background(CybrTheme.tokens.colors.bg)"))
    }

    @Test
    fun windowFrameClipsTheBackdropOnce() {
        val root = File("src/main/java/com/oni3xe/cybrsms/ui/SmsScreens.kt").readText()
        val rootFn = root.substring(root.indexOf("fun SmsRoot"))
        val rootBody = rootFn.substring(0, rootFn.indexOf("private fun applyTransparentSystemBars"))
        assertTrue(rootBody.contains("HudWindow("))
        assertTrue(rootBody.contains("backdrop = { ThemeBackdrop(theme) }"))
        assertTrue(rootBody.contains("safeDrawingPadding()"))
        assertFalse(rootBody.contains("AppInsets"))
        assertFalse(root.contains("hudScreenFrame()"))
        val chrome = File("src/main/java/com/oni3xe/cybrsms/ui/Chrome.kt").readText()
        assertFalse(chrome.contains("hudScreenFrame()"))
        assertFalse(chrome.contains("fun AppInsets"))
    }

    @Test
    fun systemBarsStayTransparentAndDarkIconsOff() {
        val root = File("src/main/java/com/oni3xe/cybrsms/ui/SmsScreens.kt").readText()
        assertTrue(root.contains("SideEffect"))
        assertTrue(root.contains("isAppearanceLightStatusBars = false"))
        assertTrue(root.contains("isAppearanceLightNavigationBars = false"))
        assertTrue(root.contains("isNavigationBarContrastEnforced = false"))
        assertTrue(root.contains("isStatusBarContrastEnforced = false"))
        val themes = File("src/main/res/values/themes.xml").readText()
        assertTrue(themes.contains("@android:color/transparent"))
        assertFalse(themes.contains("android:statusBarColor\">@color/cybr_bg"))
        assertFalse(themes.contains("android:navigationBarColor\">@color/cybr_bg"))
    }
}
