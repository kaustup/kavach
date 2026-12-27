package com.example

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.provider.Settings.Secure
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Journal
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Verdict
import com.example.guard.BubbleService
import com.example.guard.Eyes
import com.example.guard.Link
import com.example.guard.Live
import com.example.guard.MessageGuard
import com.example.guard.Printed
import com.example.guard.ScreenGuard
import com.example.guard.ScreenGuardPipeline
import com.example.guard.Trace
import com.example.ui.testPoster
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.time.Duration

private const val SCAM = "Congratulations! You have won Rs 50,000 eSewa reward. Your account will be blocked within 2 hours. Claim now at esewa-reward.xyz/claim and share the OTP sent to your phone to verify."

// The real screen service, from an open chat to the red tab. Only the camera and the word
// reader are stand-ins, because they need a phone.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class LiveGuardTest : AppBase() {
    private lateinit var tabs: BubbleService
    private lateinit var guard: ScreenGuard
    private var printed = emptyList<Printed>()
    private var shots = 0
    private var reads = 0
    private var refuse = 0
    private var tint = 0xFF202020.toInt()
    private val tab get() = BubbleService::class.java.getDeclaredField("bubble").apply { isAccessible = true }.get(tabs) as View
    private fun tabSays(name: String) = tab.javaClass.getDeclaredMethod(name).apply { isAccessible = true }.invoke(tab)
    private val colour get() = tabSays("getVerdict") as Verdict
    private val green get() = tabSays("getFresh") as Boolean && !off && colour == Verdict.CLEAR
    private val off get() = tabSays("getOff") as Boolean
    private fun pass(millis: Long = 20) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    private fun until(what: String, time: Long = 8000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + time
        while (!done()) { pass(); Thread.sleep(20); assertTrue("$what never happened\n${Trace.report(context)}", System.currentTimeMillis() < end) }
    }

    private fun begin() {
        ShadowSettings.setCanDrawOverlays(true)
        SettingsStore.get(context).update { Settings(onboarded = true, bubble = true) }
        context.getSharedPreferences("bubble", Context.MODE_PRIVATE).edit().clear().commit()
        shadowOf(context.getSystemService(android.os.PowerManager::class.java)).turnScreenOn(true)
        tabs = Robolectric.buildService(BubbleService::class.java).create().get()
        Secure.putString(context.contentResolver, "enabled_accessibility_services", ScreenGuard.component(context).flattenToString())
        Secure.putString(context.contentResolver, "enabled_notification_listeners", MessageGuard.component(context).flattenToString())
        MessageGuard.live.value = true
        guard = Robolectric.buildService(ScreenGuard::class.java).create().get()
        guard.eyes = object : Eyes { override suspend fun read(picture: Bitmap): List<Printed> { reads++; return printed } }
        guard.camera = {
            shots++
            if (refuse > 0) { refuse--; null to 3 } else Bitmap.createBitmap(720, 1500, Bitmap.Config.ARGB_8888).apply { eraseColor(tint); Canvas(this).drawBitmap(testPoster(), -100f, 400f, null) } to 0
        }
        AccessibilityService::class.java.getDeclaredMethod("onServiceConnected").let { ScreenGuard::class.java.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(guard) }
    }

    @After fun end() {
        if (::guard.isInitialized) runCatching { guard.onDestroy() }
        if (::tabs.isInitialized) runCatching { tabs.onDestroy() }
    }

    private fun node(app: String, text: String?, at: Rect, change: AccessibilityNodeInfo.() -> Unit = {}) = AccessibilityNodeInfo.obtain().apply {
        packageName = app; this.text = text; isVisibleToUser = true; setBoundsInScreen(at); change()
    }

    private fun screen(app: String, vararg texts: String, picture: Boolean = false, event: Boolean = true, password: Boolean = false) {
        val root = node(app, null, Rect(0, 0, 720, 1500))
        texts.forEachIndexed { i, text -> shadowOf(root).addChild(node(app, text, Rect(40, 100 + i * 120, 680, 200 + i * 120))) }
        if (picture) shadowOf(root).addChild(node(app, null, Rect(0, 300, 720, 1300)))
        if (password) shadowOf(root).addChild(node(app, "", Rect(0, 1300, 720, 1400)) { isPassword = true })
        shadowOf(guard).setRootInActiveWindow(root)
        if (event) guard.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = app })
    }

    private fun lines(vararg words: String) = words.mapIndexed { i, line -> Printed(line, Rect(100, 500 + i * 60, 600, 550 + i * 60)) }
    private val poster = lines("CONGRATULATIONS!", "You won Rs 50,000", "eSewa lucky draw reward", "Claim within 2 hours:", "esewa-reward.xyz/claim", "Send your OTP to verify")

    @Test fun anOpenChatTurnsTheTabRedByItself() {
        begin()
        pass(4000)
        assertFalse("Nothing was read, so nothing is green", green)
        val from = System.currentTimeMillis()
        screen("com.discord", "L 5:26 PM", SCAM)
        until("Red") { colour == Verdict.DANGER }
        val took = System.currentTimeMillis() - from
        println("TOOK text $took ms")
        assertTrue("$took ms", took < 2500)
        tab.performClick()
        waitFor("SCAM!")
    }

    @Test fun aPictureWithoutAnyTextTurnsTheTabRed() {
        begin()
        printed = poster
        val from = System.currentTimeMillis()
        screen("com.whatsapp", picture = true)
        until("Red") { colour == Verdict.DANGER }
        println("TOOK picture ${System.currentTimeMillis() - from} ms without the reading itself")
        assertEquals(com.example.guard.Route.PICTURE, Live.now!!.seen)
        assertTrue(Trace.flow.value.any { it.link == Link.OCR && it.ok })
    }

    @Test fun aRefusedScreenshotIsTriedAgain() {
        begin()
        printed = poster
        refuse = 2
        screen("com.whatsapp", picture = true)
        until("Red") { colour == Verdict.DANGER }
        assertTrue(Trace.flow.value.any { it.link == Link.SHOT && !it.ok && "too soon" in it.detail })
    }

    @Test fun aNewPictureIsFoundEvenWhenTheAppReportsNothing() {
        begin()
        printed = lines("Happy birthday Anmol", "from all of us in Itahari")
        screen("com.whatsapp", picture = true)
        until("Green") { green }
        val before = reads
        Thread.sleep(3000)
        assertEquals("The same picture is not read again", before, reads)
        printed = poster
        tint = 0xFFE0E0E0.toInt()
        until("Red") { colour == Verdict.DANGER }
    }

    @Test fun itStaysRedWhileTheScamIsStillThereUntilItIsClosed() {
        begin()
        screen("com.whatsapp", SCAM)
        until("Red") { colour == Verdict.DANGER }
        tab.performClick()
        waitFor("SCAM!")
        compose.onNodeWithText("Bandha").performClick()
        compose.waitUntil(8000) { pass(); tab.visibility == View.VISIBLE }
        pass(3000)
        assertEquals("Looked at and closed, so it does not stick", Verdict.CLEAR, colour)
        assertEquals("It does not announce the same screen twice", null, BubbleService::class.java.getDeclaredField("caught").apply { isAccessible = true }.get(tabs))
        // A home screen is not one of the apps Kavach is told about.
        shadowOf(guard).setRootInActiveWindow(node("com.android.launcher", null, Rect(0, 0, 720, 1500)))
        until("Forgotten") { colour == Verdict.CLEAR }
        assertFalse(green)
    }

    @Test fun honestScreensAreGreenAndEmptyOnesAreNot() {
        begin()
        screen("com.whatsapp", "hunxa bhana laidinu na", "Are you coming tonight? Bring the charger")
        until("Green") { green }
        screen("com.whatsapp", "Dear customer, your account statement for Mangsir is ready. Open the bank's app or visit your branch. We never ask for your OTP or PIN.")
        until("Read") { Journal.get(context).flow.value.any { it.score == 0 } }
        pass(500)
        assertEquals(Verdict.CLEAR, colour)
        screen("com.whatsapp")
        until("Nothing to say") { !green }
        screen("com.android.chrome", "Login", password = true)
        until("Resting") { ScreenGuard.pausedFor.value }
        assertFalse(green)
        assertEquals(null, Live.onScreen)
    }

    @Test fun aCodeOnTheScreenIsAmberAndItsDigitsAreNowhere() {
        begin()
        screen("com.whatsapp", "Your WhatsApp code: 591-059. Don't share this code with others")
        until("Amber") { colour == Verdict.CAREFUL }
        assertFalse("591" in Live.now!!.text)
        val report = Trace.report(context)
        listOf("591", "Congratulations", "WhatsApp code").forEach { assertFalse(it, it in report) }
    }

    @Test fun offIsSaidAsSoonAsSomethingIsMissing() {
        begin()
        until("On") { !off }
        screen("com.whatsapp", "hunxa bhana laidinu na, bholi bhetaula")
        until("Green") { green }
        // Taken away in the phone's settings: Android stops the service.
        Secure.putString(context.contentResolver, "enabled_accessibility_services", "")
        guard.onDestroy()
        until("OFF") { off }
        assertFalse(green)
        assertEquals("It stays visible", View.VISIBLE, tab.visibility)
        pass(5000)
        tab.performClick()
        compose.waitUntil(8000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Dinu")).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText("Screen padhne").assertExists()
        compose.onNodeWithText("Permission chainchha").assertExists()
        compose.onNodeWithText("Pachi").performClick()
        compose.waitUntil(8000) { pass(); tab.visibility == View.VISIBLE }
        assertTrue("Still off after Pachi", off)
        MessageGuard.live.value = false
        pass()
        assertTrue(off)
    }

    @Test fun offPictures() {
        ShadowSettings.setCanDrawOverlays(true)
        SettingsStore.get(context).update { Settings(onboarded = true, bubble = true) }
        tabs = Robolectric.buildService(BubbleService::class.java).create().get()
        pass(100)
        assertTrue(off)
        val at = tab.layoutParams
        listOf("off" to 100L, "off-tucked" to 5000L).forEach { (name, wait) ->
            pass(wait)
            tab.layout(0, 0, at.width, at.height)
            save(Bitmap.createBitmap(at.width, at.height, Bitmap.Config.ARGB_8888).also { tab.draw(Canvas(it)) }, "tab-$name")
        }
    }

    @Test fun anUploadedPictureGetsTheSameAnswerAsTheLiveScreen() {
        val live = ScreenGuardPipeline().pictures(com.example.guard.Place.GALLERY, com.example.guard.Page(emptyList(), emptyList()), poster, Rect(0, 0, 720, 1500), 50, null).maxOf { it.outcome.score }
        assertEquals(live, com.example.data.Scanner.scan(ScreenGuardPipeline().upload(poster)).score)
        val qr = "00020101021226250007fonepay01109841000000520400005303524540450005802NP5910R SHRESTHA6009KATHMANDU6304DEC5"
        assertEquals(35, com.example.data.Scanner.scan(ScreenGuardPipeline().upload(listOf(Printed(qr, Rect(0, 0, 9, 9), code = true)) + lines("Scan and pay here please"))).score)
    }

}
