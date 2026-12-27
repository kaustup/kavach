package com.example.guard

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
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
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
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
import com.example.data.FamilyStore
import com.example.data.Lang
import com.example.data.SettingsStore
import com.example.data.Skin
import com.example.data.T
import com.example.data.Verdict
import com.example.ui.GUARD_PATH
import com.example.ui.OffCard
import com.example.ui.WarnCard
import com.example.ui.Warned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

// A small paper tab at the side of the screen, on top of other apps: dark blue at rest, green
// with a tick after a real check, amber with a !, or red with a cross. It rests half hidden in
// the edge. A tap slides it out, another tap opens the panel, and holding it offers to hide it
// for an hour or open Kavach. A scam folds it out to a small card for a few seconds and then
// leaves it red. Something doubtful only shows one word. What may push itself forward is
// decided by [Quiet]. It only shows what [MessageGuard] and [ScreenGuard] found, and rests
// between those moments.
class BubbleService : Service() {
    private lateinit var windows: WindowManager
    private var bubble: BubbleView? = null
    private var bin: BinView? = null
    private var menu: View? = null
    private var panel: PanelWindow? = null
    private val main = Handler(Looper.getMainLooper())
    private var caught: Newest? = null
    // It was announced. Otherwise the tab only has its colour.
    private var loud = false
    private var notice: View? = null
    private val calm = Runnable { setCaught(null) }
    private var greenUntil = 0L
    private val fade = Runnable { paint() }

    // The app whose warning was sent away. While it stays in front, what is on its screen does
    // not colour the tab again. Something new in it still does.
    private var sentAway: String? = null

    private fun onScreen(): Newest? {
        val live = Live.onScreen
        if (live == null || live.verdict == Verdict.CLEAR || live.app != sentAway) { sentAway = null; return live }
        return null
    }

    // The colour of the tab: a warning from just now, or else what is on the screen, or else
    // nothing at all.
    private fun paint() {
        val view = bubble ?: return
        val live = onScreen()?.verdict
        val before = view.verdict
        view.verdict = caught?.verdict ?: live ?: Verdict.CLEAR
        val off = Missing.now(this).isNotEmpty()
        val turned = off != view.off
        view.off = off
        view.fresh = live == Verdict.CLEAR || live == null && sentAway == null && SystemClock.elapsedRealtime() < greenUntil
        // The guard just stopped: the tab comes out to say so. It never goes on looking as if all were well.
        if (turned && off && !dragging && caught == null && Access.mayRemind(this)) slideTo(true)
        if (view.verdict != before || turned) describe()
        if (turned || title() != said) runCatching { getSystemService(NotificationManager::class.java).notify(41, notification()) }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val prefs by lazy { place(this) }

    private val tab by lazy { params(dp(TAB) + dp(SHADOW), dp(HEIGHT)) }
    private var out = false
    private var dragging = false
    private var slide: ValueAnimator? = null
    private val tuck = Runnable { slideTo(false) }

    private val comeBack = AlarmManager.OnAlarmListener { showOrHide() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        runCatching { FileGuard.sync(this) }
        windows = getSystemService(WindowManager::class.java)
        val lang = SettingsStore.get(this).now.lang
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, T("Floating guard", "तैरिने रक्षक")[lang], NotificationManager.IMPORTANCE_MIN),
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        // Android can refuse this when it restarts the guard by itself. It comes back when Kavach is opened.
        if (runCatching { ServiceCompat.startForeground(this, 41, notification(), type) }.isFailure || !Settings.canDrawOverlays(this)) return stopSelf()
        running = this
        addBubble()
        showOrHide()
        main.postDelayed(tuck, IDLE) // First it shows where it lives.
        // Allowed, taken away or paused: the tab knows at once.
        scope.launch { combine(ScreenGuard.live, MessageGuard.live, SettingsStore.get(this@BubbleService).flow, Access.flow) { _, _, _, _ -> }.collect { paint() } }
        waiting?.takeIf { (scam, _) -> System.currentTimeMillis() - scam.time < 60_000 }?.let { (scam, say) -> setCaught(scam, say) }
        waiting = null
    }

    private var said: T? = null
    private fun title() = when {
        Missing.now(this).isNotEmpty() -> T("Kavach Guard OFF chha", "कवच रक्षक बन्द छ")
        Missing.waking(this) -> T("Kavach Guard suru hudai chha", "कवच रक्षक सुरु हुँदै छ")
        else -> T("Kavach Guard on chha", "कवच रक्षक चालु छ")
    }

    // Says that the guard is on, with a way to pause it and to switch it off.
    private fun notification(): Notification {
        val settings = SettingsStore.get(this).now
        val lang = settings.lang
        val reads = ScreenGuard.hasAccess(this)
        fun act(name: String, code: Int) = PendingIntent.getService(this, code, Intent(this, BubbleService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(title().also { said = it }[lang])
            .setContentText(T("Tap the side tab.", "किनारको ट्याब थिच्नुहोस्।")[lang])
            .setContentIntent(PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .apply { if (reads) addAction(0, (if (settings.screenPaused) T("Read again", "फेरि पढ्ने") else T("Pause", "रोक्ने"))[lang], act(PAUSE, 2)) }
            .addAction(0, T("Off", "बन्द")[lang], act(OFF, 3))
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PAUSE -> {
                SettingsStore.get(this).update { it.copy(screenPaused = !it.screenPaused) }
                if (SettingsStore.get(this).now.screenPaused) Live.gone() else ScreenGuard.lookNow()
                runCatching { getSystemService(NotificationManager::class.java).notify(41, notification()) }
            }
            OFF -> {
                SettingsStore.get(this).update { it.copy(bubble = false) }
                stopSelf()
            }
        }
        return START_STICKY
    }

    private val screenWidth get() = resources.displayMetrics.widthPixels
    private val screenHeight get() = resources.displayMetrics.heightPixels
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun params(width: Int, height: Int = width) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    // Where the tab goes: flat against its edge, or pushed into it so that only a strip is
    // left.
    private fun restX(out: Boolean): Int {
        val hidden = if (out) 0 else dp(TAB - STRIP)
        return if (prefs.getBoolean("left", false)) -hidden else screenWidth - tab.width + hidden
    }

    // Slides like a sheet of paper: quick at first, then slower, and it does not bounce.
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
        // A scam stays out for as long as it is red.
        if (out && !(caught?.verdict == Verdict.DANGER && loud)) main.postDelayed(tuck, IDLE)
    }

    // A colour means there is something to read, so one tap is enough. Without one the first
    // tap only slides the tab out.
    private fun tapped() {
        val found = caught ?: onScreen()?.takeIf { it.verdict != Verdict.CLEAR }
        when {
            found != null -> showCard(found, touched = true)
            CallWatch.again() -> Unit
            Missing.now(this).isNotEmpty() -> showOff()
            out -> open()
            else -> slideTo(true)
        }
    }

    private fun go(intent: Intent) {
        // Not every phone has every settings page.
        if (runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // The small card beside the tab. When nobody has [touched] it, it folds back into the red
    // tab by itself.
    private fun showCard(found: Newest, touched: Boolean): Boolean {
        hideNotice()
        val warned = Warned.of(found)
        return Cards.show(this, call = false) { window ->
            fun done() { voice?.stop(); sentAway = found.app; setCaught(null); window.remove() }
            fun close() { Quiet.snooze(this, found); done() }
            window.onSwipe = ::close
            if (touched) window.touch()
            WarnCard(
                warned,
                SiteActions(
                    family = { FamilyStore.get(this).now.primary.let { person -> if (person == null || !dialFrom(this, person.number)) go(MainActivity.open(this, "family/add")) }; done() },
                    open = { go(found.page?.let { MainActivity.open(this, it) } ?: MainActivity.check(this, found.text)); done() },
                    close = ::close,
                ),
                onIdle = window::rest,
            )
        }
    }

    // What is missing, and the button that leads to it.
    private fun showOff() = Cards.show(this, call = false) { window ->
        val missing = Missing.now(this)
        OffCard(
            missing,
            onGive = { miss ->
                // The first time Kavach explains itself. Who has allowed it before goes straight to the phone's switch.
                if (miss.standing == Standing.PAUSED) { SettingsStore.get(this).update { it.copy(screenPaused = false, messageGuard = true) }; ScreenGuard.lookNow() }
                else go(if (miss.known) Access.page(this, miss.need.right) else MainActivity.open(this, miss.need.page))
                window.remove()
            },
            onLater = { Access.later(this); window.remove() },
        )
    }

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
                    hideNotice()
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
        bubble?.contentDescription = when (bubble?.verdict) {
            Verdict.DANGER -> T("Kavach found a scam. Open it.", "कवचले ठगी भेट्यो। खोल्नुहोस्।")
            Verdict.CAREFUL -> T("Kavach says be careful. Open it.", "कवच भन्छ: होसियार। खोल्नुहोस्।")
            else -> if (bubble?.off == true) T("Kavach Guard is off. Open it to see why.", "कवच रक्षक बन्द छ। कारण हेर्न खोल्नुहोस्।") else T("Open the Kavach panel", "कवचको प्यानल खोल्नुहोस्")
        }[SettingsStore.get(this).now.lang]
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hideMenu()
        hideNotice()
        hideBin()
        slide?.cancel()
        dragging = false
        panel?.remove()
        bubble?.let { runCatching { windows.removeView(it) } }
        bubble = null
        addBubble()
        paint()
        showOrHide()
        slideTo(caught?.verdict == Verdict.DANGER)
    }

    // The tab rests between the call pop-up at the top and the answer, hang up and pay buttons
    // at the bottom. Android draws the keyboard over it.
    private fun inBand(y: Int) = (screenHeight * .15f).toInt().let { top -> y.coerceIn(top, maxOf(top, (screenHeight * .6f).toInt() - tab.height)) }

    // Gone while the panel is open, for the hour it was sent away, and while Kavach itself is
    // opening.
    private fun showOrHide() {
        val left = prefs.getLong("hiddenUntil", 0) - System.currentTimeMillis()
        val alarms = getSystemService(AlarmManager::class.java)
        alarms.cancel(comeBack)
        // This alarm does not wake the phone. It goes off the next time the phone is awake.
        if (left > 0) alarms.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + left, "kavach", comeBack, main)
        bubble?.visibility = if (panel != null || folded || left > 0 || aside && caught == null) View.GONE else View.VISIBLE
    }

    // What holding the bubble offers. It closes by itself when it is not used.
    private fun showMenu() {
        hideMenu()
        val lang = SettingsStore.get(this).now.lang
        val rows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(0xF00B1F3A.toInt()); cornerRadius = dp(20).toFloat() }
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        fun row(words: T, action: () -> Unit) = rows.addView(TextView(this).apply {
            text = words[lang]
            textSize = 18f
            setTextColor(0xFFF4F7FB.toInt())
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(56)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setOnClickListener { hideMenu(); action() }
        })
        row(T("Hide for 1 hour", "१ घण्टा लुकाउने")) {
            prefs.edit { putLong("hiddenUntil", System.currentTimeMillis() + HOUR) }
            showOrHide()
        }
        if (ScreenGuard.hasAccess(this)) {
            val reading = SettingsStore.get(this).now.screenPaused.not()
            row(if (reading) T("Pause screen reading", "स्क्रिन पढ्न रोक्ने") else T("Start again", "फेरि सुरु")) {
                SettingsStore.get(this).update { it.copy(screenPaused = reading) }
                if (reading) Live.gone() else ScreenGuard.lookNow()
            }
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
        if (panel != null) return
        // While something is missing, an old "nothing found" must not stand there as an answer.
        val scam = Live.now?.takeIf { it.verdict != Verdict.CLEAR || Missing.now(this).isEmpty() }
        voice?.stop()
        setCaught(null)
        val left = bubble?.left ?: return
        panel = runCatching {
            PanelWindow(this, left, scam) {
                panel = null
                showOrHide()
                ScreenGuard.lookNow()
            }
        }.getOrNull()
        showOrHide()
    }

    private fun setCaught(scam: Newest?, say: Quiet.Say = Quiet.Say.POP) {
        if (say == Quiet.Say.NOTHING) return
        // Something doubtful does not push a scam away that nobody has looked at yet, and an old one does not hide a new one.
        if (scam != null && caught?.verdict == Verdict.DANGER && (scam.verdict == Verdict.CAREFUL || say != Quiet.Say.POP)) return
        main.removeCallbacks(calm)
        caught = scam
        loud = scam != null && say == Quiet.Say.POP
        paint()
        describe()
        showOrHide()
        hideNotice()
        // It is in the history. The tab never stays red for good because of something that is long gone.
        if (scam != null) main.postDelayed(calm, if (scam.verdict == Verdict.DANGER && loud) RED else 60_000)
        if (scam != null && !loud) return
        if (!dragging) slideTo(scam != null)
        if (scam == null) return
        // A file, a call or a site has brought its own card.
        if (!scam.seen.carded || scam.verdict == Verdict.CAREFUL && scam.seen == Route.SITE) {
            if (prefs.getLong("hiddenUntil", 0) > System.currentTimeMillis()) return
            if (scam.verdict == Verdict.DANGER) { if (!dragging) showCard(scam, touched = false) } else showNotice()
        }
        if (scam.verdict != Verdict.DANGER) return buzz(VibrationEffect.createOneShot(60, 90))
        buzz(VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 180, 120, 260), -1))
        speak(scam.seen)
    }

    private fun buzz(effect: VibrationEffect) { runCatching { getSystemService(Vibrator::class.java).vibrate(effect) } }

    private var voice: Voice? = null
    private var spoke = 0L

    // Says the warning aloud, unless the phone is on silent or somebody is on a call.
    private fun speak(seen: Route) {
        val audio = getSystemService(AudioManager::class.java)
        val now = SystemClock.elapsedRealtime()
        if (!SettingsStore.get(this).now.speak || audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || audio.mode != AudioManager.MODE_NORMAL || spoke > 0 && now - spoke < 15_000) return
        spoke = now
        voice?.stop()
        // With a Nepali voice it speaks Nepali. An English voice reads the same words from Roman letters.
        voice = Voice(this, Lang.NE, if (seen == Route.SITE) T("Yo site thagi ho. Kavach le rokyo.", "यो साइट ठगी हो। कवचले रोक्यो।") else if (seen == Route.FILE) T("Roknuhos! Yo file thagi jasto chha. Install nagarnuhos.", "रोक्नुहोस्! यो फाइल ठगी जस्तो छ। इन्स्टल नगर्नुहोस्।") else T("Roknuhos! Yo scam jasto chha. Link nathichnuhos. OTP nadinuhos.", "रोक्नुहोस्! यो ठगी जस्तो छ। लिंक नथिच्नुहोस्। ओटीपी नदिनुहोस्।"))
    }

    private val closeNotice = Runnable { hideNotice() }

    // One word beside the amber tab. It opens the card when it is tapped, and goes away by
    // itself.
    private fun showNotice() {
        val now = SettingsStore.get(this).now
        val dark = now.skin == Skin.DARK || now.skin == Skin.SYSTEM && resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val pill = TextView(this).apply {
            text = T("SAVDHAN", "सावधान")[now.lang]
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setTextColor(if (dark) 0xFFF4F7FB.toInt() else 0xFF0B1F3A.toInt())
            background = GradientDrawable().apply { setColor(if (dark) 0xFF132A47.toInt() else 0xFFFFFDF8.toInt()); cornerRadius = dp(24).toFloat(); setStroke(dp(2), 0xFFF2B33D.toInt()) }
            setPadding(dp(18), 0, dp(18), 0)
            setOnClickListener { tapped() }
        }
        val place = params(WindowManager.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or if (bubble?.left == true) Gravity.START else Gravity.END
            x = tab.width + dp(4)
            y = tab.y + dp(4)
        }
        if (runCatching { windows.addView(pill, place) }.isSuccess) notice = pill
        main.postDelayed(closeNotice, IDLE)
    }

    private fun hideNotice() {
        main.removeCallbacks(closeNotice)
        notice?.let { runCatching { windows.removeView(it) } }
        notice = null
    }

    override fun onDestroy() {
        if (running === this) running = null
        scope.cancel()
        main.removeCallbacksAndMessages(null)
        getSystemService(AlarmManager::class.java).cancel(comeBack)
        slide?.cancel()
        voice?.stop()
        hideMenu()
        hideNotice()
        hideBin()
        panel?.remove()
        bubble?.let { runCatching { windows.removeView(it) } }
        bubble = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "bubble"
        private const val PAUSE = "pause"
        private const val OFF = "off"
        internal const val SIZE = .78f // The tab is drawn 62 wide and 72 high and then made this much smaller.
        private const val TAB = 48 // How far it sticks out, in dp.
        private const val STRIP = 24 // How much of it is left when it is tucked away.
        private const val HEIGHT = 56
        private const val SHADOW = 6
        private const val IDLE = 3_000L
        internal const val RED = 30_000L
        private const val HOUR = 60 * 60_000L

        // Where the bubble was left, and until when it is hidden.
        private fun place(context: Context) = context.getSharedPreferences("bubble", Context.MODE_PRIVATE)
        @SuppressLint("StaticFieldLeak") // Cleared in onDestroy.
        @Volatile private var running: BubbleService? = null

        // Starts or stops the bubble to match the settings. Call it while the app is on screen.
        fun sync(context: Context) {
            val intent = Intent(context, BubbleService::class.java)
            if (SettingsStore.get(context).now.bubble && Settings.canDrawOverlays(context)) ContextCompat.startForegroundService(context, intent)
            else {
                place(context).edit { remove("hiddenUntil") } // Switched off and on again means: show it.
                context.stopService(intent)
            }
        }

        // Kavach is opening. The tab stays away from its first page, unless it has something to
        // say.
        fun aside(on: Boolean) {
            if (aside == on) return
            aside = on
            running?.let { it.main.post { it.showOrHide() } }
        }

        private var aside = false

        // A card about a file or a call is open in the place of the tab.
        fun folded(on: Boolean) {
            folded = on
            running?.let { it.main.post { it.showOrHide() } }
        }

        private var folded = false

        // A real check just found nothing. The tab is green for a minute, and has no colour of
        // its own before and after that.
        fun checked() {
            running?.let { service ->
                service.main.post {
                    service.greenUntil = SystemClock.elapsedRealtime() + 60_000
                    service.paint()
                    service.main.removeCallbacks(service.fade)
                    service.main.postDelayed(service.fade, 60_100)
                }
            }
        }

        fun repaint() { running?.let { it.main.post { it.paint() } } }

        fun isRunning() = running != null

        fun isShown() = running?.let { it.bubble?.visibility == View.VISIBLE && Settings.canDrawOverlays(it) } == true

        // Where the tab is on the screen, so that Kavach does not read itself.
        fun spot(): Rect? = listOfNotNull(tabSpot(), Cards.spot()).reduceOrNull { all, one -> Rect(all).apply { union(one) } }

        private fun tabSpot(): Rect? = running?.takeIf { it.bubble != null }?.let { on -> on.tab.let { if (on.notice != null) Rect(0, it.y, on.screenWidth, it.y + maxOf(it.height, on.notice?.height ?: 0)) else Rect(it.x, it.y, it.x + it.width, it.y + it.height) } }

        // What was found while Android had stopped the tab. The tab shows it as soon as it is
        // back.
        @Volatile private var waiting: Pair<Newest, Quiet.Say>? = null

        fun alarm(scam: Newest) {
            running?.let { alarm(it, scam) }
        }

        // The same, and it brings the tab back first when Android has stopped it. The answer
        // says whether this may be made a fuss about.
        fun alarm(context: Context, scam: Newest): Quiet.Say {
            val say = Quiet.ask(context, scam)
            val service = running
            if (service != null) service.main.post { service.setCaught(scam, say) }
            else if (say != Quiet.Say.NOTHING && SettingsStore.get(context).now.bubble) {
                waiting = scam to say
                runCatching { sync(context.applicationContext) }
            }
            return say
        }

        // Somebody has dealt with the card, so the tab goes back to rest.
        fun seen() { running?.let { it.main.post { it.setCaught(null) } } }

        // Where a card belongs: which side the tab is on, and how far down, as a part of the
        // screen.
        fun side(context: Context) = place(context).getBoolean("left", false)
        fun height(context: Context) = place(context).getFloat("height", .33f).coerceIn(.08f, .45f)
    }
}

// A tab of coloured paper with the shield on it. The mark changes with the colour, for people
// who cannot tell the colours apart.
@SuppressLint("ViewConstructor")
private class BubbleView(context: Context) : View(context) {
    var verdict = Verdict.CLEAR
        set(value) { if (field != value) { field = value; write() }; invalidate() }
    // A check has just found nothing. Without one the tab stays dark blue, because green would
    // claim too much.
    var fresh = false
        set(value) { if (field != value) { field = value; write(); invalidate() } }
    // A permission is missing or the guard is not running. Then there is no tick, only a
    // crossed-out shield and the word OFF.
    var off = false
        set(value) { if (field != value) { field = value; write(); invalidate() } }
    // It sticks out of the left edge, so its round side is on the right.
    var left = false
        set(value) { if (field != value) { field = value; invalidate() } }
    // It touches the edge, so the edge throws a shadow on it. How much of it is behind the edge
    // is [hidden].
    var docked = true
        set(value) { field = value; invalidate() }
    var hidden = 0f
        set(value) { if (field != value) { field = value; invalidate() } }

    // How much of the tick, the cross or the line through the shield is drawn. A new mark is
    // drawn once, like with a pen.
    private var pen = 1f
    private var writer: ValueAnimator? = null
    private fun write() {
        writer?.cancel()
        pen = 1f
        if (!isAttachedToWindow || !ValueAnimator.areAnimatorsEnabled() || SettingsStore.get(context).now.calm) return
        pen = 0f
        writer = ValueAnimator.ofFloat(0f, 1f).apply { startDelay = 120; duration = 420; interpolator = DecelerateInterpolator(1.4f); addUpdateListener { pen = it.animatedValue as Float; invalidate() }; start() }
    }
    override fun onDetachedFromWindow() { writer?.cancel(); pen = 1f; super.onDetachedFromWindow() }

    private val unit = resources.displayMetrics.density * BubbleService.SIZE
    private val shield: Path = PathParser.createPathFromPathData(GUARD_PATH)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val shade = Paint().apply { shader = LinearGradient(0f, 0f, 13f, 0f, 0x4D000000, 0, Shader.TileMode.CLAMP) }

    // The sheet, sticking out to the left of x = 70, with one corner folded over. [by] makes it
    // smaller all round.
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
        val silent = off && verdict == Verdict.CLEAR
        val color = when (verdict) { Verdict.DANGER -> CRIMSON; Verdict.CAREFUL -> AMBER; Verdict.CLEAR -> if (silent) GREY else if (fresh) EMERALD else INK }
        canvas.scale(unit, unit)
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
            canvas.translate(70f - hidden / unit, 0f)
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
        val tucked = (hidden / unit / 31f).coerceIn(0f, 1f)
        val across = 39f - 17f * tucked
        canvas.translate(if (left) 70f - across else across, if (silent) 28f - 6f * tucked else 35f)
        if (silent) {
            paint.color = AMBER
            paint.textSize = 15f - 1.5f * tucked
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("OFF", 0f, 29f - 5f * tucked, paint) // Clear of the folded corner.
        }
        val size = (.42f - .14f * tucked) * if (silent) .8f else 1f
        canvas.scale(size, size)
        canvas.translate(-50f, -50f)
        paint.color = PAPER
        canvas.drawPath(shield, paint)
        paint.color = if (verdict == Verdict.CAREFUL) INK else color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 13f
        // The line from one point to the other, as far as the pen has come between [from] and
        // [to].
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, from: Float = 0f, to: Float = 1f) {
            val part = ((pen - from) / (to - from)).coerceIn(0f, 1f)
            if (part > 0f) canvas.drawLine(x1, y1, x1 + (x2 - x1) * part, y1 + (y2 - y1) * part, paint)
        }
        when (verdict) {
            Verdict.DANGER -> { line(35f, 33f, 65f, 63f, 0f, .5f); line(65f, 33f, 35f, 63f, .5f, 1f) }
            Verdict.CAREFUL -> { line(50f, 25f, 50f, 50f, 0f, .7f); if (pen > .8f) canvas.drawPoint(50f, 70f, paint) }
            Verdict.CLEAR -> if (silent) { line(18f, 14f, 82f, 86f); paint.strokeWidth = 6f; paint.color = AMBER; line(16f, 12f, 84f, 88f) } else if (fresh) { line(31f, 49f, 44f, 62f, 0f, .35f); line(44f, 62f, 69f, 36f, .35f, 1f) }
        }
    }

    private companion object {
        const val FOLD = 15f
        const val EMERALD = 0xFF0E9A6B.toInt()
        const val AMBER = 0xFFF2B33D.toInt()
        const val GREY = 0xFF4B5663.toInt()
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

// A button in the quick settings panel that checks what was copied.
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
