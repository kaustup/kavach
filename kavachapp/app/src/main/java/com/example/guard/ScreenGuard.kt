package com.example.guard

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.annotation.RequiresApi
import com.example.MainActivity
import com.example.data.Check
import com.example.data.Journal
import com.example.data.KavachDatabase
import com.example.data.SettingsStore
import com.example.data.Shared
import com.example.data.T
import com.example.data.Tally
import com.example.data.Verdict
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.abs

// Reads the screen while a chat, browser or gallery is open, and warns when it shows a scam. A
// notification listener cannot do this: it only hears about new messages, never about a picture
// that is open or a web page. The person switches it on in Android's accessibility settings
// after Kavach has said what it does. It reads visible text, and takes a picture of the screen
// to read words and QR codes inside images. The picture is thrown away as soon as it is read.
// It never reads what is being typed, stops while a password field is on the screen, and leaves
// wallets and banks alone. Nothing is sent anywhere, and it cannot and does not press anything.
@SuppressLint("AccessibilityPolicy")
class ScreenGuard : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, problem -> Trace.note(Link.SERVICE, false, "stopped by ${problem.javaClass.simpleName}") })
    private val busy = Mutex()
    private var timer: Job? = null
    private var waitingSince = 0L
    @Volatile private var places: Map<String, Place> = emptyMap()
    private val seen = object : LinkedHashMap<String, Sight>() { override fun removeEldestEntry(eldest: Map.Entry<String, Sight>) = size > 400 }
    private val shown = ConcurrentHashMap<String, Long>()
    private var lastPicture = 0L
    private var lastSketch: IntArray? = null
    private var inPicture: List<Sight> = emptyList()
    private var lastText = 0
    private var events = 0
    private var misses = 0
    private var staying: Job? = null
    private var stayingWith = ""
    // How many looks in a row found the same picture.
    @Volatile private var still = 0
    // When the change that is being looked at was reported, to measure how long a warning
    // takes.
    @Volatile private var changedAt = 0L
    var eyes: Eyes = PhoneEyes()
    // Tests put their own picture of the screen here.
    internal var camera: (() -> Pair<Bitmap?, Int>)? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = this
        watch()
        state.value = true
        Trace.note(Link.SERVICE, true, "connected, watching ${places.size} apps, Android ${Build.VERSION.SDK_INT}")
        Access.tell(this, Right.SCREEN, "Connected by Android")
        runCatching { BubbleService.sync(this) }
        CallWatch.listen(this)
        soon(SETTLE) // Something may be open already, and then no change is reported.
    }

    // Tells Android which apps this is about. Events from any other app never reach Kavach.
    private fun watch() {
        places = Places.all(this)
        serviceInfo?.let { info ->
            info.packageNames = places.keys.toTypedArray()
            serviceInfo = info
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (SettingsStore.get(this).now.screenPaused) return
        val app = event.packageName?.toString() ?: return
        val place = places[app] ?: return
        val opened = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (opened && place == Place.WALLET) { ScamTriangle.wallet(this); Panic.cover(this, Cover.WALLET) }
        if (opened && place == Place.INSTALLER) Panic.cover(this, Cover.INSTALL)
        if (place == Place.WALLET) return Live.gone()
        if (place == Place.INSTALLER) return InstallWatch.changed(this, ::installPage)
        if (app == packageName && testing.value == null) return
        if (events == 0) changedAt = SystemClock.elapsedRealtime()
        if (events++ == 0 || opened) Trace.note(Link.EVENT, true, "$app ${AccessibilityEvent.eventTypeToString(event.eventType)}")
        // A page that was just opened does not have to wait for the pause between two pictures.
        if (opened) lastPicture = minOf(lastPicture, SystemClock.elapsedRealtime() - COOL_DOWN + SHORTEST)
        soon(SETTLE)
    }

    private val panicKeys = PanicKeys()

    // Only looks for volume up, down, up. The key always goes on to the phone, and nothing
    // about it is kept.
    override fun onKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0 && SettingsStore.get(this).now.panicKeys && panicKeys.pressed(event.keyCode, event.eventTime) && !Panic.isOn(this)) Panic.start(this)
        return false
    }

    // Waits until the screen has been still for a moment, but not forever, because some screens
    // never are.
    @Synchronized
    private fun soon(wait: Long) {
        val now = SystemClock.elapsedRealtime()
        if (waitingSince == 0L) waitingSince = now
        timer?.cancel()
        timer = scope.launch {
            delay(minOf(wait, waitingSince + LONGEST - now).coerceAtLeast(0))
            waitingSince = 0
            scope.launch { if (busy.tryLock()) try { look() } finally { busy.unlock() } else soon(SETTLE) }
        }
    }

    // The app in front. Some phones say there is none for a moment, then the list of windows
    // still knows.
    private fun front(): AccessibilityNodeInfo? = runCatching { rootInActiveWindow }.getOrNull()
        ?: runCatching { windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.sortedByDescending { it.layer }.firstNotNullOfOrNull { it.root } }.getOrNull()

    private suspend fun look() {
        if (SettingsStore.get(this).now.screenPaused) return Live.gone()
        val root = front()
        if (root == null) {
            Trace.note(Link.TEXT, false, "Android gave no window")
            if (++misses <= 3) soon(SETTLE)
            return
        }
        misses = 0
        val app = root.packageName?.toString() ?: return
        val place = places[app]
        val test = app == packageName
        if (place == null || place == Place.WALLET || place == Place.INSTALLER || test && testing.value == null) {
            if (!test) Live.gone()
            return
        }
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) return Live.gone()
        stay(app, test)
        val page = read(root, place)
        pausedFor.value = page == null
        if (page == null) {
            Trace.note(Link.TEXT, true, "$app has a password field, not read")
            return Live.gone()
        }
        val name = if (test) T("Kavach test", "कवच परीक्षण")[SettingsStore.get(this).now.lang] else label(app)
        val reader = ScreenGuardPipeline(Shared.reported(this))
        val key = page.pieces.map { it.text }.hashCode()
        if (key != lastText || events > 0) Trace.note(Link.TEXT, page.pieces.isNotEmpty(), "$app events=$events nodes=${page.nodes} texts=${page.pieces.size} letters=${page.pieces.sumOf { it.text.length }} pictures=${page.pictures.size} changed=${key != lastText}")
        lastText = key
        events = 0

        var sights = emptyList<Sight>()
        if (!test && place != Place.GALLERY) {
            sights = reader.texts(place, page)
            sights.maxByOrNull { it.outcome.score }?.let { Trace.engine("text", it.outcome) }
            Tally.get(this).readText(name)
            // A web page is one thing to check, however many lines it has.
            if (place == Place.PAGE) sights.maxByOrNull { it.outcome.score }?.let { count(listOf(it), name) } else count(sights, name)
            show(sights, name, false)
            tell(sights, name, false)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (pictures(place, page, reader, name, test, app)) {
            show(sights + inPicture, name, test)
            tell(inPicture, name, test)
        }
    }

    // What the tab and the panel say about this screen. Without a word that could be read there
    // is no answer, and never a green one.
    private fun show(sights: List<Sight>, name: String, test: Boolean) {
        val worst = sights.filter { sight -> sight.outcome.verdict != Verdict.CLEAR || sight.text.count { it.isLetter() } >= 8 }.maxByOrNull { it.outcome.score }
        if (test && worst?.outcome?.verdict != Verdict.DANGER) return
        if (worst == null) return Live.gone()
        Live.show(found(worst, name))
    }

    // Stays with the app in front. Some apps draw a new picture without reporting a change, so
    // the screen is looked at again every few seconds, less often when nothing moves or the
    // battery is low. It ends when the app is left or the screen is off.
    private fun stay(app: String, test: Boolean) {
        if (staying?.isActive == true && stayingWith == app) return
        staying?.cancel()
        stayingWith = app
        still = 0
        staying = scope.launch {
            val power = getSystemService(PowerManager::class.java)
            var lost = 0
            while (true) {
                delay(if (power.isPowerSaveMode || still > 8) 5_000 else 2_500)
                if (!power.isInteractive || SettingsStore.get(this@ScreenGuard).now.screenPaused || test && testing.value == null) break
                val front = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
                if (front == null) { if (++lost > 3) break else continue }
                lost = 0
                if (front == packageName && !test) continue // The panel is open on top of it.
                if (front != app) break
                if (busy.tryLock()) try { look() } finally { busy.unlock() }
            }
            Live.gone()
        }
    }

    private fun found(sight: Sight, name: String, test: Boolean = false) = Newest(sight.text, name, key = sight.key, test = test, verdict = sight.outcome.verdict, seen = if (sight.picture) Route.PICTURE else Route.TEXT, outcome = sight.outcome,
        sender = MessageGuard.newest(this)?.takeIf { it.app == name && Tally.key(it.text) == Tally.key(sight.text) }?.sender)

    // Reads the words inside pictures. False when it could not look, so that nobody takes
    // silence for an answer.
    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun pictures(place: Place, page: Page, reader: ScreenGuardPipeline, name: String, test: Boolean, front: String): Boolean {
        val since = SystemClock.elapsedRealtime() - lastPicture
        if (since < COOL_DOWN) {
            soon(COOL_DOWN - since)
            return false
        }
        val picture = photograph() ?: return false
        // The picture shows the whole screen. When somebody left in that moment, it is the list of recent apps or another app.
        val now = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (now != null && now != front) { picture.recycle(); return false }
        if (changedAt == 0L) changedAt = SystemClock.elapsedRealtime()
        lastPicture = SystemClock.elapsedRealtime()
        try {
            val sketch = sketch(picture)
            // An app that forbids pictures of itself gives a black one. That is no reason to call it safe.
            if (sketch.drop(24).let { it.max() - it.min() } < 6) {
                Trace.note(Link.SHOT, false, "$name shows a protected or empty screen")
                return false
            }
            val same = lastSketch?.let { old -> sketch.indices.count { abs(sketch[it] - old[it]) > 10 } < 3 } == true
            if (same) {
                still++
                return true
            }
            still = 0
            val whole = Rect(0, 0, picture.width, picture.height)
            val from = SystemClock.elapsedRealtime()
            val printed = runCatching { eyes.readSmall(picture) }.onFailure { Trace.note(Link.OCR, false, "${it.javaClass.simpleName}") }.getOrNull() ?: return false
            lastRead = SystemClock.elapsedRealtime() - from
            Trace.note(Link.OCR, true, "lines=${printed.count { !it.code }} letters=${printed.filter { !it.code }.sumOf { it.text.length }} qr=${printed.count { it.code }} in ${SystemClock.elapsedRealtime() - from} ms")
            lastSketch = sketch
            inPicture = reader.pictures(place, page, printed, whole, statusBar(), BubbleService.spot())
            inPicture.maxByOrNull { it.outcome.score }?.let { Trace.engine("picture", it.outcome) }
            if (!test) {
                Tally.get(this).readPicture(name)
                count(inPicture, name)
            }
            return true
        } finally {
            picture.recycle()
        }
    }

    // Only what was not seen before counts as checked.
    private fun count(sights: List<Sight>, app: String) = sights.forEach {
        if (it.text.length >= 20 && seen.put(it.key, it) == null) {
            Tally.get(this).checked(it.text, it.outcome.verdict, app)
            Journal.get(this).add(app, if (it.picture) Journal.PICTURE else Journal.SCREEN, "", it.outcome)
        }
    }

    // Warns once about each thing, and again when it has been away and somebody opens it once
    // more.
    private suspend fun tell(sights: List<Sight>, app: String, test: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val worst = sights.filter { it.outcome.verdict != Verdict.CLEAR }.distinctBy { it.key }.filter {
            val last = shown.put(it.key, now)
            last == null || test && testing.value?.found == null || now - last > AGAIN
        }.maxByOrNull { it.outcome.score } ?: return
        if (shown.size > 300) shown.values.removeAll { now - it > 3_600_000 }
        if (test) testing.value = testing.value?.copy(found = worst, after = now - (testing.value?.since ?: now))
        val danger = worst.outcome.verdict == Verdict.DANGER
        Trace.note(Link.TAB, BubbleService.isRunning(), "${worst.outcome.verdict} ${if (worst.picture) "from a picture" else "from text"}, ${now - changedAt} ms after the change")
        changedAt = 0
        if (!danger && "****" in worst.text) ScamTriangle.code(this) // Matters while a stranger is on the phone.
        val settings = SettingsStore.get(this).now
        if (!test && settings.keepHistory && danger) KavachDatabase.get(this).dao().add(Check(text = worst.text, verdict = worst.outcome.verdict, source = app))
        val say = BubbleService.alarm(this, found(worst, app, test))
        // The tab says it already. Without the tab a notification has to.
        if (danger && !test && say == Quiet.Say.POP && !BubbleService.isShown()) Alerts.show(
            this, worst.key.hashCode(), T("SCAM! $app", "ठगी! $app")[settings.lang],
            T("Nathicha. Paisa napathau.", "नथिच्नुहोस्। पैसा नपठाउनुहोस्।")[settings.lang], MainActivity.check(this, worst.text),
        )
    }

    // The words on the phone's own install page.
    private fun installPage(): List<String> {
        val root = front()?.takeIf { places[it.packageName?.toString()] == Place.INSTALLER } ?: return emptyList()
        return read(root, Place.INSTALLER)?.pieces.orEmpty().map { it.text }
    }

    // The visible text, without anything that is being typed. Null while a password can be seen
    // or entered.
    private fun read(root: AccessibilityNodeInfo, place: Place): Page? {
        val pieces = mutableListOf<Piece>()
        val pictures = mutableListOf<Rect>()
        val typed = mutableListOf<Rect>()
        var address: String? = null
        var count = 0
        var secret = false
        val until = SystemClock.elapsedRealtime() + 1_500
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (secret || ++count > 2500 || depth > 80 || SystemClock.elapsedRealtime() > until || !node.isVisibleToUser) return
            if (node.isPassword || node.isEditable && SECRET_FIELD.containsMatchIn("${node.hintText ?: ""} ${node.contentDescription ?: ""}")) { secret = true; return }
            val text = node.text?.toString().orEmpty()
            val at = Rect().also(node::getBoundsInScreen)
            if (node.isEditable) {
                // The address bar is an input field too. It counts as an address while nobody is typing in it.
                if (place == Place.PAGE && !node.isFocused && address == null && ADDRESS.matches(text)) address = text
                typed += at
                return
            }
            // Some chat apps draw their messages themselves and only describe them to screen readers.
            val about = node.contentDescription?.toString().orEmpty()
            if (text.isNotBlank()) pieces += Piece(text.take(1500), at) else {
                if (about.length >= 20) pieces += Piece(about.take(1500), Rect())
                if (node.childCount == 0) pictures += at
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it, depth + 1) }
        }
        visit(root, 0)
        return if (secret) null else Page(pieces, pictures, address, count, typed + keyboard())
    }

    // Where the keyboard is. Its suggestions are nobody's message.
    private fun keyboard(): List<Rect> = runCatching { windows.filter { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }.map { Rect().also(it::getBoundsInScreen) } }.getOrDefault(emptyList())

    // Android allows about one picture a second and can refuse for a moment. A still screen
    // reports no change later, so it is tried again here.
    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun photograph(): Bitmap? {
        repeat(3) { attempt ->
            val (picture, code) = camera?.invoke() ?: shoot()
            Trace.note(Link.SHOT, picture != null, if (picture != null) "${picture.width}x${picture.height}, try ${attempt + 1}" else "code $code ${SHOT_CODES[code] ?: ""}, try ${attempt + 1}")
            if (picture != null) return picture
            delay(1_100)
        }
        return null
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun shoot(): Pair<Bitmap?, Int> = suspendCancellableCoroutine { next ->
        takeScreenshot(Display.DEFAULT_DISPLAY, Dispatchers.Default.asExecutor(), object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val copy = result.hardwareBuffer.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.let { hard -> hard.copy(Bitmap.Config.ARGB_8888, false).also { hard.recycle() } }
                }
                if (next.isActive) next.resume(copy to 0) else copy?.recycle()
            }

            override fun onFailure(errorCode: Int) { if (next.isActive) next.resume(null to errorCode) }
        })
    }

    // A tiny grey copy, to tell whether anything changed. Reading words costs far more than
    // this does.
    private fun sketch(picture: Bitmap): IntArray {
        val small = Bitmap.createScaledBitmap(picture, 24, 40, true)
        val dots = IntArray(24 * 40)
        small.getPixels(dots, 0, 24, 0, 0, 24, 40)
        if (small !== picture) small.recycle()
        // Without the top row, where the clock is.
        return IntArray(dots.size) { i -> if (i < 24) 0 else ((dots[i] shr 16 and 255) * 3 + (dots[i] shr 8 and 255) * 6 + (dots[i] and 255)) / 10 }
    }

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun statusBar() = resources.getIdentifier("status_bar_height", "dimen", "android").let { if (it > 0) resources.getDimensionPixelSize(it) else 0 }

    private fun label(app: String) = runCatching { packageManager.run { getApplicationLabel(getApplicationInfo(app, 0)).toString() } }.getOrDefault(app)

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        gone("Disconnected by Android")
        return super.onUnbind(intent)
    }

    // Not running any more. An old one that ends late must not switch off the new one that has
    // taken its place.
    private fun gone(why: String) {
        if (running !== this) return
        running = null
        state.value = false
        Trace.note(Link.SERVICE, false, why)
        Live.gone()
        Access.tell(this, Right.SCREEN, if (hasAccess(this)) "$why, although it is still allowed" else "$why, because it is not allowed any more")
    }

    override fun onDestroy() {
        gone("Ended by Android")
        scope.cancel()
        eyes.close()
        super.onDestroy()
    }

    // The test on Kavach's own page: when it began, and what the guard found.
    data class Test(val since: Long, val found: Sight? = null, val after: Long = 0)

    companion object {
        private const val SETTLE = 600L
        private const val LONGEST = 2_500L
        private const val COOL_DOWN = 2_000L
        private const val SHORTEST = 1_000L
        private const val AGAIN = Quiet.PAUSE
        private val SHOT_CODES = mapOf(1 to "internal error", 2 to "not allowed", 3 to "too soon", 4 to "wrong display", 5 to "wrong window", 6 to "protected window")
        private val SECRET_FIELD = Regex("(?<![a-z])(m-?pin|pin|otp|cvv|password|passcode)(?![a-z])|पासवर्ड|पिन|ओटीपी", RegexOption.IGNORE_CASE)
        private val ADDRESS = Regex("""(?:https?://)?[^\s/]+\.[^\s/]+(?:/\S*)?""")

        @SuppressLint("StaticFieldLeak") // Cleared in onDestroy.
        @Volatile private var running: ScreenGuard? = null
        private val state = MutableStateFlow(false)
        // Android has connected the guard and it is running right now.
        val live: StateFlow<Boolean> = state.asStateFlow()
        // How long the last picture took to read, in milliseconds.
        @Volatile var lastRead = 0L
            private set
        // A password field is on the screen, so nothing is read.
        val pausedFor = MutableStateFlow(false)
        val testing = MutableStateFlow<Test?>(null)

        fun component(context: Context) = ComponentName(context, ScreenGuard::class.java)

        // The person has switched it on in the phone's accessibility settings.
        fun hasAccess(context: Context) = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == component(context) }

        // Reading inside pictures needs Android 11.
        val canSeePictures get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        fun refresh() { running?.watch() }

        // The app in front, when the guard runs and Android says so.
        fun front(): String? = running?.let { runCatching { it.rootInActiveWindow?.packageName?.toString() }.getOrNull() }

        // Reads the screen now, for when the panel has just closed.
        fun lookNow() { running?.soon(SETTLE) }

        fun startTest() { testing.value = Test(SystemClock.elapsedRealtime()) }
        fun endTest() { testing.value = null }
    }
}
