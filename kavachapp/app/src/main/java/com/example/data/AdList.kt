package com.example.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

// The ad and tracking servers Safe Mode stops when "Block ads" is on. They are kept and counted
// apart from the scam sites: an ad is no scam, so it is stopped quietly, makes no message red
// and is not in the number of scam sites.
object AdList {
    // A short list of our own, for before the full one was fetched. Only big names that do
    // nothing but ads and tracking.
    private val STARTER = """
        doubleclick.net googlesyndication.com googleadservices.com googletagservices.com adservice.google.com 2mdn.net admob.com app-measurement.com google-analytics.com
        applovin.com applvn.com unityads.unity3d.com ads.unity3d.com adcolony.com vungle.com chartboost.com inmobi.com ironsrc.com ironsrc.mobi supersonicads.com supersonic.com
        startappservice.com startapp.com mintegral.com mintegral.net rayjump.com mopub.com tapjoy.com tapjoyads.com fyber.com inner-active.mobi smaato.net smaato.com pangle.io
        pangleglobal.com liftoff.io moloco.com digitalturbine.com appnext.com leadbolt.net airpush.com mobfox.com pubnative.net bidmachine.io yandexadexchange.net
        amazon-adsystem.com adnxs.com adsrvr.org rubiconproject.com pubmatic.com openx.net criteo.com criteo.net casalemedia.com indexww.com smartadserver.com adform.net
        bidswitch.net sharethrough.com 3lift.com triplelift.com contextweb.com lijit.com sovrn.com media.net gumgum.com teads.tv yieldmo.com 33across.com sonobi.com
        taboola.com outbrain.com mgid.com revcontent.com adsterra.com popads.net popcash.net propellerads.com propellerclick.com onclickads.net onclkds.com exoclick.com exosrv.com
        juicyads.com trafficjunky.net trafficstars.com hilltopads.net clickadu.com adcash.com adskeeper.com zedo.com undertone.com serving-sys.com sizmek.com flashtalking.com
        moatads.com doubleverify.com adsafeprotected.com scorecardresearch.com quantserve.com quantcount.com bluekai.com demdex.net krxd.net rlcdn.com tapad.com
        mathtag.com turn.com everesttech.net agkn.com crwdcntrl.net exelator.com eyeota.net adroll.com ads-twitter.com ads.yahoo.com ads.linkedin.com ads.pinterest.com
        an.facebook.com ads.tiktok.com analytics.tiktok.com adsmoloco.com adjust.com appsflyer.com kochava.com hotjar.com
    """.trim().split(Regex("\\s+"))

    data class Info(
        val count: Int = 0, /** Only the short list of our own so far. */ val starter: Boolean = true, val listed: Long = 0, val checked: Long = 0,
        val today: Int = 0, val busy: Boolean = false, val why: T? = null,
    )

    private val state = MutableStateFlow(Info())
    val flow: StateFlow<Info> = state.asStateFlow()
    val now get() = state.value
    @Volatile private var codes = LongArray(0)
    private val loading = Mutex()
    private val refreshing = Mutex()
    private val last = HashMap<String, Long>()

    private fun file(context: Context) = File(context.filesDir, "ads.kvl")
    private fun prefs(context: Context) = context.getSharedPreferences("ads", Context.MODE_PRIVATE)
    private fun day() = LocalDate.now().toEpochDay()

    private fun use(list: SiteList?): LongArray {
        // Our own names stay in: the full list has some of these companies only server by server.
        val own = LongArray(STARTER.size) { Blocklist.code(STARTER[it]) }
        return ((list?.codes ?: LongArray(0)) + own).apply { sort() }.distinct().toLongArray()
    }

    suspend fun load(context: Context) {
        if (codes.isNotEmpty()) return
        loading.withLock {
            if (codes.isNotEmpty()) return@withLock
            withContext(Dispatchers.IO) {
                val file = file(context)
                val list = if (file.exists()) Blocklist.unpack(file.readBytes())?.singleOrNull() else null
                if (list == null && file.exists()) file.delete()
                val prefs = prefs(context)
                val all = use(list)
                state.value = Info(all.size, list == null, list?.listed ?: 0, if (list == null) 0 else prefs.getLong("checked", 0), if (prefs.getLong("day", 0) == day()) prefs.getInt("today", 0) else 0)
                codes = all
            }
        }
    }

    // The ad server [host] belongs to, or null.
    fun find(host: String): String? {
        val all = codes
        var name = host
        while ('.' in name) {
            if (java.util.Arrays.binarySearch(all, Blocklist.code(name)) >= 0) return name
            name = name.substringAfter('.')
        }
        return null
    }

    // One more was stopped. Phones ask two or three times for the same server, so it counts
    // once a minute.
    @Synchronized
    fun stopped(context: Context, domain: String, time: Long = System.currentTimeMillis()) {
        if (time - (last[domain] ?: 0) < 60_000) return
        if (last.size > 500) last.clear()
        last[domain] = time
        val prefs = prefs(context)
        val today = (if (prefs.getLong("day", 0) == day()) now.today else 0) + 1
        state.value = now.copy(today = today)
        prefs.edit { putLong("day", day()); putInt("today", today) }
    }

    // Fetches the full list. The old one stays when the new one is not whole.
    suspend fun refresh(context: Context): Boolean = refreshing.withLock {
        load(context)
        withContext(Dispatchers.IO) {
            val prefs = prefs(context)
            state.value = now.copy(busy = true, why = null)
            try {
                val old = if (now.starter) null else SiteList(Source.ANUDEEP, now.listed, codes)
                val got = Blocklist.take(Source.ANUDEEP, old, prefs.getString("tag", null)) {}
                val time = System.currentTimeMillis()
                if (got.list != null) {
                    val next = File(context.filesDir, "ads.new")
                    next.writeBytes(Blocklist.pack(listOf(got.list)))
                    if (!next.renameTo(file(context))) { next.copyTo(file(context), overwrite = true); next.delete() }
                    val all = use(got.list)
                    codes = all
                    state.value = now.copy(count = all.size, starter = false, listed = got.list.listed)
                    prefs.edit { putString("tag", got.tag) }
                }
                if (got.why == null) { prefs.edit { putLong("checked", time) }; state.value = now.copy(checked = time) } else state.value = now.copy(why = got.why)
                got.why == null
            } finally {
                state.value = now.copy(busy = false)
            }
        }
    }

    internal fun forget() { codes = LongArray(0); last.clear(); state.value = Info() }
}
