package com.example.guard

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import com.example.data.SettingsStore
import com.example.data.T
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// What Kavach needs from the phone.
enum class Right(val title: T) {
    SCREEN(T("Screen reading (Accessibility)", "स्क्रिन पढ्ने (Accessibility)")),
    MESSAGES(T("Reading notifications", "सूचना पढ्ने")),
    OVERLAY(T("Side tab", "किनारको ट्याब")),
    CALLS(T("Call blocking", "कल ब्लकिङ")),
    MIC(T("Microphone, for call transcript", "माइक, कल लेखोटका लागि")),
    FILES(T("Seeing downloaded files", "डाउनलोड फाइल हेर्ने")),
    SAFE(T("Safe Mode", "Safe Mode")),
    BATTERY(T("Running in the background", "पछाडि चलिरहने")),
}

enum class Standing(val label: T) {
    // Allowed, and Android is running it.
    ON(T("ON", "चालु")),
    // Allowed. Android is connecting it, which takes a moment after every start. This is no
    // reason to ask for anything.
    WAKING(T("Starting", "सुरु हुँदै")),
    // Allowed, but Android has not connected it for a while.
    STOPPED(T("Stopped by Android", "Android ले रोक्यो")),
    // Allowed, and switched off inside Kavach.
    PAUSED(T("Switched off in Kavach", "कवचमा बन्द")),
    OFF(T("Not allowed", "अनुमति छैन")),
}

// Why something that was allowed is not allowed any more, as far as Android tells.
enum class Loss { UPDATE, STOP, RESTART, REMOVED }

// One line of the diary.
class Change(val time: Long, val what: String, val now: String, val why: String)

// The only place that decides whether a permission is there. It asks Android every time and
// never trusts a note of its own. It hears about changes at once, and keeps a diary of what
// changed and why, which survives restarts.
object Access {
    // How long Android may take to connect a service that is allowed.
    const val GRACE = 20_000L
    private const val DAY = 24 * 3_600_000L
    private val state = MutableStateFlow<Map<Right, Standing>>(emptyMap())
    val flow: StateFlow<Map<Right, Standing>> = state.asStateFlow()
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val downSince = HashMap<Right, Long>()
    @Volatile private var begun = false

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("access", Context.MODE_PRIVATE)

    fun allowed(context: Context, right: Right) = when (right) {
        Right.SCREEN -> ScreenGuard.hasAccess(context)
        Right.MESSAGES -> MessageGuard.hasAccess(context)
        Right.OVERLAY -> Settings.canDrawOverlays(context)
        Right.CALLS -> CallBlocking.isOn(context)
        Right.MIC -> CallTalk.allowed(context)
        Right.FILES -> FileGuard.hasAccess(context)
        Right.SAFE -> SafeMode.now.on || SafeMode.now.starting
        Right.BATTERY -> context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    @Synchronized
    private fun standing(context: Context, right: Right): Standing {
        if (!allowed(context, right)) return Standing.OFF.also { downSince.remove(right) }
        val settings = SettingsStore.get(context).now
        val (wanted, runs) = when (right) {
            Right.SCREEN -> !settings.screenPaused to ScreenGuard.live.value
            Right.MESSAGES -> settings.messageGuard to MessageGuard.live.value
            Right.OVERLAY -> settings.bubble to true
            Right.FILES -> settings.files to true
            Right.MIC -> settings.listens to true
            Right.SAFE -> (settings.safe && SafeMode.now.hitch != Hitch.PAUSED) to SafeMode.now.let { it.shields || it.starting }
            else -> true to true
        }
        if (!wanted) return Standing.PAUSED
        if (runs) return Standing.ON.also { downSince.remove(right) }
        val since = downSince.getOrPut(right) { SystemClock.elapsedRealtime() }
        return if (SystemClock.elapsedRealtime() - since < GRACE) Standing.WAKING else Standing.STOPPED
    }

    // How it stands with one permission right now. Something new is written down on the way.
    fun now(context: Context, right: Right): Standing = standing(context, right).also { if (state.value[right] != it) check(context, "Noticed while working") }

    // Looks again, tells everybody who is listening, and writes down what is different. [why]
    // is what was just observed.
    @Synchronized
    fun check(context: Context, why: String): Map<Right, Standing> {
        val app = context.applicationContext
        val now = Right.entries.associateWith { standing(app, it) }
        val prefs = prefs(app)
        now.forEach { (right, standing) ->
            val before = prefs.getString("was_$right", null)
            if (before == standing.name) return@forEach
            prefs.edit(commit = true) {
                putString("was_$right", standing.name)
                if (standing == Standing.ON || standing == Standing.WAKING || standing == Standing.PAUSED) { putBoolean("had_$right", true); remove("loss_$right") }
                if (standing == Standing.OFF && prefs.getBoolean("had_$right", false)) putString("loss_$right", (starting ?: Loss.REMOVED).name)
                if (right in GUARDS && standing == Standing.ON) remove("later")
            }
            // The very first look only takes note.
            if (before != null || standing != Standing.OFF) write(app, right.name, standing.name, why)
        }
        state.value = now
        if (now.any { it.value == Standing.WAKING }) again(app)
        return now
    }

    private var waiting = false
    private fun again(context: Context) {
        if (waiting) return
        waiting = true
        main.postDelayed({ waiting = false; MessageGuard.rebind(context); check(context, "Android did not connect it within ${GRACE / 1000} seconds"); BubbleService.repaint() }, GRACE + 200)
    }

    // Android asked for more time or lost the connection by itself: ask it to connect again, a
    // few times and further and further apart.
    fun knock(context: Context) {
        val app = context.applicationContext
        knocks.forEach(main::removeCallbacks)
        knocks = listOf(3_000L, 10_000L, 60_000L, 5 * 60_000L, 30 * 60_000L).map { wait -> Runnable { MessageGuard.rebind(app) }.also { main.postDelayed(it, wait) } }
    }
    private var knocks: List<Runnable> = emptyList()

    private var starting: Loss? = null

    // Once for each start of Kavach: writes down why it was stopped, looks at everything, and
    // listens for changes from then on.
    @SuppressLint("PrivateApi")
    fun begin(context: Context) {
        val app = context.applicationContext
        synchronized(this) { if (begun) return; begun = true }
        rememberCrashes(app)
        starting = story(app)
        check(app, when (starting) { Loss.UPDATE -> "After the update"; Loss.STOP -> "After Kavach was force-stopped, swiped away or cleaned"; Loss.RESTART -> "After the phone restarted"; else -> "Kavach started" })
        starting = null
        knock(app)
        val watch = object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) { check(app, "The list of allowed services in the phone's settings changed"); BubbleService.repaint() }
        }
        listOf(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, Settings.Secure.ACCESSIBILITY_ENABLED, "enabled_notification_listeners").forEach { name ->
            runCatching { app.contentResolver.registerContentObserver(Settings.Secure.getUriFor(name), false, watch) }
        }
        runCatching {
            app.getSystemService(AppOpsManager::class.java).startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, app.packageName) { _, _ ->
                main.post { check(app, "Display over other apps was changed in the phone's settings"); runCatching { BubbleService.sync(app) } }
            }
        }
    }

    // What Android says about the time since the last start. Only facts it reports, no guesses.
    private fun story(context: Context): Loss? {
        val prefs = prefs(context)
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val updated = info?.lastUpdateTime ?: 0
        val version = info?.versionName.orEmpty()
        val known = prefs.contains("updated")
        val isUpdate = known && prefs.getLong("updated", 0) != updated
        val isBoot = known && prefs.getInt("boot", 0) != boot
        val exit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) lastExit(context, prefs.getLong("exit", 0)) else null
        prefs.getString("crash", null)?.let { write(context, "KAVACH", "CRASHED", it) }
        val stopped = exit != null && exit.second in setOf(EXITS[10], EXITS[11])
        write(context, "KAVACH", "STARTED", listOfNotNull(
            if (!known) "First start of version $version" else null,
            if (isUpdate) "Updated from ${prefs.getString("version", "?")} to $version" else null,
            if (isBoot) "The phone was restarted" else null,
            exit?.let { "Android says it ended before because: ${it.second}${it.third}" },
        ).ifEmpty { listOf("Android gives no reason why it ended before") }.joinToString(". "))
        prefs.edit(commit = true) {
            putLong("updated", updated); putInt("boot", boot); putString("version", version); remove("crash")
            exit?.let { putLong("exit", it.first) }
        }
        return when { isUpdate -> Loss.UPDATE; stopped -> Loss.STOP; isBoot -> Loss.RESTART; else -> null }
    }

    private val EXITS = mapOf(
        1 to "IT_CLOSED_ITSELF", 2 to "KILLED_BY_SYSTEM", 3 to "LOW_MEMORY", 4 to "CRASH", 5 to "CRASH_NATIVE", 6 to "NOT_RESPONDING", 7 to "START_FAILED", 8 to "PERMISSION_CHANGED",
        9 to "USED_TOO_MUCH", 10 to "STOPPED_ON_REQUEST (force stop, swiped away, or the phone's cleaner)", 11 to "USER_STOPPED", 12 to "DEPENDENCY_ENDED", 13 to "OTHER", 14 to "FROZEN", 15 to "PACKAGE_CHANGED", 16 to "UPDATED",
    )

    private fun lastExit(context: Context, after: Long): Triple<Long, String, String>? = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val exit = context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull() ?: return null
        if (exit.timestamp <= after) return null
        Triple(exit.timestamp, EXITS[exit.reason] ?: "REASON_${exit.reason}", exit.description?.takeIf(String::isNotBlank)?.let { " (${it.take(90)})" }.orEmpty())
    }.getOrNull()

    private var catching = false
    // Keeps the kind and place of a crash for the diary. The message is left out, because it
    // could hold words from the screen.
    private fun rememberCrashes(context: Context) {
        if (catching) return
        catching = true
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val own = error.stackTrace.firstOrNull { it.className.startsWith("com.example") }
                prefs(context).edit(commit = true) { putString("crash", "${error.javaClass.simpleName} at ${own?.fileName ?: "Android"}:${own?.lineNumber ?: 0}") }
            }
            before?.uncaughtException(thread, error)
        }
    }

    @Synchronized
    private fun write(context: Context, what: String, now: String, why: String) {
        val line = listOf(System.currentTimeMillis(), what, now, why.replace('|', '/').replace('\n', ' ')).joinToString("|")
        prefs(context).edit(commit = true) { putString("diary", (listOf(line) + prefs(context).getString("diary", "").orEmpty().split('\n').filter(String::isNotEmpty)).take(80).joinToString("\n")) }
    }

    // Services say here what happened to them.
    fun tell(context: Context, right: Right, what: String) {
        write(context, right.name, "SERVICE", what)
        check(context, what)
        BubbleService.repaint()
    }

    fun diary(context: Context): List<Change> = prefs(context).getString("diary", "").orEmpty().split('\n').mapNotNull { line ->
        line.split('|').takeIf { it.size == 4 }?.let { p -> p[0].toLongOrNull()?.let { Change(it, p[1], p[2], p[3]) } }
    }

    fun loss(context: Context, right: Right) = prefs(context).getString("loss_$right", null)?.let { name -> Loss.entries.find { it.name == name } }
    // It was allowed at some time, so the person has read what it is for.
    fun hadIt(context: Context, right: Right) = prefs(context).getBoolean("had_$right", false)

    // "Pachi": the tab stays OFF, but it does not come out by itself again for a day.
    fun later(context: Context) = prefs(context).edit { putLong("later", System.currentTimeMillis()) }
    fun mayRemind(context: Context) = System.currentTimeMillis() - prefs(context).getLong("later", 0) > DAY

    // Hints that are given one time only.
    fun isDone(context: Context, hint: String) = prefs(context).getBoolean("hint_$hint", false)
    fun done(context: Context, hint: String) = prefs(context).edit { putBoolean("hint_$hint", true) }

    // The phone's own page for a permission.
    fun page(context: Context, right: Right): Intent = when (right) {
        // Many phones jump to the right row when they are told its name.
        Right.SCREEN -> ScreenGuard.component(context).flattenToString().let { name -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).putExtra(":settings:fragment_args_key", name).putExtra(":settings:show_fragment_args", android.os.Bundle().apply { putString(":settings:fragment_args_key", name) }) }
        Right.MESSAGES -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, MessageGuard.component(context).flattenToString()) else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        Right.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.fromParts("package", context.packageName, null))
        Right.CALLS -> Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        Right.MIC -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
        Right.FILES -> FileGuard.page(context)
        Right.SAFE -> com.example.MainActivity.open(context, "safe/on")
        Right.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.fromParts("package", context.packageName, null))
    }

    // The page where some makers decide which apps may start by themselves. Null when this
    // phone has none that is known.
    fun autostart(context: Context): Intent? = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
    ).map { (pack, name) -> Intent().setComponent(ComponentName(pack, name)) }.firstOrNull { runCatching { context.packageManager.resolveActivity(it, 0) }.getOrNull() != null }

    fun report(context: Context): String = buildString {
        appendLine("Permissions: " + check(context, "Report").entries.joinToString { "${it.key}=${it.value}" })
        appendLine("Screen capture (MediaProjection): not used by Kavach")
        val clock = SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT)
        diary(context).take(40).forEach { appendLine("${clock.format(Date(it.time))} ${it.what} ${it.now}: ${it.why}") }
    }

    val GUARDS = setOf(Right.SCREEN, Right.MESSAGES)

    // Tests start from nothing, as a new process does.
    internal fun forget() { knocks.forEach(main::removeCallbacks); main.removeCallbacksAndMessages(null); begun = false; waiting = false; starting = null; downSince.clear(); state.value = emptyMap() }
}
