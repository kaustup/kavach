package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AdList
import com.example.data.BlockedBy
import com.example.data.Blocklist
import com.example.data.Decision
import com.example.data.SafeSites
import com.example.data.SettingsStore
import com.example.data.Verdict
import com.example.data.Scanner
import com.example.guard.SafeMode
import com.example.guard.siteCheck
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

// "Block ads" in Safe Mode: quiet, counted apart from the scams, and never in the way of the
// real sites.
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class AdListTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fetch = Blocklist.fetch
    private val sites get() = SafeSites.get(context)

    @Before fun fresh() {
        listOf("safe", "sites", "ads").forEach { context.getSharedPreferences(it, 0).edit().clear().commit() }
        File(context.filesDir, "ads.kvl").delete(); File(context.filesDir, "sites.kvl").delete()
        SafeSites::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        AdList.forget(); Blocklist.forget(); SafeMode.forget(); SettingsStore.get(context).update { it.copy(ads = true) }
        runBlocking { Blocklist.load(context); AdList.load(context) }
    }
    @After fun done() { Blocklist.fetch = fetch; AdList.forget(); Blocklist.forget(); SafeMode.forget() }

    private fun serve(text: String, code: Int = 200) { Blocklist.fetch = { _, _ -> Blocklist.Answer(code, if (code == 200) text.byteInputStream() else null, text.length.toLong(), 1_800_000_000_000, "\"tag\"") } }
    private fun hosts(count: Int) = "# Title\n# more\n\n" + (1..count).joinToString("\n") { "0.0.0.0 ad$it.example" }

    @Test fun adsAreStoppedOffline() {
        assertTrue(AdList.now.starter); assertTrue(AdList.now.count > 120)
        assertEquals(Decision.Ad("doubleclick.net"), sites.decide("googleads.g.doubleclick.net"))
        assertEquals(Decision.Ad("applovin.com"), sites.decide("ms.applovin.com"))
        listOf("pagead2.googlesyndication.com", "www.googleadservices.com", "ssl.google-analytics.com", "adservice.google.com", "an.facebook.com", "analytics.tiktok.com")
            .forEach { assertTrue(it, sites.decide(it) is Decision.Ad) }
        listOf("google.com", "accounts.google.com", "www.facebook.com", "www.tiktok.com", "www.youtube.com", "graph.facebook.com", "esewa.com.np", "khalti.com", "fonts.gstatic.com", "firebaseinstallations.googleapis.com", "kavach.zectra.app", "web.whatsapp.com", "nepalpolice.gov.np", "iwldqwxvgmgyflchlqkx.supabase.co")
            .forEach { assertEquals(it, Decision.Pass, sites.decide(it)) }
    }

    @Test fun offMeansOffAndThePersonsOwnRulesComeFirst() {
        SettingsStore.get(context).update { it.copy(ads = false) }
        assertEquals(Decision.Pass, sites.decide("doubleclick.net"))
        SettingsStore.get(context).update { it.copy(ads = true) }
        sites.allow("doubleclick.net"); assertEquals(Decision.Pass, sites.decide("ad.doubleclick.net"))
        sites.block("criteo.com"); assertEquals(BlockedBy.YOU, (sites.decide("criteo.com") as Decision.Stop).by)
        assertEquals("Scams stay scams", BlockedBy.DEMO, (sites.decide(SafeSites.DEMO) as Decision.Stop).by)
    }

    @Test fun anAdIsNoScam() {
        SafeMode.state.value = SafeMode.now.copy(on = true)
        assertFalse(SafeMode.stops(context, "ad.doubleclick.net"))
        val text = "See https://ad.doubleclick.net/offer"
        assertFalse(siteCheck(context, text, Scanner.scan(text)).verdict == Verdict.DANGER)
        val now = System.currentTimeMillis()
        AdList.stopped(context, "doubleclick.net", now); AdList.stopped(context, "doubleclick.net", now + 500); AdList.stopped(context, "criteo.com", now)
        assertEquals("Asked twice, counted once", 2, AdList.now.today)
        assertEquals(0, sites.now.today); assertTrue(sites.now.history.isEmpty())
        AdList.forget(); runBlocking { AdList.load(context) }; assertEquals("Kept over a restart", 2, AdList.now.today)
    }

    @Test fun theFullListIsFetchedCheckedAndKept() = runBlocking<Unit> {
        val before = AdList.now.count
        serve(hosts(40_000)); assertTrue(AdList.refresh(context))
        assertEquals(before + 40_000, AdList.now.count); assertFalse(AdList.now.starter); assertFalse(AdList.now.busy)
        assertEquals("ad7.example", AdList.find("x.ad7.example")); assertEquals("doubleclick.net", AdList.find("doubleclick.net"))
        AdList.forget(); AdList.load(context); assertEquals(before + 40_000, AdList.now.count); assertTrue(AdList.now.checked > 0)
        serve(hosts(200)); assertFalse("Shrunk", AdList.refresh(context)); assertEquals(before + 40_000, AdList.now.count)
        serve("<html>sign in to this Wi-Fi</html>"); assertFalse(AdList.refresh(context))
        Blocklist.fetch = { _, _ -> throw java.io.IOException("no internet") }; assertFalse(AdList.refresh(context)); assertFalse(AdList.now.busy); assertEquals(before + 40_000, AdList.now.count)
        assertNull("The scam list has none of it", Blocklist.find("ad7.example"))
    }
}
