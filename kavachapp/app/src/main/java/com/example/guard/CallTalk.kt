package com.example.guard

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.data.CallSign
import com.example.data.Check
import com.example.data.KavachDatabase
import com.example.data.Lang
import com.example.data.SettingsStore
import com.example.data.T
import com.example.data.Verdict
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// What the microphone can do right now.
enum class Mic { OFF, LISTENING,
    // The phone is getting its voice pack. That needs the internet once.
    FETCHING,
    // It listens, but Android gives it no sound, as many phones do during a call.
    SILENT,
    // This phone has no recogniser that works without the internet, or it stopped.
    NONE }

data class Talk(val lines: List<String> = emptyList(), val signs: Set<CallSign> = emptySet(), val mic: Mic = Mic.OFF, val over: Boolean = false, val lastHeard: Long = 0) {
    val verdict get() = CallSign.judge(signs)
}

// The coach during a call from a stranger. No app can tap the call itself, so there are two
// ways: the person taps the words they hear, or they switch on the speaker and let Kavach
// listen through the microphone. See [Sound]. Words stay in memory with every number blanked
// out, and are gone when the call is over.
object CallTalk {
    private val state = MutableStateFlow(Talk())
    val flow: StateFlow<Talk> = state.asStateFlow()
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val wipe = Runnable { forget() }
    private var ear: Ear? = null
    private var voice: Voice? = null
    // How long the words stay after the call, so that they can still be kept as evidence.
    const val AFTER = 2 * 60_000L

    fun talking(context: Context) = context.getSystemService(AudioManager::class.java).mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }
    fun allowed(context: Context) = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    // The recogniser that works on the phone itself. Many phones have none.
    fun available(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    // The phone's ordinary recogniser, mostly Google's. It may use the internet, so it is only
    // used by somebody who agreed to that.
    fun hasGoogle(context: Context) = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    private fun google(context: Context) = SettingsStore.get(context).now.google && hasGoogle(context)
    fun ready(context: Context) = available(context) || google(context)
    // Before Android 13 the recogniser takes the microphone by itself, and Android gives it
    // silence during a call.
    val hearsCalls get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun tap(context: Context, sign: CallSign) {
        val now = state.value
        if (sign in now.signs) state.value = now.copy(signs = now.signs - sign) else take(context, now.copy(signs = now.signs + sign))
    }

    fun hear(context: Context, words: String) {
        if (words.isBlank()) return
        val now = state.value
        take(context, now.copy(lines = (now.lines + CallSign.redact(words.trim())).takeLast(60), signs = now.signs + CallSign.heard(words), lastHeard = System.currentTimeMillis()))
    }

    // Words of a sentence that is not over yet. Only what they mean counts. The sentence itself
    // comes when it is finished.
    fun glimpse(context: Context, words: String) {
        val now = state.value
        val signs = now.signs + CallSign.heard(words)
        if (signs != now.signs) take(context, now.copy(signs = signs, lastHeard = System.currentTimeMillis()))
    }

    // During a call the microphone only gives sound to an app with the screen guard switched
    // on.
    fun muted(context: Context) = talking(context) && !Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().contains(context.packageName)

    private fun take(context: Context, next: Talk) {
        val before = state.value.verdict
        state.value = next
        if (next.verdict == Verdict.DANGER && before != Verdict.DANGER) stop(context)
    }

    // During a real call the big stop screen comes and speaks. Without one, the page is red and
    // says it.
    private fun stop(context: Context) {
        if (talking(context) && SettingsStore.get(context).now.pause && Settings.canDrawOverlays(context)) return ScamTriangle.heard(context)
        voice?.stop()
        voice = Voice(context, Lang.NE, STOP)
    }

    fun start(context: Context) {
        ear?.close()
        ear = null
        if (!ready(context) || !allowed(context)) { state.value = state.value.copy(mic = Mic.NONE); return }
        state.value = state.value.copy(mic = Mic.LISTENING, over = false)
        ear = Ear(context.applicationContext, SettingsStore.get(context).now.lang, google(context))
    }

    fun rest() {
        ear?.close()
        ear = null
        if (state.value.mic != Mic.OFF) state.value = state.value.copy(mic = Mic.OFF)
    }

    internal fun mic(now: Mic) { if (state.value.mic != now) state.value = state.value.copy(mic = now) }

    // The call has ended. The words wait a moment for somebody who wants to keep them, then
    // they are gone.
    fun over() {
        rest()
        if (state.value.lines.isEmpty()) return forget()
        state.value = state.value.copy(over = true)
        main.removeCallbacks(wipe)
        main.postDelayed(wipe, AFTER)
    }

    // Only when the person asks for it: into the history on this phone, without any number.
    suspend fun keep(context: Context) {
        val now = state.value
        if (now.lines.isEmpty()) return
        KavachDatabase.get(context).dao().add(Check(text = now.lines.joinToString("\n").take(4000), verdict = now.verdict, source = T("Call", "कल")[SettingsStore.get(context).now.lang]))
        forget()
    }

    fun forget() {
        main.removeCallbacks(wipe)
        rest()
        voice?.stop()
        voice = null
        state.value = Talk()
    }

    val STOP = T("Roknuhos. OTP nadinu. Phone katnuhos. Family lai sodhnu.", "रोक्नुहोस्। OTP नदिनुहोस्। फोन काट्नुहोस्। परिवारलाई सोध्नुहोस्।")
}
