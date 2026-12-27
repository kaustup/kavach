package com.example.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Line icons in a 24 x 24 box.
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
    LEARN("M12 7c-1.800-1.700-4.300-2.300-8-2.200v12.700c3.700-.1 6.200.5 8 2.200 1.800-1.700 4.300-2.300 8-2.200V4.800c-3.700-.1-6.200.5-8 2.200ZM12 7v12.700"),
    STAR("M12 3.800l2.500 5.200 5.700.8-4.100 4 1 5.700-5.100-2.700-5.100 2.700 1-5.700-4.100-4 5.700-.8Z"),
    FLAME("M12.500 3.500c.5 3.200 5.500 5 5.500 10.200a6 6 0 0 1-12 0c0-2.200 1-3.700 2.300-5 .3 1.500 1 2.300 2 2.700-.3-3 .5-5.800 2.200-7.900Z"),
    LOCK("M7 11h10a1.500 1.500 0 0 1 1.500 1.500v6A1.500 1.500 0 0 1 17 20H7a1.500 1.500 0 0 1-1.500-1.500v-6A1.500 1.500 0 0 1 7 11ZM8.500 11V8a3.500 3.500 0 0 1 7 0v3"),
    WALLET("M5.500 6.500H18a1.500 1.500 0 0 1 1.500 1.500v10a1.500 1.500 0 0 1-1.500 1.500H6A2 2 0 0 1 4 17.500V6.500A2 2 0 0 1 6 4.500h10M15.500 13h.01"),
    PARCEL("M12 3.500l7.500 4v9L12 20.500l-7.500-4v-9ZM4.500 7.500l7.500 4 7.500-4M12 11.500v9M8.200 5.500l7.500 4"),
    RESCUE("M12 4a8 8 0 1 1 0 16 8 8 0 0 1 0-16ZM12 8.500a3.500 3.500 0 1 1 0 7 3.500 3.500 0 0 1 0-7ZM6.300 6.300l3.200 3.200M14.500 14.500l3.200 3.200M17.700 6.300l-3.200 3.200M9.500 14.500l-3.200 3.200"),
    MIC("M12 4a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V7a3 3 0 0 1 3-3ZM6 11.500a6 6 0 0 0 12 0M12 17.500v3M9 20.500h6"),
    PAUSE("M9 6.500v11M15 6.500v11"),
    PLUS("M12 5.500v13M5.500 12h13"),
    EDIT("M5 19l.8-3.800L16 5l3 3L8.800 18.200ZM14 7l3 3"),
    PERSON("M12 4.500a3.700 3.700 0 1 1 0 7.400 3.700 3.700 0 0 1 0-7.400ZM4.800 19.500c.8-3.600 3.500-5.300 7.200-5.300s6.400 1.700 7.200 5.300"),
    SUN("M12 8a4 4 0 1 1 0 8 4 4 0 0 1 0-8ZM12 3v1.500M12 19.500V21M3 12h1.500M19.500 12H21M5.600 5.600l1.100 1.100M17.300 17.300l1.100 1.100M18.400 5.600l-1.100 1.100M6.700 17.300l-1.100 1.100"),
    FILE("M7 3.500h7L18.500 8v10.500a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2ZM14 3.500V8h4.500"),
    DOWNLOAD("M12 4v11M8 11.500l4 4 4-4M5 19.500h14"),
    POWER("M12 4v8M7.200 6.800a7.500 7.500 0 1 0 9.600 0"),
    UPLOAD("M12 15.500v-11M8 8l4-4 4 4M5 19.500h14"),
    SEARCH("M10.500 4.500a6 6 0 1 1 0 12 6 6 0 0 1 0-12ZM15 15l4.500 4.500"),
    SIREN("M7 17v-5a5 5 0 0 1 10 0v5M5 17h14v3H5ZM12 3v1.500M4.500 6l1 1M19.500 6l-1 1"),
    FLAG("M6 20.500V4.500M6 5c4-2.500 7 2 12 0v9c-5 2-8-2.500-12 0"),
    ARROW("M5 12h14M13 6l6 6-6 6"),
    DONE("M12 4a8 8 0 1 1 0 16 8 8 0 0 1 0-16ZM8.500 12.200l2.500 2.500 4.500-5"),
    INCOMING("M8.500 4.500 10.500 9l-2 1.600a11 11 0 0 0 4.900 4.900l1.600-2 4.500 2v3a2 2 0 0 1-2.200 2A15.300 15.300 0 0 1 3.500 6.700a2 2 0 0 1 2-2.200ZM20 4l-5 5M15 4.800V9h4.200"),
    INFO("M12 4a8 8 0 1 1 0 16 8 8 0 0 1 0-16ZM12 11v5M12 8h.01"),
    LIST("M9 6.500h11M9 12h11M9 17.500h11M4.500 6.500h.01M4.500 12h.01M4.500 17.500h.01"),
    PEOPLE("M9 5a3.200 3.200 0 1 1 0 6.400A3.200 3.200 0 0 1 9 5ZM3 19c.6-3.200 2.800-4.800 6-4.800s5.400 1.600 6 4.800M15.500 5.300a3 3 0 0 1 0 5.800M17.500 14.600c2 .6 3.100 2.100 3.500 4.400"),
    AGAIN("M5 12a7 7 0 1 0 2.200-5.100M5 4.500v4h4"),
    MOON("M19.500 14.500A8 8 0 0 1 9.500 4.500a8 8 0 1 0 10 10Z"),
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

@Composable
fun Panel(
    tone: Tone = CardTone,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = LocalDark.current
    val shape = RoundedCornerShape(26.dp)
    // White cards lie on the paper with a soft shadow. On navy a shadow cannot be seen, so there is a thin line instead.
    val lift = if (tone === LocalTheme.current.card || tone === LocalTheme.current.raised) (if (dark) Modifier.border(1.dp, tone.line, shape) else Modifier.shadow(5.dp, shape, ambientColor = LocalTheme.current.shadow.copy(alpha = .35f), spotColor = LocalTheme.current.shadow.copy(alpha = .22f))) else Modifier
    val source = remember { MutableInteractionSource() }
    val press = if (onClick != null) Modifier.press(source) else Modifier
    val click = if (onClick != null) Modifier.clickable(source, ripple(), role = Role.Button, onClick = onClick) else Modifier
    Surface(tone) {
        Column(modifier.fillMaxWidth().then(press).then(lift).clip(shape).background(tone.surface).then(click).padding(padding), content = content)
    }
}

// The main button, or the quieter one when [quiet].
// Words that get smaller before they break: a title or a button stays on its line on a small
// phone with large text.
@Composable
fun Fit(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = LocalTone.current.text, lines: Int = 1) =
    BasicText(text, modifier, style.copy(color = color), maxLines = lines, softWrap = lines > 1, autoSize = TextAutoSize.StepBased(style.fontSize * .5f, style.fontSize, .5.sp))

@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, glyph: Glyph? = null, quiet: Boolean = false, enabled: Boolean = true, go: Boolean = false, narrow: Boolean = false) {
    val tone = LocalTone.current
    val source = remember { MutableInteractionSource() }
    // Solid grey with readable words says "not yet" better than a pale copy of the button.
    val back = if (!enabled) LocalTheme.current.off else if (go) LocalTheme.current.go else if (quiet) tone.well else tone.button
    val front = if (!enabled) LocalTheme.current.onOff else if (go) LocalTheme.current.onGo else if (quiet) tone.text else tone.onButton
    Row(
        modifier.press(source).clip(CircleShape).background(back)
            .clickable(source, ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = if (quiet) 54.dp else 58.dp).padding(horizontal = if (narrow) 10.dp else 22.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(if (narrow) 8.dp else 12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) GlyphIcon(glyph, 22.dp, front)
        Fit(text, Type.strong.copy(textAlign = TextAlign.Center), Modifier.weight(1f, fill = false), front)
    }
}

@Composable
fun RoundButton(glyph: Glyph, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, back: Color = LocalTone.current.well) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.press(source, .92f).size(48.dp).clip(CircleShape).background(back).clickable(source, ripple(), role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, 22.dp) }
}

// An icon in a soft circle, used at the start of rows.
@Composable
fun Tile(glyph: Glyph, back: Color = LocalTone.current.well, front: Color = LocalTone.current.text) {
    Box(Modifier.size(50.dp).clip(CircleShape).background(back), contentAlignment = Alignment.Center) { GlyphIcon(glyph, 24.dp, front) }
}

@Composable
fun VerdictTile(verdict: com.example.data.Verdict, size: Dp = 46.dp) {
    val tone = verdict.tone
    Box(Modifier.size(size).clip(RoundedCornerShape(size * .32f)).background(tone.surface), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            withTransform({ scale(this@Canvas.size.width / 100f, this@Canvas.size.width / 100f, Offset.Zero) }) {
                fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(tone.text, Offset(x1, y1), Offset(x2, y2), 11f, StrokeCap.Round)
                when (verdict) {
                    com.example.data.Verdict.DANGER -> { line(34f, 34f, 66f, 66f); line(66f, 34f, 34f, 66f) }
                    com.example.data.Verdict.CAREFUL -> { line(50f, 28f, 50f, 54f); line(50f, 72f, 50f, 72.1f) }
                    com.example.data.Verdict.CLEAR -> { line(30f, 51f, 44f, 65f); line(44f, 65f, 71f, 36f) }
                }
            }
        }
    }
}

// Everything longer than a line stands behind this. One tap opens it, another one closes it.
@Composable
fun Details(title: String = t("Details", "विवरण"), glyph: Glyph = Glyph.INFO, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 90f else 0f, if (isStill()) androidx.compose.animation.core.snap() else Motion.press(), label = "details")
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).toggleable(open, role = Role.Button) { open = it }.defaultMinSize(minHeight = 52.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlyphIcon(glyph, 22.dp, LocalTone.current.accent)
            Text(title, Modifier.weight(1f), style = Type.strong)
            GlyphIcon(Glyph.NEXT, 20.dp, LocalTone.current.quiet, Modifier.graphicsLayer { rotationZ = turn })
        }
        androidx.compose.animation.AnimatedVisibility(open) { Column(Modifier.padding(top = 6.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
    }
}

// A long explanation inside [Details].
@Composable
fun Fine(text: String) = Text(text, style = Type.body, color = LocalTone.current.quiet)

// A row that leads somewhere, or switches something when [on] is given.
@Composable
fun ActionRow(glyph: Glyph, title: String, detail: String = "", onClick: () -> Unit, on: Boolean? = null, tint: Color? = null) {
    val shape = RoundedCornerShape(18.dp)
    val base = Modifier.fillMaxWidth().clip(shape)
    val act = if (on == null) base.clickable(role = Role.Button, onClick = onClick) else base.toggleable(on, role = Role.Switch) { onClick() }
    Row(act.defaultMinSize(minHeight = 64.dp).padding(vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (tint != null) Tile(glyph, tint, LocalTone.current.onAccent) else Tile(glyph)
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.strong)
            if (detail.isNotEmpty()) Text(detail, style = Type.small, color = LocalTone.current.quiet)
        }
        if (on == null) GlyphIcon(Glyph.NEXT, 20.dp, LocalTone.current.quiet) else Knob(on)
    }
}

@Composable
private fun Knob(on: Boolean) {
    val back by animateColorAsState(if (on) LocalTheme.current.go else LocalTheme.current.off, label = "track")
    val x by animateDpAsState(if (on) 25.dp else 3.dp, if (isStill()) androidx.compose.animation.core.snap() else Motion.press(), label = "knob")
    Box(Modifier.size(54.dp, 32.dp).clip(CircleShape).background(back)) {
        Box(Modifier.offset(x, 3.dp).size(26.dp).clip(CircleShape).background(if (on) LocalTheme.current.onGo else LocalTheme.current.onOff), contentAlignment = Alignment.Center) {
            if (on) GlyphIcon(Glyph.TICK, 16.dp, LocalTheme.current.go)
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
            cursorBrush = SolidColor(tone.accent),
            decorationBox = { inner ->
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(tone.well).padding(horizontal = 18.dp, vertical = 16.dp)) {
                    if (value.isEmpty() && hint.isNotEmpty()) Text(hint, style = Type.body, color = tone.quiet)
                    inner()
                }
            },
        )
    }
}

// A scrolling page. Leaves room for the tab bar at the bottom.
@Composable
fun Page(title: String? = null, onBack: (() -> Unit)? = null, tabs: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    // A page that says something with its colour keeps it. All others are paper.
    val tone = LocalTone.current
    Box(Modifier.fillMaxSize().then(if (tone === PageTone) Modifier.page() else Modifier.background(tone.surface)), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxSize().imePadding().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars).navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = if (tabs) 124.dp else 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (onBack != null) RoundButton(Glyph.BACK, t("Back", "पछाडि"), onBack)
            if (title != null) Fit(title, Type.huge, Modifier.padding(top = if (onBack == null) 14.dp else 4.dp, bottom = 6.dp).semantics { heading() })
            content()
        }
        if (tabs) TabFade()
    }
}

// What scrolls under the tab bar fades into the page, so that no half words look out around it.
@Composable
fun androidx.compose.foundation.layout.BoxScope.TabFade() {
    val paper = LocalTheme.current.page.surface
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to paper.copy(alpha = 0f), .38f to paper, 1f to paper)).navigationBarsPadding().height(108.dp))
}

@Composable
fun Gap(size: Dp) = Spacer(Modifier.height(size))

// Switches between light and dark with one tap. "Like the phone" is in the settings.
@Composable
fun SkinButton(modifier: Modifier = Modifier, back: androidx.compose.ui.graphics.Color = CardTone.surface) {
    val store = com.example.data.SettingsStore.get(androidx.compose.ui.platform.LocalContext.current)
    val dark = LocalDark.current
    val reveal = LocalReveal.current
    var at by remember { mutableStateOf(Offset.Zero) }
    RoundButton(if (dark) Glyph.SUN else Glyph.MOON, if (dark) t("Light theme", "उज्यालो रूप") else t("Dark theme", "अँध्यारो रूप"), {
        reveal(at) { store.update { it.copy(skin = if (dark) com.example.data.Skin.LIGHT else com.example.data.Skin.DARK) } }
    }, modifier.onGloballyPositioned { at = it.boundsInRoot().center }, back)
}
