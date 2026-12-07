package com.oni3xe.cybrsms.ui

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalResources
import com.oni3xe.chromekit.theme.ChromekitThemeInfo
import com.oni3xe.cybrsms.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The ChromeKit default wallpapers, bundled from OniLauncher (res/drawable-nodpi/wp_<codename>_<glow|tower>.webp,
 * same files and names). With a local theme the active theme's own wallpaper is the background,
 * picked by the launcher's rule: "tower" with glass on, "glow" otherwise. No picker.
 */
object Wallpapers {
    /** Wallpaper id -> drawable, in theme-picker order. */
    val all: Map<String, Int> = linkedMapOf(
        "katana_glow" to R.drawable.wp_katana_glow,
        "katana_tower" to R.drawable.wp_katana_tower,
        "phantom_glow" to R.drawable.wp_phantom_glow,
        "phantom_tower" to R.drawable.wp_phantom_tower,
        "ember_glow" to R.drawable.wp_ember_glow,
        "ember_tower" to R.drawable.wp_ember_tower,
        "icebreaker_glow" to R.drawable.wp_icebreaker_glow,
        "icebreaker_tower" to R.drawable.wp_icebreaker_tower,
        "sakura_glow" to R.drawable.wp_sakura_glow,
        "sakura_tower" to R.drawable.wp_sakura_tower,
        "matrix_glow" to R.drawable.wp_matrix_glow,
        "matrix_tower" to R.drawable.wp_matrix_tower,
        "neon_glow" to R.drawable.wp_neon_glow,
        "neon_tower" to R.drawable.wp_neon_tower,
        "sodium_glow" to R.drawable.wp_sodium_glow,
        "sodium_tower" to R.drawable.wp_sodium_tower,
        "ghost_glow" to R.drawable.wp_ghost_glow,
        "ghost_tower" to R.drawable.wp_ghost_tower,
        "nomad_glow" to R.drawable.wp_nomad_glow,
        "nomad_tower" to R.drawable.wp_nomad_tower,
        "chopper_glow" to R.drawable.wp_chopper_glow,
        "chopper_tower" to R.drawable.wp_chopper_tower,
    )

    /** Launcher codename of a kit theme (its label, lowercased, e.g. red -> katana); unknown themes use katana like the launcher. */
    fun codename(theme: ChromekitThemeInfo): String = codename(theme.label)

    fun codename(label: String): String = label.lowercase().takeIf { "${it}_glow" in all } ?: "katana"

    /** The wallpaper id of [theme]: its "tower" with glass, its "glow" otherwise. */
    fun forTheme(theme: ChromekitThemeInfo, glass: Boolean): String = id(codename(theme), glass)

    fun id(codename: String, glass: Boolean): String = codename + if (glass) "_tower" else "_glow"

    fun decode(res: Resources, @DrawableRes id: Int, sample: Int): ImageBitmap? =
        BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}

/** Decodes a bundled wallpaper off the main thread ([sample] 1 = full size, larger for thumbnails). */
@Composable
fun rememberWallpaper(id: String?, sample: Int = 1): State<ImageBitmap?> {
    val res = LocalResources.current
    return produceState<ImageBitmap?>(null, id, sample) {
        val drawable = id?.let { Wallpapers.all[it] }
        value = if (drawable == null) null else withContext(Dispatchers.IO) { runCatching { Wallpapers.decode(res, drawable, sample) }.getOrNull() }
    }
}
