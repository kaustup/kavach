package com.example.guard

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.PathParser
import com.example.MainActivity
import com.example.R
import com.example.data.SettingsStore
import com.example.data.T
import com.example.data.Verdict
import com.example.ui.GUARD_PATH
import kotlin.math.abs
import kotlin.math.hypot

/**
 * A small paper tab at the side of the screen, on top of other apps: green with a tick, amber with a !, or red with a
 * cross. It rests half hidden in the edge. A tap slides it out, another tap opens the panel, and holding it offers to
 * hide it for an hour or open Kavach. When the message guard catches a scam it slides out by itself, turns red and stays
 * out until it is tapped. It cannot see the screen, and between those moments it does nothing at all.
 */
class BubbleService : Service() {
    private lateinit var windows: WindowManager
    private var bubble: BubbleView? = null
    private var bin: BinView? = null
    private var menu: View? = null
    private var panel: PanelWindow? = null
    private val main = Handler(Looper.getMainLooper())
    private var caught: Newest? = null
    private val calm = Runnable { setCaught(null) }
    private val prefs by lazy { place(this) }

    private val tab by lazy { params(dp(TAB + SHADOW), dp(HEIGHT)) }
    private var out = false
    private var dragging = false
    private var slide: ValueAnimator? = null
    private val tuck = Runnable { slideTo(false) }

    private val comeBack = AlarmManager.OnAlarmListener { showOrHide() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windows = getSystemService(WindowManager::class.java)
        val lang = SettingsStore.get(this).now.lang
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, T("Floating guard", "तैरिने रक्षक")[lang], NotificationManager.IMPORTANCE_MIN),
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(T("The floating guard is on", "तैरिने रक्षक चालु छ")[lang])
            .setContentText(T("Tap the guard to open its panel.", "प्यानल खोल्न रक्षकमा थिच्नुहोस्।")[lang])
            .setContentIntent(PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        // Android can refuse this when it restarts the guard by itself. It comes back when Kavach is opened.
        if (runCatching { ServiceCompat.startForeground(this, 41, notification, type) }.isFailure || !Settings.canDrawOverlays(this)) return stopSelf()
        running = this
        addBubble()
        showOrHide()
        main.postDelayed(tuck, IDLE) // First it shows where it lives.
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    private val screenWidth get() = resources.displayMetrics.widthPixels
    private val screenHeight get() = resources.displayMetrics.heightPixels
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun params(width: Int, height: Int = width) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    /** Where the tab goes: flat against its edge, or pushed into it so that only a strip is left. */
    private fun restX(out: Boolean): Int {
        val hidden = if (out) 0 else dp(TAB - STRIP)
        return if (prefs.getBoolean("left", false)) -hidden else screenWidth - tab.width + hidden
    }

    /** Slides like a sheet of paper: quick at first, then slower, and it does not bounce. */
    private fun slideTo(out: Boolean) {
        main.removeCallbacks(tuck)
        slide?.cancel()
        this.out = out
        val view = bubble ?: return
        val fromX = tab.x
        val fromY = tab.y
        val toX = restX(out)
        val toY = inBand(tab.y)
        view.left = prefs.getBoolean("left", false)
        view.docked = true
        fun place(part: Float) {
            tab.x = (fromX + (toX - fromX) * part).toInt()
            tab.y = (fromY + (toY - fromY) * part).toInt()
            view.hidden = maxOf(0, if (view.left) -tab.x else tab.x + tab.width - screenWidth).toFloat()
            runCatching { windows.updateViewLayout(view, tab) }
        }
        if (!ValueAnimator.areAnimatorsEnabled() || fromX == toX && fromY == toY) place(1f)
        else slide = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (abs(toX - fromX) > dp(TAB)) 350 else 300
            interpolator = DecelerateInterpolator(1.7f)
            addUpdateListener { place(it.animatedValue as Float) }
            start()
        }
        // A scam stays out until somebody looks at it.
        if (out && caught?.verdict != Verdict.DANGER) main.postDelayed(tuck, IDLE)
    }

    private fun tapped() = if (out || caught?.verdict == Verdict.DANGER) open() else slideTo(true)

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubble() {
        val view = BubbleView(this)
        view.left = prefs.getBoolean("left", false)
        out = true
        tab.x = restX(true)
        tab.y = inBand((prefs.getFloat("height", .33f) * screenHeight).toInt())
        view.setOnClickListener { tapped() }
        view.setOnLongClickListener { showMenu(); true }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var downX = 0f
        var downY = 0f
        var held = false
        val hold = Runnable {
            held = true
            view.performLongClick()
        }
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    slide?.cancel()
                    main.removeCallbacks(tuck)
                    startX = tab.x; startY = tab.y; downX = event.rawX; downY = event.rawY; dragging = false; held = false
                    hideMenu()
                    main.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && !held && hypot(dx, dy) > slop) {
                        main.removeCallbacks(hold)
                        dragging = true
                        view.docked = false
                        showBin()
                    }
                    if (dragging) {
                        tab.x = startX + dx.toInt()
                        tab.y = startY + dy.toInt()
                        view.left = tab.x + tab.width / 2 < screenWidth / 2
                        windows.updateViewLayout(view, tab)
                        bin?.hot = overBin()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(hold)
                    if (!dragging) {
                        if (event.actionMasked == MotionEvent.ACTION_UP && !held) view.performClick() else slideTo(out)
                    } else if (overBin()) {
                        SettingsStore.get(this).update { it.copy(bubble = false) }
                        stopSelf()
                    } else {
                        dragging = false
                        prefs.edit { putBoolean("left", view.left); putFloat("height", inBand(tab.y).toFloat() / screenHeight) }
                        slideTo(true)
                    }
                    dragging = false
                    hideBin()
                }
            }
            true
        }
        if (runCatching { windows.addView(view, tab) }.isFailure) return stopSelf()
        bubble = view
        describe()
    }

    private fun describe() {
        bubble?.contentDescription = when (caught?.verdict) {
            Verdict.DANGER -> T("Kavach found a scam. Open it.", "कवचले ठगी भेट्यो। खोल्नुहोस्।")
            Verdict.CAREFUL -> T("Kavach says be careful. Open it.", "कवच भन्छ: होसियार। खोल्नुहोस्।")
            else -> T("Open the Kavach panel", "कवचको प्यानल खोल्नुहोस्")
        }[SettingsStore.get(this).now.lang]
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hideMenu()
        hideBin()
        slide?.cancel()
        dragging = false
        panel?.remove()
        bubble?.let { runCatching { windows.removeView(it) } }
        bubble = null
        addBubble()
        bubble?.verdict = caught?.verdict ?: Verdict.CLEAR
        showOrHide()
        slideTo(caught?.verdict == Verdict.DANGER)
    }

    /** The tab rests between the call pop-up at the top and the answer, hang up and pay buttons at the bottom. Android draws the keyboard over it. */
    private fun inBand(y: Int) = (screenHeight * .15f).toInt().let { top -> y.coerceIn(top, maxOf(top, (screenHeight * .6f).toInt() - tab.height)) }

    /** Gone while the panel is open, for the hour it was sent away, and while Kavach itself is opening. */
    private fun showOrHide() {
        val left = prefs.getLong("hiddenUntil", 0) - System.currentTimeMillis()
        val alarms = getSystemService(AlarmManager::class.java)
        alarms.cancel(comeBack)
        // This alarm does not wake the phone. It goes off the next time the phone is awake.
        if (left > 0) alarms.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + left, "kavach", comeBack, main)
        bubble?.visibility = if (panel != null || left > 0 || aside && caught == null) View.GONE else View.VISIBLE
    }

    /** What holding the bubble offers. It closes by itself when it is not used. */
    private fun showMenu() {
        hideMenu()
        val lang = SettingsStore.get(this).now.lang
        val rows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(0xF011151C.toInt()); cornerRadius = dp(20).toFloat() }
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        fun row(words: T, action: () -> Unit) = rows.addView(TextView(this).apply {
            text = words[lang]
            textSize = 18f
            setTextColor(0xFFFCFDFF.toInt())
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(56)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setOnClickListener { hideMenu(); action() }
        })
        row(T("Hide for 1 hour", "१ घण्टा लुकाउने")) {
            prefs.edit { putLong("hiddenUntil", System.currentTimeMillis() + HOUR) }
            showOrHide()
        }
        row(T("Open Kavach", "कवच खोल्ने")) { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        rows.setOnTouchListener { _, event -> (event.actionMasked == MotionEvent.ACTION_OUTSIDE).also { if (it) hideMenu() } }
        val onLeft = bubble?.left == true
        val place = params(WindowManager.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or if (onLeft) Gravity.START else Gravity.END
            x = tab.width + dp(4)
            y = tab.y
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        }
        if (runCatching { windows.addView(rows, place) }.isSuccess) menu = rows
        main.postDelayed(closeMenu, 6_000)
    }

    private val closeMenu = Runnable { hideMenu() }

    private fun hideMenu() {
        main.removeCallbacks(closeMenu)
        menu?.let { runCatching { windows.removeView(it) } }
        menu = null
    }

    private fun showBin() {
        val size = dp(76)
        bin = BinView(this).also {
            windows.addView(it, params(size).apply { x = (screenWidth - size) / 2; y = screenHeight - size - dp(64) })
        }
    }

    private fun hideBin() {
        bin?.let { windows.removeView(it) }
        bin = null
    }

    private fun overBin() =
        abs(tab.x + tab.width / 2 - screenWidth / 2) < dp(64) && tab.y + tab.height / 2 > screenHeight - dp(170)

    private fun open() {
        val scam = caught
        setCaught(null)
        val left = bubble?.left ?: return
        panel = runCatching {
            PanelWindow(this, left, scam) {
                panel = null
                showOrHide()
            }
        }.getOrNull()
        showOrHide()
    }

    private fun setCaught(scam: Newest?) {
        // Something doubtful does not push a scam away that nobody has looked at yet.
        if (scam?.verdict == Verdict.CAREFUL && caught?.verdict == Verdict.DANGER) return
        main.removeCallbacks(calm)
        caught = scam
        bubble?.verdict = scam?.verdict ?: Verdict.CLEAR
        describe()
        showOrHide()
        if (!dragging) slideTo(scam != null)
        if (scam?.verdict == Verdict.CAREFUL) main.postDelayed(calm, 60_000)
        if (scam?.verdict == Verdict.DANGER && bubble?.visibility == View.VISIBLE) {
            runCatching { getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(60, 90)) }
        }
    }

    override fun onDestroy() {
        if (running === this) running = null
        main.removeCallbacksAndMessages(null)
        getSystemService(AlarmManager::class.java).cancel(comeBack)
        slide?.cancel()
        hideMenu()
        hideBin()
        panel?.remove()
        bubble?.let { runCatching { windows.removeView(it) } }
        bubble = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "bubble"
        private const val TAB = 62 // How far it sticks out, in dp.
        private const val STRIP = 28 // How much of it is left when it is tucked away.
        private const val HEIGHT = 72
        private const val SHADOW = 8
        private const val IDLE = 3_000L
        private const val HOUR = 60 * 60_000L

        /** Where the bubble was left, and until when it is hidden. */
        private fun place(context: Context) = context.getSharedPreferences("bubble", Context.MODE_PRIVATE)
        @SuppressLint("StaticFieldLeak") // Cleared in onDestroy.
        @Volatile private var running: BubbleService? = null

        /** Starts or stops the bubble to match the settings. Call it while the app is on screen. */
        fun sync(context: Context) {
            val intent = Intent(context, BubbleService::class.java)
            if (SettingsStore.get(context).now.bubble && Settings.canDrawOverlays(context)) ContextCompat.startForegroundService(context, intent)
            else {
                place(context).edit { remove("hiddenUntil") } // Switched off and on again means: show it.
                context.stopService(intent)
            }
        }

        /** Kavach is opening. The tab stays away from its first page, unless it has something to say. */
        fun aside(on: Boolean) {
            if (aside == on) return
            aside = on
            running?.let { it.main.post { it.showOrHide() } }
        }

        private var aside = false

        fun alarm(scam: Newest) {
            running?.let { it.main.post { it.setCaught(scam) } }
        }
    }
}

/** A tab of coloured paper with the shield on it. The mark changes with the colour, for people who cannot tell the colours apart. */
@SuppressLint("ViewConstructor")
private class BubbleView(context: Context) : View(context) {
    var verdict = Verdict.CLEAR
        set(value) { field = value; invalidate() }
    /** It sticks out of the left edge, so its round side is on the right. */
    var left = false
        set(value) { if (field != value) { field = value; invalidate() } }
    /** It touches the edge, so the edge throws a shadow on it. How much of it is behind the edge is [hidden]. */
    var docked = true
        set(value) { field = value; invalidate() }
    var hidden = 0f
        set(value) { if (field != value) { field = value; invalidate() } }

    private val dp = resources.displayMetrics.density
    private val shield: Path = PathParser.createPathFromPathData(GUARD_PATH)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val shade = Paint().apply { shader = LinearGradient(0f, 0f, 13f, 0f, 0x4D000000, 0, Shader.TileMode.CLAMP) }

    /** The sheet, sticking out to the left of x = 70, with one corner folded over. [by] makes it smaller all round. */
    private fun sheet(by: Float) = Path().apply {
        val r = 17f - by
        moveTo(71f, 8f + by)
        lineTo(8f + by + r, 8f + by)
        quadTo(8f + by, 8f + by, 8f + by, 8f + by + r)
        lineTo(8f + by, 64f - FOLD)
        lineTo(8f + FOLD, 64f - by)
        lineTo(71f, 64f - by)
        close()
    }
    private val edge = sheet(0f)
    private val face = sheet(2f)
    private val corner = Path().apply { moveTo(8f, 64f - FOLD); quadTo(18f, 64f - FOLD - 1f, 8f + FOLD - 1f, 64f - FOLD + 1f); quadTo(9f + FOLD, 54f, 8f + FOLD, 64f); close() }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        // Otherwise pulling the tab out of the edge would count as the phone's own "back" gesture.
        if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(Rect(0, 0, width, height))
    }

    override fun onDraw(canvas: Canvas) {
        val color = when (verdict) { Verdict.DANGER -> CRIMSON; Verdict.CAREFUL -> AMBER; Verdict.CLEAR -> EMERALD }
        canvas.scale(dp, dp)
        canvas.save()
        if (left) canvas.scale(-1f, 1f, 35f, 0f)
        paint.style = Paint.Style.STROKE
        paint.color = 0x06000000
        for (wide in 1..14) { // A soft shadow under the sheet.
            paint.strokeWidth = wide.toFloat()
            canvas.drawPath(edge, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = PAPER
        canvas.drawPath(edge, paint)
        paint.color = color
        canvas.drawPath(face, paint)
        if (docked) {
            canvas.save()
            canvas.clipPath(edge)
            canvas.translate(70f - hidden / dp, 0f)
            canvas.scale(-1f, 1f)
            canvas.drawRect(-1f, 0f, 13f, 72f, shade)
            canvas.restore()
        }
        paint.color = 0x33000000
        canvas.save()
        canvas.translate(1f, -1f)
        canvas.drawPath(corner, paint)
        canvas.restore()
        paint.color = PAPER
        canvas.drawPath(corner, paint)
        canvas.restore()

        // The shield is not mirrored. While the tab slides into the edge it moves to the free side, so its mark can always be read.
        val tucked = (hidden / dp / 34f).coerceIn(0f, 1f)
        val across = 39f - 17f * tucked
        canvas.translate(if (left) 70f - across else across, 35f)
        val size = .42f - .14f * tucked
        canvas.scale(size, size)
        canvas.translate(-50f, -50f)
        paint.color = PAPER
        canvas.drawPath(shield, paint)
        paint.color = if (verdict == Verdict.CAREFUL) INK else color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 13f
        when (verdict) {
            Verdict.DANGER -> { canvas.drawLine(35f, 33f, 65f, 63f, paint); canvas.drawLine(65f, 33f, 35f, 63f, paint) }
            Verdict.CAREFUL -> { canvas.drawLine(50f, 25f, 50f, 50f, paint); canvas.drawPoint(50f, 70f, paint) }
            Verdict.CLEAR -> { canvas.drawLine(31f, 49f, 44f, 62f, paint); canvas.drawLine(44f, 62f, 69f, 36f, paint) }
        }
    }

    private companion object {
        const val FOLD = 15f
        const val EMERALD = 0xFF0E9A6B.toInt()
        const val AMBER = 0xFFF2B33D.toInt()
        const val CRIMSON = 0xFFD32F3D.toInt()
        const val PAPER = 0xFFFDFAF3.toInt()
        const val INK = 0xFF0B1F3A.toInt()
    }
}

@SuppressLint("ViewConstructor")
private class BinView(context: Context) : View(context) {
    var hot = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
            val size = if (value) 1.12f else 1f
            animate().scaleX(size).scaleY(size).setDuration(150)
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    override fun onDraw(canvas: Canvas) {
        val c = width / 2f
        paint.style = Paint.Style.FILL
        paint.color = if (hot) 0xFFFF9F8A.toInt() else 0xE60B0D12.toInt()
        canvas.drawCircle(c, c, c * .86f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = c * .13f
        paint.color = if (hot) 0xFF0B0D12.toInt() else 0xFFFCFDFF.toInt()
        val r = c * .26f
        canvas.drawLine(c - r, c - r, c + r, c + r, paint)
        canvas.drawLine(c + r, c - r, c - r, c + r, paint)
    }
}

/** A button in the quick settings panel that checks what was copied. */
class CheckTile : TileService() {
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = MainActivity.checkCopied(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 2, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(intent)
        }
    }
}
