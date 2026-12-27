package com.example.guard

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.edit
import com.example.MainActivity
import com.example.data.FamilyStore
import com.example.data.Lang
import com.example.data.SettingsStore
import com.example.ui.KavachTheme
import com.example.ui.PanicScreen
import com.example.ui.isDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// What the panic screen covers at the moment.
enum class Cover { START, WALLET, INSTALL }

// Ten minutes in which a scared person cannot pay by reflex. Kavach lays its own page over
// wallets and the install page, and leaving that page takes a few seconds. It cannot freeze a
// bank, block a payment or silence every call, and does not say so.
object Panic {
    const val LENGTH = 10 * 60_000L
    // Seconds before the page can be left.
    const val WAIT = 10
    private const val LET_THROUGH = 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val state = MutableStateFlow(0L)
    // When it ends, or 0.
    val until: StateFlow<Long> = state.asStateFlow()
    private var watching: Job? = null
    private var window: PanicWindow? = null
    private var passed = 0L
    private var voice: Voice? = null

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("panic", Context.MODE_PRIVATE)

    // Survives a restart of Kavach, because the end is written down.
    fun isOn(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        if (state.value == 0L) prefs(context).getLong("until", 0).takeIf { it > now && it - now <= LENGTH }?.let { state.value = it }
        return state.value > now
    }

    fun start(context: Context) {
        val app = context.applicationContext
        state.value = System.currentTimeMillis() + LENGTH
        prefs(app).edit { putLong("until", state.value) }
        passed = 0
        runCatching { app.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 120, 300), -1)) }
        voice?.stop()
        voice = Voice(app, Lang.NE, CallTalk.STOP)
        if (!show(context, Cover.START)) runCatching { app.startActivity(MainActivity.open(app, "panic").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        watching?.cancel()
        watching = scope.launch { watch(app) }
        PanicTile.refresh(app)
    }

    // With the screen guard Android says at once when a wallet opens. Without it, usage access
    // is asked every two seconds.
    private suspend fun watch(context: Context) {
        val wallets = WalletWatch(context)
        var open = false
        while (isOn(context)) {
            if (!ScreenGuard.live.value) wallets.isOpen().let { now -> if (now && !open) cover(context, Cover.WALLET); open = now }
            delay(2_000)
        }
        end(context)
    }

    // A wallet or the install page has come to the front.
    fun cover(context: Context, what: Cover) {
        if (!isOn(context) || window != null || System.currentTimeMillis() - passed < LET_THROUGH) return
        scope.launch { show(context, what) }
    }

    private fun show(context: Context, what: Cover): Boolean {
        if (window != null) return true
        val service = context as? ScreenGuard
        if (service == null && !Settings.canDrawOverlays(context)) return false
        window = runCatching { PanicWindow(context, what, trusted = service != null) { window = null } }.getOrNull()
        return window != null
    }

    // The person waited and wants to go on. The page stays away for a minute, then it covers a
    // wallet again.
    fun pass() { passed = System.currentTimeMillis(); window?.remove() }

    fun end(context: Context) {
        watching?.cancel()
        watching = null
        state.value = 0
        prefs(context).edit { remove("until") }
        voice?.stop()
        voice = null
        window?.remove()
        PanicTile.refresh(context)
    }

    internal fun forget() { watching?.cancel(); watching = null; state.value = 0; passed = 0; runCatching { window?.remove() }; window = null; voice?.stop(); voice = null }
}

// Volume up, down, up within two seconds. The keys are only looked at and always go on to the
// phone.
class PanicKeys {
    private val last = ArrayDeque<Pair<Int, Long>>()

    fun pressed(key: Int, time: Long): Boolean {
        if (key != KeyEvent.KEYCODE_VOLUME_UP && key != KeyEvent.KEYCODE_VOLUME_DOWN) { last.clear(); return false }
        last.addLast(key to time)
        while (last.size > 3) last.removeFirst()
        val hit = last.map { it.first } == PATTERN && time - last.first().second <= 2_000
        if (hit) last.clear()
        return hit
    }

    private companion object { val PATTERN = listOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP) }
}

@SuppressLint("ViewConstructor")
class PanicWindow(private val from: Context, private val what: Cover, trusted: Boolean, onGone: () -> Unit) : OverlayWindow(from, onGone) {
    private val settings = SettingsStore.get(from)

    init {
        // Android hides the windows of ordinary apps on the install page, so there it belongs to the accessibility service.
        attach(if (!trusted) null else WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT,
        ))
    }

    @Composable
    override fun Body() {
        val now by settings.flow.collectAsState()
        val person = FamilyStore.get(from).flow.collectAsState().value.primary
        KavachTheme(now.lang, isDark(now.skin), now.calm) {
            PanicScreen(
                what, person,
                onFamily = {
                    if (person == null || !dialFrom(from, person.number)) open("family/add")
                    remove()
                },
                onHelp = { open("help"); remove() },
                onContinue = Panic::pass,
                onEnd = { Panic.end(from) },
            )
        }
    }

    private fun open(page: String) { runCatching { from.startActivity(MainActivity.open(from, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

    override fun back() = Unit
}

// The panic button in the quick settings panel.
class PanicTile : TileService() {
    override fun onStartListening() {
        val tile = qsTile ?: return
        val on = Panic.isOn(this)
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Kavach Panic"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = if (on) "ON" else "10 min"
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        if (!Panic.isOn(this)) Panic.start(this)
        else {
            val intent = MainActivity.open(this, "panic").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startActivityAndCollapse(PendingIntent.getActivity(this, 67, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            else @Suppress("DEPRECATION") startActivityAndCollapse(intent)
        }
        onStartListening()
    }

    companion object {
        fun refresh(context: Context) { runCatching { requestListeningState(context, android.content.ComponentName(context, PanicTile::class.java)) } }
    }
}
