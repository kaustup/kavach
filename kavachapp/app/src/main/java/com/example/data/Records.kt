package com.example.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

// A file that was checked. [path] is empty when somebody shared it, because then Kavach cannot
// reach the original.
data class SavedFile(val time: Long, val path: String, val report: FileReport, val gone: Boolean = false)

enum class CallKind { SAVED, FAMILY, OFFICIAL, UNKNOWN, FOREIGN, HIDDEN,
    // A call Kavach only noticed, for example in WhatsApp, without knowing who it is.
    SOMEBODY }

// What somebody said about a caller.
enum class Mark(val label: T, val verdict: Verdict) {
    SCAM(T("Scam", "ठगी"), Verdict.DANGER), SPAM(T("Spam", "स्प्याम"), Verdict.CAREFUL), SAFE(T("Safe", "सुरक्षित"), Verdict.CLEAR),
}

enum class Topic(val label: T) { OTP(T("OTP", "OTP")), MONEY(T("Paisa", "पैसा")), LINK(T("Link", "लिंक")), JOB(T("Job", "जागिर")) }

// One call. [people] is how many others had reported the number when it rang.
data class SavedCall(
    val time: Long, val number: PhoneNumber?, val name: String?, val kind: CallKind, val people: Int = 0, val mark: Mark? = null, val topic: Topic? = null, val blocked: Boolean = false,
)

data class PhoneScore(val time: Long, val percent: Int, val fixes: Int)

data class Logbook(val files: List<SavedFile> = emptyList(), val calls: List<SavedCall> = emptyList(), val scores: List<PhoneScore> = emptyList())

// What the file check, the caller card and the phone check wrote down. It stays in a file of
// this app on this phone. What the person reported is kept apart, and only as a scrambled code.
class Records private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("records", Context.MODE_PRIVATE)
    private val settings = SettingsStore.get(context)
    private fun <V> list(name: String, make: (JSONObject) -> V?): List<V> = runCatching {
        val all = JSONArray(prefs.getString(name, "[]"))
        (0 until all.length()).mapNotNull { i -> runCatching { make(all.getJSONObject(i)) }.getOrNull() }
    }.getOrDefault(emptyList())

    private val state = MutableStateFlow(Logbook(list("files", ::file), list("calls", ::call), list("scores") { PhoneScore(it.getLong("t"), it.getInt("p"), it.getInt("f")) }))
    val flow: StateFlow<Logbook> = state.asStateFlow()
    val now get() = state.value

    // With the history switched off things are only kept until Kavach is closed. Reports of the
    // person always stay.
    @Synchronized
    private fun put(next: Logbook) {
        state.value = next
        val keep = settings.now.keepHistory
        prefs.edit {
            putString("files", JSONArray(if (keep) next.files.map(::write) else emptyList<Any>()).toString())
            putString("calls", JSONArray(if (keep) next.calls.map(::write) else emptyList<Any>()).toString())
            putString("scores", JSONArray(next.scores.map { JSONObject().put("t", it.time).put("p", it.percent).put("f", it.fixes) }).toString())
        }
    }

    @Synchronized fun add(file: SavedFile) = put(now.copy(files = (listOf(file) + now.files.filter { it.path.isEmpty() || it.path != file.path }).take(40)))
    @Synchronized fun gone(time: Long) = put(now.copy(files = now.files.map { if (it.time == time) it.copy(gone = true) else it }))
    @Synchronized fun add(call: SavedCall) = put(now.copy(calls = (listOf(call) + now.calls).take(60)))
    @Synchronized fun add(score: PhoneScore) = put(now.copy(scores = (listOf(score) + now.scores).take(30)))
    @Synchronized fun clearFiles() = put(now.copy(files = emptyList()))
    @Synchronized fun clearCalls() = put(now.copy(calls = emptyList()))

    // What the person said about [subject] earlier on this phone.
    fun mark(subject: Subject?): Mark? = subject?.let { prefs.getString("mark_${it.code}", null) }?.let { name -> Mark.entries.find { it.name == name } }

    // Every code the person called a scam.
    val scams get() = prefs.all.filter { (key, value) -> key.startsWith("mark_") && value == Mark.SCAM.name }.keys.map { it.removePrefix("mark_") }.toSet()

    @Synchronized
    fun mark(subject: Subject, mark: Mark, topic: Topic? = null) {
        prefs.edit { putString("mark_${subject.code}", mark.name) }
        put(now.copy(calls = now.calls.map { if (it.number?.let(Subject::number)?.code == subject.code) it.copy(mark = mark, topic = topic ?: it.topic) else it }))
    }

    private fun T.json() = JSONArray(listOf(en, ne))
    private fun words(from: JSONArray) = T(from.getString(0), from.getString(1))

    private fun write(it: SavedFile) = it.report.facts.let { f ->
        JSONObject().put("t", it.time).put("path", it.path).put("gone", it.gone).put("name", f.name).put("size", f.size).put("kind", f.kind.name).put("sha", f.sha256).put("from", f.source).put("site", f.site)
            .put("score", it.report.score).put("why", JSONArray(it.report.reasons.map { r -> JSONObject().put("p", r.points).put("t", r.title.json()).put("d", r.detail.json()) }))
            .put("app", f.app?.let { a ->
                JSONObject().put("name", a.name).put("label", a.label).put("v", a.version).put("sig", a.signer).put("by", a.signedAs).put("asks", JSONArray(a.permissions.toList()))
                    .put("acc", a.controlsScreen).put("adm", a.admin).put("not", a.readsNotifications).put("same", a.sameMaker).put("demo", a.demo)
            })
    }

    private fun JSONObject.text(name: String) = if (isNull(name)) null else getString(name)

    private fun file(o: JSONObject): SavedFile {
        val app = o.optJSONObject("app")?.let { a ->
            val asks = a.getJSONArray("asks")
            AppFacts(a.getString("name"), a.getString("label"), a.optString("v"), (0 until asks.length()).map(asks::getString).toSet(), a.text("sig"), a.text("by"), a.optBoolean("acc"), a.optBoolean("adm"), a.optBoolean("not"), if (a.isNull("same")) null else a.getBoolean("same"), demo = a.optBoolean("demo"))
        }
        val why = o.getJSONArray("why")
        val facts = FileFacts(o.getString("name"), o.getLong("size"), FileKind.valueOf(o.getString("kind")), o.getString("sha"), app, source = o.optString("from"), site = o.text("site"))
        val reasons = (0 until why.length()).map { why.getJSONObject(it) }.map { Reason(it.getInt("p"), words(it.getJSONArray("t")), words(it.getJSONArray("d"))) }
        return SavedFile(o.getLong("t"), o.getString("path"), FileReport(facts, o.getInt("score"), reasons), o.optBoolean("gone"))
    }

    private fun write(it: SavedCall) = JSONObject().put("t", it.time).put("n", it.number?.key).put("name", it.name).put("kind", it.kind.name).put("people", it.people).put("mark", it.mark?.name).put("topic", it.topic?.name).put("b", it.blocked)
    private fun call(o: JSONObject) = SavedCall(
        o.getLong("t"), o.text("n")?.let(PhoneNumber::parse), o.text("name"), CallKind.valueOf(o.getString("kind")), o.optInt("people"),
        o.text("mark")?.let(Mark::valueOf), o.text("topic")?.let(Topic::valueOf), o.optBoolean("b"),
    )

    companion object {
        @Volatile private var instance: Records? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: Records(context.applicationContext).also { instance = it } }
    }
}

// Who is calling, as far as this phone knows. Nothing is looked up on the internet, and a name
// is never guessed.
class Caller(
    val number: PhoneNumber?, val kind: CallKind,
    // From the contacts of this phone or the family list.
    val name: String? = null,
    val official: Official? = null,
    // How many people reported the number, from the phone's own copy of the list.
    val people: Int = 0,
    // What this person said about the number earlier.
    val mark: Mark? = null,
    // How often this number has rung in the last day, this time included.
    val today: Int = 1,
) {
    val verdict get() = when {
        kind == CallKind.SAVED || kind == CallKind.FAMILY -> Verdict.CLEAR
        mark == Mark.SCAM || mark != Mark.SAFE && people > 0 -> Verdict.DANGER
        mark == Mark.SAFE -> Verdict.CLEAR
        else -> Verdict.CAREFUL
    }
    // Two words that can be read at a glance.
    val title get() = when {
        kind == CallKind.SAVED -> T("Saved contact", "चिनेको मान्छे")
        kind == CallKind.FAMILY -> T("Family", "परिवार")
        verdict == Verdict.DANGER -> T("Scam call", "ठगी कल")
        official != null && official.helpline -> official.name
        official != null -> T("${official.name.en}?", "${official.name.ne}?")
        mark == Mark.SAFE -> T("You said safe", "तपाईंले ठीक भन्नुभयो")
        mark == Mark.SPAM -> T("Spam call", "स्प्याम कल")
        kind == CallKind.SOMEBODY -> T("Call", "कल")
        kind == CallKind.HIDDEN -> T("Hidden number", "लुकाइएको नम्बर")
        kind == CallKind.FOREIGN -> T("Foreign call", "विदेशी कल")
        else -> T("Unknown call", "अपरिचित कल")
    }
    val chips get() = buildList {
        if (mark == Mark.SCAM) add(T("Scam before", "पहिले पनि ठगी"))
        if (people > 0 && mark != Mark.SAFE) add(if (people == 1) T("1 community report", "१ सामुदायिक रिपोर्ट") else T("$people community reports", "${people.ne} सामुदायिक रिपोर्ट"))
        if (official != null) add(T("Number can be faked", "नम्बर नक्कली हुन सक्छ"))
        if (kind == CallKind.FOREIGN) add(T("Outside Nepal", "नेपालबाहिर"))
        if (kind != CallKind.SAVED && kind != CallKind.FAMILY && today >= 3) add(T("$today calls today", "आज ${today.ne} पटक"))
        if (verdict != Verdict.CLEAR) add(T("Do not tell OTP", "OTP नभन्नुहोस्"))
    }
    // Somebody the phone does not know. Only these are asked about afterwards.
    val stranger get() = kind == CallKind.UNKNOWN || kind == CallKind.FOREIGN || kind == CallKind.HIDDEN
}
