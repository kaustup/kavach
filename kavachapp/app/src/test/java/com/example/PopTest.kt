package com.example

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.example.data.Decision
import com.example.data.Lang
import com.example.data.SafeSites
import com.example.data.Scanner
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Skin
import com.example.data.Verdict
import com.example.guard.BubbleService
import com.example.guard.Cards
import com.example.guard.MessageGuard
import com.example.guard.Newest
import com.example.guard.Quiet
import com.example.guard.Route
import com.example.guard.SafeService
import com.example.guard.ScreenGuard
import com.example.guard.SideWindow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Duration

// The addresses from the screenshots, and what is still a scam.
class HostTest {
    private val real = listOf(
        "connect.facebook.net", "api.whatsapp.net", "firebaselogging.googleapis.com", "graph.facebook.com", "scontent.fktm1-1.fna.fbcdn.net", "scontent.cdninstagram.com", "i.instagram.com",
        "mmg.whatsapp.net", "g.whatsapp.net", "wa.me", "update.googleapis.com", "a.b.c.update.googleapis.com", "accounts.youtube.com", "lh3.googleusercontent.com", "fonts.gstatic.com", "i.ytimg.com", "www.google-analytics.com",
        "esewa.com.np", "rc-epay.esewa.com.np", "khalti.com", "fonepay.com", "connectips.com", "nabilbank.com",
    )
    private val fake = listOf("facebook.com.evil.xyz", "esewa-bonus.xyz", "facebook-login-verify.xyz", "whatsapp-bonus.top", "google-reward-claim.site", "connect.facebook.net.evil.top", "googleapis.com.login-verify.xyz")

    @Test fun `addresses of the real companies are never a copy of them`() = real.forEach { host ->
        assertNull(host, Scanner.pretends(host))
        assertNull(host, SafeSites.doubt(host))
        listOf(host, "https://$host/", "https://$host/v1/log").forEach { assertEquals(it, Verdict.CLEAR, Scanner.scan(it).verdict) }
    }

    @Test fun `copies are still found`() = fake.forEach { host ->
        assertTrue(host, SafeSites.doubt(host) != null)
        assertEquals(host, Verdict.DANGER, Scanner.scan("https://$host/").verdict)
    }

    @Test fun `a big name alone is one sign and no scam`() {
        listOf("googleblog.example.com", "facebook-tips.com").forEach { assertNull(it, SafeSites.doubt(it)); assertTrue(it, Scanner.scan("https://$it").verdict != Verdict.DANGER) }
        assertNull("cancellation is not Ncell", Scanner.pretends("flight-cancellation.com"))
    }

    @Test fun `messages`() {
        val scam = "Congratulations! You won Rs 5000 eSewa reward. Claim now: http://esewa-bonus.xyz"
        assertEquals(Verdict.DANGER, Scanner.scan(scam).verdict)
        assertEquals("esewa-bonus.xyz", Scanner.worstSite(scam))
        val bank = Scanner.scan("Dear customer, your account statement for Mangsir is ready. Open the bank's app or visit your branch. We never ask for your OTP or PIN.")
        assertEquals(Verdict.CLEAR, bank.verdict); assertTrue(bank.reasons.isEmpty())
    }
}

// When the widget may come forward by itself, with the real services on a simulated phone.
class PopTest : AppBase() {
    private lateinit var tabs: BubbleService
    private lateinit var guard: MessageGuard
    private lateinit var eyes: ScreenGuard
    private lateinit var dns: SafeService
    private var id = 0
    private fun field(name: String) = BubbleService::class.java.getDeclaredField(name).apply { isAccessible = true }.get(tabs)
    private val tab get() = field("bubble") as View
    private val colour get() = tab.javaClass.getDeclaredMethod("getVerdict").apply { isAccessible = true }.invoke(tab) as Verdict
    private val card get() = Cards::class.java.getDeclaredField("open").apply { isAccessible = true }.get(Cards) as SideWindow?
    private val quiet get() = card == null && field("notice") == null
    private fun pass(millis: Long = 30) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    private fun until(what: String, done: () -> Boolean) { val end = System.currentTimeMillis() + 8000; while (!done()) { pass(); Thread.sleep(20); assertTrue(what, System.currentTimeMillis() < end) } }

    private fun begin(skin: Skin = Skin.LIGHT, lang: Lang = Lang.EN) {
        turnEverythingOn(); guardRuns(true)
        ShadowSettings.setCanDrawOverlays(true)
        SettingsStore.get(context).update { Settings(onboarded = true, bubble = true, skin = skin, lang = lang) }
        context.getSharedPreferences("bubble", Context.MODE_PRIVATE).edit().clear().commit()
        Quiet.home = false
        tabs = Robolectric.buildService(BubbleService::class.java).create().get()
        guard = Robolectric.buildService(MessageGuard::class.java).create().get()
        dns = Robolectric.buildService(SafeService::class.java).get()
        pass(4000)
    }

    @After fun end() {
        card?.remove()
        listOf<() -> Unit>({ guard.onDestroy() }, { eyes.onDestroy() }, { tabs.onDestroy() }).forEach { runCatching(it) }
        Quiet.home = false
    }

    private fun arrives(text: String, from: String = "+977 9812345678", app: String = "com.whatsapp") {
        val time = System.currentTimeMillis() + id
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName("me").build()).addMessage(text, time, Person.Builder().setName(from).build())
        val n = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setCategory(Notification.CATEGORY_MESSAGE).setContentTitle(from).setStyle(style).build()
        val before = com.example.data.Journal.get(context).flow.value.size
        guard.onNotificationPosted(android.service.notification.StatusBarNotification(app, app, ++id, null, 10001, 0, 0, n, android.os.Process.myUserHandle(), time))
        until("read") { com.example.data.Journal.get(context).flow.value.size > before }
        Thread.sleep(60); pass(200)
    }

    // As if [app] were in front and showed [texts].
    private fun inFront(app: String, vararg texts: String) {
        if (!::eyes.isInitialized) {
            eyes = Robolectric.buildService(ScreenGuard::class.java).create().get()
            eyes.camera = { null to 3 }
            ScreenGuard::class.java.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(eyes)
        }
        fun node(text: String?, at: Rect) = AccessibilityNodeInfo.obtain().apply { packageName = app; this.text = text; isVisibleToUser = true; setBoundsInScreen(at) }
        val root = node(null, Rect(0, 0, 720, 1500))
        texts.forEachIndexed { i, text -> shadowOf(root).addChild(node(text, Rect(40, 100 + i * 120, 680, 200 + i * 120))) }
        shadowOf(eyes).setRootInActiveWindow(root)
        eyes.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = app })
    }

    // What the web filter does with a question from [app], as Android names it, or null when it
    // does not.
    private fun asked(host: String, app: String?) {
        val decision = SafeSites.get(context).decide(host)
        if (decision is Decision.Doubt) {
            val may = SafeService::class.java.getDeclaredMethod("opened", String::class.java, Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(dns, app, false) as Boolean
            if (may) BubbleService.alarm(context, Newest("https://$host", "Safe Mode", verdict = Verdict.CAREFUL, seen = Route.SITE, outcome = Scanner.scan("https://$host").copy(verdict = Verdict.CAREFUL)))
        }
        pass(200)
    }

    @Test fun `the three screenshots stay silent`() {
        begin()
        listOf("com.instagram.android" to "connect.facebook.net", "com.whatsapp" to "api.whatsapp.net", context.packageName to "firebaselogging.googleapis.com").forEach { (app, host) ->
            assertEquals(host, Decision.Pass, SafeSites.get(context).decide(host))
            listOf(app, null, "com.android.chrome").forEach { asker -> repeat(3) { asked(host, asker) } }
            assertTrue("$host pops", quiet)
            assertEquals(Verdict.CLEAR, colour)
        }
        // The same words on the screen, for example in a group about programming.
        inFront("com.whatsapp", "the error is at connect.facebook.net and api.whatsapp.net", "see firebaselogging.googleapis.com")
        Thread.sleep(900); pass(500)
        assertTrue(quiet); assertEquals(Verdict.CLEAR, colour)
    }

    @Test fun `a copy that an app asks for in the background says nothing either`() {
        begin()
        val copy = "esewa-bonus-login.shop"
        asked(copy, "com.some.game"); assertTrue(quiet)
        asked(copy, null); assertTrue("nobody knows who asked", quiet)
        shadowOf(context.packageManager).addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.ResolveInfo().apply { activityInfo = android.content.pm.ActivityInfo().apply { packageName = "com.miui.home"; name = "Home" } })
        listOf("com.miui.home", "com.android.systemui", "com.android.settings", context.packageName).forEach { front ->
            inFront(front); asked(copy, null); asked(copy, "com.android.chrome"); assertTrue(front, quiet)
        }
        inFront("com.android.chrome"); asked(copy, null)
        assertTrue("opened in the browser: one word", field("notice") != null); assertNull("and no card", card)
    }

    @Test fun `a scam pops once, and Bandha keeps it away`() {
        begin()
        val scam = "Congratulations! You won Rs 5000 eSewa reward. Claim now: http://esewa-bonus.xyz"
        arrives(scam)
        assertTrue("red card", card != null); assertEquals(Verdict.DANGER, colour)
        compose.onNodeWithText("SCAM!").assertExists(); compose.onNodeWithText("esewa-bonus.xyz").assertExists(); compose.onNodeWithText("Fake eSewa").assertExists()
        val shape = card!!.layoutParams as WindowManager.LayoutParams
        assertTrue("at most 86 percent wide", shape.width <= context.resources.displayMetrics.widthPixels * .86f + 1)
        compose.onNodeWithText("Bandha").performClick(); pass(300)
        assertNull(card); assertEquals(Verdict.CLEAR, colour)
        arrives("$scam hurry"); assertTrue("not again after Bandha", quiet); assertEquals(Verdict.CLEAR, colour)
        arrives("Your khata will be blocked today, verify now: http://khalti-kyc.top"); assertTrue("another scam still pops", card != null)
    }

    @Test fun `an untouched card folds back into the red tab`() {
        begin()
        val scam = "You won! Send your OTP: http://esewa-bonus.xyz"
        arrives(scam); assertTrue(card != null)
        compose.waitUntil(12_000) { pass(200); compose.mainClock.advanceTimeBy(500); card == null }
        pass(300)
        assertEquals("the tab stays red", Verdict.DANGER, colour); assertEquals(View.VISIBLE, tab.visibility)
        repeat(5) { arrives("$scam $it") }
        assertTrue("no second card within half an hour", quiet); assertEquals(Verdict.DANGER, colour)
        tab.performClick(); pass(200)
        compose.onNodeWithText("SCAM!").assertExists()
    }

    @Test fun `one weak sign only colours the tab, two say one word`() {
        begin()
        arrives("Your WhatsApp code: 591-059. Don't share this code with others", from = "WhatsApp")
        assertEquals(Verdict.CAREFUL, colour); assertTrue("one sign", quiet)
        arrives("look at this my-page.xyz", from = "+977 9800000001")
        assertTrue("a stranger and a link", field("notice") != null); assertNull(card)
        (field("notice") as View).performClick(); pass(200)
        compose.onNodeWithText("SAVDHAN").assertExists(); compose.onNodeWithText("Unknown manche").assertExists()
    }

    @Test fun `nothing opens on top of Kavach, except its own test`() {
        begin()
        Quiet.home = true
        arrives("You won! Send your OTP: http://esewa-bonus.xyz")
        assertTrue(quiet); assertEquals(Verdict.DANGER, colour)
        BubbleService.alarm(context, Newest("Send me the OTP", "Kavach test", outcome = Scanner.scan("Send me the OTP"), test = true)); pass(200)
        assertTrue(card != null)
    }

    @Test fun `scrolling past the same scam does not open it again`() {
        begin()
        val scam = "Your eSewa will be blocked today. Verify and send the OTP: esewa-bonus.xyz"
        inFront("com.whatsapp", scam); until("red") { card != null }
        compose.onNodeWithText("Bandha").performClick(); pass(300)
        repeat(4) { inFront("com.whatsapp", "hello $it", scam, "message $it"); Thread.sleep(700); pass(300); assertTrue("round $it", quiet) }
    }

    @Test fun `a warning that was sent away stays away, also while the scam is still on the screen`() {
        begin()
        val scam = "Your eSewa will be blocked today. Verify and send the OTP: esewa-bonus.xyz"
        inFront("com.whatsapp", scam); until("red") { card != null }
        assertEquals(Verdict.DANGER, colour)
        compose.onNodeWithText("Bandha").performClick(); pass(300)
        assertNull(card); assertEquals("The tab let go of it", Verdict.CLEAR, colour)
        repeat(3) { inFront("com.whatsapp", "hello $it", scam); Thread.sleep(700); pass(300); assertEquals("round $it", Verdict.CLEAR, colour); assertNull(card) }
        assertFalse("Sent away is not the same as safe", tab.javaClass.getDeclaredMethod("getFresh").apply { isAccessible = true }.invoke(tab) as Boolean)
        inFront("com.whatsapp", "Congratulations! You won Rs 5000. Send your PIN now: http://khalti-gift.top"); until("A new one still warns") { colour == Verdict.DANGER && card != null }
    }

    @Test fun `a card that somebody touched does not lie there for good`() {
        begin()
        fun finger(action: Int, x: Float, time: Long = 0) = android.view.MotionEvent.obtain(0, time, action, x, 60f, 0)
        BubbleService.alarm(context, Newest("Send me the OTP", "Viber", outcome = Scanner.scan("Send me the OTP"))); until("the card") { card != null }
        card!!.dispatchTouchEvent(finger(android.view.MotionEvent.ACTION_DOWN, 40f)); card!!.dispatchTouchEvent(finger(android.view.MotionEvent.ACTION_CANCEL, 40f))
        card!!.rest(); pass(10_000); assertTrue("Time to read", card != null)
        pass(6_000); assertNull("Then it goes", card)
        BubbleService.alarm(context, Newest("Send me the PIN", "Viber", outcome = Scanner.scan("Send me the PIN"))); until("the card") { card != null }
        card!!.onSwipe(); pass(300)
        assertNull(card); assertEquals("Pushed away is sent away", Verdict.CLEAR, colour)
    }

    private fun shoot(name: String) {
        until("the card") { card != null }
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        val window = card!!
        val wide = (window.layoutParams as WindowManager.LayoutParams).width
        window.measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(4000, View.MeasureSpec.AT_MOST))
        window.layout(0, 0, wide, window.measuredHeight)
        val high = window.measuredHeight / context.resources.displayMetrics.density - 20 // Without the room for its shadow.
        println("CARD $name ${wide / context.resources.displayMetrics.density} x $high dp")
        assertTrue("$name is $high high", high <= 180)
        assertEquals(emptyList<String>(), cut(name))
        save(Bitmap.createBitmap(wide, window.measuredHeight, Bitmap.Config.ARGB_8888).also { Canvas(it).run { drawColor(if ("dark" in name) 0xFF20262E.toInt() else 0xFF9FB4C4.toInt()); window.draw(this) } }, name)
    }

    private fun shots(tag: String, skin: Skin, lang: Lang) {
        begin(skin, lang)
        val name = "$tag-${skin.name.lowercase()}"
        arrives("Congratulations! You won Rs 5000 eSewa reward. Claim now, send your OTP: http://esewa-bonus.xyz"); shoot("pop-red-$name")
        card?.remove(); pass()
        context.getSharedPreferences("quiet", Context.MODE_PRIVATE).edit().clear().commit()
        BubbleService.seen(); pass(500)
        arrives("look at this my-page.xyz", from = "+977 9800000001")
        val pill = field("notice") as View
        pill.measure(0, 0); pill.layout(0, 0, pill.measuredWidth, pill.measuredHeight)
        save(Bitmap.createBitmap(pill.width, pill.height, Bitmap.Config.ARGB_8888).also { pill.draw(Canvas(it)) }, "pop-pill-$name")
        pill.performClick(); shoot("pop-amber-$name"); card?.remove(); BubbleService.seen(); pass(500)
        guardRuns(false); BubbleService.repaint(); pass(500); tab.performClick(); shoot("pop-off-$name")
    }
    @Test fun `light cards`() = shots("normal", Skin.LIGHT, Lang.EN)
    @Test fun `dark cards`() = shots("normal", Skin.DARK, Lang.NE)
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 1.3f)
    @Test fun `light cards on a small phone with large letters`() = shots("small", Skin.LIGHT, Lang.NE)
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 1.3f)
    @Test fun `dark cards on a small phone with large letters`() = shots("small", Skin.DARK, Lang.EN)
}
