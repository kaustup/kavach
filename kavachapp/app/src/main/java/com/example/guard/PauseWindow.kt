package com.example.guard

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.MainActivity
import com.example.data.Lang
import com.example.data.SettingsStore
import com.example.data.T
import com.example.ui.KavachTheme
import com.example.ui.PauseScreen
import com.example.ui.dial
import java.util.Locale

/** Covers the screen when a stranger is on the phone and a code arrives. It shakes and speaks, because the phone may be at the ear. */
@SuppressLint("ViewConstructor")
class PauseWindow(private val service: Context, private val moment: Moment, onGone: () -> Unit) : OverlayWindow(service, onGone) {
    private val settings = SettingsStore.get(service)
    private var voice: TextToSpeech? = null

    init {
        attach()
        runCatching { service.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 350, 150, 350, 150, 350), -1)) }
        voice = runCatching { TextToSpeech(service) { status -> if (status == TextToSpeech.SUCCESS) post(::speak) } }.getOrNull()
    }

    private fun speak() {
        val voice = voice ?: return
        val words = T("Stop. Do not tell the code to anyone. Hang up the phone.", "रोकिनुहोस्। कोड कसैलाई नभन्नुहोस्। फोन काटिदिनुहोस्।")
        val nepali = settings.now.lang == Lang.NE && voice.setLanguage(Locale.forLanguageTag("ne-NP")) >= TextToSpeech.LANG_AVAILABLE
        if (!nepali && voice.setLanguage(Locale.ENGLISH) < TextToSpeech.LANG_AVAILABLE) return
        voice.speak(if (nepali) words.ne else words.en, TextToSpeech.QUEUE_FLUSH, null, "pause")
    }

    @Composable
    override fun Body() {
        val now by settings.flow.collectAsState()
        KavachTheme(now.lang, dark = false) {
            PauseScreen(
                moment,
                onFamily = {
                    service.applicationContext.run { startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + now.family)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    remove()
                },
                onHelp = {
                    service.startActivity(MainActivity.open(service, "help").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    remove()
                },
                onContinue = ::remove,
            )
        }
    }

    /** Back does nothing here: leaving takes the button, after a few seconds. */
    override fun back() = Unit

    override fun remove() {
        voice?.shutdown()
        voice = null
        super.remove()
    }
}
