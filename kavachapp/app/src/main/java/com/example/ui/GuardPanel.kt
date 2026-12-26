package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Mode
import com.example.data.Outcome
import com.example.data.Settings
import com.example.data.Verdict
import com.example.data.ne
import com.example.guard.Guards

enum class PanelSwitch { MESSAGES, CALLS, HIDDEN, FOREIGN }

class PanelState(
    val guards: Guards,
    val settings: Settings,
    /** How many of the phone's settings are fine, out of how many. Null while it is still looking. */
    val phone: Pair<Int, Int>?,
    val checked: Int,
    val caught: Int,
    val result: Pair<String, Outcome>?,
)

private val Glass = Tone(Color(0xF011151C), Paper, Color(0xFFA6B1C0), Color(0x24DCE5F1), SkyBlue, Ink)

/** The panel that slides out of the floating guard: two dials, a quick check, the mode and the switches. */
@Composable
fun GuardPanel(
    state: PanelState,
    shown: MutableTransitionState<Boolean>,
    left: Boolean,
    onClose: () -> Unit,
    onCheck: () -> Unit,
    onClear: () -> Unit,
    onOpen: (String) -> Unit,
    onWhy: () -> Unit,
    onMode: (Mode) -> Unit,
    onSwitch: (PanelSwitch) -> Unit,
) {
    val close = t("Close the panel", "प्यानल बन्द गर्नुहोस्")
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Ink.copy(alpha = .35f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = close, onClick = onClose))
        }
        val side = if (left) -1 else 1
        AnimatedVisibility(
            shown, Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd),
            enter = slideInHorizontally(spring(.82f, Spring.StiffnessMediumLow)) { it * side } + fadeIn(),
            exit = slideOutHorizontally(tween(180)) { it * side } + fadeOut(tween(180)),
        ) {
            Surface(Glass) {
                Box(Modifier.safeDrawingPadding().padding(vertical = 12.dp)) {
                    val shape = if (left) RoundedCornerShape(topEnd = 34.dp, bottomEnd = 34.dp) else RoundedCornerShape(topStart = 34.dp, bottomStart = 34.dp)
                    Column(
                        Modifier.widthIn(max = 372.dp).fillMaxWidth(.92f).clip(shape).background(Glass.surface).border(1.dp, Color(0x1FFCFDFF), shape)
                            .verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Dials(state)
                        QuickCheck(state.result, onCheck, onClear, onWhy)
                        Modes(state.settings, onMode)
                        Tiles(state, onOpen, onSwitch)
                    }
                }
            }
        }
    }
}

@Composable
private fun Dials(state: PanelState) {
    val parts = if (state.guards.callsAvailable) 2 else 1
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Dial(t("SHIELD", "सुरक्षा"), state.guards.on * 100 / parts, "%", t("${state.checked} checked", "${state.checked.ne} जाँच"), Modifier.weight(1f))
        Dial(
            t("PHONE", "फोन"), state.phone?.let { (good, all) -> good * 100 / all.coerceAtLeast(1) } ?: 0, "%",
            t(if (state.caught == 1) "1 scam caught" else "${state.caught} scams caught", "${state.caught.ne} ठगी भेटियो"), Modifier.weight(1f),
        )
    }
}

/** A ring that fills up to [value] of 100. Blue is good, coral needs attention. */
@Composable
private fun Dial(label: String, value: Int, unit: String, below: String, modifier: Modifier = Modifier) {
    val fill by animateFloatAsState(value / 100f, tween(900), label = "dial")
    val color by animateColorAsState(if (value >= 80) SkyBlue else if (value >= 50) ButterYellow else CoralRed, label = "dial colour")
    val number = if (LocalLang.current == com.example.data.Lang.NE) value.ne else "$value"
    Column(modifier.clearAndSetSemantics { contentDescription = "$label $value $unit, $below" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Smaller when the phone lies on its side, as in a game.
        val short = LocalConfiguration.current.screenHeightDp < 480
        Box(Modifier.widthIn(max = if (short) 96.dp else 132.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Ring(fill, color, Modifier.fillMaxSize())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = Type.tab, color = color)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(number, style = if (short) Type.head else Type.title)
                    Text(unit, Modifier.padding(start = 2.dp, bottom = if (short) 2.dp else 5.dp), style = Type.small, color = LocalTone.current.quiet)
                }
            }
        }
        Shrinking(below, LocalTone.current.quiet, 14f, 1)
    }
}

@Composable
private fun Ring(fill: Float, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val thick = size.width * .085f
        val inset = thick * 1.25f
        val box = Size(size.width - inset * 2, size.height - inset * 2)
        val at = Offset(inset, inset)
        drawCircle(Brush.radialGradient(0f to color.copy(alpha = 0f), .72f to color.copy(alpha = .05f), .9f to color.copy(alpha = .20f), 1f to color.copy(alpha = 0f)), size.width / 2)
        drawArc(color.copy(alpha = .18f), 0f, 360f, false, at, box, style = Stroke(thick))
        if (fill > 0f) drawArc(color, -90f, 360f * fill, false, at, box, style = Stroke(thick, cap = StrokeCap.Round))
        drawCircle(Color(0x26FCFDFF), box.width / 2 - thick * 1.2f, style = Stroke(1.5f))
    }
}

@Composable
private fun QuickCheck(result: Pair<String, Outcome>?, onCheck: () -> Unit, onClear: () -> Unit, onWhy: () -> Unit) {
    AnimatedContent(result, label = "check") { shown ->
        if (shown == null) {
            Pill(t("Check what I copied", "कपी गरेको जाँच्नुहोस्"), onCheck, Modifier.fillMaxWidth(), Glyph.PASTE)
            return@AnimatedContent
        }
        val (text, outcome) = shown
        Surface(outcome.verdict.tone) {
            val tone = LocalTone.current
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(tone.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallGuard(when (outcome.verdict) { Verdict.DANGER -> Mood.CROSS; Verdict.CAREFUL -> Mood.WARN; Verdict.CLEAR -> Mood.TICK }, 52.dp, fill = Paper)
                    Column(Modifier.weight(1f)) {
                        Text(outcome.headline[LocalLang.current], Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, style = Type.lead)
                        Text(t("Risk ${outcome.score} of 100", "जोखिम १०० मा ${outcome.score.ne}"), style = Type.small, color = tone.quiet)
                    }
                    RoundButton(Glyph.CLOSE, t("Clear this check", "यो जाँच हटाउनुहोस्"), onClear)
                }
                Text(outcome.payment?.name ?: text.replace('\n', ' '), style = Type.small, color = tone.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                outcome.reasons.take(2).forEach { Text(it.title[LocalLang.current], style = Type.strong) }
                Pill(if (outcome.verdict == Verdict.CLEAR) t("See more", "थप हेर्नुहोस्") else t("See why", "किन हेर्नुहोस्"), onWhy, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Modes(settings: Settings, onMode: (Mode) -> Unit) {
    val lang = LocalLang.current
    val current = Mode.of(settings)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LocalTone.current.well).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Mode.entries.forEach { mode ->
                val chosen = mode == current
                val back by animateColorAsState(if (chosen) SkyBlue else Color.Transparent, label = "mode")
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(back).selectable(chosen, role = Role.RadioButton) { onMode(mode) }.padding(vertical = 13.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) { Shrinking(mode.label[lang], if (chosen) Ink else LocalTone.current.quiet, 15f, 1) }
            }
        }
        Text(current?.detail?.get(lang) ?: t("Your own mix of switches.", "तपाईंको आफ्नै छनोट।"), Modifier.padding(horizontal = 6.dp), style = Type.small, color = LocalTone.current.quiet)
    }
}

@Composable
private fun Shrinking(text: String, color: Color, size: Float, lines: Int) = BasicText(
    // Broken by hand at the last space, so a small phone shrinks the words instead of splitting them.
    if (lines == 2) text.replaceRange(text.lastIndexOf(' ').let { it until it + 1 }, "\n") else text,
    softWrap = false, style = Type.strong.copy(color = color, textAlign = TextAlign.Center, lineHeight = 1.2.em()), maxLines = lines, overflow = TextOverflow.Clip,
    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = size.sp, stepSize = .5.sp),
)

private fun Double.em() = androidx.compose.ui.unit.TextUnit(toFloat(), androidx.compose.ui.unit.TextUnitType.Em)

private class TileSpec(val glyph: Glyph, val label: String, val on: Boolean?, val act: () -> Unit)

@Composable
private fun Tiles(state: PanelState, onOpen: (String) -> Unit, onSwitch: (PanelSwitch) -> Unit) {
    val guards = state.guards
    val tiles = listOf(
        TileSpec(Glyph.CHECK, t("Message warnings", "सन्देश चेतावनी"), guards.messages) { onSwitch(PanelSwitch.MESSAGES) },
        TileSpec(Glyph.PHONE, t("Call blocking", "कल ब्लकिङ"), guards.calls) { onSwitch(PanelSwitch.CALLS) },
        TileSpec(Glyph.BLOCK, t("Block hidden", "लुकेका रोक्ने"), guards.calls && state.settings.blockHidden) { onSwitch(PanelSwitch.HIDDEN) },
        TileSpec(Glyph.GLOBE, t("Silence foreign", "विदेशी मौन"), guards.calls && state.settings.silenceForeign) { onSwitch(PanelSwitch.FOREIGN) },
        TileSpec(Glyph.QR, t("Scan QR", "QR स्क्यान"), null) { onOpen("qr") },
        TileSpec(Glyph.PICTURE, t("Check a picture", "तस्बिर जाँच"), null) { onOpen("picture") },
        TileSpec(Glyph.DEVICE, t("Phone check-up", "फोन जाँच"), null) { onOpen("phone") },
        TileSpec(Glyph.KEY, t("Password leaks", "पासवर्ड चुहावट"), null) { onOpen("password") },
        TileSpec(Glyph.HELP, t("I got scammed", "ठगीमा परेँ"), null) { onOpen("help") },
        TileSpec(Glyph.REPORT, t("Write a complaint", "उजुरी लेख्ने"), null) { onOpen("report") },
        TileSpec(Glyph.BUBBLE, t("Scam or real?", "ठगी कि साँचो?"), null) { onOpen("quiz") },
        TileSpec(Glyph.HOME, t("Open Kavach", "कवच खोल्ने"), null) { onOpen("home") },
    )
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        tiles.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { PanelTile(it, Modifier.weight(1f)) } }
        }
    }
}

/** Lit when it is on, dark glass when it is off or only opens something. */
@Composable
private fun PanelTile(tile: TileSpec, modifier: Modifier) {
    val lit = tile.on == true
    val back by animateColorAsState(if (lit) SkyBlue else LocalTone.current.well, label = "tile")
    val act = if (tile.on == null) Modifier.clickable(role = Role.Button, onClick = tile.act) else Modifier.toggleable(tile.on, role = Role.Switch) { tile.act() }
    Column(modifier.clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 6.dp)).then(act), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(back), contentAlignment = Alignment.Center) {
            GlyphIcon(tile.glyph, 28.dp, if (lit) Ink else LocalTone.current.text)
            if (tile.on != null) Spacer(Modifier.align(Alignment.TopEnd).padding(9.dp).size(6.dp).clip(CircleShape).background(if (lit) Ink else LocalTone.current.quiet))
        }
        Shrinking(tile.label, LocalTone.current.text, 12.5f, 2)
    }
}
