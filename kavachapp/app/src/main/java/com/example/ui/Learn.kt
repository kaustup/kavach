package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.learn.Badge
import com.example.learn.Course
import com.example.learn.LearnStore
import com.example.learn.Learned
import com.example.learn.Lesson
import com.example.learn.Stage
import com.example.learn.Tongue
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun days(count: Int) = l(if (count == 1) "1 day" else "$count days", "$count din", "${num(count)} दिन")
@Composable
internal fun Lesson.place() = if (boss) l("Unit $unit, boss level", "Unit $unit, boss level", "एकाइ ${num(unit)}, बोस तह") else l("Unit $unit, level $number", "Unit $unit, level $number", "एकाइ ${num(unit)}, तह ${num(number)}")
// The same level in the language of the page.
@Composable
internal fun Lesson.said() = Course.lesson(id, LocalTongue.current)!!

// English, Roman Nepali or Nepali. Each one is written in itself, so that everybody finds their
// own.
@Composable
internal fun Tongues(chosen: Tongue, modifier: Modifier = Modifier, pick: (Tongue) -> Unit) = Row(modifier.fillMaxWidth().clip(CircleShape).background(CardTone.surface).border(1.dp, CardTone.line, CircleShape).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Tongue.entries.forEach { tongue ->
        val on = tongue == chosen
        val tone = CardTone
        Box(
            Modifier.weight(if (tongue == Tongue.RO) 1.45f else 1f).height(48.dp).clip(CircleShape).background(if (on) (if (LocalDark.current) LocalTheme.current.go else tone.button) else Color.Transparent).selectable(on, role = Role.RadioButton) { pick(tongue) }.padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) { BasicText(tongue.label, style = Type.strong.copy(color = if (!on) tone.text else if (LocalDark.current) LocalTheme.current.onGo else tone.onButton), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(6.sp, Type.strong.fontSize, .5.sp)) }
    }
}

// The Learn tab: how it is going, and the path through all eight units.
@Composable
fun LearnScreen(open: (String) -> Unit) {
    val store = LearnStore.get(LocalContext.current)
    val me by store.flow.collectAsStateWithLifecycle()
    var day by remember { mutableStateOf(LearnStore.today()) }
    LifecycleResumeEffect(Unit) { day = LearnStore.today(); onPauseOrDispose {} }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var drift by remember { mutableFloatStateOf(0f) }
    LearnTheme(me) {
        val still = isStill()
        val follow = remember(still) {
            object : NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (!still) drift += consumed.y * .25f; return Offset.Zero }
            }
        }
        val dot = LocalTheme.current.dots
        val units = Course.units(LocalTongue.current)
        BoxWithConstraints(Modifier.fillMaxSize().page().drawBehind { dots(dot, drift) }.nestedScroll(follow), contentAlignment = Alignment.TopCenter) {
            val high = rowHeight()
            val list = rememberLazyListState()
            // The level that comes next is brought into the middle, once each time it is a new one.
            var shown by rememberSaveable { mutableStateOf(Course.lessons[0].id) }
            val next = me.next
            // The level that was finished a moment ago. Its tick is drawn and the path runs on to the next one.
            val fresh = remember(next?.id) { shown.takeIf { next != null && it != next.id } }
            val half = with(LocalDensity.current) { (maxHeight * .42f).roundToPx() }
            val row = with(LocalDensity.current) { high.roundToPx() }
            LaunchedEffect(next?.id) {
                if (next == null || next.id == shown) return@LaunchedEffect
                shown = next.id
                val at = 2 * next.unit
                val offset = row * (next.number - 1) + row / 2 - half
                if (still) list.scrollToItem(at, offset) else { list.scrollToItem(at, offset - row / 2); list.animateScrollToItem(at, offset) }
            }
            Column(Modifier.widthIn(max = 520.dp).fillMaxSize()) {
                Header(me, day, open)
                Tongues(LocalTongue.current, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) { store.update { me -> me.copy(tongue = it) } }
                Box(Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 128.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
                    item("goal") { Goal(me, day) }
                    units.forEach { unit ->
                        item("unit${unit.number}") { if (fresh != null && next?.unit == unit.number && next.number == 1) Unfold(next.id) { Banner(unit, me, open) } else Banner(unit, me, open) }
                        item("path${unit.number}") { Trail(unit, me, high, fresh) { chosen = it.id } }
                    }
                    item("badges") { Badges(me) }
                    item("end") { Text(if (me.next == null) l("All levels finished!", "Sabai level sakiyo!", "सबै तह सकियो!") else l("All examples are demos.", "Sabai udaharan demo ho.", "सबै उदाहरण डेमो हुन्।"), Modifier.fillMaxWidth().padding(20.dp), style = Type.small, color = PageTone.quiet, textAlign = TextAlign.Center) }
                }
                // Cards slip softly under the title.
                val paper = PageTone.surface
                if (list.canScrollBackward) Box(Modifier.fillMaxWidth().height(22.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(paper, paper.copy(alpha = 0f)))))
                }
            }
            TabFade()
            LevelCard(Course.lesson(chosen), me, { chosen = null }, { chosen = it.id }) { chosen = null; open("lesson/${it.id}") }
        }
    }
}

private fun DrawScope.dots(color: Color, drift: Float) {
    val gap = 26.dp.toPx()
    val r = 1.4.dp.toPx()
    var y = drift.mod(gap) - gap
    while (y < size.height + gap) {
        var x = gap / 2
        while (x < size.width) { drawCircle(color, r, Offset(x, y)); x += gap }
        y += gap
    }
}

// Stays at the top while the path scrolls. The two counts are left out where there is no room;
// the card below has them too.
@Composable
private fun Header(me: Learned, day: Long, open: (String) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp)) {
    val room = maxWidth / LocalDensity.current.fontScale
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(l("Learn", "Sika", "सिक्ने"), Modifier.weight(1f).semantics { heading() }, style = Type.title, maxLines = 1, softWrap = false)
        val streak = me.streakOn(day)
        if (room >= 300.dp) Count(Glyph.FLAME, num(streak), days(streak))
        if (room >= 345.dp) Count(Glyph.STAR, num(me.xp), "${num(me.xp)} XP")
        SkinButton()
        RoundButton(Glyph.SETTINGS, l("Learn options", "Learn settings", "सिक्ने सेटिङ"), { open("learn/options") }, back = CardTone.surface)
    }
}

@Composable
private fun Count(glyph: Glyph, text: String, says: String) = Row(Modifier.semantics(mergeDescendants = true) { contentDescription = says }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    Filled(glyph, 20.dp, Amber)
    Text(text, style = Type.strong, maxLines = 1, softWrap = false)
}

@Composable
private fun Goal(me: Learned, day: Long) = Panel(padding = 20.dp) {
    val today = me.xpOn(day)
    val streak = me.streakOn(day)
    BoxWithConstraints {
        val scale = LocalDensity.current.fontScale
        val tight = maxWidth / scale < 250.dp
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tight) 14.dp else 18.dp)) {
                GoalRing(today, me.goal, if (tight) 68.dp else 84.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(l("Daily goal", "Aja ko goal", "आजको लक्ष्य"), style = Type.small, color = CardTone.quiet)
                    Text("${num(today)} / ${num(me.goal)} XP", style = Type.head)
                    if (today >= me.goal) Text(l("Done today!", "Aja pugyo!", "आज पुग्यो!"), style = Type.strong, color = LocalTheme.current.safe)
                }
            }
            val chips: List<Pair<Glyph, String>> = listOf(Glyph.FLAME to days(streak), Glyph.STAR to "${num(me.xp)} XP")
            val chip: @Composable (Pair<Glyph, String>, Modifier) -> Unit = { (glyph, text), modifier ->
                Row(modifier.clip(RoundedCornerShape(16.dp)).background(CardTone.well).padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Filled(glyph, 20.dp, if (glyph == Glyph.FLAME && streak == 0) LocalTheme.current.onOff.copy(alpha = .5f) else Amber)
                    Text(text, style = Type.strong)
                }
            }
            if (tight) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { chips.forEach { chip(it, Modifier.fillMaxWidth()) } }
            else Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) { chips.forEach { chip(it, Modifier.weight(1f).fillMaxHeight()) } }
        }
    }
}

@Composable
private fun GoalRing(xp: Int, goal: Int, size: Dp) {
    // It closes from where it was seen last, also when that was before a lesson.
    val still = isStill()
    var last by rememberSaveable { mutableFloatStateOf(0f) }
    val ring = remember { Animatable(if (still) (xp.toFloat() / goal).coerceIn(0f, 1f) else last) }
    LaunchedEffect(xp, goal) { last = (xp.toFloat() / goal).coerceIn(0f, 1f); if (still) ring.snapTo(last) else ring.animateTo(last, tween(Motion.COUNT, 200, Motion.Out)) }
    val part = ring.value
    val track = LocalTheme.current.off
    val front = LocalTheme.current.go
    Box(Modifier.size(size).semantics { contentDescription = "$xp / $goal XP" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val wide = 9.dp.toPx()
            val at = Offset(wide / 2, wide / 2)
            val box = Size(this.size.width - wide, this.size.height - wide)
            drawArc(track, 0f, 360f, false, at, box, style = Stroke(wide))
            if (part > 0) drawArc(front, -90f, 360f * part, false, at, box, style = Stroke(wide, cap = StrokeCap.Round))
        }
        if (xp >= goal) GlyphIcon(Glyph.TICK, size * .4f, front) else Filled(Glyph.STAR, size * .38f, Amber)
    }
}

// Units

// The start of a unit, with the roof of the Kavach sign. The unit that is being played leads on
// with one button.
@Composable
private fun Banner(unit: Stage, me: Learned, open: (String) -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val theme = LocalTheme.current
    val isOpen = me.isOpen(unit.lessons.first())
    val done = unit.lessons.count(me::isDone)
    val next = me.next?.takeIf { it.unit == unit.number }
    val tone = if (next != null) Hero else CardTone
    val roof = if (isOpen) (if (LocalDark.current) theme.hero.well else Ink) else theme.off
    Canvas(Modifier.fillMaxWidth(.9f).height(50.dp)) { roof(roof, roof.deeper(.35f), Offset.Zero, size, isOpen) }
    Panel(tone, padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (!isOpen) Tile(Glyph.LOCK, theme.off, theme.onOff) else if (next == null) Tile(Glyph.TICK, Safe.surface, Safe.text) else Tile(sign(unit.number), tone.accent, tone.onAccent)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text(l("Unit ${unit.number}", "Unit ${unit.number}", "एकाइ ${num(unit.number)}"), style = Type.small, color = tone.quiet)
                Text(unit.title, style = Type.head)
            }
        }
        Gap(10.dp)
        Text(if (isOpen) unit.line else l("Finish Unit ${unit.number - 1} first", "Pahila Unit ${unit.number - 1} sakau", "पहिले एकाइ ${num(unit.number - 1)} सक्नुहोस्"), style = Type.body, color = tone.quiet)
        if (isOpen) {
            Gap(16.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bar(done / unit.lessons.size.toFloat(), Modifier.weight(1f), tone.accent, tone.well, 10.dp)
                Text("${num(done)}/${num(unit.lessons.size)}", style = Type.strong, maxLines = 1, softWrap = false)
            }
        }
        if (next != null) {
            Gap(18.dp)
            Pill(if (next.id in me.rounds || me.stars.isNotEmpty()) l("Continue", "Agadi badha", "अगाडि बढ्नुहोस्") else l("Start", "Suru gara", "सुरु गर्नुहोस्"), { open("lesson/${next.id}") }, Modifier.fillMaxWidth(), Glyph.ARROW, go = true)
        }
    }
}

// The path

private val NODE = 72.dp
private val BOSS = 76.dp

@Composable
private fun rowHeight() = 106.dp + 70.dp * (LocalDensity.current.fontScale - 1f).coerceIn(0f, 1.5f)

@Composable
private fun Trail(unit: Stage, me: Learned, high: Dp, fresh: String?, onPick: (Lesson) -> Unit) {
    val theme = LocalTheme.current
    val next = me.next
    BoxWithConstraints(Modifier.fillMaxWidth().height(high * unit.lessons.size + 20.dp)) {
        val wide = maxWidth
        val swing = minOf(wide * .22f, 96.dp) * if (unit.number % 2 == 0) -1f else 1f
        fun x(i: Int) = wide / 2 + swing * sin(PI * (i + .5) / 3).toFloat()
        fun y(i: Int) = high * i + high / 2 + 14.dp
        val walked = unit.lessons.indexOfLast(me::isOpen)
        val grows = fresh != null && next != null && next.unit == unit.number
        val grown = drawn(if (grows) fresh else null, Motion.COUNT, 500)
        Canvas(Modifier.fillMaxSize()) {
            fun road(until: Int) = Path().apply {
                moveTo(size.width / 2, 0f)
                var px = size.width / 2
                var py = 0f
                for (i in 0..until) {
                    val nx = x(i).toPx()
                    val ny = y(i).toPx()
                    val bend = (ny - py) * .5f
                    cubicTo(px, py + bend, nx, ny - bend, nx, ny)
                    px = nx; py = ny
                }
            }
            val steps = PathEffect.dashPathEffect(floatArrayOf(1f, 14.dp.toPx()))
            fun lay(path: Path, color: Color, dot: Color) {
                drawPath(path, color, style = Stroke(22.dp.toPx(), cap = StrokeCap.Round))
                drawPath(path, dot, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, pathEffect = steps))
            }
            lay(road(unit.lessons.lastIndex), theme.road, theme.onOff.copy(alpha = .3f))
            if (walked >= 0) {
                val whole = road(walked)
                if (!grows || grown() >= 1f) lay(whole, theme.walked, theme.safe.copy(alpha = .75f))
                else {
                    // As far as it was, and then on to the new level.
                    val measure = PathMeasure()
                    val before = if (walked > 0) measure.run { setPath(road(walked - 1), false); length } else 0f
                    measure.setPath(whole, false)
                    val piece = Path()
                    measure.getSegment(0f, before + (measure.length - before) * grown(), piece, true)
                    lay(piece, theme.walked, theme.safe.copy(alpha = .75f))
                }
            }
        }
        unit.lessons.forEachIndexed { i, lesson ->
            val big = if (lesson.boss) BOSS else NODE
            val now = lesson.id == next?.id
            val open = me.isOpen(lesson)
            Node(lesson, me, now, lesson.id == fresh, Modifier.offset(x(i) - big / 2, y(i) - big / 2).size(big, big + 6.dp)) { onPick(lesson) }
            // The words stand on the side with more room, so they go left and right in turn with the path.
            val onLeft = x(i) > wide / 2
            val gap = big / 2 + 14.dp
            Column(
                Modifier.offset(if (onLeft) 0.dp else x(i) + gap, y(i) - high / 2).width(if (onLeft) x(i) - gap else wide - x(i) - gap).height(high),
                Arrangement.spacedBy(4.dp, Alignment.CenterVertically), if (onLeft) Alignment.End else Alignment.Start,
            ) {
                Text(lesson.title, style = Type.strong, color = if (open) PageTone.text else PageTone.quiet, textAlign = if (onLeft) TextAlign.End else TextAlign.Start, maxLines = 3)
                if (now) StartSign(l("Next", "Aba yo", "अब यो"))
                val stars = me.stars[lesson.id]
                if (stars != null) Stars(stars, 17.dp, fresh = lesson.id == fresh) else if (lesson.boss && !now) Text(l("Boss level", "Boss level", "बोस तह"), style = Type.small, color = theme.danger)
            }
        }
    }
}

// A small sign beside the level that comes next. The words stand still.
@Composable
private fun StartSign(text: String) {
    val theme = LocalTheme.current
    Text(text, Modifier.clip(CircleShape).background(theme.go).padding(horizontal = 14.dp, vertical = 5.dp), style = Type.strong, color = theme.onGo, maxLines = 1, softWrap = false)
}

@Composable
private fun Node(lesson: Lesson, me: Learned, now: Boolean, fresh: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val theme = LocalTheme.current
    val dark = LocalDark.current
    val done = me.isDone(lesson)
    val open = me.isOpen(lesson)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed) 1f else 0f, tween(Motion.TAP), label = "sink")
    val tick = drawn(if (fresh) lesson.id else null, Motion.DRAW, 200)
    var knocks by remember { mutableStateOf(0) }
    // Only the ring around the next level breathes.
    val breath = if (now && !isStill()) rememberInfiniteTransition(label = "ring").animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "ring").value else .5f
    val face = when { lesson.boss -> if (open) Crimson else theme.danger.copy(alpha = if (dark) .32f else .38f).compositeOver(theme.off); done -> Emerald; now -> if (dark) Color.White else Ink; else -> theme.off }
    val front = when { !open -> if (lesson.boss) Color.White else theme.onOff; done || lesson.boss -> Color.White; dark -> Ink; else -> Color.White }
    val says = "${lesson.place()}, ${lesson.title}, " + when { done -> l("finished, ${me.stars[lesson.id]} of 3 stars", "sakiyo, 3 ma ${me.stars[lesson.id]} star", "सकियो, ३ मा ${num(me.stars[lesson.id] ?: 0)} तारा"); now -> l("next", "aba yo", "अब यो"); else -> l("locked", "lock chha", "बन्द छ") }
    Box(modifier.clip(CircleShape).clickable(source, null, role = Role.Button) { if (!open) knocks++; onClick() }.semantics { contentDescription = says })
    Canvas(modifier.shake(knocks)) {
        val wide = size.width
        val middle = Offset(wide / 2, wide / 2)
        val down = 5.dp.toPx()
        val ring = if (lesson.boss) Crimson else theme.go
        if (now) {
            drawCircle(ring.copy(alpha = .16f), wide / 2 + (6 + 5 * breath).dp.toPx(), middle)
            if (!lesson.boss) drawCircle(ring, wide / 2 + 3.dp.toPx(), middle, style = Stroke(4.dp.toPx()))
        }
        if (lesson.boss) {
            val body = wide * .86f
            val left = (wide - body) / 2
            translate(left, wide * .12f + down) { shield(face.deeper(.4f), body) }
            translate(left, wide * .12f + down * sink) {
                shield(face, body)
                val icon = body * .44f
                translate((body - icon) / 2, body * .27f) { if (done) sign(true, if (fresh) tick() else 1f, front, icon, 3.2f) else if (open) filled(Glyph.STAR, front, icon) else lined(Glyph.LOCK, front, icon) }
            }
            return@Canvas
        }
        val r = wide / 2 - (if (now) 4 else 1).dp.toPx()
        drawCircle(lerp(face, if (dark && now) theme.onOff else Ink, if (open) .38f else .16f), r, middle.copy(y = middle.y + down * if (now) .5f else 1f))
        translate(0f, down * sink * .8f) {
            drawCircle(face, r, middle)
            if (done) drawCircle(Color.White.copy(alpha = .28f), r * .82f, middle, style = Stroke(2.dp.toPx()))
            val icon = wide * .42f
            translate((wide - icon) / 2, (wide - icon) / 2) { when { done -> sign(true, if (fresh) tick() else 1f, front, icon, 3.2f); open -> filled(Glyph.STAR, front, icon); else -> lined(Glyph.LOCK, front, icon) } }
        }
    }
}

// Badges

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Badges(me: Learned) = Panel(modifier = Modifier.padding(top = 28.dp), padding = 20.dp) {
    var shown by rememberSaveable { mutableStateOf<Badge?>(null) }
    val earned = Badge.entries.count { it.isEarned(me) }
    Text(l("Badges", "Badge", "ब्याज"), Modifier.semantics { heading() }, style = Type.head)
    Text("${num(earned)}/${num(Badge.entries.size)}", style = Type.body, color = CardTone.quiet)
    Gap(12.dp)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Badge.entries.forEach { badge ->
            val has = badge.isEarned(me)
            val says = "${badge.title(LocalTongue.current)}, ${if (has) l("earned", "paayau", "पाउनुभयो") else l("not yet", "baki chha", "बाँकी छ")}. ${badge.how(LocalTongue.current)}"
            Box(
                Modifier.clip(RoundedCornerShape(18.dp)).background(if (shown == badge) CardTone.well else Color.Transparent).clickable(role = Role.Button) { shown = badge.takeIf { shown != it } }
                    .semantics { contentDescription = says }.padding(6.dp),
            ) { Medal(badge, has, 50.dp) }
        }
    }
    shown?.let { badge ->
        Gap(10.dp)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardTone.well).padding(14.dp)) {
            Text(badge.title(LocalTongue.current), style = Type.strong)
            Text(badge.how(LocalTongue.current), style = Type.body, color = CardTone.quiet)
        }
    }
}

@Composable
internal fun Medal(badge: Badge, has: Boolean, size: Dp) {
    val theme = LocalTheme.current
    val gold = badge == Badge.PERFECT || badge == Badge.THREE
    val color = if (!has) theme.off else if (gold) Amber else Emerald
    val glyph = when (badge) { Badge.FIRST -> Glyph.LEARN; Badge.PERFECT -> Glyph.STAR; Badge.THREE -> Glyph.FLAME; else -> sign(badge.unit) }
    Canvas(Modifier.size(size)) {
        val wide = this.size.width
        if (has) translate(0f, wide * .05f) { shield(color.deeper(.35f), wide * .94f) }
        shield(color, wide * .94f)
        translate(wide * .25f, wide * .22f) { lined(glyph, if (!has) theme.onOff.copy(alpha = .7f) else if (gold) Ink else Color.White, wide * .45f, 2.5f) }
    }
}

// A level, before it starts

@Composable
private fun LevelCard(lesson: Lesson?, me: Learned, close: () -> Unit, pick: (Lesson) -> Unit, start: (Lesson) -> Unit) {
    var last by remember { mutableStateOf(lesson) }
    if (lesson != null) last = lesson
    BackHandler(lesson != null, close)
    val quick = if (isStill()) 0 else 200
    AnimatedVisibility(lesson != null, enter = fadeIn(tween(quick)), exit = fadeOut(tween(quick))) {
        Box(Modifier.fillMaxSize().background(LocalTheme.current.veil).clickable(remember { MutableInteractionSource() }, null, onClickLabel = l("Close", "Banda", "बन्द"), onClick = close))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(lesson != null, enter = slideInVertically(tween(quick)) { it / 3 } + fadeIn(tween(quick)), exit = slideOutVertically(tween(quick)) { it / 3 } + fadeOut(tween(quick))) {
            val shown = last ?: return@AnimatedVisibility
            val open = me.isOpen(shown)
            val stars = me.stars[shown.id]
            Panel(CardTone, Modifier.statusBarsPadding().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp).widthIn(max = 480.dp), padding = 0.dp) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(shown.place(), style = Type.strong, color = if (shown.boss) LocalTheme.current.danger else LocalTheme.current.safe)
                    Text(shown.said().title, Modifier.semantics { heading() }, style = Type.ask)
                    val before = me.next
                    if (!open) Text(l("Finish the last level first", "Pahila aghillo level sakau", "पहिले अघिल्लो तह सक्नुहोस्"), style = Type.body, color = CardTone.quiet)
                    if (stars != null) Stars(stars, 26.dp)
                    Gap(6.dp)
                    if (open) Pill(when { shown.id in me.rounds -> l("Continue", "Agadi badha", "अगाडि बढ्नुहोस्"); stars != null -> l("Play again", "Pheri khela", "फेरि खेल्नुहोस्"); else -> l("Start", "Suru gara", "सुरु गर्नुहोस्") }, { start(shown) }, Modifier.fillMaxWidth(), if (stars != null) Glyph.AGAIN else Glyph.ARROW, go = true)
                    else if (before != null) Pill(l("Go there", "Tyaha jau", "त्यहाँ जानुहोस्"), { pick(before) }, Modifier.fillMaxWidth(), Glyph.ARROW, go = true)
                    Pill(l("Close", "Banda", "बन्द"), close, Modifier.fillMaxWidth(), Glyph.CLOSE, quiet = true)
                }
            }
        }
    }
}

// The switches of Learn. They are kept here so that the settings of the app stay as they are.
@Composable
fun LearnOptions(back: () -> Unit) {
    val context = LocalContext.current
    val store = LearnStore.get(LocalContext.current)
    val me by store.flow.collectAsStateWithLifecycle()
    var sure by remember { mutableStateOf(false) }
    LearnTheme(me) {
        Page(l("Learn options", "Learn settings", "सिक्ने सेटिङ"), back) {
            Panel {
                Text(l("Language", "Bhasa", "भाषा"), style = Type.head)
                Gap(14.dp)
                Tongues(LocalTongue.current) { store.update { me -> me.copy(tongue = it) } }
            }
            Panel {
                Text(l("Daily goal", "Aja ko goal", "आजको लक्ष्य"), style = Type.head)
                Gap(14.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { listOf(20, 40, 60).forEach { goal -> Pill(num(goal), { store.update { it.copy(goal = goal) } }, Modifier.weight(1f), quiet = me.goal != goal, narrow = true) } }
            }
            Panel {
                ActionRow(Glyph.SEARCH, l("Large text", "Thulo akshar", "ठूला अक्षर"), onClick = { store.update { it.copy(large = !it.large) } }, on = me.large)
                ActionRow(Glyph.SOUND, l("Sounds", "Awaj", "आवाज"), onClick = { store.update { it.copy(sound = !it.sound) } }, on = me.sound)
                ActionRow(Glyph.DEVICE, l("Vibration", "Vibration", "कम्पन"), onClick = { store.update { it.copy(buzz = !it.buzz) } }, on = me.buzz)
                ActionRow(Glyph.PAUSE, l("Less motion", "Kam animation", "कम एनिमेसन"), onClick = { com.example.data.SettingsStore.get(context).update { it.copy(calm = !it.calm) } }, on = LocalCalm.current)
                ActionRow(Glyph.FLAME, l("Boss timer", "Boss timer", "बोस टाइमर"), onClick = { store.update { it.copy(timer = !it.timer) } }, on = me.timer)
            }
            Pill(if (sure) l("Delete all progress?", "Sabai progress metaune?", "सबै प्रगति मेट्ने?") else l("Reset progress", "Progress reset", "प्रगति रिसेट"), { if (sure) store.reset(); sure = !sure }, Modifier.fillMaxWidth(), Glyph.TRASH, quiet = !sure)
            Text(l("Saved on this phone only", "Yo phone ma matra save hunchha", "यो फोनमा मात्र सेभ हुन्छ"), style = Type.small, color = PageTone.quiet)
        }
    }
}
