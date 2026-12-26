package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Outcome
import com.example.data.Verdict
import com.example.guard.Guards

/** What the panel checked. [from] is the app a message came from, or null for copied text. */
class PanelResult(val text: String, val outcome: Outcome, val from: String? = null)

class PanelState(val guards: Guards, val hasFamily: Boolean, val result: PanelResult?)

private val Glass = Tone(Color(0xF011151C), Paper, Color(0xFFC3CCD8), Color(0x2EDCE5F1), SkyBlue, Ink)

/**
 * The panel that slides out of the floating guard. It is made for someone who finds phones hard: three big buttons
 * that say what they do, nothing to set up, and an answer that can be read aloud. Switches live in the app.
 */
@Composable
fun GuardPanel(
    state: PanelState,
    shown: MutableTransitionState<Boolean>,
    left: Boolean,
    onClose: () -> Unit,
    onCheck: () -> Unit,
    onClear: () -> Unit,
    onListen: () -> Unit,
    onWhy: () -> Unit,
    onFamily: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val close = t("Close", "बन्द")
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Ink.copy(alpha = .45f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = close, onClick = onClose))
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
                        Modifier.widthIn(max = 380.dp).fillMaxWidth(.94f).clip(shape).background(Glass.surface).border(1.dp, Color(0x1FFCFDFF), shape)
                            .verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Status(state.guards) { onOpen("protect") }
                        AnimatedContent(state.result, label = "answer") { result ->
                            if (result == null) BigButton(Sky, Glyph.CHECK, t("Is this a scam?", "यो ठगी हो?"), t("Checks your newest message or what you copied.", "नयाँ सन्देश वा कपी गरेको कुरा जाँच्छ।"), onCheck)
                            else Answer(result, onListen, onWhy, onClear)
                        }
                        if (state.hasFamily) BigButton(Butter, Glyph.PHONE, t("Call family", "परिवारलाई फोन"), t("Ask before you pay.", "पैसा तिर्नुअघि सोध्नुहोस्।"), onFamily)
                        else BigButton(Butter, Glyph.PHONE, t("Add family number", "परिवारको नम्बर राख्ने"), t("Then you can call them from here.", "त्यसपछि यहीँबाट फोन गर्न मिल्छ।"), onFamily)
                        if (state.result == null) BigButton(Coral, Glyph.HELP, t("I was scammed", "म ठगिएँ"), t("What to do right now.", "अहिल्यै के गर्ने।")) { onOpen("help") }
                        Pill(close, onClose, Modifier.fillMaxWidth(), Glyph.CLOSE, quiet = true)
                    }
                }
            }
        }
    }
}

/** One line that says whether Kavach is on, and the one thing to do when it is not. */
@Composable
private fun Status(guards: Guards, onTurnOn: () -> Unit) {
    Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        SmallGuard(if (guards.all) Mood.CALM else if (guards.on > 0) Mood.WORRIED else Mood.ASLEEP, 44.dp)
        Text(
            if (guards.all) t("Kavach is on", "कवच चालु छ") else if (guards.on > 0) t("Kavach is partly on", "कवच आधा मात्र चालु छ") else t("Kavach is off", "कवच बन्द छ"),
            Modifier.weight(1f), style = Type.head,
        )
    }
    if (!guards.all) Pill(t("Turn it on", "चालु गर्नुहोस्"), onTurnOn, Modifier.fillMaxWidth(), Glyph.SHIELD)
}

@Composable
private fun BigButton(tone: Tone, glyph: Glyph, title: String, detail: String, onClick: () -> Unit) {
    Panel(tone, onClick = onClick, padding = 18.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(glyph, 38.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.head)
                Text(detail, style = Type.body)
            }
        }
    }
}

@Composable
private fun Answer(result: PanelResult, onListen: () -> Unit, onWhy: () -> Unit, onClear: () -> Unit) {
    val lang = LocalLang.current
    val outcome = result.outcome
    Panel(outcome.verdict.tone, padding = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SmallGuard(when (outcome.verdict) { Verdict.DANGER -> Mood.CROSS; Verdict.CAREFUL -> Mood.WARN; Verdict.CLEAR -> Mood.TICK }, 60.dp, fill = Paper)
            Text(outcome.headline[lang], Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, style = Type.title)
            outcome.advice.firstOrNull()?.let { Text(it[lang], style = Type.lead) }
            Column {
                Text(result.from?.let { t("Message in $it", "$it को सन्देश") } ?: t("What you copied", "तपाईंले कपी गरेको"), style = Type.small, color = LocalTone.current.quiet)
                Text(outcome.payment?.name ?: result.text.replace('\n', ' '), style = Type.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Pill(t("Read it to me", "पढेर सुनाउनुहोस्"), onListen, Modifier.fillMaxWidth(), Glyph.SOUND)
            Pill(t("See why", "किन हेर्नुहोस्"), onWhy, Modifier.fillMaxWidth(), quiet = true)
            Pill(t("Go back", "पछाडि जानुहोस्"), onClear, Modifier.fillMaxWidth(), Glyph.BACK, quiet = true)
        }
    }
}
