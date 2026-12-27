package com.example.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.core.content.edit
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.IDN
import java.net.URL
import java.security.MessageDigest

// One web address or phone number that can be reported. [code] is the only form of it that
// leaves the phone.
data class Subject(val kind: String, val value: String) {
    val code: String by lazy { MessageDigest.getInstance("SHA-256").digest("kavach:$kind:$value".toByteArray()).joinToString("") { "%02x".format(it) } }

    companion object {
        // Sites where anyone can put a page. Only the one page is reported there, never the
        // whole site.
        private val PAGES = "bit.ly tinyurl.com t.co goo.gl is.gd cutt.ly rb.gy ow.ly shorturl.at tiny.cc rebrand.ly t.ly s.id forms.gle docs.google.com sites.google.com t.me telegram.me wa.me chat.whatsapp.com".split(' ').toSet()

        // Big sites that a group of people could otherwise get flagged for everyone.
        private val WELL_KNOWN = "youtube.com youtu.be gmail.com yahoo.com microsoft.com live.com outlook.com office.com apple.com icloud.com linkedin.com twitter.com x.com tiktok.com wikipedia.org github.com viber.com zoom.us netflix.com amazon.com paypal.com".split(' ')

        // [rest] is the part of the link after the host. Returns null for addresses that nobody
        // can report.
        fun link(host: String, rest: String): Subject? {
            val name = runCatching { IDN.toASCII(host) }.getOrDefault(host).lowercase().removePrefix("www.").trimEnd('.')
            if (name in PAGES) {
                val page = rest.substringBefore('?').substringBefore('#').trimEnd('/')
                // These two only wrap another address, so the page alone does not say which one.
                if (page.length < 2 || page.startsWith("/share/") || name == "docs.google.com" && !page.startsWith("/forms/d/")) return null
                return Subject("link", name + page)
            }
            val known = Scanner.isOfficial(name) || name.endsWith(".gov.np") || name.endsWith(".edu.np") || WELL_KNOWN.any { name == it || name.endsWith(".$it") }
            return if (known) null else Subject("link", name)
        }

        fun number(number: PhoneNumber) = Subject("number", number.key).takeIf { number.type != PhoneNumber.Type.SHORT }
    }
}

// LATER means there was no connection and the report is waiting on the phone.
enum class Sent { OK, LIMIT, FAILED, LATER }

// Scams reported by other people. The phone downloads the whole list of confirmed ones and
// looks things up in its own copy, so nobody learns what is being checked. Reporting sends one
// scrambled code and nothing else. The other half of this is supabase/shared-reports.sql.
object Shared {
    internal var address = BuildConfig.SUPABASE_URL
    internal var key = BuildConfig.SUPABASE_KEY

    // False in a build made without a Supabase project. Then the app does not mention shared
    // reports at all.
    val available get() = address.isNotEmpty()

    private const val FRESH = 6 * 60 * 60 * 1000L
    private const val TRY_AGAIN = 10 * 60 * 1000L
    private const val BIGGEST = 1_000_000
    private val CODE = Regex("[0-9a-f]{64}")
    private val lock = Mutex()
    @Volatile private var list: Map<String, Int>? = null
    @Volatile private var tried = 0L

    private fun file(context: Context) = File(context.filesDir, "shared-scams.json")
    private fun mine(context: Context) = context.getSharedPreferences("shared", Context.MODE_PRIVATE)

    // Reads the answer of the server. Anything that is not a code with a count is dropped.
    fun parse(answer: String): Map<String, Int> = JSONObject(answer).let { all ->
        all.keys().asSequence().filter(CODE::matches).associateWith { all.optInt(it) }.filterValues { it > 0 }
    }

    // How many people reported each confirmed scam, from the copy on this phone. Empty while it
    // is switched off.
    suspend fun reported(context: Context): Map<String, Int> {
        if (!available || !SettingsStore.get(context).now.shared) return emptyMap()
        list?.let { return it }
        val saved = withContext(Dispatchers.IO) { runCatching { parse(file(context).readText()) }.getOrDefault(emptyMap()) }
        // A download may have finished in the meantime, and its list is newer than the file that was just read.
        return synchronized(this) { list ?: saved.also { list = it } }
    }

    // Fetches the list again when the copy is older than six hours. A failure keeps the old
    // copy. Returns false if it failed.
    suspend fun refresh(context: Context, now: Boolean = false): Boolean = lock.withLock {
        if (!available || !SettingsStore.get(context).now.shared) return true
        val time = System.currentTimeMillis()
        if (!now && (time - file(context).lastModified() in 0 until FRESH || time - tried in 0 until TRY_AGAIN)) return true
        tried = time
        val answer = call("kavach_scams", null).orEmpty().ifEmpty { return false }
        val fresh = runCatching { parse(answer) }.getOrNull() ?: return false
        // It may have been switched off while the list was on its way.
        if (!SettingsStore.get(context).now.shared) return true
        withContext(Dispatchers.IO) { runCatching { file(context).writeText(answer) } }
        synchronized(this) { list = fresh }
        true
    }

    // Throws the copy away, for when the person switches this off.
    suspend fun forget(context: Context) = lock.withLock {
        list = null
        tried = 0
        withContext(Dispatchers.IO) { file(context).delete() }
    }

    private fun saved(context: Context, name: String) = mine(context).getStringSet(name, emptySet()).orEmpty().toSet()

    fun hasReported(context: Context, subject: Subject) = subject.code in saved(context, "mine") || saved(context, "waiting").any { it.startsWith("${subject.kind}|${subject.code}") }

    // [topic] is one of four words, such as OTP. It is all that is told about what happened.
    suspend fun report(context: Context, subject: Subject, topic: Topic? = null): Sent {
        val sent = send(context, subject.kind, subject.code, topic?.name)
        if (sent == Sent.LATER) {
            mine(context).edit { putStringSet("waiting", saved(context, "waiting") + listOfNotNull(subject.kind, subject.code, topic?.name).joinToString("|")) }
            SendLater.schedule(context)
        }
        return sent
    }

    // Sends the reports that were made without a connection. Returns false if some are still
    // waiting.
    suspend fun sendWaiting(context: Context): Boolean = lock.withLock {
        if (!available) return true
        for (entry in saved(context, "waiting")) {
            val part = entry.split('|')
            val sent = send(context, part[0], part.getOrNull(1).orEmpty(), part.getOrNull(2))
            if (sent == Sent.LATER || sent == Sent.LIMIT) return false
            mine(context).edit { putStringSet("waiting", saved(context, "waiting") - entry) }
        }
        true
    }

    private suspend fun send(context: Context, kind: String, code: String, topic: String? = null): Sent {
        fun body(word: String?) = JSONObject().put("p_hash", code).put("p_kind", kind).apply { if (word != null) put("p_category", word) }.toString()
        var answer = call("kavach_report", body(topic)) ?: return Sent.LATER
        // A database that was set up before version 2.9 does not know the word, but it takes the report.
        if (answer.isEmpty() && topic != null) answer = call("kavach_report", body(null)) ?: return Sent.LATER
        if ("limit" in answer) return Sent.LIMIT
        if ("ok" !in answer) return Sent.FAILED
        mine(context).edit { putStringSet("mine", saved(context, "mine") + code) }
        return Sent.OK
    }

    // The answer, empty if the server refused, or null if it could not be reached.
    private suspend fun call(function: String, body: String?): String? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL("$address/rest/v1/rpc/$function").openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("apikey", key)
            connection.setRequestProperty("User-Agent", "kavach") // The usual one names the phone's model.
            try {
                if (body != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray()) }
                }
                if (connection.responseCode != 200) return@runCatching if (connection.responseCode >= 500) null else ""
                connection.inputStream.bufferedReader().use { reader ->
                    val text = StringBuilder()
                    val part = CharArray(8192)
                    while (true) {
                        val read = reader.read(part)
                        if (read < 0) break
                        text.append(part, 0, read)
                        if (text.length > BIGGEST) return@runCatching ""
                    }
                    text.toString()
                }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}

// Wakes up when the phone is online again and sends the waiting reports.
class SendLater : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(job: JobParameters): Boolean {
        scope.launch { jobFinished(job, !Shared.sendWaiting(this@SendLater)) }
        return true
    }

    override fun onStopJob(job: JobParameters): Boolean {
        scope.coroutineContext.cancelChildren()
        return true
    }

    companion object {
        fun schedule(context: Context) {
            val job = JobInfo.Builder(7, ComponentName(context, SendLater::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }
    }
}

// The full check: the rules, the numbers this person blocked, and what other people reported.
suspend fun judge(context: Context, text: String): Outcome =
    Scanner.scan(text, KavachDatabase.get(context).dao().blocked().first().map { it.key }.toSet(), Shared.reported(context))
        .let { com.example.guard.siteCheck(context, text, it) }
        .let { Shops.check(context, it) }
        .let { if (it.verdict == Verdict.CLEAR) Scanner.codeCaution(forHistory(text)) ?: it else it }
