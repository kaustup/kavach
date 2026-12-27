package com.example.guard

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.os.Build
import com.example.data.T
import kotlin.math.roundToInt

// One line of a score. [on] is null when the phone does not say. [page] or [fix] leads to where
// it can be changed.
class Part(val title: T, val detail: T, val weight: Int, val on: Boolean?, val page: String? = null, val fix: Intent? = null)

// A score is the weight of what is fine out of the weight of everything that is known. Nothing
// is guessed.
class Score(val parts: List<Part>) {
    val percent: Int? = parts.filter { it.on != null }.sumOf { it.weight }.takeIf { it > 0 }?.let { all -> (parts.filter { it.on == true }.sumOf { it.weight } * 100f / all).roundToInt().let { if (it == 100 && parts.any { p -> p.on == false && p.weight > 0 }) 99 else it } }
}

object Health {
    // How ready Kavach is. The weights add up to 100, so with anything off it cannot be 100.
    fun shield(guards: Guards, family: Boolean, proven: Boolean) = Score(
        listOf(
            Part(T("Message warnings", "सन्देशको चेतावनी"), T("Reads new message notifications.", "नयाँ सन्देशका सूचना पढ्छ।"), 25, guards.messages, "messages"),
            Part(T("Screen guard: text", "स्क्रिन रक्षक: अक्षर"), T("Reads open chats and web pages.", "खुला च्याट र वेब पेज पढ्छ।"), 25, guards.screen, "screen"),
            Part(T("Screen guard: pictures", "स्क्रिन रक्षक: तस्बिर"), if (ScreenGuard.canSeePictures) T("Reads words and QR codes in pictures on the screen.", "स्क्रिनका तस्बिरमा भएका अक्षर र QR पढ्छ।") else T("Needs Android 11. Share a screenshot to Kavach instead.", "Android ११ चाहिन्छ। बरु स्क्रिनसट कवचमा पठाउनुहोस्।"), 15, guards.pictures, "screen"),
            Part(T("Call blocking", "कल ब्लकिङ"), T("Stops blocked numbers", "ब्लक नम्बर रोक्छ"), 15, guards.calls, "protect"),
            Part(T("Side tab", "किनारको ट्याब"), T("Slides out when there is a scam.", "ठगी भेटिए बाहिर निस्कन्छ।"), 10, guards.bubble, "protect"),
            Part(T("Family number", "परिवारको नम्बर"), T("Somebody to ask, one tap away.", "एक थिचाइमै सोध्न मिल्ने मान्छे।"), 5, family, "family"),
            Part(T("First real check", "पहिलो साँचो जाँच"), T("Kavach has really checked something on this phone.", "कवचले यो फोनमा साँच्चै केही जाँचेको छ।"), 5, proven),
        ),
    )

    // How safe the phone itself is, from the phone check. What only is good to know stays out
    // of it.
    fun phone(findings: List<Finding>?): Score = Score(findings.orEmpty().filter { it.weight > 0 }.map { Part(it.title, it.detail, it.weight, it.on, if (it.on == true) null else it.page, it.fix) })

    // Whether the Wi-Fi in use has a password, or null when that cannot be known.
    internal fun wifi(context: Context): Boolean? = runCatching {
        val network = context.getSystemService(ConnectivityManager::class.java)
        val now = network.getNetworkCapabilities(network.activeNetwork) ?: return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !now.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
        when ((now.transportInfo as? WifiInfo)?.currentSecurityType) {
            null, WifiInfo.SECURITY_TYPE_UNKNOWN -> null
            WifiInfo.SECURITY_TYPE_OPEN, WifiInfo.SECURITY_TYPE_WEP -> false
            else -> true
        }
    }.getOrNull()
}
