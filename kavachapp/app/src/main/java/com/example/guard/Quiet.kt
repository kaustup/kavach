package com.example.guard

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.edit
import com.example.data.Scanner
import com.example.data.Subject
import com.example.data.Tally
import com.example.data.Verdict

// Decides whether something that was found may push itself in front of the person. The tab
// always takes its colour, but it only comes out by itself for a scam or for two signs
// together, once in half an hour for the same thing in the same app, and never on top of
// Kavach. "Bandha" keeps that thing silent for half an hour whatever is found next.
object Quiet {
    const val PAUSE = 30 * 60_000L

    enum class Say { /** Come out and say it. */ POP, /** Only the colour of the tab. */ COLOUR, /** The person has just sent it away. */ NOTHING }

    // Kavach itself is open.
    @Volatile var home = false

    private fun prefs(context: Context) = context.getSharedPreferences("quiet", Context.MODE_PRIVATE)

    // The same site in the same app is the same thing, however the words around it change.
    // Scrambled, so the file tells nothing.
    private fun key(found: Newest) = Subject("quiet", "${found.app}:${found.site ?: found.key ?: Tally.key(found.text)}").code

    fun ask(context: Context, found: Newest, now: Long = System.currentTimeMillis()): Say {
        // A file or a call happens once, and the person pressed the button of a test themselves.
        if (found.test || found.seen == Route.FILE || found.seen == Route.CALL) return Say.POP
        val prefs = prefs(context)
        val key = key(found)
        fun recent(name: String) = (now - prefs.getLong(name, 0)).let { it in 0 until PAUSE }
        if (recent("off$key")) return Say.NOTHING
        val strong = found.verdict == Verdict.DANGER || found.verdict == Verdict.CAREFUL && found.outcome?.let { Scanner.signals(it, found.text) >= 2 } == true
        val name = "${found.verdict}$key"
        if (!strong || home || recent(name)) return Say.COLOUR
        prefs.edit { if (prefs.all.size > 300) clear(); putLong(name, now) }
        return Say.POP
    }

    // "Bandha": not again for half an hour.
    fun snooze(context: Context, found: Newest) = prefs(context).edit { putLong("off${key(found)}", System.currentTimeMillis()) }

    // Places where nobody reads a link: the home screen with the list of recent apps, and the
    // phone's settings.
    fun isSystem(context: Context, app: String): Boolean {
        val homes = runCatching { context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName } }.getOrDefault(emptyList())
        return app == context.packageName || app == "com.android.systemui" || app.endsWith(".settings") || app in homes
    }
}
