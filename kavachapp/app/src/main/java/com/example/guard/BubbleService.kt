package com.example.guard

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.PathParser
import com.example.MainActivity
import com.example.R
import com.example.data.SettingsStore
import com.example.data.T
import com.example.ui.GUARD_PATH
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The guard on top of other apps. Tap it and a panel slides out with the switches and a check of what was copied.
 * It cannot see the screen. When the message guard catches a scam it turns red, and a tap shows that message.
 */
class BubbleService : Service() {
    private lateinit var windows: WindowManager
    private var bubble: BubbleView? = null
    private var bin: BinView? = null
    private var panel: PanelWindow? = null
    private val main = Handler(Looper.getMainLooper())
    private var caught: String? = null
    private val calm = Runnable { setCaught(null) }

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
        ServiceCompat.startForeground(this, 41, notification, type)
        if (!Settings.canDrawOverlays(this)) return stopSelf()
        running = this
        addBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    private val screenWidth get() = resources.displayMetrics.widthPixels
    private val screenHeight get() = resources.displayMetrics.heightPixels
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun params(size: Int) = WindowManager.LayoutParams(
        size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubble() {
        val size = dp(64)
        val at = params(size).apply {
            x = screenWidth - size - dp(4)
            y = screenHeight / 3
        }
        val view = BubbleView(this)
        view.contentDescription = T("Open the Kavach panel", "कवचको प्यानल खोल्नुहोस्")[SettingsStore.get(this).now.lang]
        view.setOnClickListener { open() }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var downX = 0f
        var downY = 0f
        var dragging = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = at.x; startY = at.y; downX = event.rawX; downY = event.rawY; dragging = false
                    view.animate().scaleX(.9f).scaleY(.9f).setDuration(120)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && hypot(dx, dy) > slop) {
                        dragging = true
                        showBin()
                    }
                    if (dragging) {
                        at.x = startX + dx.toInt()
                        at.y = startY + dy.toInt()
                        windows.updateViewLayout(view, at)
                        bin?.hot = overBin(at, size)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator())
                    if (!dragging) {
                        if (event.actionMasked == MotionEvent.ACTION_UP) view.performClick()
                    } else if (overBin(at, size)) {
                        SettingsStore.get(this).update { it.copy(bubble = false) }
                        stopSelf()
                    } else {
                        at.x = if (at.x + size / 2 < screenWidth / 2) dp(4) else screenWidth - size - dp(4)
                        at.y = at.y.coerceIn(dp(40), screenHeight - size - dp(40))
                        windows.updateViewLayout(view, at)
                    }
                    hideBin()
                }
            }
            true
        }
        windows.addView(view, at)
        bubble = view
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        panel?.remove()
        bubble?.let { windows.removeView(it) }
        addBubble()
        bubble?.angry = caught != null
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

    private fun overBin(at: WindowManager.LayoutParams, size: Int) =
        abs(at.x + size / 2 - screenWidth / 2) < dp(64) && at.y + size / 2 > screenHeight - dp(170)

    private fun open() {
        val text = caught
        setCaught(null)
        val view = bubble ?: return
        val left = (view.layoutParams as? WindowManager.LayoutParams)?.let { it.x + it.width / 2 < screenWidth / 2 } ?: false
        view.visibility = View.GONE
        panel = PanelWindow(this, left, text) {
            panel = null
            bubble?.visibility = View.VISIBLE
        }
    }

    private fun setCaught(text: String?) {
        main.removeCallbacks(calm)
        caught = text
        bubble?.angry = text != null
        if (text != null) main.postDelayed(calm, 60_000)
    }

    override fun onDestroy() {
        if (running === this) running = null
        main.removeCallbacksAndMessages(null)
        hideBin()
        panel?.remove()
        bubble?.let { windows.removeView(it) }
        bubble = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "bubble"
        @SuppressLint("StaticFieldLeak") // Cleared in onDestroy.
        @Volatile private var running: BubbleService? = null

        /** Starts or stops the bubble to match the settings. Call it while the app is on screen. */
        fun sync(context: Context) {
            val intent = Intent(context, BubbleService::class.java)
            if (SettingsStore.get(context).now.bubble && Settings.canDrawOverlays(context)) ContextCompat.startForegroundService(context, intent)
            else context.stopService(intent)
        }

        fun alarm(text: String) {
            running?.let { it.main.post { it.setCaught(text) } }
        }
    }
}

/** The guard's face: calm blue, or red with a cross when something was caught. */
@SuppressLint("ViewConstructor")
private class BubbleView(context: Context) : View(context) {
    var angry = false
        set(value) {
            field = value
            invalidate()
            if (value) animate().rotationBy(360f).setDuration(600)
        }
    private val shield: Path = PathParser.createPathFromPathData(GUARD_PATH)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    override fun onDraw(canvas: Canvas) {
        val scale = width / 100f
        canvas.scale(.78f, .78f, width / 2f, height / 2f) // Room for the outline.
        canvas.scale(scale, scale)
        fun shape(color: Int, stroke: Float) {
            paint.color = color
            paint.style = Paint.Style.FILL_AND_STROKE
            paint.strokeWidth = stroke
            canvas.drawPath(shield, paint)
        }
        shape(0xFF0B0D12.toInt(), 22f)
        shape(if (angry) 0xFFFF9F8A.toInt() else 0xFFA3CCFF.toInt(), 6f)
        paint.color = 0xFF0B0D12.toInt()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 10f
        if (angry) {
            canvas.drawLine(36f, 34f, 64f, 62f, paint)
            canvas.drawLine(64f, 34f, 36f, 62f, paint)
        } else {
            canvas.drawLine(36f, 41f, 36f, 51f, paint)
            canvas.drawLine(64f, 41f, 64f, 51f, paint)
        }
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
