package com.example.guard

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.example.MainActivity
import com.example.data.SettingsStore
import com.example.data.T
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// What is going on around a call from a stranger. [who] is null when there is no such call.
data class Moment(val who: String? = null, val code: Boolean = false, val wallet: Boolean = false, val said: Boolean = false) {
    // Nothing counts without the caller: a code and then a wallet is just somebody logging in.
    val score get() = if (who == null) 0 else 25 + (if (code) 35 else 0) + (if (wallet) 30 else 0) + (if (said) 35 else 0)

    companion object {
        const val PAUSE = 60
        const val WARN = 55
    }
}

// The scam triangle: a stranger on the phone, a secret code arriving, a wallet being opened.
// Kavach cannot stop a payment in another app. It covers the screen and gives the person a
// moment to think. It learns of the call from [CallGuard] and of the code from [MessageGuard].
// It never hears the call.
object ScamTriangle {
    private const val AFTER_CALL = 5 * 60_000L
    private const val RINGING = 90_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watching: Job? = null
    private var answered = false
    private var shown = 0
    private var window: PauseWindow? = null

    @Volatile var moment = Moment()
        private set

    private fun talking(context: Context) =
        context.getSystemService(AudioManager::class.java).mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }

    // A call from someone who is not in the contacts is coming in.
    @Synchronized
    fun caller(context: Context, who: String) {
        if (!SettingsStore.get(context).now.pause) return
        // Somebody else is on the line already, so what happens now is not about this caller.
        if (talking(context)) return
        val app = context.applicationContext
        watching?.cancel()
        moment = Moment(who)
        answered = false
        shown = 0
        watching = scope.launch { watch(app) }
    }

    // A message with a secret code has arrived.
    fun code(context: Context) {
        if (answered || talking(context)) sign(context) { it.copy(code = true) }
    }

    // A wallet or bank was opened. Only its name is known, and it only matters during or just
    // after a stranger's call.
    fun wallet(context: Context) {
        if (answered) sign(context) { it.copy(wallet = true) }
    }

    // The caller asked for something nobody honest asks for: heard by the coach, or tapped by
    // the person.
    fun heard(context: Context) {
        if (moment.who != null) return sign(context) { it.copy(said = true) }
        // The call began before Kavach knew of it. The person has just said what is wrong, so that is enough.
        scope.launch { withContext(Dispatchers.Main) { show(context.applicationContext, Moment("", said = true)) } }
    }

    // Follows the call, and looks for a wallet until five minutes after it ended.
    private suspend fun watch(context: Context) {
        val me = currentCoroutineContext()[Job]
        var last = System.currentTimeMillis()
        var quiet = 0 // How many looks in a row found no call.
        var rang = false
        var over = false
        val wallets = WalletWatch(context)
        while (true) {
            val now = System.currentTimeMillis()
            val talking = talking(context)
            quiet = if (context.getSystemService(AudioManager::class.java).mode == AudioManager.MODE_NORMAL) quiet + 1 else 0
            if (!talking && quiet == 0) rang = true
            // One quiet look can be the moment between ringing and talking. Two are not.
            if (quiet >= 2) {
                if (answered) over = true else if (rang) break
            }
            // A later call, to family for example, is a different one.
            if (talking && !over) {
                answered = true
                last = now
            }
            if (now - last > (if (answered) AFTER_CALL else RINGING)) break
            if (answered && wallets.isOpen()) sign(context) { it.copy(wallet = true) }
            delay(if (answered) 2000 else 1000)
        }
        finish(me)
    }

    @Synchronized
    private fun sign(context: Context, change: (Moment) -> Moment) {
        if (moment.who == null) return
        moment = change(moment)
        // Once for each step up, so "continue" is respected until things get worse.
        if (moment.score < Moment.WARN || moment.score <= shown) return
        shown = moment.score
        val now = moment
        scope.launch { withContext(Dispatchers.Main) { show(context.applicationContext, now) } }
    }

    private fun show(context: Context, moment: Moment) {
        if (moment.score >= Moment.PAUSE && Settings.canDrawOverlays(context)) {
            window?.remove()
            window = runCatching { PauseWindow(context, moment) { window = null } }.getOrNull()
            // The lock screen is drawn on top of the window, so there it takes a notification as well.
            if (window != null && !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        }
        val lang = SettingsStore.get(context).now.lang
        Alerts.show(
            context, 77, T("STOP! Stranger calling?", "रोकिनुहोस्! नचिनेको फोन?")[lang],
            (if (moment.code || moment.said) T("OTP nadinu.", "OTP नदिनुहोस्।") else T("Paisa napathau.", "पैसा नपठाउनुहोस्।"))[lang],
            MainActivity.open(context, "pause"), onLockScreen = true,
        )
    }

    // Ends the watch, unless a newer call has started one of its own.
    @Synchronized
    private fun finish(job: Job?) {
        if (watching === job) end()
    }

    @Synchronized
    fun end() {
        watching?.cancel()
        watching = null
        moment = Moment()
        answered = false
        shown = 0
    }
}

// Sees which app is in front, if the person allowed it. Only used around a call from a
// stranger.
class WalletWatch(private val context: Context) {
    private val usage = context.getSystemService(UsageStatsManager::class.java)
    private var from = System.currentTimeMillis() - 30 * 60_000
    private var front = ""

    fun isOpen(): Boolean {
        if (!isAllowed(context)) return false
        val now = System.currentTimeMillis()
        val events = usage.queryEvents(from, now) ?: return false
        from = now - 3000 // Android can be a little late in writing these down.
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            @Suppress("DEPRECATION")
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) front = event.packageName
        }
        return front.isNotEmpty() && isWallet(front, runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(front, 0)).toString() } }.getOrDefault(""))
    }

    companion object {
        private val NAMES = Regex("bank|esewa|khalti|ime ?pay|fone ?pay|connect ?ips|nepal ?pay|prabhu ?pay|wallet", RegexOption.IGNORE_CASE)

        fun isWallet(name: String, label: String) = name != "com.example" && (NAMES.containsMatchIn(name) || NAMES.containsMatchIn(label))

        fun isAllowed(context: Context): Boolean {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val answer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            return answer == AppOpsManager.MODE_ALLOWED
        }
    }
}
