package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.example.data.Reason
import com.example.guard.Missing
import com.example.guard.Newest
import com.example.guard.SiteActions
import com.example.guard.Standing
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CallKind
import com.example.data.Caller
import com.example.data.Mark
import com.example.data.PhoneNumber
import com.example.data.Sent
import com.example.data.T
import com.example.data.Topic
import com.example.data.Verdict
import com.example.guard.CallActions
import com.example.guard.FileActions
import com.example.guard.Phase
import com.example.guard.Scan
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

// Which edge a card folds out of.
val LocalLeft = staticCompositionLocalOf { false }

// Pushing a card back into its edge closes it. Null where a card only lies on a page.
val LocalSwipe = staticCompositionLocalOf<(() -> Unit)?> { null }

// Colour of the rail at the edge of a card, and of its shield.
internal val Verdict.signal @Composable get() = when (this) { Verdict.DANGER -> Crimson; Verdict.CAREFUL -> Amber; Verdict.CLEAR -> Emerald }

// The side tab, folded out: a sheet of paper with a coloured rail at its left. It slides in
// once and then stands still. Very large letters are held back a little here, because the card
// must leave the app below in sight. Kavach itself shows them in full.
@Composable
internal fun SideCard(rail: Color, content: @Composable ColumnScope.() -> Unit) {
    val still = isStill()
    val away = remember { Animatable(1f) }
    val from = if (LocalLeft.current) -1f else 1f
    LaunchedEffect(Unit) { away.animateTo(0f, tween(if (still) 150 else 220, easing = Motion.Out)) }
    val shape = RoundedCornerShape(24.dp)
    val density = LocalDensity.current
    val swipe by rememberUpdatedState(LocalSwipe.current)
    var pushed by remember { mutableFloatStateOf(0f) }
    var wide by remember { mutableIntStateOf(1) }
    val drag = rememberDraggableState { pushed = if (from > 0) (pushed + it).coerceAtLeast(0f) else (pushed + it).coerceAtMost(0f) }
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
        Surface(RaisedTone) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp).graphicsLayer { if (still) alpha = 1f - away.value else translationX = size.width * away.value * from; translationX += pushed }.onSizeChanged { wide = it.width }
                    .draggable(drag, Orientation.Horizontal, enabled = swipe != null, onDragStopped = { speed -> if (pushed * from > wide * .3f || speed * from > 900 * density.density) swipe?.invoke() else animate(pushed, 0f) { now, _ -> pushed = now } })
                    .shadow(10.dp, shape).clip(shape).background(LocalTone.current.surface).border(1.dp, LocalTone.current.line, shape)
                    .drawBehind { drawRect(rail, size = Size(6.dp.toPx(), size.height)) },
            ) { Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 7.dp, bottom = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
        }
    }
}

// The first two lines of every card: sign, one or two words, a way out, and below them what it
// is about.
@Composable
internal fun CardHead(words: String, line: String?, onClose: () -> Unit, demo: Boolean = false, sign: @Composable () -> Unit) = Column {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        sign()
        BasicText(words, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Assertive }, style = Type.head.copy(color = LocalTone.current.text), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(13.sp, Type.head.fontSize, .5.sp))
        if (demo) Text("Demo", style = Type.tab, color = LocalTone.current.quiet)
        RoundButton(Glyph.CLOSE, t("Close", "बन्द"), onClose, back = Color.Transparent)
    }
    if (line != null) Text(line, Modifier.fillMaxWidth(), style = Type.tab.copy(fontSize = 13.sp), color = LocalTone.current.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

// The shield of a card in a circle with a breath of its colour.
@Composable
internal fun CardSign(verdict: Verdict) = Box(Modifier.size(38.dp).clip(CircleShape).background(verdict.signal.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
    SmallGuard(when (verdict) { Verdict.DANGER -> Mood.CROSS; Verdict.CAREFUL -> Mood.WARN; Verdict.CLEAR -> Mood.TICK }, 26.dp, fill = verdict.signal, face = if (verdict == Verdict.CAREFUL) Ink else Color.White)
}

// At most three, on one line. One that does not fit whole is left out, never cut.
@Composable
internal fun CardChips(words: List<T>, verdict: Verdict) {
    if (words.isEmpty()) return
    Layout({ words.take(3).forEach { Text(it[LocalLang.current], Modifier.clip(CircleShape).background(verdict.signal.copy(alpha = .18f)).padding(horizontal = 10.dp, vertical = 5.dp), style = Type.tab.copy(fontSize = 13.sp), maxLines = 1, softWrap = false) } }, Modifier.fillMaxWidth()) { all, room ->
        val gap = 6.dp.roundToPx()
        var x = 0
        val placed = all.map { it.measure(Constraints()) }.mapNotNull { one -> if (x + one.width > room.maxWidth) null else (x to one).also { x += one.width + gap } }
        layout(room.maxWidth, placed.maxOfOrNull { it.second.height } ?: 0) { placed.forEach { (at, one) -> one.place(at, 0) } }
    }
}

// Buttons side by side that always keep their whole word: the first is filled, the second has a
// line around it, the last is only its word.
@Composable
internal fun ButtonRow(vararg buttons: Pair<String, () -> Unit>, glyphs: List<Glyph> = emptyList()) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    buttons.forEachIndexed { i, (word, act) ->
        val tone = LocalTone.current
        val source = remember { MutableInteractionSource() }
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier.weight(1f).press(source).height(44.dp).clip(shape).background(if (i == 0) tone.button else Color.Transparent)
                .then(if (i == 1) Modifier.border(1.5.dp, tone.quiet, shape) else Modifier)
                .clickable(source, ripple(), role = Role.Button, onClick = act).padding(horizontal = 6.dp), contentAlignment = Alignment.Center,
        ) { Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            glyphs.getOrNull(i)?.let { GlyphIcon(it, 17.dp, if (i == 0) tone.onButton else tone.text) }
            BasicText(word, style = Type.strong.copy(color = if (i == 0) tone.onButton else tone.text, textAlign = TextAlign.Center), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(9.sp, 15.sp, .5.sp)) } }
    }
}

// What the card says about something that was found.
class Warned(val words: T, val verdict: Verdict, val line: String, val chips: List<T>) {
    companion object {
        // The long reasons in two or three words. What has no short form is told behind
        // "Details".
        internal val SHORT = listOf(
            "Asks secret code" to T("OTP nadinu", "OTP नदिनुहोस्"), "Never share it" to T("OTP nadinu", "OTP नदिनुहोस्"),
            "PIN to receive" to T("PIN nahalnu", "PIN नहाल्नुहोस्"), "Wants phone control" to T("App nahalnu", "एप नहाल्नुहोस्"), "Downloads an app" to T("App nahalnu", "एप नहाल्नुहोस्"),
            "Threatens" to T("Dhamki chha", "धम्की छ"), "Says you won" to T("Inam fake chha", "नक्कली इनाम"), "Fake prize" to T("Inam fake chha", "नक्कली इनाम"),
            "Wants money first" to T("Paisa nadinu", "पैसा नदिनुहोस्"), "Friend needs money" to T("Paisa nadinu", "पैसा नदिनुहोस्"), "Parcel fee" to T("Paisa nadinu", "पैसा नदिनुहोस्"), "Fee for loan" to T("Paisa nadinu", "पैसा नदिनुहोस्"),
            "Too much money" to T("Fake kaam", "नक्कली काम"), "Offers easy" to T("Fake kaam", "नक्कली काम"),
            "Scam-like" to T("Shankaspad", "शंकास्पद"), "Easy loan" to T("Fake rin", "नक्कली ऋण"), "Refund trick" to T("Paisa nadinu", "पैसा नदिनुहोस्"), "Claims to be support" to T("Fake support", "नक्कली सपोर्ट"), "Moves the chat" to T("Chat nagara", "च्याट नगर्नुहोस्"),
            "Receiver changed" to T("QR hera", "QR हेर्नुहोस्"), "You do not know" to T("Unknown manche", "अपरिचित"), 
            "QR may be" to T("QR hera", "QR हेर्नुहोस्"), "Personal account" to T("Naam hera", "नाम हेर्नुहोस्"), "Amount already" to T("Amount hera", "रकम हेर्नुहोस्"),
            "Rushes" to T("Hatar nagara", "हतार नगर्नुहोस्"), "Account threat" to T("Khata dhamki", "खाताको धम्की"),
            "Asks for login" to T("Login nagara", "लगइन नगर्नुहोस्"), "Bait words" to T("Link nathicha", "लिंक नथिच्नुहोस्"), "Ends in" to T("Link nathicha", "लिंक नथिच्नुहोस्"), "Hides" to T("Link nathicha", "लिंक नथिच्नुहोस्"),
            "Hidden address" to T("Link nathicha", "लिंक नथिच्नुहोस्"), "Uses" to T("Link nathicha", "लिंक नथिच्नुहोस्"), "Number, no name" to T("Link nathicha", "लिंक नथिच्नुहोस्"), "Free website" to T("Link nathicha", "लिंक नथिच्नुहोस्"),
        )

        internal fun short(reason: Reason): T? {
            val title = reason.title.en
            if (title.startsWith("Pretends to be ")) return title.removePrefix("Pretends to be ").let { T("Fake $it", "नक्कली $it") }
            if (title.contains("reported", ignoreCase = true)) return T("Report bhayeko", "रिपोर्ट भएको")
            return SHORT.firstOrNull { title.startsWith(it.first) }?.second
        }

        fun of(found: Newest): Warned {
            val outcome = found.outcome
            val carded = found.seen.carded && found.verdict == Verdict.DANGER
            val words = if (found.verdict == Verdict.CAREFUL) T("SAVDHAN", "सावधान") else if (carded && outcome != null) outcome.headline else T("SCAM!", "ठगी!")
            val chips = outcome?.reasons.orEmpty().mapNotNull { if (carded) it.title else short(it) }.distinct().take(3)
            return Warned(words, found.verdict, found.site ?: if (carded) found.text else found.sender?.name?.takeIf(String::isNotBlank) ?: found.app, chips.ifEmpty { listOf(T("Family lai sodhnu", "परिवारलाई सोध्नुहोस्")) })
        }
    }
}

// A warning beside the tab. [onIdle] folds it back when nobody touches it.
@Composable
fun WarnCard(warned: Warned, actions: SiteActions, onIdle: (() -> Unit)? = null, demo: Boolean = false) {
    if (onIdle != null) Away(onIdle)
    SideCard(warned.verdict.signal) {
        CardHead(warned.words[LocalLang.current], warned.line, actions.close, demo) { CardSign(warned.verdict) }
        CardChips(warned.chips, warned.verdict)
        ButtonRow(t("Family", "परिवार") to actions.family, t("Details", "विवरण") to actions.open, t("Bandha", "बन्द") to actions.close, glyphs = listOf(Glyph.PEOPLE, Glyph.INFO, Glyph.CLOSE))
    }
}

// Six seconds, or as long as somebody who uses a screen reader has asked for.
@Composable
internal fun Away(onIdle: () -> Unit) {
    val patience = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(6_000, containsIcons = true, containsText = true, containsControls = true) ?: 6_000
    LaunchedEffect(Unit) { delay(patience); onIdle() }
}

// The guard is off: what is missing, and the button that gives it.
@Composable
fun OffCard(missing: List<Missing>, onGive: (Missing) -> Unit, onLater: () -> Unit) = SideCard(LocalTheme.current.quietRail) {
    val asks = missing.filter { it.standing != Standing.PAUSED }
    CardHead("OFF", if (asks.isEmpty()) t("Timile rokeko", "तपाईंले रोक्नुभएको") else t("Permission chainchha", "अनुमति चाहिन्छ"), onLater) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(LocalTone.current.well), contentAlignment = Alignment.Center) { SmallGuard(Mood.ASLEEP, 26.dp, fill = LocalTone.current.quiet, face = LocalTone.current.surface) }
    }
    // One thing at a time: the button gives the first one that is missing, and the card names them all.
    CardChips(asks.map { it.need.title }, Verdict.CAREFUL)
    missing.firstOrNull { it.standing != Standing.PAUSED }.let { miss ->
        val word = if (miss == null) t("On gara", "चालु गर्नुहोस्") else if (miss.standing == Standing.STOPPED) t("Khola", "खोल्नुहोस्") else t("Dinu", "दिनुहोस्")
        ButtonRow(word to { (miss ?: missing.firstOrNull())?.let(onGive) ?: Unit }, t("Pachi", "पछि") to onLater, glyphs = listOf(Glyph.POWER, Glyph.CLOSE))
    }
}

// What Kavach is doing with a new file, and then what it found. [installing] when the phone's
// install page is open below.
@Composable
fun FileCard(scans: StateFlow<Scan>, onClose: () -> Unit, actions: FileActions, installing: Boolean = false) {
    val scan by scans.collectAsState()
    val saved = scan.saved
    val report = saved?.report
    val lang = LocalLang.current
    val view = LocalView.current
    var asking by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(report != null, scan.failed) {
        if (report != null) tick(view)
        // Good news leaves by itself. A warning folds back into the coloured tab, except on the install page, where Android hides the tab.
        if (scan.failed != null || report?.verdict == Verdict.CLEAR) { delay(6000); onClose() }
    }
    if (report != null && report.verdict != Verdict.CLEAR && !installing) Away(actions.rest)
    SideCard(report?.verdict?.signal ?: LocalTheme.current.quietRail) {
        CardHead(report?.headline?.get(lang) ?: t("File check", "फाइल जाँच"), scan.name, onClose) {
            if (report != null) CardSign(report.verdict) else ScanShield((scan.step.ordinal + 1) / 4f, null, 38.dp, busy = scan.failed == null)
        }
        if (scan.failed != null) Text(scan.failed!![lang], style = Type.body)
        else if (report == null) Rail(scan.step)
        else Unfold(saved) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (report.verdict != Verdict.CLEAR) CardChips(report.reasons.map { it.title }, report.verdict)
                when {
                    gone == true -> Text(t("Deleted.", "मेटियो।"), style = Type.strong)
                    asking -> {
                        Text(t("Delete file?", "फाइल मेट्ने?"), style = Type.strong)
                        ButtonRow(t("Yes, delete", "हो, मेट्ने") to { gone = actions.delete(saved); asking = false }, t("No", "होइन") to { asking = false })
                    }
                    else -> {
                        if (gone == false) Text(t("Not deleted. Use the Files app.", "मेटिएन। Files एप प्रयोग गर्नुहोस्।"), style = Type.strong)
                        Text(if (report.verdict == Verdict.CLEAR) report.advice[lang] else if (installing) t("Tap Cancel below.", "तल Cancel थिच्नुहोस्।") else t("Do not install", "इन्स्टल नगर्नुहोस्"), style = Type.strong)
                        if (report.verdict != Verdict.CLEAR) ButtonRow(
                            *listOfNotNull(
                                if (installing) t("Go back", "फर्कनुहोस्") to actions.stop else null,
                                if (saved.path.isNotEmpty() && gone == null) t("Delete", "मेट्ने") to { asking = true } else null,
                                t("Family", "परिवार") to actions.family,
                                "Details" to { actions.open(saved) },
                            ).take(3).toTypedArray(),
                        )
                    }
                }
            }
        }
    }
}

// Who is calling while it rings, and the question afterwards how it was.
@Composable
fun CallCard(caller: Caller, phases: StateFlow<Phase>, actions: CallActions, onClose: () -> Unit, demo: Boolean = false, coach: CoachActions = CoachActions(), always: Boolean = false) {
    val phase by phases.collectAsState()
    if (phase == Phase.TALKING && (always || caller.verdict != Verdict.CLEAR)) {
        val talk by com.example.guard.CallTalk.flow.collectAsState()
        return CoachCard(talk, coach, onClose, demo)
    }
    val lang = LocalLang.current
    val over = phase == Phase.OVER
    SideCard(if (over) LocalTheme.current.quietRail else caller.verdict.signal) {
        CardHead(
            if (over) t("How was it?", "कस्तो थियो?") else caller.name ?: caller.title[lang],
            if (caller.name != null) caller.title[lang] else caller.number?.display ?: t("No number shown", "नम्बर देखाइएको छैन"), onClose, demo,
        ) {
            Pulse(phase == Phase.RINGING && caller.verdict != Verdict.CLEAR, caller.verdict == Verdict.DANGER, caller.verdict.signal, 46.dp) {
                if (caller.name != null) Avatar(caller.name, 38.dp) else CardSign(if (over) Verdict.CLEAR else caller.verdict)
            }
        }
        if (!over) {
            CardChips(caller.chips, caller.verdict)
            if (caller.verdict != Verdict.CLEAR) Blocker(caller.number, actions, t("Family", "परिवार") to actions.family)
        } else Unfold(phase) { AfterCall(caller.number, actions, onClose) }
    }
}

// The block button, with the truth about what it did.
@Composable
private fun Blocker(number: PhoneNumber?, actions: CallActions, vararg more: Pair<String, () -> Unit>) {
    val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf<T?>(null) }
    said?.let { Text(it[LocalLang.current], Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong) }
    val buttons = listOfNotNull(
        if (number != null && number.type != PhoneNumber.Type.SHORT && said == null) t("Block", "ब्लक") to {
            scope.launch {
                said = when (actions.block()) {
                    true -> T("Blocked.", "ब्लक भयो।")
                    false -> T("Saved. Turn on call blocking.", "राखियो। कल ब्लकिङ चालु गर्नुहोस्।")
                    null -> T("Could not block it.", "ब्लक गर्न सकिएन।")
                }
            }
            Unit
        } else null, *more,
    )
    if (buttons.isNotEmpty()) ButtonRow(*buttons.toTypedArray())
}

// Scam, spam or safe, what it was about, and only then a report.
@Composable
internal fun AfterCall(number: PhoneNumber?, actions: CallActions, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val lang = LocalLang.current
    val view = LocalView.current
    var mark by remember { mutableStateOf<Mark?>(null) }
    var topic by remember { mutableStateOf<Topic?>(null) }
    var said by remember { mutableStateOf<T?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        said?.let {
            Text(it[lang], Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong)
            Blocker(number.takeIf { mark != Mark.SAFE }, actions, t("Done", "भयो") to onDone)
            return@Column
        }
        Choice(Mark.entries, mark, { it.label[lang] }) { mark = it }
        if (mark == Mark.SCAM || mark == Mark.SPAM) {
            Text(t("They wanted?", "के खोजे?"), style = Type.strong)
            Choice(Topic.entries, topic, { it.label[lang] }) { topic = if (topic == it) null else it }
        }
        val chosen = mark
        if (chosen != null) Pill(t("Save", "राख्नुहोस्"), {
            if (!actions.mark(chosen, topic)) said = T("Could not save it.", "राख्न सकिएन।")
            else {
                tick(view)
                said = T("Saved on this phone.", "यही फोनमा राखियो।")
                val share = actions.share
                if (chosen == Mark.SCAM && share != null) scope.launch {
                    said = when (share(topic)) {
                        Sent.OK -> T("Saved and shared.", "राखियो र साझा भयो।")
                        Sent.LATER -> T("Saved. Shared later.", "राखियो। पछि साझा हुन्छ।")
                        else -> T("Saved. Not shared.", "राखियो। साझा भएन।")
                    }
                }
            }
        }, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun <V> Choice(all: List<V>, chosen: V?, word: @Composable (V) -> String, onPick: (V) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    all.forEach { one ->
        val on = one == chosen
        val tone = LocalTone.current
        Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) tone.button else tone.well).selectable(on, role = Role.RadioButton) { onPick(one) }.padding(horizontal = 4.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
            BasicText(word(one), style = Type.strong.copy(color = if (on) tone.onButton else tone.text, textAlign = TextAlign.Center), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(9.sp, Type.strong.fontSize, .5.sp))
        }
    }
}

// A made-up number nobody can have, only for the demonstration.
internal val DEMO_CALLER = Caller(PhoneNumber.parse("9800000000"), CallKind.UNKNOWN, people = 3)
