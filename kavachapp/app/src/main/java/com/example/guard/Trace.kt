package com.example.guard

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.data.Outcome
import com.example.data.T
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The links between something appearing on the phone and the tab turning red, in order.
enum class Link(val label: T) {
    LISTENER(T("Hears notifications", "सूचना सुन्ने")),
    SERVICE(T("Screen reader connected", "स्क्रिन पढ्ने जोडिएको")),
    EVENT(T("Android reports changes", "Android ले परिवर्तन भन्ने")),
    TEXT(T("Text found on the screen", "स्क्रिनका अक्षर भेटिने")),
    SHOT(T("Picture of the screen", "स्क्रिनको तस्बिर")),
    OCR(T("Words read in the picture", "तस्बिरका अक्षर पढ्ने")),
    ENGINE(T("Scam rules asked", "ठगीका नियम सोध्ने")),
    CALL(T("Calls noticed", "कल थाहा पाउने")),
    TAB(T("Side tab told", "किनारको ट्याबलाई भन्ने")),
}

class Step(val time: Long, val link: Link, val ok: Boolean, val detail: String)

// What each link did last, so that a broken one can be found instead of guessed. It holds
// sizes, codes and app names, never any words from a message. It lives in memory only and is
// gone when Kavach stops.
object Trace {
    private const val TAG = "KavachChain"
    private val state = MutableStateFlow<List<Step>>(emptyList())
    val flow: StateFlow<List<Step>> = state.asStateFlow()

    @Synchronized
    fun note(link: Link, ok: Boolean, detail: String) {
        state.value = (listOf(Step(System.currentTimeMillis(), link, ok, detail)) + state.value).take(120)
        if (ok) Log.i(TAG, "$link ok: $detail") else Log.w(TAG, "$link FAILED: $detail")
    }

    // The score and which rules spoke up. The titles are Kavach's own words.
    fun engine(from: String, outcome: Outcome) = note(Link.ENGINE, true, "$from score=${outcome.score} ${outcome.verdict} ${outcome.reasons.take(4).joinToString { it.title.en }}")

    fun clear() { state.value = emptyList() }

    // Everything needed to find a problem on somebody else's phone, without anything private.
    fun report(context: Context): String = buildString {
        val guards = Guards.now(context)
        appendLine("Kavach ${BuildConfig.VERSION_NAME}, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})")
        appendLine("messages=${guards.messages} listener=${MessageGuard.live.value} screenAllowed=${ScreenGuard.hasAccess(context)} screenConnected=${ScreenGuard.live.value} pictures=${guards.pictures} tab=${guards.bubble} tabShown=${BubbleService.isShown()}")
        append(Access.report(context))
        appendLine(com.example.data.FamilyStore.get(context).report())
        Link.entries.forEach { link -> if (state.value.none { it.link == link }) appendLine("$link: nothing yet") }
        val clock = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)
        state.value.take(60).forEach { appendLine("${clock.format(Date(it.time))} ${it.link} ${if (it.ok) "ok" else "FAILED"} ${it.detail}") }
    }
}
