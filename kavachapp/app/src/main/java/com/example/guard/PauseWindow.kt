package com.example.guard

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.telecom.TelecomManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.MainActivity
import com.example.data.SettingsStore
import com.example.data.T
import com.example.ui.KavachTheme
import com.example.ui.PauseScreen

// Covers the screen when a stranger is on the phone and a code arrives. It shakes and speaks,
// because the phone may be at the ear.
@SuppressLint("ViewConstructor")
class PauseWindow(private val service: Context, private val moment: Moment, onGone: () -> Unit) : OverlayWindow(service, onGone) {
    private val settings = SettingsStore.get(service)
    private var voice: Voice? = null

    init {
        attach()
        shake()
        voice = Voice(service, com.example.data.Lang.NE, CallTalk.STOP)
    }

    // Sent as an alarm, because Android can drop ordinary vibration from an app in the
    // background.
    private fun shake() = runCatching {
        val vibrator = service.getSystemService(Vibrator::class.java)
        val pattern = VibrationEffect.createWaveform(longArrayOf(0, 350, 150, 350, 150, 350), -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) vibrator.vibrate(pattern, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") vibrator.vibrate(pattern, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    @Composable
    override fun Body() {
        val now by settings.flow.collectAsState()
        val person = com.example.data.FamilyStore.get(service).flow.collectAsState().value.primary
        KavachTheme(now.lang, com.example.ui.isDark(now.skin), now.calm) {
            PauseScreen(
                moment,
                onCall = {
                    remove()
                    showCall(service)
                },
                onFamily = person?.let { { if (dialFrom(service, it.number)) remove() } },
                onHelp = {
                    service.startActivity(MainActivity.open(service, "help").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    remove()
                },
                onContinue = ::remove,
                family = person,
                onPanic = {
                    Panic.start(service)
                    service.startActivity(MainActivity.open(service, "panic").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    remove()
                },
            )
        }
    }

    // Back does nothing here: leaving takes a button.
    override fun back() = Unit

    override fun remove() {
        voice?.stop()
        voice = null
        super.remove()
    }
}

// Brings the phone's own call screen back, if the phone allows it. Otherwise the call is still
// in the notifications.
@SuppressLint("MissingPermission")
fun showCall(context: Context) {
    runCatching { context.getSystemService(TelecomManager::class.java).showInCallScreen(false) }
}
