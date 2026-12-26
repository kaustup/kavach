package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The guard's outline in a 100 x 100 box, the same one the website uses. */
const val GUARD_PATH = "M50 9C61 17 74 21 87 21V48C87 70 72 85 50 92C28 85 13 70 13 48V21C26 21 39 17 50 9Z"
private fun path(data: String) = PathParser().parsePathString(data).toPath()
private val GuardShape by lazy { path(GUARD_PATH) }
private val Tick by lazy { path("M30 49.5 44 63 70 35") }

enum class Mood { CALM, WORRIED, ASLEEP, TICK, WARN, CROSS }

private fun DrawScope.guard(fill: Color, face: Color, mood: Mood, open: Float = 1f, drawn: Float = 1f) {
    drawPath(GuardShape, fill)
    drawPath(GuardShape, fill, style = Stroke(6f, join = StrokeJoin.Round))
    val line = Stroke(11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun stroke(a: Offset, b: Offset, width: Float = 11f) = drawLine(face, a, b, width, StrokeCap.Round)
    fun eyes(y: Float, height: Float) = listOf(35.5f, 64.5f).forEach { x ->
        val h = (height * open).coerceAtLeast(3f)
        drawRoundRect(face, Offset(x - 4.5f, y - h / 2), Size(9f, h), CornerRadius(4.5f))
    }
    when (mood) {
        Mood.CALM -> eyes(45.5f, 19f)
        Mood.WORRIED -> {
            eyes(47f, 14f)
            stroke(Offset(28f, 35f), Offset(39f, 31f), 5f)
            stroke(Offset(72f, 35f), Offset(61f, 31f), 5f)
            stroke(Offset(44f, 67f), Offset(56f, 67f), 6f)
        }
        Mood.ASLEEP -> {
            stroke(Offset(29f, 48f), Offset(41f, 48f), 7f)
            stroke(Offset(59f, 48f), Offset(71f, 48f), 7f)
        }
        Mood.TICK -> if (drawn >= 1f) drawPath(Tick, face, style = line) else {
            // The short arm first, then the long one.
            val corner = Offset(44f, 63f)
            val first = (drawn / .4f).coerceIn(0f, 1f)
            stroke(Offset(30f, 49.5f), Offset(30f + 14f * first, 49.5f + 13.5f * first))
            if (drawn > .4f) ((drawn - .4f) / .6f).let { stroke(corner, Offset(44f + 26f * it, 63f - 28f * it)) }
        }
        Mood.WARN -> {
            stroke(Offset(50f, 30f), Offset(50f, 30f + 22f * drawn))
            stroke(Offset(50f, 70f), Offset(50f, 70.1f))
        }
        Mood.CROSS -> {
            stroke(Offset(36f, 34f), Offset(36f + 28f * drawn, 34f + 28f * drawn))
            stroke(Offset(64f, 34f), Offset(64f - 28f * drawn, 34f + 28f * drawn))
        }
    }
}

/** The guard, Kavach's mascot. It breathes and blinks, and shows a verdict on its face. */
@Composable
fun Guard(mood: Mood, size: Dp, modifier: Modifier = Modifier, fill: Color = SkyBlue, face: Color = Ink) {
    val life = rememberInfiniteTransition(label = "guard")
    val time by life.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "time")
    val enter = remember(mood) { Animatable(0f) }
    LaunchedEffect(mood) { enter.animateTo(1f, tween(650, delayMillis = 150)) }
    Canvas(modifier.size(size)) {
        val blink = if (time in .9f..1f) abs((time - .95f) / .05f) else 1f
        val bob = sin(time * 2 * PI).toFloat() * 2.2f
        withTransform({
            scale(this@Canvas.size.width / 100f, this@Canvas.size.width / 100f, Offset.Zero)
            translate(0f, bob)
            if (mood == Mood.CROSS) rotate(sin(enter.value * PI * 6).toFloat() * 9f * (1f - enter.value), Offset(50f, 50f))
        }) { guard(fill, face, mood, blink, enter.value) }
    }
}

/** A guard that stands still, for lists and buttons. */
@Composable
fun SmallGuard(mood: Mood, size: Dp, modifier: Modifier = Modifier, fill: Color = SkyBlue, face: Color = Ink) {
    Canvas(modifier.size(size)) {
        withTransform({ scale(this@Canvas.size.width / 100f, this@Canvas.size.width / 100f, Offset.Zero) }) { guard(fill, face, mood) }
    }
}

private val Slate = Color(0xFF2B333A)
private val Grey = Color(0xFF87939A)
private val Navy = Color(0xFF0D2A57)

/**
 * The ribbon from the website: messages, codes and calls travel around it. They are grey on the left,
 * and come out checked on the right.
 */
@Composable
fun RibbonScene(modifier: Modifier = Modifier) {
    val turn = rememberInfiniteTransition(label = "ribbon")
    val time by turn.animateFloat(0f, 1f, infiniteRepeatable(tween(36_000, easing = LinearEasing)), label = "turn")
    Canvas(modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        val center = Offset(w / 2, h / 2)
        fun blob(color: Color, x: Float, y: Float, rx: Float, ry: Float) =
            drawOval(color, Offset(x * w - rx * w, y * h - ry * h), Size(rx * 2 * w, ry * 2 * h))
        blob(Color(0xFFFF7D5C), .02f, .0f, .30f, .20f)
        blob(Color(0xFFFFD46B), .98f, .02f, .28f, .22f)
        blob(Color(0xFFFFD46B), .02f, 1.0f, .30f, .18f)
        blob(Color(0xFFFF7D5C), .98f, 1.0f, .30f, .20f)
        val band = Stroke(w * .15f)
        fun swoosh(color: Color, y1: Float, y2: Float) = drawPath(
            Path().apply {
                moveTo(-.1f * w, y1 * h)
                cubicTo(.35f * w, y1 * h, .65f * w, y2 * h, 1.1f * w, y2 * h)
            },
            color, style = band,
        )
        swoosh(Color(0xFF132F63), .28f, .72f)
        swoosh(Color(0xFF4A3B10), .78f, .34f)
        swoosh(Color(0xFF5A2418), .50f, .56f)

        val rx = w * .515f
        val ry = h * .43f
        val wide = w * .085f
        fun point(a: Double) = Offset(center.x + rx * cos(a).toFloat(), center.y + ry * sin(a).toFloat())
        // The ribbon turns over at the top and bottom, where it narrows to nothing.
        fun narrow(a: Double) = (abs(cos(a)) * 2.6).coerceAtMost(1.0).let { it * it * (3 - 2 * it) }.toFloat()
        fun half(from: Double, color: Color) {
            val outer = ArrayList<Offset>()
            val inner = ArrayList<Offset>()
            for (i in 0..160) {
                val a = from + PI * i / 160
                val p = point(a)
                val nx = (cos(a) / rx).toFloat()
                val ny = (sin(a) / ry).toFloat()
                val length = kotlin.math.hypot(nx, ny)
                val half = wide * narrow(a)
                outer += Offset(p.x + nx / length * half, p.y + ny / length * half)
                inner += Offset(p.x - nx / length * half, p.y - ny / length * half)
            }
            drawPath(
                Path().apply {
                    moveTo(outer[0].x, outer[0].y)
                    outer.forEach { lineTo(it.x, it.y) }
                    inner.asReversed().forEach { lineTo(it.x, it.y) }
                    close()
                },
                color,
            )
        }
        half(PI / 2, Slate)
        half(-PI / 2, Royal)

        for (i in 0 until ITEMS) {
            val a = 2 * PI * (time + i / ITEMS.toDouble()) - PI / 2
            val lit = cos(a) > 0
            val p = point(a)
            // Tilted along the ribbon, but only half as much, so the marks stay readable.
            val along = Math.toDegrees(atan2(ry * cos(a), -rx * sin(a))).toFloat()
            val tilt = (if (lit) along - 90f else along + 90f) * .45f
            val unit = wide * 1.35f / 100f
            withTransform({
                translate(p.x, p.y)
                rotate(tilt, Offset.Zero)
                scale(unit, unit * narrow(a), Offset.Zero)
                translate(-50f, -50f)
            }) { item(i % 4, lit) }
        }
    }
}

private const val ITEMS = 12

/** One thing on the ribbon, in a 100 x 100 box: a message, a code, a call or the guard itself. */
private fun DrawScope.item(kind: Int, lit: Boolean) {
    val tile = if (lit) SkyBlue else Grey
    val mark = if (lit) Navy else Slate
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(mark, Offset(x1, y1), Offset(x2, y2), 9f, StrokeCap.Round)
    fun tick() {
        line(34f, 48f, 45f, 59f)
        line(45f, 59f, 66f, 36f)
    }
    when (kind) {
        0 -> guard(tile, mark, if (lit) Mood.TICK else Mood.CALM)
        1 -> {
            drawRoundRect(tile, Offset(4f, 12f), Size(92f, 68f), CornerRadius(24f))
            drawPath(Path().apply { moveTo(20f, 70f); lineTo(22f, 98f); lineTo(50f, 76f); close() }, tile)
            if (lit) tick() else { line(28f, 38f, 72f, 38f); line(28f, 56f, 56f, 56f) }
        }
        2 -> {
            drawRoundRect(tile, Offset(-14f, 22f), Size(128f, 56f), CornerRadius(26f))
            listOf(8f, 36f, 64f, 92f).forEach { drawCircle(mark, 8f, Offset(it, 50f)) }
        }
        else -> {
            drawRoundRect(tile, Offset(20f, -4f), Size(60f, 108f), CornerRadius(17f))
            if (lit) tick() else { line(40f, 42f, 40f, 50f); line(60f, 42f, 60f, 50f) }
            line(44f, 90f, 56f, 90f)
        }
    }
}
