package com.example.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Update
import com.example.guard.SafeState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val NODES = 7

// Safe Mode as a picture. Off: the ring stands open, grey, with a line through the seal. Going
// on: the ring closes, the name servers around it are joined to it one by one, and the paper
// seal is stamped. Going off is the same way back. While a new list comes the ring shows how
// much is here and the names run into it.
@Composable
internal fun SafeShield(state: SafeState, update: Update, size: Dp, modifier: Modifier = Modifier) {
    val still = isStill()
    val theme = LocalTheme.current
    val tone = LocalTone.current
    val time by animateFloatAsState(if (state.shields) 1f else if (state.starting) .3f else 0f, tween(if (still) Motion.QUICK else if (state.shields) Motion.PARTY else Motion.DRAW, easing = LinearEasing), label = "safe")
    val loading = update as? Update.Loading
    val come by animateFloatAsState(loading?.part ?: 0f, tween(Motion.MOVE), label = "list")
    // Turns so slowly that nobody waits for it, and only while Safe Mode really works.
    val drift = if (state.shields && !still) rememberInfiniteTransition(label = "nodes").animateFloat(0f, 1f, infiniteRepeatable(tween(48_000, easing = LinearEasing)), label = "nodes") else null
    val run = if (loading != null && !still) rememberInfiniteTransition(label = "names").animateFloat(0f, 1f, infiniteRepeatable(tween(1_100, easing = LinearEasing)), label = "names") else null
    val off = if (state.hitch != null) theme.warn else tone.quiet
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val all = this.size.width
            val middle = Offset(all / 2, all / 2)
            val ring = all * .335f
            val wide = all * .05f
            val closed = Motion.part(time, 0f, .5f)
            val around = ((drift?.value ?: 0f) - .25f + .12f * (1 - closed)) * 2 * PI
            fun at(i: Int, far: Float) = (around + 2 * PI * i / NODES).let { Offset(middle.x + far * cos(it).toFloat(), middle.y + far * sin(it).toFloat()) }
            repeat(NODES) { i ->
                val joined = Motion.part(time, .25f + .06f * i, .42f + .06f * i)
                val far = all * (if (i % 2 == 0) .465f else .435f)
                if (joined > 0) drawLine(theme.safe.copy(alpha = .55f), at(i, far), at(i, far - (far - ring) * joined), 1.8.dp.toPx(), StrokeCap.Round)
                drawCircle(if (joined > .5f) theme.safe else tone.quiet.copy(alpha = .45f), all * (if (i % 2 == 0) .024f else .018f), at(i, far))
                run?.let { r -> ((r.value + i / NODES.toFloat()) % 1f).let { drawCircle(theme.safe.copy(alpha = 1 - it), all * .014f, at(i, far - (far - ring) * it)) } }
            }
            val box = Size(ring * 2, ring * 2)
            val corner = middle - Offset(ring, ring)
            drawArc(tone.well, 0f, 360f, false, corner, box, style = Stroke(wide))
            // Off it stands open at the top. It closes from both sides.
            val gap = 110f * (1 - closed)
            val color = if (time >= .5f) theme.safe else if (state.starting) theme.safe.copy(alpha = .7f) else off
            if (loading != null) drawArc(theme.safe, -90f, 360f * come, false, corner, box, style = Stroke(wide, cap = StrokeCap.Round))
            else drawArc(color, -90f + gap / 2, 360f - gap, false, corner, box, style = Stroke(wide, cap = StrokeCap.Round))
        }
        val stamp = Motion.part(time, .68f, .92f)
        Canvas(Modifier.size(size * .56f)) {
            drawCircle(Scene.sheetBack, this.size.width / 2)
            drawCircle(Scene.sheet, this.size.width / 2 - 2.dp.toPx())
        }
        Image(painterResource(R.drawable.logo), null, Modifier.height(size * .4f).graphicsLayer {
            // It comes down like a stamp: large and faint first, then in its place.
            alpha = if (time <= .68f) .42f else .42f + .58f * stamp
            val grown = if (still || time <= .68f) 1f else 1f + .22f * (1 - stamp)
            scaleX = grown; scaleY = grown
        })
        Canvas(Modifier.size(size * .5f)) {
            val left = 1 - Motion.part(time, 0f, .25f)
            if (left > 0) {
                val a = Offset(this.size.width * .16f, this.size.height * .16f)
                val b = Offset(this.size.width * .84f, this.size.height * .84f)
                drawLine(Scene.sheet, a, a + (b - a) * left, 9.dp.toPx(), StrokeCap.Round)
                drawLine(if (state.hitch != null) Amber else Scene.slate, a, a + (b - a) * left, 4.5.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

// The name of a stopped site on a slip of paper that is torn once. The name itself stays where
// it is and can be read.
@Composable
internal fun TornSlip(name: String, modifier: Modifier = Modifier) {
    val tone = LocalTone.current
    val part = drawn(name, Motion.FOLD, 220)
    Box(modifier.drawBehind {
        val by = part()
        val split = size.width * .62f
        val thin = density
        val points = listOf(0f to 0f, 9f to .22f, -5f to .45f, 8f to .68f, -2f to 1f).map { (x, y) -> Offset(split + x * density, size.height * y) }
        val round = 14.dp.toPx()
        fun half(left: Boolean) = Path().apply {
            val edge = if (left) 0f else size.width
            val turn = if (left) round else size.width - round
            moveTo(points[0].x, 0f)
            lineTo(turn, 0f); quadraticTo(edge, 0f, edge, round)
            lineTo(edge, size.height - round); quadraticTo(edge, size.height, turn, size.height)
            lineTo(points.last().x, size.height)
            points.asReversed().forEach { lineTo(it.x, it.y) }
            close()
        }
        listOf(true, false).forEach { left ->
            withTransform({
                translate((if (left) -2f else 2f) * thin * by, 0f)
                rotate((if (left) -.6f else 1.1f) * by, Offset(if (left) 0f else size.width, size.height / 2))
            }) { drawPath(half(left), tone.well) }
        }
    }.padding(horizontal = 16.dp, vertical = 12.dp)) { Text(name, style = Type.strong, maxLines = 2, overflow = TextOverflow.MiddleEllipsis) }
}
