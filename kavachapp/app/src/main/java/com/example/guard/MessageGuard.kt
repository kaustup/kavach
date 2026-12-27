package com.example.guard

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.Check
import com.example.data.Journal
import com.example.data.KavachDatabase
import com.example.data.Outcome
import com.example.data.Scanner
import com.example.data.SettingsStore
import com.example.data.Shared
import com.example.data.T
import com.example.data.Tally
import com.example.data.forHistory
import com.example.data.Verdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

// A message that came in: what it says, the name of the app it came to, and when.
class Newest(
    val text: String, val app: String, val time: Long = System.currentTimeMillis(), val verdict: Verdict = Verdict.DANGER,
    val seen: Route = Route.MESSAGE, val outcome: Outcome? = null, val sender: Sender? = null,
    // The page of Kavach that tells more, for a file or a call.
    val page: String? = null,
    // What makes it the same thing the next time, when the words alone do not.
    val key: String? = null,
    // The person pressed the button of a test.
    val test: Boolean = false,
) {
    // The site it is about.
    val site by lazy { com.example.data.Scanner.worstSite(text) ?: text.takeIf { seen == Route.SITE } }
}

// How Kavach came to know: from a notification, from text or a picture on the screen, from a
// file, from a call, or from a site that was stopped.
enum class Route { MESSAGE, TEXT, PICTURE, FILE, CALL, SITE;

    // These have a card of their own and need no words beside the tab.
    val carded get() = this == FILE || this == CALL || this == SITE
}

// One message inside a notification.
class Incoming(val text: String, val sender: String, val sent: Long)

// Reads message notifications as they arrive and warns when one looks like a scam. Everything
// happens on the phone. The newest message stays in memory for up to an hour, so the floating
// guard can check it when asked. Nothing is written down except the ones it warned about, and
// only if history is on.
class MessageGuard : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.notification.category == Notification.CATEGORY_CALL && sbn.packageName in CHAT_APPS) {
            sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.let { CallWatch.app(this, it.toString()) }
            return
        }
        if (!SettingsStore.get(this).now.messageGuard || !isMessage(sbn)) return
        incoming(sbn.notification, sbn.packageName in Places.PAGES && sbn.packageName !in CHAT_APPS).forEach { hear(sbn, it) }
    }

    private fun hear(sbn: StatusBarNotification, message: Incoming) {
        if (message.text.isBlank()) return
        val isHidden = message.text == hidden
        if (isRepeat(sbn, message, isHidden)) return
        val isCode = Scanner.isCode(message.text) || isHidden
        if (isCode) ScamTriangle.code(this)
        val app = appName(sbn.packageName)
        Trace.note(Link.LISTENER, true, "${sbn.packageName} letters=${message.text.length} urls=${Scanner.hosts(message.text).size} hidden=$isHidden")
        // From here on a secret code has no digits any more. Android already took them out of a hidden message.
        val text = if (isHidden) "Code: ****" else forHistory(message.text)
        val test = sbn.packageName == packageName
        val sender = Senders.of(this, sbn.packageName, message.sender)
        if (!test && !isHidden) newest = Newest(text, app, sender = sender)
        scope.launch {
            val plain = Scanner.scan(text, reported = Shared.reported(this@MessageGuard))
            val outcome = Scanner.weigh(plain, text, sender.signs).let { if (it.verdict == Verdict.CLEAR && isCode) Scanner.codeCaution(text) ?: it else it }
            val verdict = outcome.verdict
            val settings = SettingsStore.get(this@MessageGuard).now
            if (test) {
                heard.value = verdict
                Journal.get(this@MessageGuard).add(app, Journal.TEST, sender.known.name, outcome)
                BubbleService.alarm(this@MessageGuard, Newest(text, T("Kavach test", "कवच परीक्षण")[settings.lang], verdict = verdict, outcome = outcome, sender = sender, test = true))
                return@launch
            }
            Senders.remember(this@MessageGuard, sbn.packageName, message.sender, verdict)
            Tally.get(this@MessageGuard).run { readMessage(app); checked(text, verdict, app) }
            Journal.get(this@MessageGuard).add(app, Journal.MESSAGE, sender.known.name, outcome)
            val found = Newest(text, app, verdict = verdict, outcome = outcome, sender = sender)
            Trace.engine("notification", outcome)
            if (Live.onScreen?.verdict != Verdict.DANGER) Live.show(found)
            when {
                verdict == Verdict.CLEAR -> BubbleService.checked()
                verdict == Verdict.DANGER || settings.warnCareful && !isCode -> caught(this@MessageGuard, found)
                else -> BubbleService.alarm(this@MessageGuard, found) // Only the tab moves.
            }
            Shared.refresh(this@MessageGuard)
        }
    }

    // Apps post the same message again and again while a chat is open, so the same words with
    // the same time, or within half a minute, count once. Sent again later they are a new
    // message. Hidden messages all read the same, so only the time counts.
    private fun isRepeat(sbn: StatusBarNotification, message: Incoming, isHidden: Boolean): Boolean = synchronized(seen) {
        val what = sbn.packageName + message.text + if (isHidden) sbn.key else ""
        val now = System.currentTimeMillis()
        if (seen.any { it.what == what && (it.sent == message.sent || !isHidden && now - it.at < 30_000) }) return true
        seen.addLast(Seen(what, message.sent, now))
        if (seen.size > 200) seen.removeFirst()
        false
    }

    // Android 15 hides messages with a code from apps like this one, and puts this text in
    // their place.
    @get:SuppressLint("DiscouragedApi")
    private val hidden by lazy {
        val id = Resources.getSystem().getIdentifier("redacted_notification_message", "string", "android")
        if (id != 0) getString(id) else "Sensitive notification content hidden"
    }

    private fun isMessage(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (sbn.packageName == packageName) return sbn.tag == TEST
        if (sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        return n.category == Notification.CATEGORY_MESSAGE || n.category == Notification.CATEGORY_EMAIL ||
            sbn.packageName in CHAT_APPS || sbn.packageName in Places.PAGES && n.category != Notification.CATEGORY_PROGRESS && n.category != Notification.CATEGORY_TRANSPORT || sbn.packageName == Telephony.Sms.getDefaultSmsPackage(this)
    }

    private fun appName(name: String) = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0)).toString()
    }.getOrDefault(name)

    override fun onListenerConnected() {
        current = this
        live.value = true
        Access.tell(this, Right.MESSAGES, "Connected by Android")
        Trace.note(Link.LISTENER, true, "connected")
        // The listener starts by itself after a restart, so it brings the tab back too.
        runCatching { BubbleService.sync(this) }
        // What arrived while Android had the listener switched off is looked at now.
        runCatching { activeNotifications }.getOrNull().orEmpty().filter { System.currentTimeMillis() - it.postTime < RECENT }.forEach(::onNotificationPosted)
    }

    override fun onListenerDisconnected() {
        live.value = false
        Trace.note(Link.LISTENER, false, "Android disconnected it, asking again")
        Access.tell(this, Right.MESSAGES, if (hasAccess(this)) "Disconnected by Android, although it is still allowed. Asking it to connect again" else "Disconnected, because it is not allowed any more")
        rebind(this)
        Access.knock(this)
    }

    override fun onDestroy() {
        // An old one that ends late must not switch off the new one that has taken its place.
        if (current === this || current == null) {
            if (live.value) { live.value = false; Access.tell(this, Right.MESSAGES, "Ended by Android") }
            current = null
        }
        scope.cancel()
        newest = null
        super.onDestroy()
    }

    companion object {
        val CHAT_APPS = setOf(
            "com.discord", "org.thoughtcrime.securesms", "com.imo.android.imoim", "jp.naver.line.android", "com.snapchat.android", "com.facebook.katana", "com.facebook.lite",
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.twitter.android", "com.tencent.mm", "com.skype.raider", "com.microsoft.teams", "com.Slack", "com.linkedin.android",
            "com.whatsapp", "com.whatsapp.w4b", "com.facebook.orca", "com.facebook.mlite", "com.viber.voip", "org.telegram.messenger",
            "com.instagram.android", "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.google.android.gm",
        )

        private class Seen(val what: String, val sent: Long, val at: Long)
        // Outlives the listener, so nothing is announced twice when Android starts it again.
        private val seen = ArrayDeque<Seen>()
        private const val RECENT = 10 * 60_000L

        // Asks Android to connect the listener again. Some phones drop it to save battery.
        fun rebind(context: Context) {
            if (hasAccess(context) && !live.value) runCatching { requestRebind(component(context)) }
        }

        // Every message in a notification that may be new, with who sent it. What the person
        // wrote is left out.
        fun incoming(n: Notification, web: Boolean = false): List<Incoming> {
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val chat = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages.orEmpty()
            if (chat.isNotEmpty()) {
                val now = System.currentTimeMillis()
                return chat.takeLast(8).filter { it.person != null && (it === chat.last() || now - it.timestamp < RECENT) }
                    .map { Incoming(it.text?.toString().orEmpty(), it.person?.name?.toString() ?: title, it.timestamp) }
            }
            val lines = n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().map { it.toString() }
            if (lines.isNotEmpty()) return lines.takeLast(5).map { Incoming(it, title, n.`when`) }
            // A website can put its bait in the title.
            // The small line above can carry an address. An account name or "2 new messages" there says nothing.
            val small = n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.takeIf { '@' !in it && Scanner.hosts(it).isNotEmpty() }
            return listOf(Incoming(listOfNotNull(title.takeIf { web }, textOf(n), small).joinToString("\n"), title, n.`when`))
        }

        @SuppressLint("StaticFieldLeak") // Cleared in onDestroy.
        @Volatile private var current: MessageGuard? = null
        // Android has connected the listener and it is running right now.
        val live = MutableStateFlow(false)
        // What came of Kavach's own test notification.
        val heard = MutableStateFlow<Verdict?>(null)
        private const val TEST = "kavach-test"

        // Sends a sample scam through the same way real messages take. It is not counted and
        // not kept.
        fun test(context: Context) {
            heard.value = null
            synchronized(seen) { seen.removeAll { it.what.startsWith(context.packageName) } }
            Alerts.show(context, 78, "+977 980-0000000", "Congratulations! You won Rs 5000 eSewa reward. Claim now and send your OTP: http://esewa-reward.example", MainActivity.open(context, "health"), tag = TEST)
        }

        @Volatile private var newest: Newest? = null

        // The last message that came in, if message warnings are on and it is less than an hour
        // old.
        fun newest(context: Context) = newest?.takeIf { SettingsStore.get(context).now.messageGuard && hasAccess(context) && System.currentTimeMillis() - it.time < 3_600_000 }

        // The newest message in a notification.
        fun textOf(n: Notification): String {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages?.lastOrNull()?.text?.let { return it.toString() }
            val extras = n.extras
            return (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT) ?: "").toString()
        }

        // The person has given Kavach access to notifications in the phone's settings.
        fun hasAccess(context: Context) = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        fun component(context: Context) = ComponentName(context, MessageGuard::class.java)

        suspend fun caught(context: Context, text: String, app: String, verdict: Verdict = Verdict.DANGER) = caught(context, Newest(text, app, verdict = verdict))

        suspend fun caught(context: Context, found: Newest) {
            val (text, app, verdict) = Triple(found.text, found.app, found.verdict)
            val settings = SettingsStore.get(context).now
            if (settings.keepHistory) KavachDatabase.get(context).dao().add(Check(text = forHistory(text), verdict = verdict, source = app))
            // The same thing again makes no second noise.
            val say = BubbleService.alarm(context, found)
            if (say == Quiet.Say.NOTHING) return
            Alerts.show(
                context, text.hashCode(),
                (if (verdict == Verdict.DANGER) T("SCAM! $app", "ठगी! $app") else T("Be careful: $app", "होसियार: $app"))[settings.lang],
                T("SCAM! Link nathichnuhos.", "ठगी! लिंक नथिच्नुहोस्।")[settings.lang],
                MainActivity.check(context, text), onLockScreen = true, silent = say != Quiet.Say.POP && !Quiet.home, // It names the app, never the words.
            )
        }
    }
}

object Alerts {
    private const val CHANNEL = "scam-alerts"

    fun show(context: Context, id: Int, title: String, body: String, open: Intent, onLockScreen: Boolean = false, tag: String? = null, silent: Boolean = false) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, T("Scam warnings", "ठगीको चेतावनी")[SettingsStore.get(context).now.lang], NotificationManager.IMPORTANCE_HIGH),
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setColor(0xFFD32F3D.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(if (onLockScreen) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true).setSilent(silent)
            .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        // Without the notification permission there is nothing to show; the catch is still in the history.
        try {
            manager.notify(tag, id, notification)
        } catch (_: SecurityException) {
        }
    }
}
