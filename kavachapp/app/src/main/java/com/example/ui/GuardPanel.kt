package com.example.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.data.Counts
import com.example.data.Family
import com.example.data.Lang
import com.example.data.Member
import com.example.guard.Health
import com.example.guard.Loss
import com.example.guard.Missing
import com.example.guard.Standing
import com.example.guard.Part
import com.example.guard.Score
import java.util.Date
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
import com.example.data.ne
import com.example.guard.Guards
import com.example.guard.Route
import com.example.guard.SafeState
import com.example.guard.Sender

// What the panel shows. [from] is the app a message came from, or null for copied text.
class PanelResult(val text: String, val outcome: Outcome, val from: String? = null, val seen: Route = Route.MESSAGE, val marks: List<String> = emptyList(), val sender: Sender? = null, val time: Long = System.currentTimeMillis())

class PanelState(
    val guards: Guards, val family: Family, val result: PanelResult?, val counts: Counts = Counts(), val missing: List<Missing> = emptyList(),
    val shield: Score = Health.shield(guards, family.members.isNotEmpty(), counts.checked > 0), val phone: Score = Score(emptyList()), val waking: Boolean = false,
    val safe: SafeState = SafeState(),
    // Agreed to, and Android gives the microphone.
    val mic: Boolean = false,
)

// The panel that slides out of the side tab, over whatever app is open: what Kavach thinks of
// this screen, how ready it is, how safe the phone is, and a check of copied text. The rings
// are only here, never in the app itself.
@Composable
fun GuardPanel(
    state: PanelState,
    shown: MutableTransitionState<Boolean>,
    left: Boolean,
    onClose: () -> Unit = {},
    onCheck: () -> Unit = {},
    onListen: () -> Unit = {},
    onWhy: () -> Unit = {},
    onFamily: (Member?) -> Unit = {},
    onOpen: (String) -> Unit = {},
    onFix: (Part) -> Unit = {},
    onLook: () -> Unit = {},
    onGive: (Missing) -> Unit = {},
    onLater: () -> Unit = onClose,
    onSafe: () -> Unit = {},
) {
    val close = t("Close", "बन्द")
    var more by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(LocalTheme.current.veil).clickable(remember { MutableInteractionSource() }, null, onClickLabel = close, onClick = onClose))
        }
        val side = if (left) -1 else 1
        AnimatedVisibility(
            shown, Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd),
            enter = slideInHorizontally(spring(.82f, Spring.StiffnessMediumLow)) { it * side } + fadeIn(),
            exit = slideOutHorizontally(tween(180)) { it * side } + fadeOut(tween(180)),
        ) {
            Surface(PageTone) {
                Box(Modifier.safeDrawingPadding().padding(vertical = 12.dp)) {
                    val shape = if (left) RoundedCornerShape(topEnd = 34.dp, bottomEnd = 34.dp) else RoundedCornerShape(topStart = 34.dp, bottomStart = 34.dp)
                    Column(
                        Modifier.widthIn(max = 380.dp).fillMaxWidth(.94f).clip(shape).background(LocalTone.current.surface).border(1.dp, LocalTone.current.line, shape)
                            .verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Scene.sheet), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.logo), null, Modifier.height(31.dp)) }
                            Column(Modifier.weight(1f)) {
                                Text(t("Kavach Guard", "कवच रक्षक"), style = Type.head)
                                Text(route(state), style = Type.small, color = LocalTone.current.quiet)
                            }
                        }
                        AnimatedContent(state.result, label = "answer") { result -> if (result == null) { if (state.missing.isEmpty()) Nothing(onLook) } else Answer(result, state.family, onListen, onWhy, onFamily) }
                        if (state.missing.isNotEmpty()) Off(state.missing, onGive, onLook, onLater)
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Ring(t("SHIELD", "ढाल"), state.shield.percent, t("${state.counts.checked} checked", "${state.counts.checked.ne} जाँच"), Modifier.weight(1f)) { more = "shield".takeIf { more != it } }
                            Ring(t("PHONE", "फोन"), state.phone.percent, t(if (state.counts.caught == 1) "1 scam caught" else "${state.counts.caught} scams caught", "${state.counts.caught.ne} ठगी भेटियो"), Modifier.weight(1f)) { more = "phone".takeIf { more != it } }
                        }
                        if (more == "shield") {
                            Breakdown(t("Shield", "ढाल"), state.shield, t("Only parts that are on right now count.", "अहिले चालु भएका भाग मात्र गनिन्छन्।"), onFix)
                            Pill(t("Live check", "लाइभ जाँच"), { onOpen("health") }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.INFO)
                        }
                        if (more == "phone") Breakdown(t("Phone", "फोन"), state.phone, t("What cannot be checked is left out, not guessed.", "जाँच्न नमिलेको कुरा गनिँदैन।"), onFix)
                        Panel(padding = 18.dp) {
                            ActionRow(Glyph.SHIELD, "Safe Mode", if (state.safe.shields) t("Scam site block", "ठगी साइट ब्लक") else state.safe.hitch?.label?.get(LocalLang.current) ?: "OFF", onSafe, state.safe.shields)
                            ActionRow(Glyph.MIC, t("Call transcript", "कल लेखोट"), if (state.mic) t("Speaker ON in call", "कलमा स्पिकर खोल्नुहोस्") else t("OFF. Dinu", "बन्द। दिनुहोस्"), { onOpen("coach/listen") })
                        }
                        Pill(t("Check copied", "कपी जाँच्ने"), onCheck, Modifier.fillMaxWidth(), Glyph.PASTE)
                        if (state.result == null) Pill(t("I was scammed", "म ठगिएँ"), { onOpen("help") }, Modifier.fillMaxWidth(), Glyph.HELP, quiet = true)
                        Pill(close, onClose, Modifier.fillMaxWidth(), Glyph.CLOSE, quiet = true)
                    }
                }
            }
        }
    }
}

// Whether the guard is on, and what it looked at last.
@Composable
private fun route(state: PanelState): String {
    if (state.missing.isNotEmpty()) return t("Guard OFF chha", "रक्षक बन्द छ")
    if (state.waking) return t("Guard suru hudai chha", "रक्षक सुरु हुँदै छ")
    val last = listOfNotNull(state.counts.text, state.counts.picture).maxByOrNull { it.time } ?: return t("Guard ON", "रक्षक चालु")
    val time = DateFormat.getTimeFormat(LocalContext.current).format(Date(last.time))
    return t("Guard ON: ${last.app}, $time", "रक्षक चालु: ${last.app}, $time")
}

// The guard is allowed to look but has read nothing on this screen. This is never green.
@Composable
private fun Nothing(onLook: () -> Unit) = Panel(RaisedTone, padding = 18.dp) {
    Text(t("Nothing read yet", "अझै पढेको छैन"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.title)
    Gap(4.dp)
    Text(t("Not checked, so not safe yet.", "जाँचिएको छैन, सुरक्षित भन्न मिल्दैन।"), style = Type.body)
    Gap(14.dp)
    Pill(t("Check screen", "स्क्रिन जाँच्ने"), onLook, Modifier.fillMaxWidth(), Glyph.CHECK)
}

// Three short words and one button. Why it happened is told inside Kavach, on the page with the
// live check.
@Composable
private fun Off(missing: List<Missing>, onGive: (Missing) -> Unit, onOn: () -> Unit, onLater: () -> Unit) = Panel(RaisedTone, padding = 18.dp) {
    val asks = missing.filter { it.standing != Standing.PAUSED }
    Text("OFF", Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, style = Type.title, color = LocalTheme.current.warn)
    Text(
        when {
            asks.isEmpty() -> t("Timile rokeko", "तपाईंले रोक्नुभएको")
            asks.all { it.standing == Standing.STOPPED } -> t("Feri on gara", "फेरि चालु गर्नुहोस्")
            asks.any { it.loss == Loss.UPDATE } -> t("Update pachi feri dinu", "अपडेटपछि फेरि दिनुहोस्")
            else -> t("Permission chainchha", "अनुमति चाहिन्छ")
        }, style = Type.strong,
    )
    if (asks.isEmpty()) {
        Gap(12.dp)
        Pill(t("On gara", "चालु गर्नुहोस्"), onOn, Modifier.fillMaxWidth(), Glyph.SHIELD)
    }
    asks.forEach { miss ->
        Gap(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(miss.need.title[LocalLang.current], Modifier.weight(1f), style = Type.strong)
            Pill(if (miss.standing == Standing.STOPPED) t("Khola", "खोल्नुहोस्") else t("Dinu", "दिनुहोस्"), { onGive(miss) }, glyph = Glyph.SETTINGS)
        }
    }
    Gap(12.dp)
    Pill(t("Pachi", "पछि"), onLater, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.CLOSE)
}

@Composable
private fun Answer(result: PanelResult, family: Family, onListen: () -> Unit, onWhy: () -> Unit, onFamily: (Member?) -> Unit) {
    val lang = LocalLang.current
    val outcome = result.outcome
    val bad = outcome.verdict != Verdict.CLEAR
    Panel(when (outcome.verdict) { Verdict.DANGER -> Danger; Verdict.CAREFUL -> Warn; Verdict.CLEAR -> Safe }, padding = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Stamp(50.dp, result.time) { SmallGuard(when (outcome.verdict) { Verdict.DANGER -> Mood.CROSS; Verdict.CAREFUL -> Mood.WARN; Verdict.CLEAR -> Mood.TICK }, 50.dp) }
                Text(
                    when (outcome.verdict) { Verdict.DANGER -> if (result.seen.carded) outcome.headline[lang] else t("YO SCAM HO", "यो ठगी हो"); Verdict.CAREFUL -> t("SAVDHAN", "सावधान"); Verdict.CLEAR -> t("No red flags", "खतरा भेटिएन") },
                    Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Assertive }, style = Type.title,
                )
            }
            if (bad && !result.seen.carded) Text(outcome.headline[lang], style = Type.head)
            outcome.advice.firstOrNull()?.let { Text(it[lang], style = Type.lead) }
            if (bad) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(t("Risk ${outcome.score}/100", "जोखिम ${outcome.score.ne}/१००"), style = Type.strong)
                result.sender?.let { Text(listOf(it.label[lang], it.name).filter(String::isNotBlank).joinToString(": "), style = Type.strong) }
                outcome.reasons.take(3).forEachIndexed { i, it -> Text("• " + it.title[lang], Modifier.arrive(3 + i, result.time), style = Type.body) }
            }
            Column {
                Text(result.from?.let {
                    when (result.seen) { Route.MESSAGE -> t("Message in $it", "$it को सन्देश"); Route.TEXT -> t("$it screen", "$it स्क्रिन"); Route.PICTURE -> t("$it picture", "$it तस्बिर"); Route.FILE -> t("A file, $it", "फाइल, $it"); Route.CALL, Route.SITE -> it }
                } ?: t("What you copied", "तपाईंले कपी गरेको"), style = Type.small, color = LocalTone.current.quiet)
                Text(DateFormat.getTimeFormat(LocalContext.current).format(Date(result.time)), style = Type.small, color = LocalTone.current.quiet)
                if (bad || result.from == null) Text(marked(outcome.payment?.name ?: result.text.replace('\n', ' '), result.marks), style = Type.body, maxLines = if (result.marks.isEmpty()) 2 else 5, overflow = TextOverflow.Ellipsis)
            }
            if (bad) Box(Modifier.nudge(result.time, 900)) { FamilyLine(family, onFamily) }
            Pill(t("Sunnuhos", "सुन्नुहोस्"), onListen, Modifier.fillMaxWidth(), Glyph.SOUND, quiet = true)
            Pill(t("See why", "किन हेर्नुहोस्"), onWhy, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.LIST)
        }
    }
}
