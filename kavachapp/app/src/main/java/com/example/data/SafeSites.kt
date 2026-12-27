package com.example.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

// Why a site was stopped.
enum class BlockedBy(val label: T) {
    LIST(T("Scam link", "ठगी लिंक")), YOU(T("You blocked it", "तपाईंले रोकेको")), DEMO(T("Demo", "डेमो")),
}

// One stopped site. [app] is the app that asked, when Android says so.
data class BlockedSite(val time: Long, val host: String, val domain: String, val by: BlockedBy, val sources: List<String>, val app: String? = null)

data class Sites(
    val today: Int = 0, val total: Int = 0, val history: List<BlockedSite> = emptyList(),
    // Sites the person trusts although a list names them, and sites they blocked themselves.
    val allowed: Set<String> = emptySet(), val mine: Set<String> = emptySet(),
    // Apps that go around Safe Mode, by package.
    val around: Set<String> = emptySet(),
    // Allowed for a few minutes only, with the time it ends.
    val once: Map<String, Long> = emptyMap(),
)

sealed interface Decision {
    data object Pass : Decision
    data class Stop(val domain: String, val by: BlockedBy, val sources: List<Source>) : Decision
    // An ad or tracking server. It is stopped without a word.
    data class Ad(val domain: String) : Decision
    // Not on any list, but the address looks dressed up. It opens, with a warning.
    data class Doubt(val reason: Reason) : Decision
}

// The person's own rules for Safe Mode and what it really stopped. All of it stays in a file of
// this app.
class SafeSites private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("safe", Context.MODE_PRIVATE)
    private val settings = SettingsStore.get(context)
    private val state = MutableStateFlow(
        Sites(
            if (prefs.getLong("day", 0) == day()) prefs.getInt("today", 0) else 0, prefs.getInt("total", 0), read(),
            set("allowed"), set("mine"), set("around"),
        ),
    )
    val flow: StateFlow<Sites> = state.asStateFlow()
    val now get() = state.value
    private val last = LinkedHashMap<String, Long>()

    private fun set(name: String) = prefs.getStringSet(name, emptySet()).orEmpty().toSet()
    private fun day() = LocalDate.now().toEpochDay()

    private fun read(): List<BlockedSite> = runCatching {
        val all = JSONArray(prefs.getString("history", "[]"))
        (0 until all.length()).map(all::getJSONObject).map { o ->
            val from = o.getJSONArray("s")
            BlockedSite(o.getLong("t"), o.getString("h"), o.getString("d"), BlockedBy.valueOf(o.getString("b")), (0 until from.length()).map(from::getString), if (o.isNull("a")) null else o.getString("a"))
        }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun put(next: Sites) {
        state.value = next
        prefs.edit {
            putLong("day", day()); putInt("today", next.today); putInt("total", next.total)
            putStringSet("allowed", next.allowed); putStringSet("mine", next.mine); putStringSet("around", next.around)
            putString("history", JSONArray(if (settings.now.keepHistory) next.history.map { JSONObject().put("t", it.time).put("h", it.host).put("d", it.domain).put("b", it.by.name).put("s", JSONArray(it.sources)).put("a", it.app) } else emptyList<Any>()).toString())
        }
    }

    private fun covers(rule: String, host: String) = host == rule || host.endsWith(".$rule")

    // What happens with a question for [host]. The person's own rules come first, then the real
    // sites, then the lists.
    fun decide(host: String, time: Long = System.currentTimeMillis()): Decision {
        val now = state.value
        if (now.once.any { (rule, until) -> covers(rule, host) && time < until }) return Decision.Pass
        now.mine.find { covers(it, host) }?.let { return Decision.Stop(it, BlockedBy.YOU, emptyList()) }
        if (now.allowed.any { covers(it, host) }) return Decision.Pass
        val ad = if (settings.now.ads) AdList.find(host)?.let(Decision::Ad) else null
        // Google's ad servers belong to Google as well. No fetched list may name an official site, so this is only our own short one.
        if (Blocklist.isOfficial(host)) return ad ?: Decision.Pass
        if (covers(DEMO, host)) return Decision.Stop(DEMO, BlockedBy.DEMO, emptyList())
        Blocklist.find(host)?.let { return Decision.Stop(it.domain, BlockedBy.LIST, it.sources) }
        return ad ?: doubt(host)?.let(Decision::Doubt) ?: Decision.Pass
    }

    // Writes a stopped site down. A phone asks two or three times for one tap, so the same site
    // counts once a minute. The demo entry is written down but never counted. False when it was
    // only such a repetition.
    @Synchronized
    fun stopped(site: BlockedSite): Boolean {
        val before = last[site.domain]
        last[site.domain] = site.time
        if (last.size > 200) last.remove(last.keys.first())
        if (before != null && site.time - before < 60_000) return false
        val counts = if (site.by == BlockedBy.DEMO) 0 else 1
        val today = if (prefs.getLong("day", 0) == day()) now.today else 0
        put(now.copy(today = today + counts, total = now.total + counts, history = (listOf(site) + now.history).take(100)))
        return true
    }

    // Midnight has passed since the last stop.
    @Synchronized
    fun newDay() { if (now.today > 0 && prefs.getLong("day", 0) != day()) put(now.copy(today = 0)) }

    // For ten minutes, which is long enough to look and short enough to forget about it.
    @Synchronized
    fun once(domain: String) = put(now.copy(once = now.once.filterValues { it > System.currentTimeMillis() } + (domain to System.currentTimeMillis() + ONCE)))
    @Synchronized
    fun allow(domain: String) = put(now.copy(allowed = now.allowed + domain, mine = now.mine - domain))
    @Synchronized
    fun block(domain: String) { last.remove(domain); put(now.copy(mine = now.mine + domain, allowed = now.allowed - domain, once = now.once - domain)) }
    @Synchronized
    fun forget(domain: String) { last.remove(domain); put(now.copy(mine = now.mine - domain, allowed = now.allowed - domain, once = now.once - domain)) }
    @Synchronized
    fun around(app: String, on: Boolean) = put(now.copy(around = if (on) now.around + app else now.around - app))
    @Synchronized
    fun clear() = put(now.copy(history = emptyList(), today = 0, total = 0))

    companion object {
        // A real, harmless website that is reserved for examples by the people who run the
        // internet's names. Safe Mode always stops it, so that anybody can see it work without
        // going near a real scam.
        const val DEMO = "example.net"
        const val ONCE = 10 * 60_000L
        @Volatile private var instance: SafeSites? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: SafeSites(context.applicationContext).also { instance = it } }

        // A site that carries the name of a bank, a wallet or a big company, is not theirs, and
        // has a second thing wrong with it. One sign alone is nothing.
        fun doubt(host: String): Reason? = Scanner.link("https://$host")?.takeIf { it.subject != null && it.signs.size >= 2 }?.signs?.find { it.title.en.startsWith("Pretends to be") || it.title.en == "Uses look-alike letters" }

        // "Fake eSewa", when the address of a stopped site carries such a name, and the real
        // address.
        fun fake(host: String): Pair<T, String>? = Scanner.pretends(host)?.let { T("Fake ${it.name}", "नक्कली ${it.name}") to it.domains.first() }
    }
}
