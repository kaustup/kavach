package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Line icons in a 24 x 24 box. */
enum class Glyph(data: String) {
    HOME("M4 11.2 12 4.5l8 6.7V18a2 2 0 0 1-2 2h-3.5v-5h-5v5H6a2 2 0 0 1-2-2Z"),
    CHECK("M7 5h10a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3h-4l-4.500 3.500V17H7a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3ZM9 11l2.200 2.200L15 9.300"),
    SHIELD("M12 3.500c2.500 1.900 5 2.700 8 2.700V12c0 4.700-3 7.600-8 9-5-1.400-8-4.300-8-9V6.200c3 0 5.500-.8 8-2.700ZM8.700 12l2.300 2.300 4.300-4.600"),
    HELP("M4 13a8 8 0 0 1 16 0M4 13v3a2 2 0 0 0 4 0v-2a2 2 0 0 0-4 0M20 13v3a2 2 0 0 1-4 0v-2a2 2 0 0 1 4 0M20 16c0 3-2.500 4.500-6 4.500"),
    SETTINGS("M4 8h9M17 8h3M4 16h3M11 16h9M15 5.800a2.200 2.200 0 1 1 0 4.400 2.200 2.200 0 0 1 0-4.400ZM9 13.800a2.200 2.200 0 1 1 0 4.400 2.200 2.200 0 0 1 0-4.400Z"),
    PASTE("M9 5H7a2 2 0 0 0-2 2v11a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2M9 3.500h6v3H9ZM9 11.500h6M9 15.500h4"),
    PICTURE("M6 4.500h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2ZM4.500 16.500l4.500-4.500 4 4 2.500-2.500 4 4M15 8.700h.01"),
    QR("M4.500 4.500h5.500v5.500H4.500ZM14 4.500h5.500v5.500H14ZM4.500 14h5.500v5.500H4.500ZM14 14h2v2M19.500 14v2M14 19.500h2M19.500 18.500v1"),
    PHONE("M8.500 4.500 10.500 9l-2 1.600a11 11 0 0 0 4.900 4.900l1.600-2 4.500 2v3a2 2 0 0 1-2.200 2A15.300 15.300 0 0 1 3.500 6.700a2 2 0 0 1 2-2.200Z"),
    BLOCK("M12 4a8 8 0 1 1 0 16 8 8 0 0 1 0-16ZM6.500 6.500l11 11"),
    BUBBLE("M12 4a8 8 0 1 1 0 16 8 8 0 0 1 0-16ZM9.500 10.500v1.500M14.500 10.500v1.500"),
    GLOBE("M12 4a8 8 0 1 1 0 16 8 8 0 0 1 0-16ZM4 12h16M12 4c2.500 2.300 3.500 5 3.500 8s-1 5.700-3.500 8c-2.500-2.300-3.500-5-3.500-8s1-5.700 3.500-8Z"),
    KEY("M8 11a4 4 0 1 1 0 8 4 4 0 0 1 0-8ZM11 12l8-8M16 7l3 3M13.500 9.500l2 2"),
    DEVICE("M9 3h6a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2ZM11 18h2"),
    REPORT("M7 3.500h7L18.500 8v10.500a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2ZM9 12h6M9 16h4"),
    BACK("M19 12H5M11 6l-6 6 6 6"),
    NEXT("M9.500 6l6 6-6 6"),
    OUT("M18 15V6H9M18 6 6.250 17.750"),
    CLOSE("M6.500 6.500l11 11M17.500 6.500l-11 11"),
    TRASH("M5 7h14M10 7V4.500h4V7M7 7l.8 12.500h8.400L17 7M10.300 11v5M13.700 11v5"),
    COPY("M9 9h10v10H9ZM15 9V5H5v10h4"),
    SHARE("M12 15V4M8 7.500l4-4 4 4M6 11.500H5v8h14v-8h-1"),
    SOUND("M4 9.500v5h3.500L12 18.500v-13L7.500 9.500ZM15.500 9a4.300 4.300 0 0 1 0 6M18 6.500a8 8 0 0 1 0 11"),
    MAIL("M5 5.500h14a1.500 1.500 0 0 1 1.500 1.500v10a1.500 1.500 0 0 1-1.500 1.500H5A1.500 1.500 0 0 1 3.500 17V7A1.500 1.500 0 0 1 5 5.500ZM4 7.500l8 6 8-6"),
    TICK("M5 12.500l4.500 4.500L19 7.500"),
    ;

    val path by lazy { PathParser().parsePathString(data).toPath() }
}

@Composable
fun GlyphIcon(glyph: Glyph, size: Dp = 24.dp, color: Color = LocalContentColor.current, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        withTransform({ scale(this@Canvas.size.width / 24f, this@Canvas.size.width / 24f, Offset.Zero) }) {
            drawPath(glyph.path, color, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Shrinks a little while pressed. */
@Composable
private fun Modifier.press(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    return scale(scale)
}

@Composable
fun Panel(
    tone: Tone = CardTone,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 22.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    // A black panel would vanish on the black page of dark mode.
    val tone = if (tone === Night && LocalTone.current.surface == Ink) CardTone else tone
    val source = remember { MutableInteractionSource() }
    val press = if (onClick != null) Modifier.press(source) else Modifier
    val click = if (onClick != null) Modifier.clickable(source, ripple(), role = Role.Button, onClick = onClick) else Modifier
    Surface(tone) {
        Column(modifier.fillMaxWidth().then(press).clip(RoundedCornerShape(28.dp)).background(tone.surface).then(click).padding(padding), content = content)
    }
}

/** The main button, or the quieter one when [quiet]. */
@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, glyph: Glyph? = null, quiet: Boolean = false, enabled: Boolean = true) {
    val tone = LocalTone.current
    val source = remember { MutableInteractionSource() }
    val back = if (quiet) tone.well else tone.button
    val front = if (quiet) tone.text else tone.onButton
    Row(
        modifier.press(source).clip(CircleShape).background(if (enabled) back else back.copy(alpha = back.alpha * .4f))
            .clickable(source, ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 54.dp).padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) GlyphIcon(glyph, 21.dp, front)
        Text(text, style = Type.strong, color = front)
    }
}

@Composable
fun RoundButton(glyph: Glyph, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, back: Color = LocalTone.current.well) {
    Box(
        modifier.size(48.dp).clip(CircleShape).background(back).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, 22.dp) }
}

/** An icon on a soft tile, used at the start of rows. */
@Composable
fun Tile(glyph: Glyph, back: Color = LocalTone.current.well, front: Color = LocalTone.current.text) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(back), contentAlignment = Alignment.Center) { GlyphIcon(glyph, 23.dp, front) }
}

@Composable
fun VerdictTile(verdict: com.example.data.Verdict, size: Dp = 46.dp) {
    val tone = verdict.tone
    Box(Modifier.size(size).clip(RoundedCornerShape(size * .32f)).background(tone.surface), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            withTransform({ scale(this@Canvas.size.width / 100f, this@Canvas.size.width / 100f, Offset.Zero) }) {
                fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(Ink, Offset(x1, y1), Offset(x2, y2), 11f, StrokeCap.Round)
                when (verdict) {
                    com.example.data.Verdict.DANGER -> { line(34f, 34f, 66f, 66f); line(66f, 34f, 34f, 66f) }
                    com.example.data.Verdict.CAREFUL -> { line(50f, 28f, 50f, 54f); line(50f, 72f, 50f, 72.1f) }
                    com.example.data.Verdict.CLEAR -> { line(30f, 51f, 44f, 65f); line(44f, 65f, 71f, 36f) }
                }
            }
        }
    }
}

/** A row that leads somewhere, or switches something when [on] is given. */
@Composable
fun ActionRow(glyph: Glyph, title: String, detail: String, onClick: () -> Unit, on: Boolean? = null, tint: Color? = null) {
    val shape = RoundedCornerShape(18.dp)
    val base = Modifier.fillMaxWidth().clip(shape)
    val act = if (on == null) base.clickable(role = Role.Button, onClick = onClick) else base.toggleable(on, role = Role.Switch) { onClick() }
    Row(act.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (tint != null) Tile(glyph, tint, Ink) else Tile(glyph)
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.strong)
            Text(detail, style = Type.small, color = LocalTone.current.quiet)
        }
        if (on == null) GlyphIcon(Glyph.NEXT, 20.dp, LocalTone.current.quiet) else Knob(on)
    }
}

@Composable
private fun Knob(on: Boolean) {
    val back by animateColorAsState(if (on) SkyDeep else LocalTone.current.well, label = "track")
    val x by animateDpAsState(if (on) 25.dp else 3.dp, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "knob")
    Box(Modifier.size(54.dp, 32.dp).clip(CircleShape).background(back)) {
        Box(Modifier.offset(x, 3.dp).size(26.dp).clip(CircleShape).background(if (on) Paper else LocalTone.current.quiet), contentAlignment = Alignment.Center) {
            if (on) GlyphIcon(Glyph.TICK, 16.dp, Royal)
        }
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String = "",
    lines: Int = 1,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    look: VisualTransformation = VisualTransformation.None,
    showLabel: Boolean = true,
) {
    val tone = LocalTone.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (showLabel) Text(label, style = Type.strong)
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().semantics { contentDescription = label },
            textStyle = Type.body.copy(color = tone.text),
            singleLine = lines == 1,
            minLines = lines,
            maxLines = if (lines == 1) 1 else 10,
            keyboardOptions = keyboard,
            visualTransformation = look,
            cursorBrush = SolidColor(SkyDeep),
            decorationBox = { inner ->
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(tone.well).padding(horizontal = 18.dp, vertical = 16.dp)) {
                    if (value.isEmpty() && hint.isNotEmpty()) Text(hint, style = Type.body, color = tone.quiet)
                    inner()
                }
            },
        )
    }
}

/** A scrolling page. Leaves room for the tab bar at the bottom. */
@Composable
fun Page(title: String? = null, onBack: (() -> Unit)? = null, tabs: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(LocalTone.current.surface), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxSize().imePadding().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars).navigationBarsPadding().padding(horizontal = 14.dp).padding(top = 8.dp, bottom = if (tabs) 104.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onBack != null) RoundButton(Glyph.BACK, t("Back", "पछाडि"), onBack)
            if (title != null) Text(title, Modifier.padding(start = 8.dp, top = if (onBack == null) 14.dp else 4.dp, bottom = 6.dp).semantics { heading() }, style = Type.huge)
            content()
        }
    }
}

@Composable
fun Gap(size: Dp) = Spacer(Modifier.height(size))
