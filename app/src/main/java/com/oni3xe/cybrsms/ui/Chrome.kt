package com.oni3xe.cybrsms.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.oni3xe.chromekit.HudWindowButton
import com.oni3xe.chromekit.HudRule
import com.oni3xe.chromekit.theme.BackgroundMode
import com.oni3xe.chromekit.theme.ButtonSize
import com.oni3xe.chromekit.theme.ChromekitSection
import com.oni3xe.chromekit.theme.ChromekitSettingsContent
import com.oni3xe.chromekit.theme.LocalButtonSize
import com.oni3xe.chromekit.theme.ChromekitThemeState
import com.oni3xe.chromekit.theme.CybrTheme
import com.oni3xe.chromekit.theme.LauncherThemeContract
import com.oni3xe.chromekit.theme.chromekitGlassBackground
import com.oni3xe.cybrsms.BuildConfig
import com.oni3xe.cybrsms.chromekit.Tokens as AppTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val WALLPAPER_MAX_BYTES = 8 * 1024 * 1024

/**
 * Glass backdrop, same wiring as OpSync and Notes: follow the launcher, resolve DEFAULT with a
 * shared wallpaper URI through [LauncherThemeContract.effectiveBackground], and open the image
 * with [ChromekitThemeState.openSharedWallpaper]. Glass blur uses [chromekitGlassBackground].
 * A local theme (not following) shows its own bundled wallpaper, see [Wallpapers].
 */
@Composable
fun ThemeBackdrop(state: ChromekitThemeState) {
    val tokens = CybrTheme.tokens
    val following = state.followingLauncher
    val mode = LauncherThemeContract.effectiveBackground(state.background, state.wallpaperUri)
    val wallpaper = produceState<ImageBitmap?>(null, following, mode, state.wallpaperUri) {
        value = null
        if (following && mode == BackgroundMode.IMPORT) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    state.openSharedWallpaper()?.use { stream ->
                        val bytes = com.oni3xe.cybrsms.data.readCapped(stream, WALLPAPER_MAX_BYTES) ?: return@use null
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }
    // Local theme: the theme's own bundled default wallpaper (launcher rule: "tower" with glass, else "glow").
    val bundled = rememberWallpaper(if (following) null else Wallpapers.forTheme(state.active, state.glass))
    val fill = if (mode == BackgroundMode.NONE) Color(AppTokens.Color.BG) else tokens.colors.bg
    val layer = Modifier.fillMaxSize().chromekitGlassBackground(tokens)
    val image = wallpaper.value ?: bundled.value
    // The bitmap decodes off the main thread; fade it in over the theme fill instead of popping.
    Crossfade(targetState = image, animationSpec = tween(220), label = "wallpaper") { shown ->
        if (shown != null) {
            Image(shown, contentDescription = null, modifier = layer, contentScale = ContentScale.Crop)
        } else {
            Box(layer.background(fill))
        }
    }
}

/**
 * Settings tab body. Theme (launcher sync, picker, glass, shadow) comes from the kit, then button
 * style and about. No header and no Back: the Settings tab opens it and the main dock stays.
 * No opaque fill; the window clip lives on HudWindow.
 */
@Composable
fun SmsSettingsPage(state: ChromekitThemeState, modifier: Modifier = Modifier, alertsOn: Boolean? = null, onAlerts: () -> Unit = {}) {
    ChromekitSettingsContent(
        state = state,
        modifier = modifier,
        appOptions = {
            ButtonStyleSection(state)
            if (alertsOn != null) {
                ChromekitSection("Alerts") {
                    // Shows the real state; a tap asks for POST_NOTIFICATIONS once (API 33+), else opens the system page.
                    com.oni3xe.chromekit.HudCheckBox("Message alerts + quick reply", checked = alertsOn, onToggle = { onAlerts() })
                }
            }
            ChromekitSection("About") {
                Readout("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                Readout("Licence", "GPLv3")
            }
        },
    )
}

/** Full-width accent stroke. The thread title, contact header and compose bar share it. */
@Composable
internal fun ThreadRule(modifier: Modifier = Modifier) {
    HudRule(modifier, color = CybrTheme.tokens.colors.red)
}

@Composable
fun SmsFrame(
    title: String,
    status: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    bottom: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val t = CybrTheme.tokens
    Column(modifier.fillMaxSize()) {
        GlitchHeader(title) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(t.spacing.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (status.isNotBlank()) GlitchStatus(status)
                actions()
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = t.spacing.gutter, end = t.spacing.gutter, top = t.spacing.m, bottom = t.spacing.l),
        ) { bottom() }
    }
}

@Composable
fun SmsError(message: String, onDismiss: () -> Unit) {
    val t = CybrTheme.tokens
    NoticeSlot(
        accent = t.colors.error,
        modifier = Modifier.padding(horizontal = t.spacing.gutter, vertical = t.spacing.s),
        end = {
            CompositionLocalProvider(LocalButtonSize provides ButtonSize.Compact) {
                com.oni3xe.chromekit.HudChamferButton("Ok", onClick = onDismiss)
            }
        },
    ) {
        Text("!! $message", style = t.type.caption, color = t.colors.error, maxLines = 2)
    }
}

/** Message body: the kit field, one line tall and up to four, then it scrolls. */
@Composable
fun SmsBodyField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    com.oni3xe.chromekit.HudTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = "MESSAGE",
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = 1,
        maxLines = 4,
        modifier = modifier.semantics { contentDescription = "Message" },
    )
}

@Composable
fun rememberSmsTheme(): ChromekitThemeState =
    com.oni3xe.chromekit.theme.rememberChromekitThemeState(allowDebug = BuildConfig.DEBUG || BuildConfig.TRUST_BOX_SIGNED_LAUNCHER)
