package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.Verdict

// Every colour of Kavach. No other file of the app writes a colour down (the side tab draws
// with the same values, see BubbleView). Emerald means fine, crimson means danger, amber means
// careful, and nothing else has a colour.

// Brand colours. They are the same in the light and the dark theme.
val Ink = Color(0xFF0B1F3A)
val Paper = Color(0xFFF4F7FB)
val Emerald = Color(0xFF0E9A6B)
val Crimson = Color(0xFFD32F3D)
val Amber = Color(0xFFF2B33D)

// The colours of one surface. Everything placed on it picks its own colours from here. [accent]
// stands out on it, [line] hardly does.
class Tone(
    val surface: Color, val text: Color, val quiet: Color, val well: Color, val button: Color, val onButton: Color,
    val accent: Color, val onAccent: Color, val line: Color,
)

// Everything that differs between light and dark.
class Theme(
    val page: Tone, val card: Tone, val raised: Tone, val hero: Tone, val navy: Tone,
    val softSafe: Tone, val softDanger: Tone, val softWarn: Tone,
    // Text and thin icons in the three signal colours, dark or light enough to be read.
    val safe: Color, val danger: Color, val warn: Color,
    // The main button of a lesson.
    val go: Color, val onGo: Color,
    // A button that cannot be pressed yet, and things that are still locked.
    val off: Color, val onOff: Color,
    // The path between the levels, before and after somebody walked it, and its dots.
    val road: Color, val walked: Color, val dots: Color,
    val shadow: Color, val veil: Color,
) {
    // The edge of a side card that has no colour of its own.
    val quietRail get() = card.quiet
}

private fun light(surface: Color, quiet: Color, well: Color, line: Color, accent: Color = Color(0xFF0A7551)) = Tone(surface, Ink, quiet, well, Ink, Color.White, accent, Color.White, line)
private fun dark(surface: Color, quiet: Color, well: Color, line: Color, accent: Color = Color(0xFF2CC48E)) = Tone(surface, Paper, quiet, well, Paper, Ink, accent, Color(0xFF071426), line)

internal val LightTheme = Theme(
    page = light(Color(0xFFF7F3EA), Color(0xFF5B6B80), Color(0xFFE8EBEF), Color(0xFFE6E1D5)),
    card = light(Color.White, Color(0xFF5B6B80), Color(0xFFEDF1F6), Color(0xFFE6E9EE)),
    raised = light(Color(0xFFFFFDF8), Color(0xFF5B6B80), Color(0xFFEDF1F6), Color(0xFFE6E1D5)),
    hero = dark(Ink, Color(0xFFB4C3D6), Color(0xFF1D3A60), Color(0xFF1D3A60)),
    navy = light(Color(0xFFE3EAF3), Color(0xFF44566D), Color(0xFFD2DDEB), Color(0xFFD2DDEB), Ink),
    softSafe = light(Color(0xFFDFF3EA), Color(0xFF35584C), Color(0xFFC6E8D9), Color(0xFFC6E8D9)),
    softDanger = light(Color(0xFFFCE6E8), Color(0xFF6B3A42), Color(0xFFF7CFD3), Color(0xFFF7CFD3), Color(0xFFC22433)),
    softWarn = light(Color(0xFFFDF0D2), Color(0xFF5F5233), Color(0xFFF8E2AE), Color(0xFFF8E2AE), Ink),
    safe = Color(0xFF0A7551), danger = Color(0xFFC22433), warn = Color(0xFF875A00),
    go = Color(0xFF0A7551), onGo = Color.White, off = Color(0xFFDDE3EA), onOff = Color(0xFF55657A),
    road = Color(0xFFE2E6EB), walked = Color(0xFF9FD8C1), dots = Color(0xFFE9E3D5), shadow = Color(0xFF0B1F3A), veil = Color(0x8C0B1F3A),
)

internal val DarkTheme = Theme(
    page = dark(Color(0xFF071426), Color(0xFFA9B8CC), Color(0xFF16304F), Color(0xFF1B3352)),
    card = dark(Color(0xFF0E2138), Color(0xFFA9B8CC), Color(0xFF1B3655), Color(0xFF1B3352)),
    raised = dark(Color(0xFF132A47), Color(0xFFA9B8CC), Color(0xFF203D61), Color(0xFF24405F)),
    hero = dark(Color(0xFF132A47), Color(0xFFB4C3D6), Color(0xFF203D61), Color(0xFF24405F)),
    navy = dark(Color(0xFF17324F), Color(0xFFB4C3D6), Color(0xFF254568), Color(0xFF254568)),
    softSafe = dark(Color(0xFF0D3A34), Color(0xFFB2D3C8), Color(0xFF17504A), Color(0xFF17504A)),
    softDanger = dark(Color(0xFF431D2A), Color(0xFFE3BFC5), Color(0xFF5E2A39), Color(0xFF5E2A39), Color(0xFFFF8A94)),
    softWarn = dark(Color(0xFF3B3118), Color(0xFFDCCDA6), Color(0xFF544522), Color(0xFF544522), Amber),
    safe = Color(0xFF3AD09A), danger = Color(0xFFFF8A94), warn = Amber,
    go = Color(0xFF22B980), onGo = Color(0xFF071426), off = Color(0xFF223B59), onOff = Color(0xFFA9B8CC),
    road = Color(0xFF152B47), walked = Color(0xFF14594C), dots = Color(0xFF10243F), shadow = Color.Black, veil = Color(0xB3030A14),
)

val LocalTheme = staticCompositionLocalOf { LightTheme }
val LocalTone = staticCompositionLocalOf { LightTheme.card }
val LocalDark = staticCompositionLocalOf { false }

val PageTone @Composable get() = LocalTheme.current.page
val CardTone @Composable get() = LocalTheme.current.card
val RaisedTone @Composable get() = LocalTheme.current.raised
// The navy stage at the top of Home, and other cards that lead.
val Hero @Composable get() = LocalTheme.current.hero
val SoftNavy @Composable get() = LocalTheme.current.navy
val SoftSafe @Composable get() = LocalTheme.current.softSafe
val SoftDanger @Composable get() = LocalTheme.current.softDanger
val SoftWarn @Composable get() = LocalTheme.current.softWarn

// Answers. They are the same in both themes, so that red is always the same red.
val Safe = Tone(Color(0xFF0A7551), Color.White, Color(0xFFD9F5E9), Color(0xFF08634A), Color.White, Ink, Color.White, Color(0xFF0A7551), Color(0xFF2C9270))
val Danger = Tone(Color(0xFFC92938), Color.White, Color(0xFFFFE6E8), Color(0xFFA81F2D), Color.White, Ink, Color.White, Color(0xFFC92938), Color(0xFFDB5E69))
val Warn = Tone(Amber, Ink, Color(0xFF453509), Color(0xFFFFD27A), Ink, Color.White, Ink, Amber, Color(0xFFFFD27A))

val Verdict.tone get() = when (this) {
    Verdict.DANGER -> Danger
    Verdict.CAREFUL -> Warn
    Verdict.CLEAR -> Safe
}

// Faces without a photo. Which one somebody gets follows from the name, and none of them is the
// red of danger.
val FACES = listOf(Color(0xFF0A7551) to Color.White, Color(0xFF24507F) to Color.White, Color(0xFF875A00) to Color.White, Color(0xFF3E5A78) to Color.White, Color(0xFF0E6E78) to Color.White)

// The sign of Google on its button: blue, green, yellow and red.
internal val GoogleSign = listOf(Color(0xFF4285F4), Color(0xFF34A853), Color(0xFFFBBC05), Color(0xFFEA4335))

// The picture at the top of Home, which is a night scene in both themes.
internal object Scene {
    val glow = Color(0xFF0E7F62)
    val gold = Color(0xFFC8912C)
    val waves = listOf(Color(0xFF17406B), Color(0xFF0D4A4A), Color(0xFF1A3558))
    val slate = Color(0xFF33465E)
    val grey = Color(0xFF8D9CAF)
    val ribbon = Emerald
    val tile = Paper
    val sheet = Color(0xFFF8F4EC)
    val sheetBack = Color(0xFFEFE8DA)
    val nightSheet = Color(0xFF0E2138)
    val nightSheetBack = Color(0xFF17304F)
}
