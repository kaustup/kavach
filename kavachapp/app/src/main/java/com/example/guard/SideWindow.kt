package com.example.guard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.accessibility.AccessibilityManager
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.data.SettingsStore
import com.example.ui.KavachTheme
import com.example.ui.isDark

// The side tab, folded out to a card: about a file or about a caller. It takes only its own
// part of the screen, so everything around it can still be touched. [trusted] is for the
// install page, where Android hides the windows of all ordinary apps. There the card belongs to
// the accessibility service.
@SuppressLint("ViewConstructor")
class SideWindow(context: Context, trusted: Boolean, height: Float, val left: Boolean, onGone: () -> Unit, private val content: @Composable (SideWindow) -> Unit) : OverlayWindow(context, onGone) {
    private val settings = SettingsStore.get(context)

    init {
        attach(
            WindowManager.LayoutParams(
                // Never the whole width, so that the app below stays in sight and can be touched.
                resources.displayMetrics.run { minOf((widthPixels * .86f).toInt(), (400 * density).toInt()) }, WindowManager.LayoutParams.WRAP_CONTENT,
                if (trusted) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or if (left) Gravity.START else Gravity.END; y = (resources.displayMetrics.heightPixels * height).toInt() },
        )
    }

    @Composable
    override fun Body() {
        val now by settings.flow.collectAsState()
        KavachTheme(now.lang, isDark(now.skin), now.calm) { androidx.compose.runtime.CompositionLocalProvider(com.example.ui.LocalLeft provides left, com.example.ui.LocalSwipe provides { onSwipe() }) { content(this) } }
    }

    // What pushing the card towards its edge does.
    var onSwipe: () -> Unit = ::remove

    // Somebody has put a finger on it, so it waits for them. Not for ever, or it would lie on
    // top of everything else.
    private var touched = 0L
    fun touch() { touched = SystemClock.elapsedRealtime() }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean { touch(); return super.dispatchTouchEvent(event) }
    private val hands = Handler(Looper.getMainLooper())
    private val patience by lazy {
        if (Build.VERSION.SDK_INT < 29) PATIENCE else context.getSystemService(AccessibilityManager::class.java)
            .getRecommendedTimeoutMillis(PATIENCE.toInt(), AccessibilityManager.FLAG_CONTENT_CONTROLS or AccessibilityManager.FLAG_CONTENT_TEXT).toLong()
    }

    // Folds back into the tab, once nobody has touched it for a while.
    fun rest() {
        hands.removeCallbacksAndMessages(null)
        val left = if (touched == 0L) 0 else touched + patience - SystemClock.elapsedRealtime()
        if (left <= 0) remove() else hands.postDelayed(::rest, left)
    }

    override fun remove() { hands.removeCallbacksAndMessages(null); super.remove() }

    companion object { const val PATIENCE = 15_000L }

    override fun back() = remove()
}

// At most one card is open. A call pushes a file away, never the other way round.
object Cards {
    private var open: SideWindow? = null
    private var isCall = false

    // Call it on the main thread. False when Android does not allow a window right now.
    fun show(context: Context, call: Boolean, trusted: Boolean = false, content: @Composable (SideWindow) -> Unit): Boolean {
        if (open != null && isCall && !call) return false
        open?.remove()
        var made: SideWindow? = null
        made = runCatching { SideWindow(context, trusted, if (call) .26f else if (trusted) .13f else BubbleService.height(context), BubbleService.side(context), { if (open === made) { open = null; BubbleService.folded(false) } }, content) }.getOrNull() ?: return false
        open = made
        isCall = call
        BubbleService.folded(true)
        return true
    }

    internal fun forget() { runCatching { open?.remove() }; open = null; BubbleService.folded(false) }
    fun close(call: Boolean) { if (isCall == call) open?.remove() }
    fun isOpen(call: Boolean) = open != null && isCall == call

    // Where the card is, so that Kavach does not read its own words.
    fun spot(): Rect? = open?.let { card -> IntArray(2).also(card::getLocationOnScreen).let { Rect(it[0], it[1], it[0] + card.width, it[1] + card.height) } }
}
