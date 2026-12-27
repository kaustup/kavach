package com.example.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.Font
import androidx.core.view.WindowCompat
import com.example.R
import com.example.data.Skin
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.data.Lang

// Nothing should move by itself.
internal val LocalCalm = staticCompositionLocalOf { false }
val LocalLang = staticCompositionLocalOf { Lang.EN }

// Plus Jakarta Sans. Letters it does not have, like all of Devanagari, come from the phone.
private val Jakarta = FontFamily(Font(R.font.plus_jakarta_sans))

@Composable
fun t(en: String, ne: String) = if (LocalLang.current == Lang.NE) ne else en

// Nepali letters carry signs above and below the line, so they get more height and no tight
// spacing.
@Composable
private fun style(size: TextUnit, weight: FontWeight, tight: Float, line: Float): TextStyle {
    val nepali = LocalLang.current == Lang.NE
    return TextStyle(
        fontSize = if (nepali && size > 24.sp) size * .86f else size,
        fontWeight = weight,
        fontFamily = Jakarta,
        letterSpacing = if (nepali) 0.em else (tight * .5f).em,
        lineHeight = (if (nepali) line + .25f else line).em,
        lineBreak = if (size > 20.sp) LineBreak.Heading else LineBreak.Paragraph,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
}

object Type {
    val huge @Composable get() = style(46.sp, FontWeight.Bold, -.045f, 1f)
    val title @Composable get() = style(34.sp, FontWeight.Bold, -.04f, 1.05f)
    val head @Composable get() = style(23.sp, FontWeight.Bold, -.03f, 1.15f)
    val lead @Composable get() = style(19.sp, FontWeight.SemiBold, -.02f, 1.25f)
    val strong @Composable get() = style(16.sp, FontWeight.SemiBold, -.01f, 1.35f)
    val body @Composable get() = style(16.sp, FontWeight.Normal, -.005f, 1.42f)
    val small @Composable get() = style(14.sp, FontWeight.Normal, 0f, 1.4f)
    // The question of a lesson.
    val ask @Composable get() = style(26.sp, FontWeight.Bold, -.03f, 1.18f)
    val tab @Composable get() = style(12.sp, FontWeight.SemiBold, 0f, 1.2f)
}

@Composable
fun Surface(tone: Tone, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTone provides tone,
        LocalContentColor provides tone.text,
        LocalTextSelectionColors provides TextSelectionColors(Emerald, Emerald.copy(alpha = .35f)),
        content = content,
    )
}

// Whether [skin] means dark right now.
@Composable
fun isDark(skin: Skin) = when (skin) { Skin.LIGHT -> false; Skin.DARK -> true; Skin.SYSTEM -> isSystemInDarkTheme() }

@Composable
fun KavachTheme(lang: Lang, dark: Boolean = isSystemInDarkTheme(), calm: Boolean = false, content: @Composable () -> Unit) {
    val theme = if (dark) DarkTheme else LightTheme
    CompositionLocalProvider(LocalLang provides lang, LocalDark provides dark, LocalTheme provides theme, LocalCalm provides calm) {
        val page = theme.page
        MaterialTheme(if (dark) darkColorScheme(primary = theme.go, background = page.surface, surface = page.surface) else lightColorScheme(primary = theme.go, background = page.surface, surface = page.surface)) {
            Surface(page, content)
        }
    }
}

// Dark clock, battery and navigation signs on light pages, and light ones on dark pages.
@Composable
fun BarIcons(onDark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply { isAppearanceLightStatusBars = !onDark; isAppearanceLightNavigationBars = !onDark }
    }
}

// The page: warm paper with a faint grain in the light theme, plain navy in the dark one.
@Composable
fun Modifier.page(): Modifier {
    val color = LocalTheme.current.page.surface
    if (LocalDark.current) return background(color)
    val resources = LocalResources.current
    val grain = remember(resources) { ImageBitmap.imageResource(resources, R.drawable.paper_grain) }
    return drawWithCache {
        val texture = ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated))
        val tint = ColorFilter.tint(color, BlendMode.Modulate)
        onDrawBehind { drawRect(color); drawRect(texture, alpha = .45f, colorFilter = tint) }
    }
}
