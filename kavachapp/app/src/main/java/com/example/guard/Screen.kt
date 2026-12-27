package com.example.guard

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.net.Uri
import android.provider.Telephony
import com.example.data.Outcome
import com.example.data.Scanner
import com.example.data.Tally
import com.example.data.Verdict

// What sort of app is open. It decides what may be read there.
enum class Place {
    // Every message on its own, and the pictures between them.
    CHAT,
    // A web page or an email, where one thought is spread over several lines.
    PAGE,
    // Pictures only.
    GALLERY,
    // Never read and never photographed. Kavach only notices that a wallet or bank is open, and
    // only during a stranger's call.
    WALLET,
    // The phone's own install page. Only [InstallWatch] looks at it, and only with Download
    // Guard on.
    INSTALLER,
}

// The apps the screen guard looks at. Android itself keeps everything else away from Kavach.
object Places {
    private val CHATS = MessageGuard.CHAT_APPS + setOf("org.telegram.messenger.web", "com.android.mms", "com.android.messaging") - "com.google.android.gm"
    val PAGES = setOf(
        "com.android.chrome", "org.mozilla.firefox", "com.opera.browser", "com.opera.mini.native", "com.sec.android.app.sbrowser", "com.microsoft.emmx",
        "com.brave.browser", "com.duckduckgo.mobile.android", "com.UCMobile.intl", "com.mi.globalbrowser", "com.vivo.browser", "com.heytap.browser", "com.google.android.gm",
    )
    private val GALLERIES = setOf(
        "com.google.android.apps.photos", "com.google.android.apps.photosgo", "com.google.android.apps.nbu.files", "com.sec.android.gallery3d", "com.miui.gallery",
        "com.coloros.gallery3d", "com.vivo.gallery", "com.oneplus.gallery", "com.huawei.photos", "com.android.gallery3d", "com.transsion.gallery3d",
    )

    // All apps on this phone that are looked at, asked once when the guard starts and again
    // when Kavach is opened.
    fun all(context: Context): Map<String, Place> {
        val pm = context.packageManager
        fun who(intent: Intent) = runCatching { pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName } }.getOrDefault(emptyList())
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        return buildMap {
            // An app that calls itself social or an image app counts too, so a chat app nobody thought of is not missed.
            apps.forEach {
                when (it.activityInfo.applicationInfo?.category) {
                    ApplicationInfo.CATEGORY_SOCIAL -> put(it.activityInfo.packageName, Place.CHAT)
                    ApplicationInfo.CATEGORY_IMAGE -> put(it.activityInfo.packageName, Place.GALLERY)
                }
            }
            GALLERIES.forEach { put(it, Place.GALLERY) }
            who(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)).forEach { put(it, Place.GALLERY) }
            PAGES.forEach { put(it, Place.PAGE) }
            who(Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)).forEach { put(it, Place.PAGE) }
            CHATS.forEach { put(it, Place.CHAT) }
            Telephony.Sms.getDefaultSmsPackage(context)?.let { put(it, Place.CHAT) }
            // Last, so that nothing above can make a bank readable.
            apps.forEach { if (WalletWatch.isWallet(it.activityInfo.packageName, it.loadLabel(pm).toString())) put(it.activityInfo.packageName, Place.WALLET) }
            InstallWatch.APPS.forEach { put(it, Place.INSTALLER) }
            put(context.packageName, Place.GALLERY) // Only for Kavach's own test picture.
        }
    }
}

// One piece of visible text that an app shows, and where. The place is empty when the app only
// describes a whole row.
class Piece(val text: String, val at: Rect)

// What the screen shows. [pictures] are the places without any text of their own.
class Page(val pieces: List<Piece>, val pictures: List<Rect>, val address: String? = null, val nodes: Int = 0, /** Where the person types: the text field and the keyboard. */ val typed: List<Rect> = emptyList())

// Something on the screen that Kavach has an opinion about.
class Sight(val text: String, val outcome: Outcome, val picture: Boolean) {
    val marks by lazy { Scanner.marks(text) }
    // The same sight, also when the picture is read a little differently the next time.
    val key by lazy { if (picture) "picture" + marks.map { Tally.key(it) }.sorted().ifEmpty { listOf(Tally.key(text)) } else Tally.key(text) }
}

// The one way from a picture or a screen to an answer: words, links and QR codes, codes blanked
// out, rules, verdict. The live guard and a picture that somebody uploads both use it. No
// Android service in here, so every rule can be tested.
class ScreenGuardPipeline(private val reported: Map<String, Int> = emptyMap()) {
    // Checks each piece of text by itself, because two harmless messages must not add up to a
    // scam.
    fun texts(place: Place, page: Page): List<Sight> {
        val all = page.pieces.map { it.text.trim() }.filter { it.length >= 8 }.distinct()
        // A row that is described as a whole and the text inside it are the same message.
        val lines = all.filter { line -> all.none { it.length > line.length && line in it } }
        val single = lines.map { sight(listOf(it), false) }
        if (place != Place.PAGE) return single
        val address = page.address?.let { Scanner.scan(it, reported = reported).let { outcome -> Sight(it, outcome, false) } }
        if (address?.outcome?.official != null) return emptyList()
        // On a web page three lines next to each other belong together.
        return listOfNotNull(address) + single + lines.windowed(3).map { sight(listOf(it.joinToString("\n")), false) }
    }

    // Leaves out what the app already gave as text, the status bar and Kavach's own tab. The
    // rest is printed in pictures.
    fun pictures(place: Place, page: Page, printed: List<Printed>, whole: Rect, top: Int, tab: Rect?): List<Sight> {
        fun Rect.size() = width().toLong() * height()
        fun Rect.holds(what: Printed) = contains(what.at.centerX(), what.at.centerY())
        // Only when the app gave these very words. A caption such as "Photo" must not hide what the photo says.
        fun given(what: Printed) = page.pieces.any { piece -> piece.at.holds(what) && alike(what.text, piece.text) }
        val left = printed.filter { it.at.centerY() > top && tab?.holds(it) != true && page.typed.none { field -> field.holds(it) } && (it.code || !given(it)) }
        val lines = left.filter { !it.code }
        // A picture that fills the screen is one picture in a viewer. In a chat it is only the background.
        val viewer = place == Place.GALLERY || page.pieces.size <= 8
        val frames = page.pictures.filter { it.size() * 25 > whole.size() && (viewer || it.size() * 10 < whole.size() * 8) }
        val groups = frames.map { frame -> lines.filter(frame::holds) } + (if (viewer) listOf(lines) else apart(lines.filter { line -> frames.none { it.holds(line) } }))
        return left.filter { it.code }.map { sight(listOf(it.text), true) } + groups.filter { it.isNotEmpty() }.distinct().mapNotNull { group ->
            val words = group.sortedBy { it.at.top }.map { it.text.trim() }.filter { it.isNotEmpty() }
            // A sentence on a poster runs over several lines, so it is read both ways.
            if (words.sumOf { line -> line.count { it.isLetter() } } >= 10) sight(listOf(words.joinToString("\n"), words.joinToString(" ")), true) else null
        }
    }

    // The most worrying part of a picture that somebody chose, as the text to check. Empty when
    // nothing can be read.
    fun upload(printed: List<Printed>): String = pictures(Place.GALLERY, Page(emptyList(), emptyList()), printed, Rect(0, 0, Int.MAX_VALUE, Int.MAX_VALUE), -1, null)
        .maxByOrNull { it.outcome.score }?.text ?: printed.joinToString("\n") { it.text }

    private fun alike(line: String, text: String): Boolean {
        val there = text.lowercase()
        val words = line.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }
        return words.isEmpty() || words.count { it in there } * 2 >= words.size
    }

    // Lines far from each other in a chat are different messages.
    private fun apart(lines: List<Printed>): List<List<Printed>> {
        val groups = mutableListOf<MutableList<Printed>>()
        lines.sortedBy { it.at.top }.forEach { line ->
            val last = groups.lastOrNull()?.maxOf { it.at.bottom }
            if (last == null || line.at.top - last > line.at.height() * 1.3f) groups += mutableListOf(line) else groups.last() += line
        }
        return groups
    }

    private fun sight(ways: List<String>, picture: Boolean): Sight {
        val best = ways.map { it to Scanner.scan(it, reported = reported) }.maxBy { it.second.score }
        // A code is not a scam, but it is the thing a scammer calls for. Its digits go no further than this line.
        if (best.second.verdict == Verdict.CLEAR && Scanner.isCode(best.first)) return com.example.data.forHistory(best.first).let { Sight(it, Scanner.codeCaution(it) ?: best.second, picture) }
        return Sight(com.example.data.forHistory(best.first), best.second, picture)
    }
}
