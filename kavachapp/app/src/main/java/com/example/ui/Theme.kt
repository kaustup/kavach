package com.example.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.data.Lang
import com.example.data.Verdict

/* The same colours as the Kavach website. */
val Ink = Color(0xFF0B0D12)
val Paper = Color(0xFFFCFDFF)
val SkyBlue = Color(0xFFA3CCFF)
val SkyDeep = Color(0xFF3B82F6)
val Royal = Color(0xFF1F58C4)
val CoralRed = Color(0xFFFF9F8A)
val ButterYellow = Color(0xFFFFE07A)

/** The colours of one surface. Everything placed on it picks its own colours from here. */
class Tone(val surface: Color, val text: Color, val quiet: Color, val well: Color, val button: Color, val onButton: Color)

val Sky = Tone(SkyBlue, Ink, Color(0xFF23405F), Color(0xFFC2DDFF), Ink, Paper)
val Butter = Tone(ButterYellow, Ink, Color(0xFF594D23), Color(0xFFFFEBA9), Ink, Paper)
val Coral = Tone(CoralRed, Ink, Color(0xFF552A1F), Color(0xFFFFBCAC), Ink, Paper)
val Night = Tone(Ink, Paper, Color(0xFF9AA6B5), Color(0xFF1B212B), SkyBlue, Ink)
val Blue = Tone(Royal, Paper, Color(0xFFDBE8FF), Color(0xFF1A4BA8), SkyBlue, Ink)

private val LightCard = Tone(Paper, Ink, Color(0xFF55606E), Color(0xFFE8EEF6), Ink, Paper)
private val DarkCard = Tone(Color(0xFF171B22), Paper, Color(0xFF9AA6B5), Color(0xFF252C37), SkyBlue, Ink)
private val LightPage = Tone(Color(0xFFF1F4F9), Ink, Color(0xFF55606E), Color(0xFFE1E8F1), Ink, Paper)
private val DarkPage = Tone(Color(0xFF0B0D12), Paper, Color(0xFF9AA6B5), Color(0xFF1D232D), SkyBlue, Ink)

val LocalLang = staticCompositionLocalOf { Lang.EN }
val LocalTone = staticCompositionLocalOf { LightCard }
val LocalDark = staticCompositionLocalOf { false }

val CardTone @Composable get() = if (LocalDark.current) DarkCard else LightCard
val PageTone @Composable get() = if (LocalDark.current) DarkPage else LightPage

val Verdict.tone get() = when (this) {
    Verdict.DANGER -> Coral
    Verdict.CAREFUL -> Butter
    Verdict.CLEAR -> Sky
}

@Composable
fun t(en: String, ne: String) = if (LocalLang.current == Lang.NE) ne else en

/** Nepali letters carry signs above and below the line, so they get more height and no tight spacing. */
@Composable
private fun style(size: TextUnit, weight: FontWeight, tight: Float, line: Float): TextStyle {
    val nepali = LocalLang.current == Lang.NE
    return TextStyle(
        fontSize = if (nepali && size > 24.sp) size * .86f else size,
        fontWeight = weight,
        letterSpacing = if (nepali) 0.em else tight.em,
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
    val tab @Composable get() = style(12.sp, FontWeight.SemiBold, 0f, 1.2f)
}

@Composable
fun Surface(tone: Tone, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTone provides tone,
        LocalContentColor provides tone.text,
        LocalTextSelectionColors provides TextSelectionColors(SkyDeep, SkyDeep.copy(alpha = .35f)),
        content = content,
    )
}

@Composable
fun KavachTheme(lang: Lang, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLang provides lang, LocalDark provides dark) {
        val page = PageTone
        MaterialTheme(if (dark) darkColorScheme(primary = SkyBlue, background = page.surface, surface = page.surface) else lightColorScheme(primary = Royal, background = page.surface, surface = page.surface)) {
            Surface(page, content)
        }
    }
}
