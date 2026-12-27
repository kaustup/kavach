package com.example.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.Lang
import com.example.data.ne
import com.example.learn.Learned
import com.example.learn.Tongue
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private val SIGNS = listOf(Glyph.PAUSE, Glyph.MAIL, Glyph.QR, Glyph.WALLET, Glyph.PARCEL, Glyph.PHONE, Glyph.KEY, Glyph.RESCUE)
internal fun sign(unit: Int) = SIGNS[(unit - 1).mod(SIGNS.size)]
internal fun Color.deeper(by: Float = .3f) = lerp(this, Ink, by)

val LocalTongue = androidx.compose.runtime.staticCompositionLocalOf { Tongue.EN }

// The same words in the three ways to read Learn.
@Composable
internal fun l(en: String, ro: String, ne: String) = LocalTongue.current.of(en, ro, ne)
@Composable
internal fun num(number: Int) = if (LocalTongue.current == Tongue.NE) number.ne else "$number"

// The language of the app, until somebody picks another one here.
@Composable
internal fun Learned.reads() = tongue ?: if (LocalLang.current == Lang.NE) Tongue.NE else Tongue.EN

// Learn has its own language, looks like the rest of Kavach, and is larger when the person
// wants that.
@Composable
internal fun LearnTheme(me: Learned, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val tongue = me.reads()
    CompositionLocalProvider(
        LocalTongue provides tongue,
        LocalLang provides if (tongue == Tongue.NE) Lang.NE else Lang.EN,
        LocalDensity provides if (me.large) Density(density.density, density.fontScale * 1.2f) else density,
    ) { Surface(PageTone, content) }
}

// The person switched animations off, in Kavach or in the phone's settings.
@Composable
internal fun isStill(): Boolean {
    val context = LocalContext.current
    return LocalCalm.current || remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

@Composable
internal fun Bar(part: Float, modifier: Modifier = Modifier, front: Color = LocalTheme.current.go, back: Color = LocalTheme.current.off, high: Dp = 14.dp) {
    val now by animateFloatAsState(part.coerceIn(0f, 1f), if (isStill()) androidx.compose.animation.core.snap() else Motion.slide(), label = "bar")
    Canvas(modifier.fillMaxWidth().height(high).semantics { progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f) }) {
        val r = size.height / 2
        drawLine(back, Offset(r, r), Offset(size.width - r, r), size.height, StrokeCap.Round)
        if (now > 0f) {
            val end = r + (size.width - 2 * r) * now
            drawLine(front, Offset(r, r), Offset(end, r), size.height, StrokeCap.Round)
        }
    }
}

// With [fresh] they were just earned and come in one after the other.
@Composable
internal fun Stars(count: Int, size: Dp, on: Color = Amber, off: Color = LocalTheme.current.off, fresh: Boolean = false) =
    Row(Modifier.semantics { contentDescription = "$count of 3 stars" }, horizontalArrangement = Arrangement.spacedBy(size / 8)) { repeat(3) { val part = drawn(fresh, Motion.MOVE, 500 + 140 * it); Filled(Glyph.STAR, size, if (it < count) on else off, if (fresh && it < count) Modifier.graphicsLayer { scaleX = part(); scaleY = part() } else Modifier) } }

// An icon that is filled in.
@Composable
internal fun Filled(glyph: Glyph, size: Dp, color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) { filled(glyph, color, this.size.width) }

internal fun DrawScope.filled(glyph: Glyph, color: Color, wide: Float) = withTransform({ scale(wide / 24f, wide / 24f, Offset.Zero) }) {
    drawPath(glyph.path, color)
    drawPath(glyph.path, color, style = Stroke(1.6f, join = StrokeJoin.Round))
}

internal fun DrawScope.lined(glyph: Glyph, color: Color, wide: Float, thick: Float = 2.4f) = withTransform({ scale(wide / 24f, wide / 24f, Offset.Zero) }) {
    drawPath(glyph.path, color, style = Stroke(thick, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private val Shield by lazy { PathParser().parsePathString(GUARD_PATH).toPath() }

// The guard's shield, [wide] across, with its top left corner at the origin.
internal fun DrawScope.shield(color: Color, wide: Float) = withTransform({ scale(wide / 100f, wide / 100f, Offset.Zero) }) {
    drawPath(Shield, color)
    drawPath(Shield, color, style = Stroke(7f, join = StrokeJoin.Round))
}

// A roof with turned-up corners, like the pagoda in the Kavach sign. It fills the given box.
internal fun DrawScope.roof(color: Color, shade: Color, at: Offset, box: Size, gold: Boolean = true) {
    fun x(part: Float) = at.x + box.width * part
    fun y(part: Float) = at.y + box.height * part
    fun tier(tip: Float, top: Float, bottom: Float, ridge: Float, inner: Float, color: Color) = drawPath(
        Path().apply {
            val rise = bottom - (bottom - top) * .62f
            moveTo(x(tip), y(rise))
            quadraticTo(x(tip + (ridge - tip) * .55f), y(rise + (bottom - rise) * .35f), x(ridge), y(top))
            lineTo(x(1 - ridge), y(top))
            quadraticTo(x(1 - tip - (ridge - tip) * .55f), y(rise + (bottom - rise) * .35f), x(1 - tip), y(rise))
            quadraticTo(x(1 - inner), y(bottom), x(1 - inner - .05f), y(bottom))
            lineTo(x(inner + .05f), y(bottom))
            quadraticTo(x(inner), y(bottom), x(tip), y(rise))
            close()
        }, color,
    )
    // The golden point on top, the upper roof, the wall between them, and the wide roof.
    drawPath(Path().apply { moveTo(x(.5f), y(0f)); lineTo(x(.5f) + box.height * .07f, y(.2f)); lineTo(x(.5f) - box.height * .07f, y(.2f)); close() }, if (gold) Amber else color)
    tier(.27f, .18f, .5f, .42f, .33f, color)
    drawRect(shade, Offset(x(.36f), y(.5f)), Size(box.width * .28f, box.height * .12f))
    tier(0f, .6f, 1f, .2f, .05f, color)
}

// Two soft notes for a right answer, one low note for another try, four at the end of a lesson.
// Silent when the phone is.
internal object Chime {
    private const val RATE = 22_050

    fun play(context: Context, vararg notes: Double) {
        if (context.getSystemService(AudioManager::class.java)?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        Thread {
            runCatching {
                val step = RATE / 9
                val sound = ShortArray(step * notes.size + RATE / 3)
                notes.forEachIndexed { i, pitch ->
                    for (n in 0 until sound.size - i * step) {
                        val t = n / RATE.toDouble()
                        val wave = (sin(2 * PI * pitch * t) + .25 * sin(4 * PI * pitch * t)) * exp(-t * 9) * minOf(1.0, t * 200)
                        sound[i * step + n] = (sound[i * step + n] + wave * 5200).toInt().coerceIn(-32_000, 32_000).toShort()
                    }
                }
                val track = AudioTrack.Builder().setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(sound.size * 2)
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).build()
                track.write(sound, 0, sound.size)
                track.play()
                Thread.sleep(sound.size * 1000L / RATE + 60)
                track.release()
            }
        }.start()
    }
}

// Tells the finger and the ear how an answer went, if the person wants that.
internal fun respond(view: View, me: Learned, right: Boolean) {
    if (me.buzz) view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) (if (right) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT) else HapticFeedbackConstants.VIRTUAL_KEY)
    if (me.sound) if (right) Chime.play(view.context, 659.3, 987.8) else Chime.play(view.context, 311.1)
}

// Reads aloud in the language of the page. Null while the phone has no voice for it, because a
// wrong voice is worse than none.
@Composable
internal fun reader(): ((String) -> Unit)? {
    val context = LocalContext.current
    val tongue = LocalTongue.current
    // Roman Nepali is spoken like Nepali, so it is read from the same words in Devanagari.
    val locale = if (tongue == Tongue.EN) java.util.Locale.ENGLISH else java.util.Locale.forLanguageTag("ne-NP")
    var voice by remember(tongue) { androidx.compose.runtime.mutableStateOf<TextToSpeech?>(null) }
    androidx.compose.runtime.DisposableEffect(tongue) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        var engine: TextToSpeech? = null
        var gone = false
        engine = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                main.post { engine?.let { if (!gone && status == TextToSpeech.SUCCESS && runCatching { it.setLanguage(locale) }.getOrDefault(-2) >= TextToSpeech.LANG_AVAILABLE) voice = it } }
            }
        }.getOrNull()
        onDispose { gone = true; engine?.shutdown() }
    }
    return voice?.let { ready -> { text -> ready.speak(text, TextToSpeech.QUEUE_FLUSH, null, "learn") } }
}
