package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.IDN
import java.net.URL
import java.security.MessageDigest

// Where the scam sites come from. Only lists whose terms allow an app like this one, both read
// on 2026-12-26: Phishing.Database is under the MIT licence, and CERT Polska allows any use of
// its Warning List. OpenPhish was left out because its terms forbid passing the list on, and
// URLhaus because it needs a private key now.
enum class Source(val id: Int, val title: String, val terms: T, val url: String, val sum: String?, val page: String) {
    PHISHING_DB(1, "Phishing.Database", T("MIT licence", "MIT लाइसेन्स"), "https://phish.co.za/latest/phishing-domains-ACTIVE.txt", "https://raw.githubusercontent.com/Phishing-Database/checksums/refs/heads/master/phishing-domains-ACTIVE.txt.sha256", "https://github.com/Phishing-Database/Phishing.Database"),
    CERT_PL(2, "CERT Polska Warning List", T("Free for any use", "जुनसुकै प्रयोगका लागि खुला"), "https://hole.cert.pl/domains/v2/domains.txt", null, "https://cert.pl/en/warning-list/"),
    // Ad and tracking servers, not scams. Read on 2026-12-27: MIT licence, collected by its
    // author and from nowhere else. See [AdList].
    ANUDEEP(3, "Anudeep's Blacklist", T("MIT licence", "MIT लाइसेन्स"), "https://raw.githubusercontent.com/anudeepND/blacklist/master/adservers.txt", null, "https://github.com/anudeepND/blacklist"),
    ;

    companion object { /** The lists of scam sites. */ val SCAMS = listOf(PHISHING_DB, CERT_PL) }
}

// One list on the phone. [listed] is when its makers last changed it. The names themselves are
// kept as short codes.
class SiteList(val source: Source, val listed: Long, val codes: LongArray)

class Hit(val domain: String, val sources: List<Source>)

// What the update is doing. [part] is between 0 and 1.
sealed interface Update {
    data object Idle : Update
    data class Loading(val source: Source, val part: Float) : Update
    data class Done(val before: Int, val now: Int) : Update
    // The old list is still in use.
    data class Failed(val why: T) : Update
}

// The scam sites Safe Mode blocks. A list from the day the app was built comes with it, so it
// also works without the internet. Looking something up takes a search in a sorted list in
// memory and never asks anybody.
object Blocklist {
    private val MAGIC = "KVL1".toByteArray()
    private val NAME = Regex("[a-z0-9_](?:[a-z0-9_-]*[a-z0-9_])?(?:\\.[a-z0-9_](?:[a-z0-9_-]*[a-z0-9_])?)+")

    // Places where anybody can put a page. One bad page must never block all the others.
    private val SHARED = ("sites.google.com docs.google.com drive.google.com forms.gle telegra.ph t.me github.io github.com gitlab.io vercel.app netlify.app web.app firebaseapp.com pages.dev workers.dev r2.dev " +
        "blogspot.com wordpress.com weebly.com wixsite.com webflow.io glitch.me herokuapp.com onrender.com surge.sh ipfs.io dweb.link cloudflare-ipfs.com amazonaws.com s3.amazonaws.com storage.googleapis.com azurewebsites.net " +
        "duckdns.org ngrok.io ngrok-free.app bit.ly tinyurl.com is.gd cutt.ly rb.gy t.co linktr.ee godaddysites.com square.site myshopify.com canva.site notion.site framer.app repl.co replit.app 000webhostapp.com " +
        "googleapis.com googleusercontent.com youtu.be youtube.com yahoo.com microsoft.com live.com outlook.com office.com apple.com icloud.com linkedin.com twitter.com x.com tiktok.com wikipedia.org zoom.us netflix.com amazon.com paypal.com cloudflare.com").split(' ').toSet()
    private val ENDINGS = "com.np org.np net.np gov.np edu.np mil.np name.np coop.np co.uk org.uk com.au co.in com.br com.pl".split(' ').toSet()

    // A short code for a name. The tool that packs the starter list, tools/pack_blocklist.py,
    // makes the same one.
    fun code(name: String): Long {
        var hash = -0x340d631b7bdddcdbL
        for (c in name) hash = (hash xor c.code.toLong()) * 0x100000001b3L
        hash = (hash xor (hash ushr 30)) * -0x40a7b892e31b1a47L
        hash = (hash xor (hash ushr 27)) * -0x6b2fb644ecceee15L
        return (hash xor (hash ushr 31)) ushr 16
    }

    // One line of a list as a plain name, or null when it is something else or must never be
    // blocked as a whole.
    fun name(line: String): String? {
        val text = line.substringBefore('#').trim().removePrefix("0.0.0.0 ").trim().trimEnd('.').let { if (it.any { c -> c.code > 127 }) runCatching { IDN.toASCII(it) }.getOrDefault("") else it }.lowercase()
        if (text.length !in 4..253 || !NAME.matches(text) || text in SHARED || text in ENDINGS || text.last().isDigit()) return null
        return text.takeUnless(::isOfficial)
    }

    // The real sites of banks, wallets, telecoms and the government are never blocked by a
    // list.
    fun isOfficial(host: String) = Scanner.isOfficial(host) || host.endsWith(".gov.np")

    // Reads a list line by line. The answer is sorted and holds every name once, together with
    // how many lines were not usable.
    fun parse(lines: Sequence<String>): Pair<LongArray, Int> {
        var codes = LongArray(1 shl 16)
        var size = 0
        var bad = 0
        lines.forEach { line ->
            if (line.isBlank() || line.startsWith('#')) return@forEach
            val name = name(line)
            if (name == null) bad++ else { if (size == codes.size) codes = codes.copyOf(size * 2); codes[size++] = code(name) }
        }
        codes = codes.copyOf(size).apply { sort() }
        var kept = 0
        for (i in codes.indices) if (i == 0 || codes[i] != codes[i - 1]) codes[kept++] = codes[i]
        return codes.copyOf(kept) to bad
    }

    // The lists in one small file, with a checksum at the end that shows whether it is whole.
    fun pack(lists: List<SiteList>): ByteArray {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        out.write(MAGIC)
        out.writeByte(lists.size)
        lists.forEach { list ->
            out.writeByte(list.source.id); out.writeLong(list.listed); out.writeInt(list.codes.size)
            var last = 0L
            list.codes.forEach { code -> var step = code - last; last = code; while (step >= 128) { out.write((step and 127 or 128).toInt()); step = step ushr 7 }; out.write(step.toInt()) }
        }
        out.flush()
        val body = bytes.toByteArray()
        return body + MessageDigest.getInstance("SHA-256").digest(body)
    }

    // Null when the file is damaged.
    fun unpack(file: ByteArray): List<SiteList>? = runCatching {
        val body = file.copyOf(file.size - 32)
        if (!MessageDigest.getInstance("SHA-256").digest(body).contentEquals(file.copyOfRange(file.size - 32, file.size))) return null
        var at = 5
        fun number(bytes: Int): Long { var all = 0L; repeat(bytes) { all = all shl 8 or (body[at++].toLong() and 255) }; return all }
        if (!body.copyOf(4).contentEquals(MAGIC)) return null
        List(body[4].toInt()) {
            val id = number(1).toInt()
            val listed = number(8)
            val codes = LongArray(number(4).toInt())
            var last = 0L
            for (i in codes.indices) {
                var step = 0L
                var shift = 0
                while (true) { val b = body[at++].toLong(); step = step or (b and 127 shl shift); if (b >= 0) break; shift += 7 }
                last += step
                codes[i] = last
            }
            Source.entries.find { it.id == id }?.let { SiteList(it, listed, codes) }
        }.filterNotNull()
    }.getOrNull()

    data class Info(val lists: List<SiteList> = emptyList(), val count: Int = 0, /** When Kavach last asked for a newer list. */ val checked: Long = 0, /** The list that came with the app is still in use. */ val starter: Boolean = true)

    private val state = MutableStateFlow(Info())
    val flow: StateFlow<Info> = state.asStateFlow()
    val now get() = state.value
    val update = MutableStateFlow<Update>(Update.Idle)
    private val lock = Mutex()
    private val loading = Mutex()

    private fun file(context: Context) = File(context.filesDir, "sites.kvl")
    private fun prefs(context: Context) = context.getSharedPreferences("sites", Context.MODE_PRIVATE)

    private fun count(lists: List<SiteList>): Int {
        val a = lists.getOrNull(0)?.codes ?: return 0
        val b = lists.getOrNull(1)?.codes ?: return a.size
        var i = 0; var j = 0; var both = 0
        while (i < a.size && j < b.size) if (a[i] == b[j]) { both++; i++; j++ } else if (a[i] < b[j]) i++ else j++
        return a.size + b.size - both
    }

    // Puts the list into memory. A damaged file is thrown away and the one that came with the
    // app takes its place.
    suspend fun load(context: Context) = loading.withLock {
        if (state.value.count > 0) return@withLock
        withContext(Dispatchers.IO) {
            val file = file(context)
            val own = if (file.exists()) unpack(file.readBytes())?.takeIf { it.isNotEmpty() } else null
            if (own == null && file.exists()) file.delete()
            val lists = own ?: runCatching { context.assets.open("sites.kvl").use(InputStream::readBytes) }.getOrNull()?.let(::unpack).orEmpty()
            state.value = Info(lists, count(lists), prefs(context).getLong("checked", 0), own == null)
        }
    }

    // Whether [host] or a site it belongs to is on a list.
    fun find(host: String): Hit? {
        val lists = state.value.lists
        if (lists.isEmpty()) return null
        var name = host
        while ('.' in name) {
            val code = code(name)
            val sources = lists.filter { java.util.Arrays.binarySearch(it.codes, code) >= 0 }.map { it.source }
            if (sources.isNotEmpty()) return Hit(name, sources)
            name = name.substringAfter('.')
        }
        return null
    }

    internal class Answer(val code: Int, val body: InputStream?, val size: Long, val listed: Long, val tag: String?)
    // Fetches [url], unless it is still the one named by [tag]. Tests answer here themselves.
    internal var fetch: (url: String, tag: String?) -> Answer = { url, tag ->
        val call = URL(url).openConnection() as HttpURLConnection
        call.connectTimeout = 15_000
        call.readTimeout = 30_000
        call.setRequestProperty("User-Agent", "blocklist-update") // Says nothing about the phone.
        if (tag != null) call.setRequestProperty("If-None-Match", tag)
        val code = call.responseCode
        Answer(code, if (code == 200) call.inputStream else null, call.contentLengthLong, call.lastModified, call.getHeaderField("ETag"))
    }

    // What came for one list. No list and no [why] means that ours is still the newest.
    internal class Taken(val list: SiteList? = null, val tag: String? = null, val why: T? = null)

    // Fetches one list and looks whether it is whole. [old] is what the phone has now.
    internal fun take(source: Source, old: SiteList?, tag: String?, loading: (Float) -> Unit): Taken = try {
        val answer = fetch(source.url, tag.takeIf { old != null })
        if (answer.code == 304) Taken()
        else if (answer.code != 200 || answer.body == null) Taken(why = T("${source.title} did not answer.", "${source.title} ले उत्तर दिएन।"))
        else {
            val digest = MessageDigest.getInstance("SHA-256")
            var read = 0L
            val (codes, bad) = answer.body.use { body ->
                val counted = object : java.io.FilterInputStream(java.security.DigestInputStream(body, digest)) {
                    override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, len).also {
                        if (it > 0) { read += it; check(read < 60_000_000); if (answer.size > 0) loading((read / 65_536 * 65_536f / answer.size).coerceIn(0f, 1f)) }
                    }
                }
                parse(counted.bufferedReader().lineSequence())
            }
            val sum = source.sum?.let { fetch(it, null).body?.use { b -> b.bufferedReader().readText() }?.trim()?.take(64)?.lowercase() }
            val whole = (answer.size < 0 || answer.size == read) && (source.sum == null || sum == digest.digest().joinToString("") { "%02x".format(it) })
            if (!whole || codes.size < 100 || bad > codes.size / 5 || old != null && codes.size < old.codes.size / 2) Taken(why = T("${source.title} came damaged. The old list stays.", "${source.title} बिग्रेको आयो। पुरानै सूची चल्छ।"))
            else Taken(SiteList(source, answer.listed, codes), answer.tag)
        }
    } catch (_: Exception) {
        Taken(why = T("No connection to ${source.title}.", "${source.title} सँग जोडिएन।"))
    }

    // Fetches newer lists. A list only replaces the old one when it came completely, matches
    // the checksum its makers publish (Phishing.Database does), is made of names, and has not
    // suddenly shrunk to less than half.
    suspend fun refresh(context: Context): Boolean = lock.withLock {
        load(context)
        withContext(Dispatchers.IO) {
            val prefs = prefs(context)
            val before = state.value
            var lists = before.lists
            var why: T? = null
            for (source in Source.SCAMS) {
                update.value = Update.Loading(source, 0f)
                val old = lists.find { it.source == source }
                val got = take(source, old, prefs.getString("tag_$source", null).takeIf { !before.starter }) { update.value = Update.Loading(source, it) }
                if (got.why != null) why = got.why
                if (got.list != null) { lists = lists.filter { it.source != source } + got.list; prefs.edit().putString("tag_$source", got.tag).apply() }
            }
            lists = lists.sortedBy { it.source.id }
            val changed = lists !== before.lists && lists.zip(before.lists).any { (a, b) -> a !== b } || lists.size != before.lists.size
            val time = System.currentTimeMillis()
            if (changed) {
                // Written beside the old one first, so that there is always one that is whole.
                val next = File(context.filesDir, "sites.new")
                next.writeBytes(pack(lists))
                if (!next.renameTo(file(context))) { next.copyTo(file(context), overwrite = true); next.delete() }
            }
            if (why == null) prefs.edit().putLong("checked", time).apply()
            state.value = Info(lists, if (changed) count(lists) else before.count, if (why == null) time else before.checked, before.starter && !changed)
            update.value = why?.let(Update::Failed) ?: Update.Done(before.count, state.value.count)
            why == null
        }
    }

    internal fun forget() { state.value = Info(); update.value = Update.Idle }
}
