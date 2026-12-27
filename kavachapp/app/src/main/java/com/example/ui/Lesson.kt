package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.learn.Asked
import com.example.learn.Bit
import com.example.learn.Choose
import com.example.learn.Finish
import com.example.learn.LearnStore
import com.example.learn.Learned
import com.example.learn.Lesson
import com.example.learn.Note
import com.example.learn.Order
import com.example.learn.Pairs
import com.example.learn.Round
import com.example.learn.Spot
import com.example.learn.Talk
import com.example.learn.Teach
import com.example.learn.Course
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.random.Random

// One level, from the first card to the stars. All decisions are made by [Round]; this only
// shows them.
@Composable
fun LessonScreen(id: String?, next: (String) -> Unit, back: () -> Unit) {
    val store = LearnStore.get(LocalContext.current)
    val me by store.flow.collectAsStateWithLifecycle()
    val finish by store.finish.collectAsStateWithLifecycle()
    val lesson = Course.lesson(id)
    var begun by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (!begun && lesson != null) store.open(lesson)
        begun = true
        // Locked, unknown, or its last page is gone because Android stopped the app.
        if (lesson == null || (lesson.id !in store.now.rounds && store.finish.value == null)) back()
    }
    LearnTheme(me) {
        Box(Modifier.fillMaxSize().page(), contentAlignment = Alignment.TopCenter) {
            val end = finish?.takeIf { it.lesson == lesson }
            val round = me.rounds[id]
            if (lesson != null && begun) {
                if (end != null) Ending(end, me, { store.close(); next(it) }, { store.restart(lesson) }) { store.close(); back() }
                else if (round != null) Playing(store, me, lesson, round, back)
            }
        }
    }
}

@Composable
private fun Playing(store: LearnStore, me: Learned, lesson: Lesson, round: Round, back: () -> Unit) {
    val view = LocalView.current
    val size = lesson.steps.size
    val still = isStill()
    // The same level in the language of the page. Its questions stand in the same order in all three.
    val words = lesson.said()
    val read = reader()
    Column(Modifier.widthIn(max = 620.dp).fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RoundButton(Glyph.CLOSE, l("Close. Your place is saved.", "Banda. Thau save hunchha.", "बन्द। ठाउँ सेभ हुन्छ।"), back, back = CardTone.surface)
            Bar(round.progress(size), Modifier.weight(1f).semantics { contentDescription = "${minOf(round.turn + 1, size)}/$size" }, high = 12.dp)
            if (LocalDensity.current.fontScale < 1.2f || read == null) Text("${num(minOf(round.turn + 1, size))}/${num(size)}", style = Type.strong, color = PageTone.quiet, maxLines = 1, softWrap = false)
            if (read != null) RoundButton(Glyph.SOUND, l("Read aloud", "Padhera sunau", "पढेर सुनाउनुहोस्"), { round.at(lesson.steps)?.let { at -> read(aloud(Course.lesson(lesson.id, if (words === lesson) com.example.learn.Tongue.EN else com.example.learn.Tongue.NE)!!.steps[at])) } }, back = CardTone.surface)
        }
        if (lesson.boss && me.timer) Timer(round.turn, round.said != null)
        AnimatedContent(round.turn, Modifier.weight(1f), transitionSpec = { fadeIn(tween(if (still) 0 else 200)) togetherWith fadeOut(tween(if (still) 0 else 90)) }, label = "step") { turn ->
            // While one step fades out, only the current one may change anything.
            val here = round.copy(turn = turn, said = round.said.takeIf { turn == round.turn })
            val at = here.at(lesson.steps)
            val step = at?.let(words.steps::get)
            fun answer(right: Boolean) {
                val before = store.now.rounds[lesson.id]
                store.answer(lesson, turn, right)
                if (store.now.rounds[lesson.id] != before) respond(view, store.now, right)
            }
            val go = { store.next(lesson, turn); if (store.finish.value != null && me.sound) Chime.play(view.context, 523.3, 659.3, 784.0, 1046.5) }
            // The first card of a level turns over like a sheet.
            Box(if (turn == 0) Modifier.flip(lesson.id) else Modifier) { when (step) {
                null -> if (here.isBreak(size)) Break(round.missed.size, go) else Box(Modifier.fillMaxSize())
                is Teach -> TeachCard(step, go)
                is Asked -> Question(step, at, here, lesson, ::answer, go)
            } }
        }
    }
}

// Runs down in 30 seconds. When it is empty it only says that there is no hurry.
@Composable
private fun Timer(turn: Int, told: Boolean) {
    val time = remember(turn) { Animatable(0f) }
    LaunchedEffect(turn, told) { if (!told) time.animateTo(1f, tween(((1f - time.value) * 30_000).toInt(), easing = LinearEasing)) }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Bar(1f - time.value, front = Amber, high = 6.dp)
        Text(if (time.value >= 1f) l("Take your time.", "Hatar chhaina.", "हतार छैन।") else l("Stay calm.", "Shanta rahau.", "शान्त रहनुहोस्।"), style = Type.small, color = PageTone.quiet)
    }
}

// The scrolling part of a step. What is below it always stays on the screen.
@Composable
private fun Stage(scroll: androidx.compose.foundation.ScrollState = rememberScrollState(), foot: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
    foot()
}

@Composable
private fun Foot(text: String, glyph: Glyph, enabled: Boolean = true, above: (@Composable () -> Unit)? = null, onClick: () -> Unit) =
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        above?.invoke()
        Pill(text, onClick, Modifier.fillMaxWidth(), glyph, enabled = enabled, go = true)
    }

@Composable
private fun Ask(text: String) = Text(text, Modifier.semantics { heading() }, style = if (text.length > 60) Type.head else Type.ask)

// One idea: a demo that shows it, and two short lines that say it.
@Composable
private fun TeachCard(step: Teach, go: () -> Unit) = Stage(foot = { Foot(l("Got it", "Bujhe", "बुझें"), Glyph.TICK, onClick = go) }) {
    Ask(step.title)
    Message(step.demo, true)
    Panel(padding = 20.dp) {
        step.lines.forEachIndexed { i, line ->
            if (i > 0) Gap(18.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val tone = if (i == 0) SoftWarn else SoftSafe
                Tile(if (i == 0) Glyph.INFO else Glyph.SHIELD, tone.surface, tone.accent)
                Text(line, Modifier.weight(1f), style = Type.lead)
            }
        }
    }
}

// What is read aloud: the question, the message and the answers, the way they stand on the
// page.
internal fun aloud(step: com.example.learn.Step): String = when (step) {
    is Teach -> listOf(step.title, step.demo.text) + step.lines
    is Choose -> listOfNotNull(step.ask, step.note?.text) + if (step.look == Choose.Look.LINK || step.look == Choose.Look.PAY) emptyList() else step.options
    is Spot -> listOf(step.ask, step.note.text)
    is Talk -> listOf(step.ask, step.turns.first().them)
    is Pairs -> listOf(step.ask) + step.pairs.map { it.first }
    is Order -> listOf(step.ask)
}.joinToString(". ")

@Composable
private fun Break(count: Int, go: () -> Unit) = Stage(foot = { Foot(l("Try again", "Pheri try gara", "फेरि प्रयास गर्नुहोस्"), Glyph.AGAIN, onClick = go) }) {
    Gap(30.dp)
    SmallGuard(Mood.CALM, 120.dp, Modifier.align(Alignment.CenterHorizontally))
    Text(l(if (count == 1) "1 question comes back" else "$count questions come back", "$count prashna pheri", "${num(count)} प्रश्न फेरि"), Modifier.fillMaxWidth().semantics { heading() }, style = Type.ask, textAlign = TextAlign.Center)
    Text(l("Mistakes help you learn.", "Galti bata sikinchha.", "गल्तीबाट सिकिन्छ।"), Modifier.fillMaxWidth(), style = Type.body, color = PageTone.quiet, textAlign = TextAlign.Center)
}

// Demo pictures

@Composable
private fun Demo() = Text(l("Demo", "Demo", "डेमो"), Modifier.clip(CircleShape).background(LocalTone.current.well).padding(horizontal = 10.dp, vertical = 4.dp), style = Type.small, color = LocalTone.current.quiet, maxLines = 1, softWrap = false)

@Composable
private fun Sender(from: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val navy = SoftNavy
    Box(Modifier.size(38.dp).clip(CircleShape).background(navy.surface), contentAlignment = Alignment.Center) { Text(from.first { it.isLetterOrDigit() }.uppercase(), style = Type.strong, color = navy.text) }
    val big = LocalDensity.current.fontScale > 1.4f
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(from, style = Type.strong)
        if (big) Demo()
    }
    if (!big) Demo()
}

private val Speech = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp)

// A chat with one message. Its risky words are marked when [told].
@Composable
private fun Message(note: Note, told: Boolean) = Panel(padding = 18.dp) {
    Sender(note.from)
    Gap(12.dp)
    val red = SoftDanger
    val mark = LocalTheme.current.danger
    Text(buildAnnotatedString {
        note.bits.forEach { bit -> if (told && bit.kind == Bit.Kind.FLAG) withStyle(SpanStyle(mark, fontWeight = FontWeight.Bold, background = red.surface)) { append(bit.text) } else append(bit.text) }
    }, Modifier.fillMaxWidth().clip(Speech).background(LocalTone.current.well).padding(horizontal = 16.dp, vertical = 13.dp), style = Type.lead.copy(fontWeight = FontWeight.Medium, lineHeight = Type.lead.fontSize * 1.45f))
}

// What a question is about, as a small picture. It never gives the answer away.
private enum class About(val glyph: Glyph) { CALL(Glyph.INCOMING), LINK(Glyph.GLOBE), CODE(Glyph.KEY), MONEY(Glyph.WALLET), PARCEL(Glyph.PARCEL), QR(Glyph.QR), CALM(Glyph.SHIELD) }

private val HINTS = listOf(
    About.CALL to Regex("\\b(call|calls|caller|calling|phone rings|hang up|officer)\\b"), About.QR to Regex("\\bqr\\b"), About.PARCEL to Regex("parcel|delivery|courier"),
    About.CODE to Regex("\\b(otp|code|codes|pin|password|passwords|sim|login)\\b"), About.LINK to Regex("\\b(link|links|website|address|page|web)\\b"),
    About.MONEY to Regex("money|\\bpay|\\bfee|wallet|\\brs |buyer|refund|prize"),
)

private fun picture(text: String, unit: Int): About = text.lowercase().let { low -> HINTS.firstOrNull { it.second.containsMatchIn(low) }?.first }
    ?: listOf(About.CALM, About.CODE, About.LINK, About.MONEY, About.PARCEL, About.CALL, About.CODE, About.CALM)[(unit - 1).mod(8)]

@Composable
private fun Picture(what: About) = Panel(padding = 18.dp, modifier = Modifier.clearAndSetSemantics {}) {
    val theme = LocalTheme.current
    val tone = LocalTone.current
    val big = LocalDensity.current.fontScale > 1.4f
    val keys: @Composable () -> Unit = {
        listOf(Danger.surface, theme.go).forEach { color ->
            Box(Modifier.size(42.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) { GlyphIcon(if (color == Danger.surface) Glyph.CLOSE else Glyph.PHONE, 20.dp, if (color == Danger.surface) Color.White else theme.onGo) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        when (what) {
            About.CALM -> SmallGuard(Mood.CALM, 54.dp)
            About.QR -> FakeCode("scene", 64.dp)
            else -> Box(Modifier.size(54.dp).clip(CircleShape).background(SoftNavy.surface), contentAlignment = Alignment.Center) { GlyphIcon(what.glyph, 28.dp, SoftNavy.text) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (what) {
                About.CODE -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(6) { Box(Modifier.weight(1f, false).size(26.dp, 30.dp).clip(RoundedCornerShape(8.dp)).background(tone.well), contentAlignment = Alignment.Center) { Box(Modifier.size(7.dp).clip(CircleShape).background(tone.quiet)) } } }
                About.CALL -> if (big) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { keys() }
                About.CALM -> {}
                else -> Column(verticalArrangement = Arrangement.spacedBy(7.dp)) { listOf(.9f, .6f).forEach { Box(Modifier.fillMaxWidth(it).height(9.dp).clip(CircleShape).background(tone.well)) } }
            }
        }
        if (what == About.CALL && !big) keys()
    }
}

// Questions

private enum class Look { IDLE, CHOSEN, RIGHT, WRONG, REST }

@Composable
private fun Question(step: Asked, at: Int, round: Round, lesson: Lesson, answer: (Boolean) -> Unit, go: () -> Unit) {
    val told = round.said != null
    val scroll = rememberScrollState()
    // What was picked so far. It is kept when the phone is turned.
    var picks by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var misses by rememberSaveable { mutableIntStateOf(0) }
    val two = step is Choose && (step.look == Choose.Look.VERDICT || step.look == Choose.Look.TRUTH)
    val check = l("Check", "Check gara", "जाँच्नुहोस्")
    val foot: @Composable () -> Unit = {
        if (told) Feedback(step, round.said == true, go)
        else when (step) {
            // "Scam" and "Real" stand below the message, where they are always in sight.
            is Choose -> Foot(check, Glyph.DONE, picks.isNotEmpty(), if (two) ({ Two(step, picks.firstOrNull()) { picks = listOf(it) } }) else null) { answer(picks.first() == step.right) }
            is Spot -> Foot(check, Glyph.DONE, picks.isNotEmpty()) { answer(step.right(picks.toSet())) }
            is Order -> Foot(check, Glyph.DONE, picks.size == step.steps.size) { answer(picks == step.steps.indices.toList()) }
            is Pairs -> Foot(check, Glyph.DONE, picks.size == step.pairs.size) { answer(misses == 0) }
            is Talk -> Foot(check, Glyph.DONE, picks.size == step.turns.size) { answer(picks.all { it == 0 }) }
        }
    }
    Stage(scroll, foot) {
        if (round.isAgain(lesson.steps.size)) Text(l("Second look", "Dosro patak", "दोस्रो पटक"), style = Type.strong, color = LocalTheme.current.warn)
        Ask(step.ask)
        when (step) {
            is Choose -> {
                step.note?.let { Message(it, told) } ?: if (step.look == Choose.Look.ACTION || step.look == Choose.Look.TRUTH) Picture(picture((lesson.steps[at] as Asked).ask, lesson.unit)) else {}
                if (!two) Options(step, round.options(step, at), picks.firstOrNull(), told) { picks = listOf(it) }
            }
            is Spot -> Flags(step, picks, told) { picks = if (it in picks) picks - it else picks + it }
            is Order -> Ordering(step, round.mixed(step.steps.indices.toList(), at), picks, told) { picks = if (it in picks) picks - it else picks + it }
            is Pairs -> Matching(step, round.mixed(step.pairs.indices.toList(), at), picks, told, { picks = picks + it }) { misses++ }
            is Talk -> Chat(step, round, at, picks) { picks = picks + it }
        }
    }
    // The newest part of a chat is at the bottom.
    if (step is Talk) LaunchedEffect(picks.size, scroll.maxValue) { if (picks.isNotEmpty()) scroll.animateScrollTo(scroll.maxValue) }
}

// Two large buttons next to each other.
@Composable
private fun Two(step: Choose, chosen: Int?, pick: (Int) -> Unit) = Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    step.options.indices.forEach { i ->
        val no = (i == 0) == (step.look == Choose.Look.VERDICT)
        val tone = if (no) SoftDanger else SoftSafe
        val shape = RoundedCornerShape(22.dp)
        Surface(tone) {
            Row(
                Modifier.weight(1f).fillMaxHeight().clip(shape).background(tone.surface).border(if (chosen == i) 3.dp else 1.5.dp, if (chosen == i) tone.accent else tone.line, shape)
                    .selectable(chosen == i, true, Role.RadioButton) { pick(i) }.heightIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                val word: @Composable () -> Unit = { SmallGuard(if (no) Mood.CROSS else Mood.TICK, 34.dp); BasicText(step.options[i], style = Type.head.copy(color = LocalTone.current.text), maxLines = 1, softWrap = false, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(14.sp, Type.head.fontSize, .5.sp)) }
                // Large letters need the whole width, so the picture moves above the word.
                if (LocalDensity.current.fontScale > 1.4f) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { word() } else word()
            }
        }
    }
}

@Composable
private fun Options(step: Choose, order: List<Int>, chosen: Int?, told: Boolean, pick: (Int) -> Unit) {
    order.forEachIndexed { place, i ->
        val look = when {
            !told -> if (chosen == i) Look.CHOSEN else Look.IDLE
            i == step.right -> Look.RIGHT
            i == chosen -> Look.WRONG
            else -> Look.REST
        }
        Answer(look, !told, { pick(i) }, place = place + 1) {
            when (step.look) {
                Choose.Look.LINK -> Address(step.options[i], told)
                Choose.Look.PAY -> Payment(step.options[i])
                else -> Text(step.options[i], style = Type.strong)
            }
        }
    }
    if (step.look == Choose.Look.LINK || step.look == Choose.Look.PAY) Text(l("Demo only", "Demo matra", "डेमो मात्र"), style = Type.small, color = PageTone.quiet)
}

@Composable
private fun Payment(option: String) {
    val (name, amount) = option.split('|')
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f)) {
            Text(l("Pay to", "Paune", "पाउने"), style = Type.small, color = LocalTone.current.quiet)
            Text(name, style = Type.lead)
            Text(amount, style = Type.ask)
        }
        FakeCode(name, 72.dp)
    }
}

// An address as a browser shows it. Afterwards the part that names the owner is marked.
@Composable
private fun Address(address: String, told: Boolean) {
    val host = address.substringBefore('/')
    val names = host.split('.')
    val owner = names.takeLast(if (names.last() == "np" && names.size > 2) 3 else 2).joinToString(".")
    val from = host.length - owner.length
    val quiet = LocalTone.current.quiet
    val big = LocalDensity.current.fontScale > 1.4f
    // An address too long for one line goes on after a dot or a slash, never in the middle of a name.
    fun parts(piece: String) = if (big) piece.replace(".", ".\u200B").replace("/", "/\u200B") else piece
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!big) GlyphIcon(Glyph.GLOBE, 22.dp, quiet)
        Text(buildAnnotatedString {
            if (!told) append(parts(address)) else {
                withStyle(SpanStyle(quiet)) { append(parts(address.take(from))) }
                withStyle(SpanStyle(Warn.text, background = Warn.surface, fontWeight = FontWeight.Bold)) { append(parts(owner)) }
                withStyle(SpanStyle(quiet)) { append(parts(address.drop(host.length))) }
            }
        }, Modifier.weight(1f).semantics { text = AnnotatedString(address) }, style = Type.lead)
    }
}

// Looks like a QR code but holds nothing.
@Composable
private fun FakeCode(name: String, size: Dp) = Canvas(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(Color.White).border(1.dp, LocalTone.current.line, RoundedCornerShape(12.dp)).padding(8.dp)) {
    val cell = this.size.width / 13
    val dice = Random(name.hashCode())
    fun corner(x: Int, y: Int) {
        drawRoundRect(Ink, Offset(x * cell, y * cell), Size(cell * 4, cell * 4), CornerRadius(cell))
        drawRect(Color.White, Offset((x + .8f) * cell, (y + .8f) * cell), Size(cell * 2.4f, cell * 2.4f))
        drawRect(Ink, Offset((x + 1.4f) * cell, (y + 1.4f) * cell), Size(cell * 1.2f, cell * 1.2f))
    }
    for (x in 0..12) for (y in 0..12) if (dice.nextBoolean() && !(x < 5 && y < 5) && !(x > 7 && y < 5) && !(x < 5 && y > 7)) drawRect(Ink, Offset(x * cell, y * cell), Size(cell, cell))
    corner(0, 0); corner(9, 0); corner(0, 9)
}

// One answer: a full-width card with a mark at the start that shows whether it is chosen, right
// or wrong.
@Composable
private fun Answer(look: Look, enabled: Boolean, onClick: () -> Unit, number: Int? = null, place: Int = 0, content: @Composable () -> Unit) {
    val theme = LocalTheme.current
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val line2 = drawn(look, Motion.MOVE)
    val tone = when (look) { Look.CHOSEN -> theme.navy; Look.RIGHT -> theme.softSafe; Look.WRONG -> theme.softDanger; else -> theme.card }
    val line = when (look) { Look.CHOSEN, Look.RIGHT -> theme.go; Look.WRONG -> Danger.surface; else -> tone.line }
    val shape = RoundedCornerShape(22.dp)
    val state = when (look) { Look.RIGHT -> l("Right answer", "Sahi jawaf", "सही जवाफ"); Look.WRONG -> l("Your answer", "Timro jawaf", "तपाईंको जवाफ"); else -> "" }
    Surface(tone) {
        Row(
            Modifier.arrive(place).shake(if (look == Look.WRONG) 1 else 0).press(source, .985f).fillMaxWidth().clip(shape).background(tone.surface)
                .then(if (look == Look.IDLE || look == Look.REST) Modifier.border(1.5.dp, line, shape) else Modifier.border(1.5.dp, tone.line, shape).outlined(line2, line, 22.dp, pulse = look == Look.RIGHT))
                .selectable(look == Look.CHOSEN || look == Look.WRONG, source, androidx.compose.foundation.LocalIndication.current, enabled, Role.RadioButton, onClick = onClick).semantics { if (state.isNotEmpty()) stateDescription = state }
                .heightIn(min = 68.dp).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val filled = look != Look.IDLE && look != Look.REST
            Box(Modifier.size(30.dp).clip(CircleShape).then(if (filled || number != null && number > 0) Modifier.background(if (look == Look.WRONG) Danger.surface else theme.go) else Modifier.border(2.dp, theme.onOff.copy(alpha = .55f), CircleShape)), contentAlignment = Alignment.Center) {
                if (number != null && number > 0) Text("$number", style = Type.strong, color = theme.onGo)
                else if (look == Look.WRONG) DrawnSign(false, 18.dp, Danger.text)
                else if (look == Look.RIGHT || look == Look.CHOSEN && number == null) DrawnSign(true, 18.dp, theme.onGo, wait = 0)
            }
            Box(Modifier.weight(1f)) { content() }
        }
    }
}

// The message as it would stand in a chat. Some of its words can be tapped where they are, in
// the middle of the text.
@Composable
private fun Flags(step: Spot, chosen: List<Int>, told: Boolean, pick: (Int) -> Unit) {
    Panel(padding = 18.dp) {
        Sender(step.note.from)
        Gap(14.dp)
        val theme = LocalTheme.current
        val tone = LocalTone.current
        val red = theme.softDanger
        val yellow = theme.softWarn
        val flagged = l("Red flag", "Khatara", "खतरा")
        val harmless = l("Harmless", "Thik chha", "ठीक छ")
        var layout by remember(step) { mutableStateOf<TextLayoutResult?>(null) }
        val starts = remember(step) { step.note.bits.runningFold(0) { sum, bit -> sum + bit.text.length } }
        val spots = step.note.bits.indices.filter { step.note.bits[it].kind != Bit.Kind.PLAIN }
        // The colour runs over the words like a marker. The words stay where they are.
        val still = isStill()
        val sweeps = spots.associateWith { i -> androidx.compose.animation.core.animateFloatAsState(if (i in chosen || told) 1f else 0f, tween(if (still) 0 else Motion.MOVE, easing = Motion.Out), label = "marker") }
        // Where the words of one piece stand, one box for each line.
        fun boxes(now: TextLayoutResult, i: Int): List<Rect> {
            val from = starts[i]
            val to = starts[i + 1]
            return (now.getLineForOffset(from)..now.getLineForOffset(to - 1)).map { line ->
                val a = maxOf(from, now.getLineStart(line))
                val b = minOf(to, now.getLineEnd(line, true))
                Rect(now.getBoundingBox(a).left, now.getLineTop(line), now.getBoundingBox(maxOf(a, b - 1)).right, now.getLineBottom(line))
            }
        }
        Box(Modifier.fillMaxWidth().clip(Speech).background(tone.well).padding(horizontal = 16.dp, vertical = 8.dp)) {
            val style = Type.lead.copy(fontWeight = FontWeight.Medium, lineHeight = Type.lead.fontSize * 2f)
            Text(
                buildAnnotatedString {
                    step.note.bits.forEachIndexed { i, bit ->
                        val flag = bit.kind == Bit.Kind.FLAG
                        if (if (told) flag else i in chosen) withStyle(SpanStyle(theme.danger)) { append(bit.text) } else append(bit.text)
                    }
                },
                Modifier.drawBehind {
                    val now = layout ?: return@drawBehind
                    val pad = 4.dp.toPx()
                    val round = CornerRadius(9.dp.toPx())
                    spots.forEach { i ->
                        val flag = step.note.bits[i].kind == Bit.Kind.FLAG
                        val on = i in chosen
                        val (back, line) = when {
                            told && flag -> red.surface to Danger.surface
                            told && on -> yellow.surface to Amber
                            told -> return@forEach
                            on -> red.surface to Danger.surface
                            else -> tone.surface to theme.onOff.copy(alpha = .45f)
                        }
                        boxes(now, i).forEach { box ->
                            // Measured from the line the letters stand on, so the stroke stays under them on every line.
                            val base = now.getLineBaseline(now.getLineForVerticalPosition(box.center.y))
                            val em = style.fontSize.toPx()
                            val top = base - em * 1.02f
                            val high = em * 1.5f
                            val far = sweeps.getValue(i).value
                            if (far < 1f) drawRoundRect(tone.surface, Offset(box.left - pad, top), Size(box.width + pad * 2, high), round)
                            if (far > 0f || back == tone.surface) drawRoundRect(back, Offset(box.left - pad, top), Size((box.width + pad * 2) * if (back == tone.surface) 1f else far, high), round)
                            val y = base + em * .34f
                            drawLine(line, Offset(box.left, y), Offset(if (on || told) box.left + box.width * far else box.right, y), (if (on || told) 2.5f else 1.5f).dp.toPx(), StrokeCap.Round)
                        }
                    }
                },
                style = style, onTextLayout = { layout = it },
            )
            val now = layout
            if (now != null) spots.forEach { i ->
                val bit = step.note.bits[i]
                boxes(now, i).forEachIndexed { part, box ->
                    val density = LocalDensity.current
                    Box(
                        Modifier.offset { IntOffset(box.left.toInt(), box.top.toInt()) }.size(with(density) { box.width.toDp() }, with(density) { box.height.toDp() })
                            .then(if (part > 0) Modifier.clearAndSetSemantics {} else Modifier.semantics { text = AnnotatedString(bit.text); if (told) stateDescription = if (bit.kind == Bit.Kind.FLAG) flagged else harmless })
                            .toggleable(i in chosen, remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, !told, Role.Checkbox) { pick(i) },
                    )
                }
            }
        }
    }
    Text(
        if (!told) l("${chosen.size} selected", "${chosen.size} chhaneko", "${num(chosen.size)} छानियो") else if (chosen.any { it !in step.note.flags }) l("Red is a warning. Yellow is harmless.", "Rato khatara. Pahelo thik.", "रातो खतरा। पहेंलो ठीक।") else l("Red is a warning.", "Rato khatara ho.", "रातो खतरा हो।"),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body, color = PageTone.quiet,
    )
}

@Composable
private fun Ordering(step: Order, mixed: List<Int>, picks: List<Int>, told: Boolean, pick: (Int) -> Unit) {
    if (!told) Text(l("Tap first to last", "Pahila dekhi antim thicha", "पहिलोदेखि अन्तिम थिच्नुहोस्"), style = Type.body, color = PageTone.quiet)
    (if (told) step.steps.indices.toList() else mixed).forEach { i ->
        val look = if (told) (if (picks.isEmpty() || picks.getOrNull(i) == i) Look.RIGHT else Look.REST) else if (i in picks) Look.CHOSEN else Look.IDLE
        Answer(look, !told, { pick(i) }, number = if (told) i + 1 else picks.indexOf(i) + 1) { Text(step.steps[i], style = Type.strong) }
    }
}

@Composable
private fun Matching(step: Pairs, mixed: List<Int>, done: List<Int>, told: Boolean, match: (Int) -> Unit, miss: () -> Unit) {
    val theme = LocalTheme.current
    var left by rememberSaveable { mutableStateOf<Int?>(null) }
    var wrong by remember { mutableStateOf<Int?>(null) }
    if (!told) Text(if (left == null && done.size < step.pairs.size) l("Tap one on the left", "Baya tira euta thicha", "बायाँ एउटा थिच्नुहोस्") else if (wrong != null) l("Try another", "Arko try gara", "अर्को प्रयास गर्नुहोस्") else if (left != null) l("Now tap its partner", "Aba jodi thicha", "अब जोडी थिच्नुहोस्") else l("All matched", "Sabai milyo", "सबै मिल्यो"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body, color = PageTone.quiet)
    @Composable
    fun card(i: Int, text: String, chosen: Boolean, bad: Boolean, modifier: Modifier, tap: () -> Unit) {
        val found = i in done || told
        val tone = if (found) theme.softSafe else if (bad) theme.softDanger else if (chosen) theme.navy else theme.card
        val line = if (found || chosen) theme.go else if (bad) Danger.surface else tone.line
        val shape = RoundedCornerShape(20.dp)
        // The same number on both sides shows what belongs together.
        val number = if (told) i + 1 else done.indexOf(i) + 1
        Surface(tone) {
            Column(
                modifier.heightIn(min = 72.dp).clip(shape).background(tone.surface).border(if (found || chosen || bad) 2.5.dp else 1.5.dp, line, shape)
                    .selectable(chosen, !found, Role.Button, onClick = tap).semantics { if (found) stateDescription = "$number" }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                if (found) Box(Modifier.sizeIn(24.dp, 24.dp).clip(CircleShape).background(theme.go).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) { Text("$number", style = Type.small, color = theme.onGo) }
                Text(text, style = Type.strong)
            }
        }
    }
    step.pairs.indices.forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Afterwards the partners stand next to each other.
            val other = if (told) row else mixed[row]
            card(row, step.pairs[row].first, left == row, false, Modifier.weight(1f).fillMaxHeight()) { left = row; wrong = null }
            card(other, step.pairs[other].second, false, wrong == other, Modifier.weight(1f).fillMaxHeight()) {
                val from = left ?: return@card
                if (from == other) { match(other); left = null; wrong = null } else { wrong = other; miss() }
            }
        }
    }
}

@Composable
private fun Chat(step: Talk, round: Round, at: Int, picks: List<Int>, pick: (Int) -> Unit) {
    Panel(padding = 18.dp) { Sender(step.who) }
    step.turns.take(picks.size + 1).forEachIndexed { i, turn ->
        Speak(turn.them, false)
        val picked = picks.getOrNull(i)
        if (picked != null) {
            Speak(if (picked == 0) turn.good else turn.bad, true)
            if (picked != 0) Panel(SoftWarn, padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlyphIcon(Glyph.PAUSE, 24.dp, LocalTheme.current.warn)
                    Column(Modifier.weight(1f)) {
                        Text(l("Pause here", "Yaha roka", "यहाँ रोकिनुहोस्"), style = Type.strong)
                        Text(turn.ifBad, style = Type.body)
                    }
                }
            }
        }
    }
    step.turns.getOrNull(picks.size)?.let { turn ->
        Text(l("Your reply", "Timro jawaf", "तपाईंको जवाफ"), Modifier.padding(top = 6.dp), style = Type.strong, color = PageTone.quiet)
        round.mixedReplies(at, picks.size).forEach { i -> Answer(Look.IDLE, true, { pick(i) }) { Text(if (i == 0) turn.good else turn.bad, style = Type.strong) } }
    }
}

private fun Round.mixedReplies(at: Int, turn: Int) = listOf(0, 1).shuffled(Random(seed * 41 + at * 10 + turn))

@Composable
private fun Speak(text: String, mine: Boolean) = Box(Modifier.fillMaxWidth(), if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
    val tone = if (mine) Hero else CardTone
    val shape = RoundedCornerShape(20.dp, 20.dp, if (mine) 6.dp else 20.dp, if (mine) 20.dp else 6.dp)
    Text(
        text, Modifier.widthIn(max = 340.dp).padding(start = if (mine) 40.dp else 0.dp, end = if (mine) 0.dp else 40.dp).clip(shape).background(tone.surface).border(1.dp, tone.line, shape)
            .semantics { contentDescription = if (mine) "You: $text" else "They write: $text" }.padding(horizontal = 16.dp, vertical = 12.dp),
        style = Type.lead.copy(fontWeight = FontWeight.Medium), color = tone.text,
    )
}

// Comes up from below after every answer: right or not, why, and what to do in real life. It
// leaves more than half of the screen to the question.
@Composable
private fun Feedback(step: Asked, right: Boolean, go: () -> Unit) {
    val theme = LocalTheme.current
    val tone = if (right) theme.softSafe else theme.softDanger
    val still = isStill()
    var up by remember { mutableStateOf(still) }
    LaunchedEffect(Unit) { up = true }
    val most = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * .42f
    AnimatedVisibility(up, enter = slideInVertically(tween(Motion.MOVE, easing = Motion.Out)) { it } + fadeIn(tween(Motion.QUICK))) {
        Surface(tone) {
            val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(tone.surface).navigationBarsPadding().heightIn(max = most).padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 18.dp)) {
                val scroll = rememberScrollState()
                Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(if (right) theme.go else Danger.surface), contentAlignment = Alignment.Center) { DrawnSign(right, 21.dp, if (right) theme.onGo else Danger.text, wait = 160) }
                        Text(if (right) l("Correct!", "Sahi!", "सही!") else l("Not quite", "Milena", "मिलेन"), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Assertive }, style = Type.head, color = if (right) theme.safe else theme.danger)
                    }
                    val faded = drawn(Unit, Motion.MOVE, 200)
                    Text(step.why, Modifier.graphicsLayer { alpha = faded() }, style = Type.lead)
                }
                Gap(18.dp)
                Pill(l("Continue", "Agadi badha", "अगाडि बढ्नुहोस्"), go, Modifier.fillMaxWidth(), Glyph.ARROW, go = right)
            }
        }
    }
}

// The end of a level

@Composable
private fun Ending(end: Finish, me: Learned, next: (String) -> Unit, again: () -> Unit, back: () -> Unit) = Box(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
    val still = isStill()
    val theme = LocalTheme.current
    val opened = end.opened
    Box(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
        Stage(foot = {
            Column(Modifier.arrive(6).fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (opened != null) Pill(l("Next level", "Arko level", "अर्को तह"), { next(opened.id) }, Modifier.fillMaxWidth(), Glyph.ARROW, go = true) else Pill(l("Back", "Farka", "फर्कनुहोस्"), back, Modifier.fillMaxWidth(), Glyph.LEARN, go = true)
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill(l("Again", "Pheri", "फेरि"), again, Modifier.weight(1f).fillMaxHeight(), Glyph.AGAIN, quiet = true, narrow = true)
                    if (opened != null) Pill(l("Back", "Farka", "फर्कने"), back, Modifier.weight(1f).fillMaxHeight(), Glyph.LEARN, quiet = true, narrow = true)
                }
            }
        }) {
            Gap(8.dp)
            val color = if (end.lesson.boss) Crimson else Emerald
            // The seal is stamped, its tick is drawn, and for a whole unit a ring of eight bolts closes around it.
            val stamp = drawn(end.lesson.id, Motion.DRAW, 60)
            val tick = drawn(end.lesson.id, Motion.DRAW, 420)
            val vault = drawn(end.lesson.id, Motion.PARTY - 300, 200)
            Canvas(Modifier.align(Alignment.CenterHorizontally).size(if (end.lesson.boss) 176.dp else 132.dp).graphicsLayer { val s = if (still) 1f else 1f + .24f * (1 - stamp()); scaleX = s; scaleY = s }) {
                val full = size.width
                if (end.lesson.boss) {
                    val r = full * .47f
                    val box = Offset(full / 2 - r, full / 2 - r)
                    drawCircle(theme.off, r, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx()))
                    drawArc(Amber, -90f, 360f * vault(), false, box, Size(r * 2, r * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                    repeat(8) { i -> (-PI / 2 + 2 * PI * i / 8).let { a -> if (vault() * 8 >= i) drawCircle(Amber, 5.5.dp.toPx(), Offset(full / 2 + r * kotlin.math.cos(a).toFloat(), full / 2 + r * kotlin.math.sin(a).toFloat())) } }
                }
                val wide = if (end.lesson.boss) full * .74f else full
                translate((full - wide) / 2, (full - wide) / 2) {
                val middle = Offset(wide / 2, wide / 2)
                drawCircle(color.copy(alpha = .12f), wide * .56f, middle)
                stamp().let { if (it < 1f && !still) drawCircle(color.copy(alpha = .4f * (1 - it)), wide * (.5f + .25f * it), middle, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx())) }
                val body = wide * .7f
                translate((wide - body) / 2, wide * .22f + 6.dp.toPx()) { shield(color.deeper(.4f), body) }
                translate((wide - body) / 2, wide * .22f) { shield(color, body) }
                roof(if (theme.onGo == Color.White) Ink else theme.hero.well, Ink, Offset(wide * .17f, wide * .02f), Size(wide * .66f, wide * .28f))
                translate(wide * .34f, wide * .44f) { sign(true, tick(), Color.White, wide * .32f, 3.4f) }
                }
            }
            Text(if (end.lesson.boss) l("Unit ${end.lesson.unit} complete!", "Unit ${end.lesson.unit} sakiyo!", "एकाइ ${num(end.lesson.unit)} सकियो!") else if (end.again) l("Well practised!", "Ramro abhyas!", "राम्रो अभ्यास!") else l("Level complete!", "Level sakiyo!", "तह सकियो!"), Modifier.fillMaxWidth().semantics { heading() }, style = Type.title, textAlign = TextAlign.Center)
            Row(Modifier.align(Alignment.CenterHorizontally).semantics(mergeDescendants = true) { contentDescription = "${end.stars}/3" }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { i ->
                    val grow = remember { Animatable(if (still) 1f else .2f) }
                    LaunchedEffect(Unit) { if (!still) { kotlinx.coroutines.delay(150L + 180 * i); grow.animateTo(1f, Motion.pop()) } }
                    Filled(Glyph.STAR, if (i == 1) 58.dp else 46.dp, if (i < end.stars) Amber else theme.off, Modifier.scale(grow.value))
                }
            }
            val count = drawn(end.lesson.id, Motion.COUNT, 500)
            val xp by remember { androidx.compose.runtime.derivedStateOf { (end.xp * count()).toInt() } }
            val facts = listOf(Glyph.STAR to "+${num(xp)} XP", Glyph.TICK to "${num(end.right)}/${num(end.lesson.asked)}", Glyph.FLAME to days(end.streak))
            BoxWithConstraints {
                val side = maxWidth / LocalDensity.current.fontScale >= 300.dp
                val fact: @Composable (Pair<Glyph, String>, Modifier) -> kotlin.Unit = { (glyph, text), modifier ->
                    Panel(CardTone, modifier, padding = 18.dp) {
                        val icon: @Composable () -> kotlin.Unit = { if (glyph == Glyph.TICK) GlyphIcon(glyph, 24.dp, theme.safe) else Filled(glyph, 24.dp, Amber, Modifier.nudge(end.lesson.id, if (glyph == Glyph.FLAME) 1100 else 700)) }
                        if (side) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { icon(); Text(text, style = Type.strong, textAlign = TextAlign.Center) }
                        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { icon(); Text(text, style = Type.strong) }
                    }
                }
                if (side) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) { facts.forEach { fact(it, Modifier.weight(1f).fillMaxHeight()) } }
                else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { facts.forEach { fact(it, Modifier) } }
            }
            Panel(padding = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(l("Today: ${end.dayXp} / ${end.goal} XP", "Aja: ${end.dayXp} / ${end.goal} XP", "आज: ${num(end.dayXp)} / ${num(end.goal)} XP"), Modifier.weight(1f), style = Type.strong)
                    if (end.dayXp >= end.goal) DrawnSign(true, 24.dp, theme.safe, end.lesson.id, 1300)
                }
                Gap(10.dp)
                Bar(end.dayXp / end.goal.toFloat() * count(), high = 10.dp)
            }
            end.badges.forEachIndexed { i, badge ->
                Panel(modifier = Modifier.flip(badge, 800 + 120 * i), padding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Medal(badge, true, 52.dp)
                        Column(Modifier.weight(1f)) {
                            Text(l("New badge", "Naya badge", "नयाँ ब्याज"), style = Type.small, color = LocalTone.current.quiet)
                            Text(badge.title(LocalTongue.current), style = Type.head)
                        }
                    }
                }
            }
            if (opened != null) Text(l("Next: ", "Aba: ", "अब: ") + opened.said().title, Modifier.fillMaxWidth(), style = Type.body, color = PageTone.quiet, textAlign = TextAlign.Center)
            if (me.next == null && !end.again) Text(l("All done! Now teach someone.", "Sabai sakiyo! Aba arulai sikau.", "सबै सकियो! अब अरूलाई सिकाउनुहोस्।"), Modifier.fillMaxWidth(), style = Type.lead, color = PageTone.quiet, textAlign = TextAlign.Center)
        }
    }
    if (!still && !end.again) Pieces()
}

// A few pieces of paper fall once. They take no taps and are soon gone.
@Composable
internal fun Pieces(colors: List<Color> = listOf(Emerald, Amber, if (LocalDark.current) Paper else Ink, Emerald.copy(alpha = .6f))) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween(Motion.PARTY, 300, LinearEasing)) }
    if (time.value >= 1f) return
    Canvas(Modifier.fillMaxSize()) {
        val dice = Random(7)
        repeat(22) { i ->
            val x = dice.nextFloat() * size.width
            val start = dice.nextFloat() * .35f
            val side = (7 + dice.nextInt(6)).dp.toPx()
            val spin = 200f + dice.nextInt(260)
            val part = ((time.value - start) / .65f).coerceIn(0f, 1f)
            if (part > 0f && part < 1f) {
                val at = Offset(x + kotlin.math.sin(part * 7f + i) * 14.dp.toPx(), size.height * .75f * part - side)
                rotate(spin * part, at) { drawRect(colors[i % colors.size].let { it.copy(alpha = it.alpha * (1f - part * part)) }, at - Offset(side / 2, side / 3), Size(side, side * .66f)) }
            }
        }
    }
}
