package com.example.guard

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.system.Os
import android.system.OsConstants
import androidx.annotation.RequiresApi
import com.example.data.Lang
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Hears the loudspeaker through the microphone while the person has asked for it, and hands the
// sound to the recogniser. During a call Android gives silence to every ordinary app, and the
// recogniser is one. An app whose accessibility service is switched on may hear the microphone,
// as long as its own page is in front. So Kavach takes the sound itself. The sound goes from
// memory straight into the recogniser on this phone and is never written down.
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class Sound(private val onSound: (Boolean) -> Unit) : Thread("kavach-ear") {
    @Volatile private var on = true
    private val waiting = ArrayDeque<ByteArray>() // What was said while no sentence was open, so that no word is lost.
    private var sink: ParcelFileDescriptor? = null

    // Opens the way for the next sentence and returns the end that the recogniser reads.
    fun next(): ParcelFileDescriptor {
        val (read, write) = ParcelFileDescriptor.createPipe()
        // When the recogniser does not keep up, sound is dropped. The thread must never hang on it.
        Os.fcntlInt(write.fileDescriptor, OsConstants.F_SETFL, OsConstants.O_NONBLOCK)
        synchronized(waiting) {
            sink?.let { runCatching { it.close() } }
            sink = write
            while (waiting.isNotEmpty()) send(waiting.removeFirst())
        }
        return read
    }

    fun pause() = synchronized(waiting) { sink?.let { runCatching { it.close() } }; sink = null }

    private fun send(part: ByteArray) { sink?.let { runCatching { Os.write(it.fileDescriptor, part, 0, part.size) } } }

    @SuppressLint("MissingPermission") // CallTalk.start has looked.
    override fun run() {
        val least = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(least * 2, RATE)) }.getOrNull()
        if (record?.state != AudioRecord.STATE_INITIALIZED) { record?.release(); return onSound(false) }
        try {
            record.startRecording()
            val part = ByteArray(RATE / 5) // A tenth of a second.
            var silent = 0
            var told: Boolean? = null
            while (on) {
                val read = record.read(part, 0, part.size)
                if (read <= 0) break
                // Android does not refuse, it hands out zeros. A real room is never that quiet.
                silent = if (loudest(part, read) < 4 || record.activeRecordingConfiguration?.isClientSilenced == true) silent + 1 else 0
                val now = if (silent == 0) true else if (silent >= 30) false else told
                if (now != null && now != told) { told = now; onSound(now) }
                val copy = part.copyOf(read)
                synchronized(waiting) { if (sink != null) send(copy) else { waiting.addLast(copy); if (waiting.size > 15) waiting.removeFirst() } }
            }
        } catch (_: IllegalStateException) {
            onSound(false)
        } finally {
            runCatching { record.stop() }
            record.release()
        }
    }

    fun close() { on = false; pause(); synchronized(waiting) { waiting.clear() } }

    companion object {
        const val RATE = 16_000
        internal fun loudest(part: ByteArray, size: Int): Int {
            val all = ByteBuffer.wrap(part, 0, size).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            var top = 0
            while (all.hasRemaining()) top = maxOf(top, kotlin.math.abs(all.get().toInt()))
            return top
        }
    }
}

// Which of the phone's voice packs to use, and which one is worth fetching. Nepali first, then
// Hindi, which many phones have and which writes the same words.
internal fun pickTongue(lang: Lang, installed: List<String>, possible: List<String>): Pair<String?, String?> {
    val wish = if (lang == Lang.NE) listOf("ne", "hi", "en-in", "en") else listOf("hi", "en-in", "ne", "en")
    fun first(all: List<String>) = wish.firstNotNullOfOrNull { want -> all.find { it.lowercase().replace('_', '-').startsWith(want) } }
    val have = first(installed)
    val best = first(installed + possible)
    return have to best.takeIf { it != have }
}

// Keeps the phone's own recogniser listening, sentence after sentence. It is made and used on
// the main thread.
internal class Ear(private val context: Context, private val lang: Lang, private val google: Boolean = false) : RecognitionListener {
    private val main = Handler(Looper.getMainLooper())
    private val level = Handler(Looper.getMainLooper()) // Apart from [main], which is emptied between sentences.
    private val tongues = ArrayDeque(if (lang == Lang.NE) listOf("ne-NP", "hi-IN", "en-IN", "en-US") else listOf("hi-IN", "en-IN", "en-US", "ne-NP"))
    private var recognizer: SpeechRecognizer? = null
    private var sound: Sound? = null
    private var read: ParcelFileDescriptor? = null
    private var failed = 0
    private var fetched = false
    private var waited = 0
    private var asked = false
    private var open = true

    init { if (Build.VERSION.SDK_INT >= 33) prepare() else listen() }

    private fun here(): SpeechRecognizer? {
        if (!google && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return recognizer ?: runCatching { (if (google) SpeechRecognizer.createSpeechRecognizer(context) else SpeechRecognizer.createOnDeviceSpeechRecognizer(context)).also { it.setRecognitionListener(this); recognizer = it } }.getOrNull()
    }

    private fun ask(tongue: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tongue).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !google).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)

    // Asks the phone which voice packs it has. Many phones come without one, and then nothing
    // would ever be understood.
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun prepare() {
        val ear = here() ?: return end()
        val answer = object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                if (!open || asked) return
                val (have, better) = pickTongue(lang, support.installedOnDeviceLanguages + if (google) support.onlineLanguages else emptyList(), support.supportedOnDeviceLanguages + support.pendingOnDeviceLanguages)
                Trace.note(Link.CALL, have != null, "voice packs ${support.installedOnDeviceLanguages.size}, using ${have ?: "none"}, fetching ${better ?: "none"}")
                if (better != null && !google && !fetched && (have == null || !CallTalk.talking(context))) { fetched = true; runCatching { ear.triggerModelDownload(ask(better)) } }
                when {
                    have != null -> { asked = true; tongues.remove(have); tongues.addFirst(have); listen() }
                    // Some phones promise a voice pack that never comes. After a minute that is said, not waited for any longer.
                    better != null && !google -> if (++waited > 12) end() else { CallTalk.mic(Mic.FETCHING); main.postDelayed({ if (open) prepare() }, 5_000) }
                    else -> { asked = true; listen() }
                }
            }
            override fun onError(error: Int) = goOn()
            fun goOn() { if (open && !asked) { asked = true; listen() } }
        }
        runCatching { ear.checkRecognitionSupport(ask(tongues.first()), context.mainExecutor, answer) }.onFailure { answer.goOn() }
        // Not every recogniser answers this question.
        if (google) level.postDelayed(answer::goOn, 2_500)
    }

    private fun listen() {
        if (!open) return
        val ear = here() ?: return end()
        val intent = ask(tongues.first())
        if (Build.VERSION.SDK_INT >= 33) {
            val from = sound ?: Sound { heard -> level.post { if (open) CallTalk.mic(if (heard) Mic.LISTENING else Mic.SILENT) } }.also { sound = it; it.start() }
            read?.let { runCatching { it.close() } }
            read = runCatching { from.next() }.getOrNull() ?: return end()
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, read).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, Sound.RATE)
        }
        if (runCatching { ear.startListening(intent) }.isFailure) return end()
        // Somebody who talks without a pause would never finish a sentence.
        main.postDelayed(cut, 15_000)
    }

    private val cut = Runnable { runCatching { recognizer?.stopListening() }; pause() }
    private val glance = Runnable { CallTalk.glimpse(context, partial) }
    private var partial = ""

    private fun pause() { if (Build.VERSION.SDK_INT >= 33) sound?.pause() }
    private fun again(wait: Long = 60) { if (!open) return; main.removeCallbacksAndMessages(null); pause(); main.postDelayed(::listen, wait) }
    private fun end() { close(); CallTalk.mic(Mic.NONE) }

    override fun onResults(results: Bundle?) {
        failed = 0
        words(results).let { if (it.isNotBlank()) CallTalk.hear(context, it) }
        again()
    }

    // Words come in while somebody is still speaking. What was said a moment ago already
    // counts, so the warning does not wait for the end.
    override fun onPartialResults(partialResults: Bundle?) {
        val now = words(partialResults)
        if (now.isBlank() || now == partial) return
        partial = now
        main.removeCallbacks(glance)
        // "OTP … nadinu" is a warning, so the last words get a chance to turn it around.
        main.postDelayed(glance, 1_100)
        CallTalk.glimpse(context, now.split(' ').dropLast(5).joinToString(" "))
    }

    private fun words(from: Bundle?) = from?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    override fun onError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { if (partial.isNotBlank()) CallTalk.hear(context, partial); partial = ""; again() }
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> end()
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> { tongues.removeFirst(); if (tongues.isEmpty()) end() else again() }
            else -> { Trace.note(Link.CALL, false, "recogniser error $error"); if (++failed > 6) end() else again(700) }
        }
    }

    fun close() {
        open = false
        main.removeCallbacksAndMessages(null)
        if (Build.VERSION.SDK_INT >= 33) sound?.close()
        sound = null
        read?.let { runCatching { it.close() } }
        read = null
        recognizer?.let { runCatching { it.cancel(); it.destroy() } }
        recognizer = null
    }

    override fun onReadyForSpeech(params: Bundle?) { partial = "" }
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}
}
