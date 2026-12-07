package com.oni3xe.cybrsms

import com.oni3xe.chromekit.theme.ChromekitThemes
import com.oni3xe.cybrsms.ui.Wallpapers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpapersTest {
    @Test fun everyKitThemeHasItsOwnWallpaperPair() {
        assertEquals(22, Wallpapers.all.size)
        val codes = ChromekitThemes.all.map { Wallpapers.codename(it) }
        assertEquals("every theme maps to a distinct wallpaper", codes.size, codes.toSet().size)
        ChromekitThemes.all.forEach { t ->
            assertTrue(t.id, Wallpapers.forTheme(t, glass = false) in Wallpapers.all)
            assertTrue(t.id, Wallpapers.forTheme(t, glass = true) in Wallpapers.all)
        }
    }

    @Test fun launcherRuleTowerWithGlassGlowWithout() {
        val red = ChromekitThemes.byId("red")
        assertEquals("katana_glow", Wallpapers.forTheme(red, glass = false))
        assertEquals("katana_tower", Wallpapers.forTheme(red, glass = true))
        assertEquals("chopper_glow", Wallpapers.forTheme(ChromekitThemes.byId("noir"), glass = false))
        assertEquals("katana", Wallpapers.codename("UNKNOWN"))
    }
}
