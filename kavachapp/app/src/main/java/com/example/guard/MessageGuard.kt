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
import com.example.data.KavachDatabase
import com.example.data.Scanner
import com.example.data.SettingsStore
import com.example.data.Shared
import com.example.data.T
import com.example.data.forHistory
import com.example.data.Verdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** A message that came in: what it says, the name of the app it came to, and when. */
class Newest(val text: String, val app: String, val time: Long = System.currentTimeMillis(), val verdict: Verdict = Verdict.DANGER)

/**
 * Reads message notifications as they arrive and warns when one looks like a scam. Everything happens on the phone.
 * The newest message stays in memory for up to an hour, so the floating guard can check it when asked. Nothing is written
 * down except the ones it warned about, and only if history is on.
 */
class MessageGuard : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private class Seen(val what: String, val sent: Long, val at: Long)
    private val seen = ArrayDeque<Seen>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!SettingsStore.get(this).now.messageGuard || !isMessage(sbn)) return
        val text = textOf(sbn.notification)
        if (text.isBlank()) return
        val isHidden = text == hidden
        if (isRepeat(sbn, text, isHidden)) return
        if (Scanner.isCode(text) || isHidden) ScamTriangle.code(this)
        if (isHidden) return
        newest = Newest(text, appName(sbn.packageName))
        scope.launch {
            val verdict = Scanner.scan(text, reported = Shared.reported(this@MessageGuard)).verdict
            val careful = verdict == Verdict.CAREFUL && SettingsStore.get(this@MessageGuard).now.warnCareful
            if (verdict == Verdict.DANGER || careful) caught(this@MessageGuard, text, appName(sbn.packageName), verdict)
            else if (verdict == Verdict.CAREFUL) BubbleService.alarm(Newest(text, appName(sbn.packageName), verdict = verdict)) // Only the colour changes.
            Shared.refresh(this@MessageGuard)
        }
    }

    /**
     * Apps post the same message again and again while a chat is open, so the same words with the same time, or within
     * half a minute, count once. Sent again later they are a new message. Hidden messages all read the same, so only the time counts.
     */
    private fun isRepeat(sbn: StatusBarNotification, text: String, isHidden: Boolean): Boolean = synchronized(seen) {
        val what = sbn.packageName + text + if (isHidden) sbn.key else ""
        val sent = sentAt(sbn.notification)
        val now = System.currentTimeMillis()
        if (seen.any { it.what == what && (it.sent == sent || !isHidden && now - it.at < 30_000) }) return true
        seen.addLast(Seen(what, sent, now))
        if (seen.size > 100) seen.removeFirst()
        false
    }

    /** Android 15 hides messages with a code from apps like this one, and puts this text in their place. */
    @get:SuppressLint("DiscouragedApi")
    private val hidden by lazy {
        val id = Resources.getSystem().getIdentifier("redacted_notification_message", "string", "android")
        if (id != 0) getString(id) else "Sensitive notification content hidden"
    }

    private fun isMessage(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (sbn.packageName == packageName || sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        return n.category == Notification.CATEGORY_MESSAGE || n.category == Notification.CATEGORY_EMAIL ||
            sbn.packageName in CHAT_APPS || sbn.packageName == Telephony.Sms.getDefaultSmsPackage(this)
    }

    private fun appName(name: String) = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0)).toString()
    }.getOrDefault(name)

    override fun onDestroy() {
        scope.cancel()
        newest = null
        super.onDestroy()
    }

    companion object {
        private val CHAT_APPS = setOf(
            "com.whatsapp", "com.whatsapp.w4b", "com.facebook.orca", "com.facebook.mlite", "com.viber.voip", "org.telegram.messenger",
            "com.instagram.android", "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.google.android.gm",
        )

        @Volatile private var newest: Newest? = null

        /** The last message that came in, if message warnings are on and it is less than an hour old. */
        fun newest(context: Context) = newest?.takeIf { SettingsStore.get(context).now.messageGuard && hasAccess(context) && System.currentTimeMillis() - it.time < 3_600_000 }

        /** The newest message in a notification. */
        fun textOf(n: Notification): String {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages?.lastOrNull()?.text?.let { return it.toString() }
            val extras = n.extras
            return (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT) ?: "").toString()
        }

        private fun sentAt(n: Notification) = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages?.lastOrNull()?.timestamp ?: n.`when`

        /** The person has given Kavach access to notifications in the phone's settings. */
        fun hasAccess(context: Context) = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        fun component(context: Context) = ComponentName(context, MessageGuard::class.java)

        suspend fun caught(context: Context, text: String, app: String, verdict: Verdict = Verdict.DANGER) {
            val settings = SettingsStore.get(context).now
            if (settings.keepHistory) KavachDatabase.get(context).dao().add(Check(text = forHistory(text), verdict = verdict, source = app))
            BubbleService.alarm(Newest(text, app, verdict = verdict))
            Alerts.show(
                context, text.hashCode(),
                (if (verdict == Verdict.DANGER) T("Looks like a scam: $app", "ठगी जस्तो देखिन्छ: $app") else T("Be careful: $app", "होसियार: $app"))[settings.lang],
                T("Do not tap or reply. Open to see why.", "नथिच्नुहोस्, जवाफ नदिनुहोस्। कारण हेर्न खोल्नुहोस्।")[settings.lang],
                MainActivity.check(context, text),
            )
        }
    }
}

object Alerts {
    private const val CHANNEL = "scam-alerts"

    fun show(context: Context, id: Int, title: String, body: String, open: Intent, onLockScreen: Boolean = false) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, T("Scam warnings", "ठगीको चेतावनी")[SettingsStore.get(context).now.lang], NotificationManager.IMPORTANCE_HIGH),
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setColor(0xFFD9482B.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(if (onLockScreen) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        // Without the notification permission there is nothing to show; the catch is still in the history.
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
        }
    }
}
