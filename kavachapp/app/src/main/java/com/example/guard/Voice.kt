package com.example.guard

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import com.example.data.Lang
import com.example.data.T
import java.util.Locale

/** Says [words] aloud once, with the phone's own voice. In English when the phone has no Nepali voice. */
class Voice(context: Context, private val lang: Lang, private val words: T) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null

    init {
        engine = runCatching { TextToSpeech(context.applicationContext) { status -> if (status == TextToSpeech.SUCCESS) main.post(::speak) } }.getOrNull()
    }

    private fun speak() {
        val engine = engine ?: return
        val nepali = lang == Lang.NE && engine.setLanguage(Locale.forLanguageTag("ne-NP")) >= TextToSpeech.LANG_AVAILABLE
        if (!nepali && engine.setLanguage(Locale.ENGLISH) < TextToSpeech.LANG_AVAILABLE) return
        engine.speak(if (nepali) words.ne else words.en, TextToSpeech.QUEUE_FLUSH, null, "kavach")
    }

    fun stop() {
        engine?.shutdown()
        engine = null
    }
}
