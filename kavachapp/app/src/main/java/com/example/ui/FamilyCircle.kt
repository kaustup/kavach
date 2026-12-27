package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Family
import com.example.data.Member
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

internal fun face(name: String) = FACES[name.trim().lowercase().fold(7) { sum, c -> sum * 31 + c.code }.mod(FACES.size)]

// A round picture made of the first letter. The colour always stays the same for the same name.
@Composable
internal fun Avatar(member: Member, size: Dp, modifier: Modifier = Modifier) = Avatar(member.name, size, modifier)

@Composable
internal fun Avatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    val (back, front) = if (name.isBlank()) LocalTheme.current.off to LocalTheme.current.onOff else face(name)
    Box(modifier.size(size).clip(CircleShape).background(back).border(2.dp, LocalTheme.current.raised.surface, CircleShape), contentAlignment = Alignment.Center) {
        val letter = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase()
        val grown = androidx.compose.ui.platform.LocalDensity.current.fontScale
        if (letter == null) GlyphIcon(Glyph.PERSON, size * .5f, front)
        else Text(letter, style = Type.head.copy(fontSize = Type.head.fontSize * (size / 52.dp) / grown.coerceAtLeast(1f), lineHeight = Type.head.lineHeight * (size / 52.dp) / grown.coerceAtLeast(1f)), color = front, maxLines = 1, softWrap = false)
    }
}

// How long somebody takes to join the circle, in milliseconds, and where each part of it begins
// and ends.
private const val JOIN = 2000f
private fun part(time: Float, from: Int, to: Int) = FastOutSlowInEasing.transform(((time * JOIN - from) / (to - from)).coerceIn(0f, 1f))

// One place on the ring, from the top and clockwise.
private fun place(slot: Int, middle: Float, radius: Float) = (2 * PI * slot / Family.MAX - PI / 2).let { Offset(middle + radius * cos(it).toFloat(), middle + radius * sin(it).toFloat()) }

// The family around the Kavach shield. Every line is somebody who can be asked, and every
// dashed circle is a free place. When [joining] is set, that person's card is folded into the
// shield, turns over and takes its place, and the line to the shield is drawn. A tap anywhere
// ends that at once.
@Composable
internal fun FamilyCircle(family: Family, joining: Long?, leaving: Long?, onAdd: () -> Unit, onPick: (Member) -> Unit, onJoined: () -> Unit) {
    val theme = LocalTheme.current
    val still = isStill()
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val time = remember(joining) { Animatable(if (joining == null || still) 1f else 0f) }
    LaunchedEffect(joining) {
        if (joining == null) return@LaunchedEffect
        if (!still) {
            time.animateTo(.66f, tween((JOIN * .66f).toInt(), easing = LinearEasing))
            tick(view)
            time.animateTo(1f, tween((JOIN * .34f).toInt(), easing = LinearEasing))
        } else tick(view)
        onJoined()
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth().pointerInput(joining) {
            if (joining != null) awaitEachGesture { awaitFirstDown(false, PointerEventPass.Initial); scope.launch { time.snapTo(1f) } }
        },
        contentAlignment = Alignment.TopCenter,
    ) {
        val wide = minOf(maxWidth, 330.dp)
        val node = if (wide < 290.dp) 54.dp else 62.dp
        val grown = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val label = 24.dp * grown.coerceAtLeast(1f)
        val radius = wide / 2 - node / 2 - 6.dp
        Box(Modifier.width(wide).height(wide + label * .6f)) {
            if (family.members.isEmpty() && !still) Floating(Modifier.fillMaxWidth().height(wide))
            Canvas(Modifier.size(wide)) {
                val now = time.value
                val middle = size.width / 2
                val ring = radius.toPx()
                val centre = Offset(middle, middle)
                val full = family.isFull
                drawCircle(theme.road, ring, centre, style = Stroke(3.dp.toPx(), pathEffect = if (full) null else PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 8.dp.toPx()))))
                if (full) drawCircle(theme.walked, ring, centre, style = Stroke(4.dp.toPx()))
                family.members.filter { it.id != leaving }.forEach { member ->
                    val end = place(member.slot, middle, ring)
                    val long = if (member.id == joining) part(now, 1050, 1400) else 1f
                    if (long > 0f) drawLine(theme.safe, centre, centre + (end - centre) * long, (if (member.id == family.primary?.id) 5 else 3).dp.toPx(), StrokeCap.Round)
                }
                if (joining != null) {
                    val pulse = part(now, 1300, 1800)
                    if (pulse > 0f && pulse < 1f) drawCircle(theme.safe.copy(alpha = .55f * (1 - pulse)), ring * (.45f + .6f * pulse), centre, style = Stroke((10 * (1 - pulse) + 1).dp.toPx()))
                }
            }
            repeat(Family.MAX) { slot ->
                val member = family.members.find { it.slot == slot && it.id != leaving }
                val at = place(slot, wide.value / 2, radius.value)
                val box = Modifier.offset(at.x.dp - node / 2, at.y.dp - node / 2)
                if (member == null) {
                    val says = t("Free place. Family add garnu", "खाली ठाउँ। परिवार थप्नुहोस्")
                    Box(box.size(node).clip(CircleShape).background(theme.page.surface).clickable(role = Role.Button, onClick = onAdd).semantics { contentDescription = says }, contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) { drawCircle(theme.onOff.copy(alpha = .6f), size.width / 2 - 2.dp.toPx(), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))) }
                        GlyphIcon(Glyph.PLUS, node * .38f, theme.onOff)
                    }
                } else Node(member, member.id == family.primary?.id, node, label, wide, box, Offset(wide.value / 2 - at.x, wide.value / 2 - at.y), if (member.id == joining) ({ time.value }) else ({ 1f }), { onPick(member) })
            }
            Middle(Modifier.offset(wide / 2 - 48.dp, wide / 2 - 48.dp).size(96.dp), if (joining != null) ({ time.value }) else ({ 1f }))
        }
        if (joining != null && !still) Box(Modifier.width(wide).height(wide)) { Pieces(listOf(Emerald, Amber, theme.hero.surface, theme.walked)) }
    }
}

@Composable
private fun Node(member: Member, first: Boolean, node: Dp, label: Dp, wide: Dp, modifier: Modifier, away: Offset, time: () -> Float, onClick: () -> Unit) {
    val theme = LocalTheme.current
    val says = "${member.name}, ${member.relation.label[LocalLang.current]}" + if (first) t(", first to call", ", पहिलो फोन") else ""
    val mark = node * .36f
    Box(modifier.size(node, node + label).graphicsLayer {
        val now = time()
        val turn = part(now, 380, 700)
        val fly = part(now, 700, 1100)
        translationX = away.x * density * (1 - fly)
        translationY = away.y * density * (1 - fly)
        rotationY = -90f * (1 - turn)
        cameraDistance = 14f * density
        val grow = .7f + .45f * turn - .15f * fly
        scaleX = grow; scaleY = grow
        alpha = if (turn <= 0f) 0f else 1f
    }) {
        Avatar(member, node, Modifier.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = says })
        // The tick means: this number is saved.
        Canvas(Modifier.offset(node - mark * .9f, node - mark * .95f).size(mark)) {
            val drawn = part(time(), 1320, 1650)
            if (drawn <= 0f) return@Canvas
            scale(.6f + .4f * drawn) {
                drawCircle(theme.page.surface, size.width / 2 + 2.dp.toPx())
                if (first) drawCircle(Amber) else drawCircle(theme.go)
                val inner = size.width * .66f
                translate((size.width - inner) / 2, (size.width - inner) / 2) { if (first) filled(Glyph.STAR, Ink, inner) else lined(Glyph.TICK, theme.onGo, inner * drawn.coerceAtLeast(.2f), 3.4f) }
            }
        }
        // The words may be wider than the face.
        Text(
            member.relation.short[LocalLang.current], Modifier.align(Alignment.BottomCenter).wide(wide * .3f).background(theme.page.surface.copy(alpha = .85f), CircleShape),
            style = Type.small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = theme.page.text, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
        )
    }
}

// Lets the word be wider than its place, and keeps it in the middle.
private fun Modifier.wide(max: Dp) = layout { measurable, limits ->
    val word = measurable.measure(androidx.compose.ui.unit.Constraints(maxWidth = max.roundToPx()))
    layout(minOf(word.width, limits.maxWidth), word.height) { word.place((minOf(word.width, limits.maxWidth) - word.width) / 2, 0) }
}

// The sign of Kavach. A new card is folded into it before it comes out as a face.
@Composable
private fun Middle(modifier: Modifier, time: () -> Float) {
    val theme = LocalTheme.current
    Box(modifier.graphicsLayer {
        val taken = part(time(), 250, 420) - part(time(), 420, 700)
        scaleX = 1 + .08f * taken; scaleY = 1 + .08f * taken
    }.clip(CircleShape).background(theme.raised.surface).border(2.dp, theme.raised.line, CircleShape), contentAlignment = Alignment.Center) {
        Image(painterResource(if (LocalDark.current) R.drawable.logo_light else R.drawable.logo), null, Modifier.height(66.dp))
    }
    Canvas(modifier) {
        val fold = part(time(), 0, 380)
        if (time() >= 1f || fold >= 1f) return@Canvas
        // A sheet of paper that is folded twice and disappears into the sign.
        val high = size.height * 1.25f * (1 - fold)
        val across = size.width * 1.1f * (1 - .55f * fold)
        val left = (size.width - across) / 2
        val top = (size.height - high) / 2
        drawRoundRect(theme.raised.surface, Offset(left, top), Size(across, high), CornerRadius(10.dp.toPx()))
        drawRoundRect(theme.raised.line, Offset(left, top), Size(across, high), CornerRadius(10.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        drawRect(theme.shadow.copy(alpha = .16f * fold), Offset(left, top + high / 2), Size(across, high / 2))
        drawLine(theme.raised.line, Offset(left, top + high / 2), Offset(left + across, top + high / 2), 1.5.dp.toPx())
    }
}

// Pale plus signs that drift behind the empty circle: here is room for people.
@Composable
private fun Floating(modifier: Modifier) {
    val color = LocalTheme.current.walked.copy(alpha = .5f)
    val drift = rememberInfiniteTransition(label = "float").animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float")
    Canvas(modifier) {
        listOf(.08f to .1f, .93f to .14f, .3f to .3f, .74f to .32f, .04f to .92f, .95f to .9f).forEachIndexed { i, (x, y) ->
            val at = Offset(size.width * x, size.height * y + (if (i % 2 == 0) 1 else -1) * 7.dp.toPx() * (drift.value - .5f))
            val arm = (4 + i % 3 * 2).dp.toPx()
            drawLine(color, at - Offset(arm, 0f), at + Offset(arm, 0f), 2.5.dp.toPx(), StrokeCap.Round)
            drawLine(color, at - Offset(0f, arm), at + Offset(0f, arm), 2.5.dp.toPx(), StrokeCap.Round)
        }
    }
}

// Shield, line and face, on the red and yellow answers of the widget. The line lights up once
// and the ring beats once.
@Composable
internal fun FamilyLink(member: Member?, modifier: Modifier = Modifier) {
    val theme = LocalTheme.current
    val still = isStill()
    val time = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) time.animateTo(1f, tween(1500, 250, LinearEasing)) }
    Box(modifier.fillMaxWidth().height(64.dp).semantics(mergeDescendants = true) {}) {
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height / 2
            val from = Offset(30.dp.toPx(), y)
            val to = Offset(size.width - 32.dp.toPx(), y)
            drawLine(theme.road, from, to, 4.dp.toPx(), StrokeCap.Round, if (member == null) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 9.dp.toPx())) else null)
            val lit = (time.value / .5f).coerceIn(0f, 1f)
            if (member != null && lit > 0f) drawLine(theme.safe, from, Offset(from.x + (to.x - from.x) * lit, y), 4.dp.toPx(), StrokeCap.Round)
            val beat = ((time.value - .45f) / .55f).coerceIn(0f, 1f)
            if (beat > 0f && beat < 1f) drawCircle(Crimson.copy(alpha = 1 - beat), (26 + 8 * beat).dp.toPx(), to, style = Stroke(4.dp.toPx()))
        }
        SmallGuard(Mood.CALM, 48.dp, Modifier.align(Alignment.CenterStart).offset(4.dp))
        val spot = Modifier.align(Alignment.CenterEnd).offset((-6).dp)
        if (member != null) Avatar(member, 52.dp, spot)
        else Box(spot.size(52.dp).clip(CircleShape).background(theme.card.surface), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawCircle(theme.onOff, size.width / 2 - 2.dp.toPx(), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))) }
            GlyphIcon(Glyph.PLUS, 22.dp, theme.onOff)
        }
    }
}
