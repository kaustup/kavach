package com.example.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.guard.Guards
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot

private val Turning = CubicBezierEasing(.42f, 0f, .5f, 1f)

private const val STILL = 350
private const val TURN = 650
private const val FADE = 220
private const val STATUS = 700 // The very first start stays a little longer, to be read.

// The sheet of paper that lies on the app when it is opened from its icon. Its corner lifts and
// it turns away. What is under it is the real page, already drawn. A tap takes the sheet away
// at once. People who switched animations off get a short fade. [ready] is only waited for when
// the phone is slow, and only then there is a line at the bottom.
@Composable
fun Opening(first: Boolean, guards: Guards, ready: Boolean, onDone: () -> Unit) {
    val done by rememberUpdatedState(onDone)
    val isReady by rememberUpdatedState(ready)
    val still = remember { !ValueAnimator.areAnimatorsEnabled() }
    var turned by remember { mutableFloatStateOf(0f) }
    var slow by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        run(STILL + if (first) STATUS else 0) {}
        if (!isReady) {
            slow = true
            withTimeoutOrNull(4_000) { snapshotFlow { isReady }.first { it } }
            slow = false
        }
        run(if (still) FADE else TURN) { turned = it }
        done()
    }

    val says = "Kavach. Shanka lagyo? Check gara."
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onPress = { done() }) }.clearAndSetSemantics { contentDescription = says }
            .then(if (still) Modifier.graphicsLayer { alpha = 1 - turned }.paper { 0f } else Modifier.paper { Turning.transform(turned) }),
        contentAlignment = Alignment.Center,
    ) {
        // The same size and place as in Android's own start screen, so that nothing jumps.
        val dark = LocalDark.current
        Image(painterResource(if (dark) R.drawable.logo_light else R.drawable.logo), null, Modifier.height(LOGO.dp).graphicsLayer { if (!dark) blendMode = BlendMode.Multiply })
        val Navy = PageTone.text
        Column(Modifier.align(Alignment.TopCenter).padding(horizontal = 24.dp).belowCentre(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Shanka lagyo? Check gara.", color = Navy, style = Type.lead)
            if (first) {
                Text(if (guards.on > 0) t("Kavach is on", "कवच चालु छ") else t("Kavach is ready", "कवच तयार छ"), Modifier.padding(top = 22.dp), color = Navy, style = Type.strong.copy(fontWeight = FontWeight.Bold))
                Text(t("Scam check: ready", "ठगी जाँच: तयार"), color = Navy.copy(alpha = .78f), style = Type.small)
                Text(if (guards.messages) t("Message warnings: on", "सन्देश चेतावनी: चालु") else t("Messages: OFF", "सन्देश: बन्द"), color = Navy.copy(alpha = .78f), style = Type.small)
                if (guards.callsAvailable) Text(if (guards.calls) t("Call blocking: on", "कल रोक्ने: चालु") else t("Calls: OFF", "कल: बन्द"), color = Navy.copy(alpha = .78f), style = Type.small)
            }
        }
        if (slow) SlowLine()
    }
}

// In step with the screen, and also when animations are switched off, so that the fade is seen.
private suspend fun run(millis: Int, step: (Float) -> Unit) {
    val begin = withFrameNanos { it }
    var part = 0f
    while (part < 1f) {
        part = ((withFrameNanos { it } - begin) / 1e6f / millis).coerceAtMost(1f)
        step(part)
    }
}

// Puts the words under the logo, which is in the exact middle.
private fun Modifier.belowCentre() = layout { measurable, limits ->
    val words = measurable.measure(limits.copy(minHeight = 0))
    layout(words.width, limits.maxHeight) { words.place(0, limits.maxHeight / 2 + (LOGO / 2 + 24).dp.roundToPx()) }
}

private const val LOGO = 150

// Fills up towards the end but never pretends to be finished.
@Composable
private fun SlowLine() {
    val Navy = PageTone.text
    var part by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { run(4_000) { part = it } }
    Box(Modifier.fillMaxSize().drawWithCache {
        val y = size.height - 56.dp.toPx()
        val from = size.width / 2 - 70.dp.toPx()
        val long = 140.dp.toPx()
        onDrawBehind {
            drawLine(Navy.copy(alpha = .14f), Offset(from, y), Offset(from + long, y), 2.dp.toPx())
            drawLine(Navy, Offset(from, y), Offset(from + long * .9f * (1 - (1 - part) * (1 - part)), y), 2.dp.toPx())
        }
    })
}

// Draws the sheet with its grain, and turns it away from the bottom right corner to the top
// left one.
@Composable
private fun Modifier.paper(turned: () -> Float): Modifier {
    val resources = LocalResources.current
    val grain = remember(resources) { ImageBitmap.imageResource(resources, R.drawable.paper_grain) }
    val dark = LocalDark.current
    return drawWithCache {
        val texture = ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated))
        val front = ColorFilter.tint(if (dark) Scene.nightSheet else Scene.sheet, BlendMode.Modulate)
        val back = ColorFilter.tint(if (dark) Scene.nightSheetBack else Scene.sheetBack, BlendMode.Modulate)
        val corners = listOf(Offset.Zero, Offset(size.width, 0f), Offset(size.width, size.height), Offset(0f, size.height))
        val corner = corners[2]
        val way = Offset(-size.width, -size.height * .62f).let { it / hypot(it.x, it.y) }
        val whole = -(size.width * way.x + size.height * way.y)
        fun along(p: Offset) = (p - corner).let { it.x * way.x + it.y * way.y }

        onDrawWithContent {
            val part = turned()
            if (part <= 0f) {
                drawRect(texture, colorFilter = front)
                drawContent()
                return@onDrawWithContent
            }
            if (part >= 1f) return@onDrawWithContent
            val at = part * whole
            val fold = corner + way * at
            val lying = cut(corners) { along(it) - at }
            val lifted = cut(corners) { at - along(it) }.map { it + way * (2 * (at - along(it))) }

            // The shadow of the sheet on the page under it.
            val deep = 54.dp.toPx() * minOf(1f, part * 6)
            drawPath(shape(cut(cut(corners) { at - along(it) }) { along(it) - at + deep }), Brush.linearGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent), fold, fold - way * deep))

            val rest = shape(lying)
            clipPath(rest) {
                drawRect(texture, colorFilter = front)
                this@onDrawWithContent.drawContent()
                val flap = shape(lifted)
                for (wide in 1..5) drawPath(flap, Color.Black.copy(alpha = .022f), style = Stroke(wide * 5.dp.toPx()))
                drawPath(flap, texture, colorFilter = back)
                // Round where it bends, flat further on.
                val bend = minOf(at, 130.dp.toPx())
                drawPath(flap, Brush.linearGradient(0f to Color.Black.copy(alpha = .17f), .16f to Color.White.copy(alpha = .5f), .45f to Color.Transparent, 1f to Color.Black.copy(alpha = .05f), start = fold, end = fold + way * bend))
            }
        }
    }
}

private fun shape(points: List<Offset>) = Path().apply {
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    close()
}

// The part of a shape where [side] is not below zero.
private fun cut(points: List<Offset>, side: (Offset) -> Float): List<Offset> = buildList {
    points.forEachIndexed { i, a ->
        val b = points[(i + 1) % points.size]
        val sa = side(a)
        val sb = side(b)
        if (sa >= 0) add(a)
        if ((sa >= 0) != (sb >= 0)) add(a + (b - a) * (sa / (sa - sb)))
    }
}
