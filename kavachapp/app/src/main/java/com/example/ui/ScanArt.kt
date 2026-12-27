package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.T
import com.example.data.Verdict
import com.example.data.ne
import com.example.guard.Stage

// The guard in a ring. While something is checked a radar beam goes round and the ring fills to
// [part]. With [verdict] the ring closes and the guard shows the answer.
@Composable
internal fun ScanShield(part: Float, verdict: Verdict?, size: Dp, modifier: Modifier = Modifier, busy: Boolean = verdict == null) {
    val still = isStill()
    val filled by animateFloatAsState(if (verdict != null) 1f else part, tween(if (still) 0 else 420, easing = FastOutSlowInEasing), label = "ring")
    val beam = if (busy && !still) rememberInfiniteTransition(label = "radar").animateFloat(0f, 360f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "radar") else null
    val color = if (verdict == null) LocalTheme.current.safe else LocalTone.current.text
    val track = LocalTone.current.well
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val wide = this.size.width * .06f
            val box = Size(this.size.width - wide, this.size.height - wide)
            val at = Offset(wide / 2, wide / 2)
            beam?.let { turn -> rotate(turn.value) { drawCircle(Brush.sweepGradient(0f to color.copy(alpha = 0f), .7f to color.copy(alpha = 0f), 1f to color.copy(alpha = .45f)), this.size.width / 2 - wide) } }
            drawArc(track, 0f, 360f, false, at, box, style = Stroke(wide))
            drawArc(color, -90f, 360f * filled.coerceIn(0f, 1f), false, at, box, style = Stroke(wide, cap = StrokeCap.Round))
        }
        SmallGuard(when (verdict) { null -> Mood.CALM; Verdict.DANGER -> Mood.CROSS; Verdict.CAREFUL -> Mood.WARN; Verdict.CLEAR -> Mood.TICK }, size * .66f)
    }
}

// The four steps of a file check, joined by a line that fills. The words themselves stand
// still.
@Composable
internal fun Rail(step: Stage) {
    val lang = LocalLang.current
    val tone = LocalTone.current
    val go = LocalTheme.current.go
    val onGo = LocalTheme.current.onGo
    val far by animateFloatAsState(step.ordinal / 3f, tween(if (isStill()) 0 else 320), label = "rail")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val from = size.width / 8
            val long = size.width * 3 / 4
            val y = size.height / 2
            drawLine(tone.well, Offset(from, y), Offset(from + long, y), 4.dp.toPx(), StrokeCap.Round)
            if (far > 0) drawLine(go, Offset(from, y), Offset(from + long * far, y), 4.dp.toPx(), StrokeCap.Round)
            repeat(4) { i ->
                val at = Offset(from + long * i / 3, y)
                drawCircle(if (i <= step.ordinal) go else tone.well, 8.dp.toPx(), at)
                // A step gets its tick when the line has left it.
                val done = if (i == 3 && step == Stage.RESULT) far * 3 - 2 else far * 3 - i
                if (done > 0) translate(at.x - 5.5.dp.toPx(), at.y - 5.5.dp.toPx()) { sign(true, (done * 2).coerceAtMost(1f), onGo, 11.dp.toPx(), 3.4f) }
            }
        }
        Row {
            Stage.entries.forEach {
                BasicText(it.label[lang], Modifier.weight(1f).padding(horizontal = 2.dp), Type.small.copy(color = if (it.ordinal <= step.ordinal) tone.text else tone.quiet, textAlign = TextAlign.Center), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, Type.small.fontSize, .5.sp))
            }
        }
    }
}

// A result that unfolds from its upper edge, like a sheet of paper. Without motion it is simply
// there.
@Composable
internal fun Unfold(key: Any?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val still = isStill()
    val open = remember(key) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(key) { if (!still) open.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
    Box(modifier.graphicsLayer {
        transformOrigin = TransformOrigin(.5f, 0f)
        rotationX = -70f * (1 - open.value)
        cameraDistance = 14f * density
        alpha = (open.value * 2).coerceAtMost(1f)
    }) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(words: List<T>, modifier: Modifier = Modifier) = FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    words.forEach { Text(it[LocalLang.current], Modifier.clip(CircleShape).background(LocalTone.current.well).padding(horizontal = 12.dp, vertical = 7.dp), style = Type.small) }
}

// The score of the phone. It counts up once, and a radar beam goes round while Kavach looks.
@Composable
internal fun ScoreRing(percent: Int?, busy: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val still = isStill()
    val shown = remember { Animatable(if (still) (percent ?: 0).toFloat() else 0f) }
    LaunchedEffect(percent, busy) {
        val to = if (busy) 0f else (percent ?: 0).toFloat()
        if (still) shown.snapTo(to) else shown.animateTo(to, tween(if (busy) 250 else 900, easing = FastOutSlowInEasing))
    }
    val radar = if (busy && !still) rememberInfiniteTransition(label = "radar").animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "radar") else remember { mutableFloatStateOf(0f) }
    val theme = LocalTheme.current
    val tone = LocalTone.current
    val color = when { percent == null || percent >= 80 -> theme.safe; percent >= 50 -> theme.warn; else -> theme.danger }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val wide = this.size.width * .085f
            val at = Offset(wide / 2, wide / 2)
            val box = Size(this.size.width - wide, this.size.height - wide)
            if (busy && !still) {
                rotate(radar.value * 360) { drawCircle(Brush.sweepGradient(.0f to theme.safe.copy(alpha = 0f), .65f to theme.safe.copy(alpha = 0f), 1f to theme.safe.copy(alpha = .4f)), this.size.width / 2 - wide) }
                repeat(2) { i -> ((radar.value + i * .5f) % 1f).let { drawCircle(theme.safe.copy(alpha = .5f * (1 - it)), (this.size.width / 2 - wide) * it, style = Stroke(2.dp.toPx())) } }
            }
            drawArc(tone.well, 0f, 360f, false, at, box, style = Stroke(wide))
            if (shown.value > 0) drawArc(color, -90f, 3.6f * shown.value, false, at, box, style = Stroke(wide, cap = if (shown.value < 100) StrokeCap.Round else StrokeCap.Butt))
        }
        if (busy) SmallGuard(Mood.CALM, size * .5f)
        else BasicText(
            percent?.let { shown.value.toInt().let { n -> t("$n%", "${n.ne}%") } } ?: "–", Modifier.padding(horizontal = size * .16f), Type.huge.copy(color = tone.text, textAlign = TextAlign.Center), maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(12.sp, if (size > 120.dp) 40.sp else 24.sp, .5.sp),
        )
    }
}

// Rings that go out from somebody who calls. Fast and red for a scam, slow for a stranger, none
// for a friend.
@Composable
internal fun Pulse(on: Boolean, fast: Boolean, color: Color, size: Dp, content: @Composable () -> Unit) {
    val beat = if (on && !isStill()) rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(if (fast) 900 else 1900, easing = LinearEasing)), label = "pulse") else null
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val most = this.size.width / 2
            if (beat == null) drawCircle(color.copy(alpha = .5f), most * .9f, style = Stroke(2.5.dp.toPx()))
            else repeat(2) { i -> ((beat.value + i * .5f) % 1f).let { drawCircle(color.copy(alpha = .8f * (1 - it)), most * (.7f + .3f * it), style = Stroke(3.dp.toPx())) } }
        }
        content()
    }
}

// A seal that is stamped: one ring runs out from it, once.
@Composable
internal fun Stamp(size: Dp, key: Any? = Unit, content: @Composable () -> Unit) {
    val part = drawn(key, Motion.DRAW, 120)
    val still = isStill()
    val color = LocalTone.current.text
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { part().let { if (it > 0f && it < 1f && !still) drawCircle(color.copy(alpha = .5f * (1 - it)), this.size.width * (.36f + .2f * it), style = Stroke(2.5.dp.toPx())) } }
        Box(Modifier.graphicsLayer { val s = if (still) 1f else 1f + .2f * (1 - part()); scaleX = s; scaleY = s }) { content() }
    }
}
