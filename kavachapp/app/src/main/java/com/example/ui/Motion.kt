package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalView
import androidx.core.view.drawToBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.Lang
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

// How everything in Kavach moves. Paper is the idea behind it: sheets slide, fold and turn,
// seals are stamped, lines are drawn. Whoever asks for less motion gets a fade in its place,
// and nothing here ever waits for an animation to end before it takes a tap. Times are in
// milliseconds.
internal object Motion {
    // A finger goes down.
    const val TAP = 90
    // Something leaves, or a colour changes.
    const val QUICK = 160
    // Something comes in or changes its place.
    const val MOVE = 280
    // A tick, a cross or a ring is drawn.
    const val DRAW = 420
    // A sheet unfolds or a card turns over.
    const val FOLD = 380
    // Numbers count up.
    const val COUNT = 900
    // The end of a level, or Safe Mode going on. Nothing takes longer.
    const val PARTY = 1300
    // The wait between two things that come one after the other.
    const val STEP = 55

    // Fast at first, then it settles. For everything that comes in.
    val Out = CubicBezierEasing(.16f, 1f, .3f, 1f)
    val Even = FastOutSlowInEasing

    // Buttons, switches and the side tab. It gives a little, but it does not bounce about.
    fun <V> press(): FiniteAnimationSpec<V> = spring(.72f, 900f)
    fun <V> slide(): FiniteAnimationSpec<V> = spring(.82f, 420f)
    fun <V> pop(): FiniteAnimationSpec<V> = spring(.62f, 520f)

    // The part of a longer movement that lies between [from] and [to], as 0 to 1.
    fun part(time: Float, from: Float, to: Float) = Even.transform(((time - from) / (to - from)).coerceIn(0f, 1f))
}

// Sinks a little while pressed. The tap itself counts at once.
@Composable
internal fun Modifier.press(source: InteractionSource, to: Float = .97f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val still = isStill()
    val scale by animateFloatAsState(if (pressed && !still) to else 1f, Motion.press(), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

// Runs from 0 to 1 once for every new [key]. It is 1 at once for people who want no motion.
@Composable
internal fun drawn(key: Any?, millis: Int = Motion.DRAW, wait: Int = 0): () -> Float {
    val still = isStill()
    val part = remember(key) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(key) { if (!still) part.animateTo(1f, tween(millis, wait, Motion.Even)) }
    return { part.value }
}

// Cards of a page come up one after the other the first time it is seen, and then never again.
// Without motion they fade in.
@Composable
internal fun Modifier.arrive(place: Int, key: Any? = Unit): Modifier {
    var seen by rememberSaveable(key) { mutableStateOf(false) }
    val still = isStill()
    val part = remember(key) { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(key) { if (!seen) { seen = true; part.animateTo(1f, tween(Motion.MOVE, Motion.STEP * place.coerceAtMost(6), Motion.Out)) } }
    return graphicsLayer { alpha = part.value; if (!still) translationY = 18.dp.toPx() * (1 - part.value) }
}

// A sheet of paper that turns over from its left edge, for the first card of a lesson and new
// badges.
@Composable
internal fun Modifier.flip(key: Any?, wait: Int = 0): Modifier {
    val part = drawn(key, Motion.FOLD, wait)
    return graphicsLayer {
        transformOrigin = TransformOrigin(.5f, .5f)
        rotationY = -78f * (1 - part())
        cameraDistance = 16f * density
        alpha = (part() * 1.8f).coerceAtMost(1f)
    }
}

// Two pixels to the left and right, for "not that one". Nobody is shaken about.
@Composable
internal fun Modifier.shake(count: Int): Modifier {
    val still = isStill()
    val time = remember { Animatable(1f) }
    LaunchedEffect(count) { if (count > 0 && !still) { time.snapTo(0f); time.animateTo(1f, tween(Motion.MOVE, easing = LinearEasing)) } }
    return graphicsLayer { translationX = if (time.value < 1f) sin(time.value * PI * 6).toFloat() * 2.dp.toPx() * (1 - time.value) else 0f }
}

// Grows once by a tenth and comes back, when something was added.
@Composable
internal fun Modifier.pop(count: Int): Modifier {
    val still = isStill()
    val scale = remember { Animatable(1f) }
    var last by remember { mutableStateOf(count) }
    LaunchedEffect(count) { if (count > last && !still) { scale.snapTo(1.14f); scale.animateTo(1f, Motion.pop()) }; last = count }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

// A number that counts to its new value. With a new [replay] that is not null it starts from
// nothing again.
@Composable
internal fun counted(value: Int, replay: Any? = Unit): () -> Int {
    val still = isStill()
    val shown = remember { Animatable(value.toFloat()) }
    var last by remember { mutableStateOf(replay) }
    LaunchedEffect(value, replay) {
        if (still) { shown.snapTo(value.toFloat()); return@LaunchedEffect }
        if (last != replay) { last = replay; if (replay != null) shown.snapTo(0f) }
        if (shown.value != value.toFloat()) shown.animateTo(value.toFloat(), tween(Motion.COUNT, easing = Motion.Out))
    }
    return { if (shown.isRunning) shown.value.toInt() else value }
}

// 517,694 or ५१७,६९४.
internal fun grouped(number: Int, lang: Lang) = "%,d".format(java.util.Locale.US, number).let { if (lang == Lang.NE) it.map { c -> if (c.isDigit()) '०' + (c - '0') else c }.joinToString("") else it }

private val Measure = PathMeasure()

// The first [part] of [path], as if a pen was drawing it. A path with several lines is drawn
// line by line.
internal fun DrawScope.traced(path: Path, part: Float, color: Color, thick: Float) {
    val style = Stroke(thick, cap = StrokeCap.Round, join = StrokeJoin.Round)
    if (part >= 1f) { drawPath(path, color, style = style); return }
    if (part <= 0f) return
    val piece = Path()
    Measure.setPath(path, false)
    Measure.getSegment(0f, Measure.length * part, piece, true)
    drawPath(piece, color, style = style)
}

private val TickPath by lazy { Path().apply { moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f) } }
private val Cross1 by lazy { Path().apply { moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f) } }
private val Cross2 by lazy { Path().apply { moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f) } }

// A tick or a cross in a 24 x 24 box, drawn up to [part].
internal fun DrawScope.sign(good: Boolean, part: Float, color: Color, wide: Float, thick: Float = 2.6f) = withTransform({ scale(wide / 24f, wide / 24f, Offset.Zero) }) {
    if (good) traced(TickPath, part, color, thick)
    else { traced(Cross1, part * 2, color, thick); traced(Cross2, part * 2 - 1, color, thick) }
}

@Composable
internal fun DrawnSign(good: Boolean, size: Dp, color: Color, key: Any? = good, wait: Int = 80, modifier: Modifier = Modifier) {
    val part = drawn(key, Motion.DRAW, wait)
    Canvas(modifier.size(size)) { sign(good, part(), color, this.size.width) }
}

// Grows a little and comes back, once, to say "this one".
@Composable
internal fun Modifier.nudge(key: Any?, wait: Int = 0): Modifier {
    val part = drawn(key, Motion.DRAW, wait)
    val still = isStill()
    return graphicsLayer { val s = if (still) 1f else 1f + .045f * sin(part() * PI).toFloat(); scaleX = s; scaleY = s }
}

// A line that is drawn around a card once, from its upper left corner. With [pulse] a second,
// wider one fades out behind it.
internal fun Modifier.outlined(part: () -> Float, color: Color, round: Dp, wide: Dp = 2.5.dp, pulse: Boolean = false) = drawWithCache {
    val half = wide.toPx() / 2
    val path = Path().apply { addRoundRect(RoundRect(half, half, size.width - half, size.height - half, CornerRadius(round.toPx() - half))) }
    onDrawWithContent {
        drawContent()
        val now = part()
        if (pulse && now > 0f && now < 1f) drawPath(path, color.copy(alpha = .45f * (1 - now)), style = Stroke(wide.toPx() * 4))
        traced(path, now, color, wide.toPx())
    }
}

// Changes the theme behind a circle that grows from where it was tapped. Outside the app itself
// the change is simply made.
internal val LocalReveal = staticCompositionLocalOf<(Offset, () -> Unit) -> Unit> { { _, change -> change() } }

// Keeps a picture of the old theme on top and opens a hole in it. It takes no taps. Without
// motion the picture fades.
@Composable
internal fun Reveal(content: @Composable () -> Unit) {
    val view = LocalView.current
    val still = isStill()
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var from by remember { mutableStateOf(Offset.Zero) }
    var part by remember { mutableFloatStateOf(1f) }
    val reveal = remember(view) {
        { at: Offset, change: () -> Unit ->
            val shot = runCatching { view.drawToBitmap().asImageBitmap() }.getOrNull()
            part = 0f; from = at; old = shot
            change()
            scope.launch { try { animate(0f, 1f, animationSpec = tween(Motion.DRAW, easing = Motion.Even)) { now, _ -> part = now } } finally { if (old === shot) old = null } }
            Unit
        }
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalReveal provides reveal, content = content)
        old?.let { picture ->
            Canvas(Modifier.fillMaxSize()) {
                if (still) drawImage(picture, alpha = 1 - part)
                else {
                    val far = hypot(maxOf(from.x, size.width - from.x), maxOf(from.y, size.height - from.y))
                    clipPath(Path().apply { addOval(Rect(from, far * part)) }, ClipOp.Difference) { drawImage(picture) }
                }
            }
        }
    }
}
