package com.example

import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.compose.setContent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Check
import com.example.data.KavachDatabase
import com.example.data.Lang
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Verdict
import com.example.data.Scanner
import com.example.data.Shared
import com.example.data.Subject
import com.example.guard.Guards
import com.example.guard.Moment
import com.example.guard.Newest
import com.example.guard.ScamTriangle
import com.example.ui.PauseScreen
import com.example.ui.GuardPanel
import com.example.ui.KavachTheme
import com.example.ui.PanelResult
import com.example.ui.PanelState
import com.example.guard.BubbleService
import com.example.guard.MessageGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.io.File

private const val PHONE = "w411dp-h891dp-xhdpi"

/** Runs the real app without a phone, clicks through it, and saves a picture of every screen in build/screens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = PHONE)
abstract class AppBase {
    @get:Rule val compose = createEmptyComposeRule()
    protected val context: Context = ApplicationProvider.getApplicationContext()
    protected lateinit var scenario: ActivityScenario<MainActivity>

    @Before fun fresh() {
        listOf(KavachDatabase::class.java, SettingsStore::class.java).forEach { type ->
            type.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
        Shared.address = ""
        Shared::class.java.getDeclaredField("list").apply { isAccessible = true }.set(Shared, null)
        File(context.filesDir, "shared-scams.json").delete()
        SettingsStore.get(context).update { it.copy(lang = Lang.EN) }
        // Robolectric keeps some of the phone's state from one test to the next.
        runBlocking(Dispatchers.IO) { KavachDatabase.get(context).clearAllTables() }
        android.provider.Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "")
        shadowOf(context.getSystemService(RoleManager::class.java)).apply { if (RoleManager.ROLE_CALL_SCREENING in heldRoles()) removeHeldRole(RoleManager.ROLE_CALL_SCREENING) }
    }

    protected fun heldRoles() = context.getSystemService(RoleManager::class.java).let { roles -> listOf(RoleManager.ROLE_CALL_SCREENING).filter(roles::isRoleHeld) }

    protected fun start(settings: Settings = Settings(onboarded = true), intent: Intent = Intent(context, MainActivity::class.java)) {
        SettingsStore.get(context).update { settings }
        scenario = ActivityScenario.launch(intent)
    }

    protected fun model(use: (KavachModel) -> Unit) = scenario.onActivity { use(ViewModelProvider(it)[KavachModel::class.java]) }

    protected fun picture(name: String) {
        compose.waitForIdle()
        scenario.onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            save(bitmap, name)
        }
    }

    protected fun save(bitmap: Bitmap, name: String) =
        File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

    protected fun waitFor(text: String) = compose.waitUntil(8000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    protected fun tap(text: String) = compose.onNodeWithText(text).performClick()

    protected fun panel(name: String, lang: Lang, guards: Guards, left: Boolean = true, checked: String? = null, family: Boolean = true) {
        start(Settings(onboarded = true))
        scenario.onActivity { activity ->
            activity.setContent {
                KavachTheme(lang, dark = true) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2A6FA8), Color(0xFFE8B7C8), Color(0xFF8CC6E8))))) {
                        val state = PanelState(guards, family, checked?.let { PanelResult(it, Scanner.scan(it), "Viber") })
                        GuardPanel(state, remember { MutableTransitionState(false).apply { targetState = true } }, left, {}, {}, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        compose.waitForIdle()
        picture(name)
    }

    protected fun stop(name: String, lang: Lang, moment: Moment) {
        start()
        scenario.onActivity { it.setContent { KavachTheme(lang, dark = false) { PauseScreen(moment, {}, {}, {}, {}) } } }
        picture(name)
    }

    protected fun turnEverythingOn() {
        android.provider.Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", MessageGuard.component(context).flattenToString())
        shadowOf(context.getSystemService(RoleManager::class.java)).apply {
            addAvailableRole(RoleManager.ROLE_CALL_SCREENING)
            addHeldRole(RoleManager.ROLE_CALL_SCREENING)
        }
    }

    protected fun tour(lang: Lang, tag: String) {
        val dao = KavachDatabase.get(context).dao()
        runBlocking {
            listOf(Verdict.CLEAR, Verdict.DANGER, Verdict.CLEAR, Verdict.CAREFUL, Verdict.CLEAR, Verdict.DANGER).forEachIndexed { i, verdict ->
                dao.add(Check(text = listOf("https://esewa.com.np", "Your account will be blocked today: esewa-kyc.top", "+977 9841234567")[i % 3], verdict = verdict, source = if (verdict == Verdict.DANGER) "Viber" else "", time = 1_790_000_000_000 + i))
            }
        }
        start(Settings(onboarded = true, lang = lang))
        compose.waitForIdle()
        picture("$tag-home")
        listOf("check", "protect", "help", "messages", "phone", "password", "blocked", "report", "quiz", "settings").forEach { page ->
            model { it.target = page }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1000)
            picture("$tag-$page")
        }
        listOf("Dear customer, your eSewa account will be blocked today. Verify: http://esewa-kyc.top/login", "https://bit.ly/3xYz", "https://esewa.com.np/login").forEachIndexed { i, text ->
            val message = if (lang == Lang.NE && i == 0) "प्रिय ग्राहक, तपाईंको खाता बन्द हुँदैछ। ओटीपी पठाउनुहोस्: http://esewa-kyc.top/login" else text
            model { it.check(message) }
            compose.waitUntil(8000) { compose.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1500)
            picture("$tag-result-$i")
        }
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = PHONE)
class AppTest : AppBase() {
    @Test fun firstStart() {
        start(Settings())
        picture("welcome-1")
        tap("Next")
        picture("welcome-2")
        tap("Look around first")
        waitFor("Wake your guard")
        picture("home-empty")
        assertTrue(SettingsStore.get(context).now.onboarded)
    }

    @Test fun checkAMessageAndSeeItInTheHistory() {
        start()
        tap("Check")
        compose.onNode(hasSetTextAction()).performTextInput("Send me the OTP now. esewa-kyc.top")
        compose.onNode(hasText("Check it") and hasClickAction()).performClick()
        waitFor("This looks like a scam")
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("History")
        assertEquals(Verdict.DANGER, runBlocking { KavachDatabase.get(context).dao().checks().first() }.single().verdict)
    }

    @Test fun aSecretCodeIsNeverWrittenDown() {
        start()
        model { it.check("Your OTP is 482913. Do not share it with anyone.") }
        waitFor("No warning signs found")
        runBlocking { MessageGuard.caught(context, "You won Rs 5000. Your OTP is 482913, send it to 9841234567 now", "Viber") }
        val kept = runBlocking { KavachDatabase.get(context).dao().checks().first() }.map { it.text }
        assertEquals(2, kept.size)
        assertTrue(kept.toString(), kept.none { "482913" in it } && kept.any { "9841234567" in it })
    }

    @Test fun historyOffKeepsNothing() {
        start(Settings(onboarded = true, keepHistory = false))
        model { it.check("Send me the OTP") }
        waitFor("This looks like a scam")
        assertEquals(0, runBlocking { KavachDatabase.get(context).dao().checks().first() }.size)
    }

    @Test fun sharedAndCopiedTextIsChecked() {
        start(Settings(), Intent(context, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "https://khaltii.com"))
        waitFor("This looks like a scam")
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", "+92 300 1234567"))
        scenario.onActivity { MainActivity::class.java.getDeclaredMethod("onNewIntent", Intent::class.java).apply { isAccessible = true }.invoke(it, MainActivity.checkCopied(it)) }
        waitFor("This is a foreign number")
        picture("result-number")
        compose.onNodeWithText("Block this number").performScrollTo().performClick()
        waitFor("You blocked this number")
    }

    @Test fun aCaughtMessageWarnsAndIsKept() = runBlocking {
        start()
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        MessageGuard.caught(context, "Send me the OTP", "Viber")
        val shown = shadowOf(context.getSystemService(android.app.NotificationManager::class.java)).allNotifications
        assertEquals("Looks like a scam: Viber", shown.single().extras.getCharSequence("android.title").toString())
        assertEquals("Viber", KavachDatabase.get(context).dao().checks().first().single().source)
    }

    @Test fun writeAComplaint() {
        start()
        model { it.target = "report" }
        waitFor("Kind of incident")
        compose.onNodeWithText("Write my complaint").performScrollTo().performClick()
        compose.onNodeWithText("Choose the kind of incident and tell what happened.").assertIsDisplayed()
        compose.onNodeWithText("Money taken by a scam").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Tell it in order").performScrollTo().performTextInput("They called me and I paid.")
        compose.onNodeWithText("Write my complaint").performScrollTo().performClick()
        waitFor("Your complaint")
        compose.onNodeWithText("They called me and I paid.", substring = true).assertExists()
        picture("report-done")
    }

    @Test fun quiz() {
        start()
        model { it.target = "quiz" }
        waitFor("1 / 8")
        picture("quiz-question")
        tap("Scam")
        waitFor("Right!")
        picture("quiz-right")
        repeat(7) {
            compose.onNodeWithText("Next").performScrollTo().performClick()
            compose.onNodeWithText("Real").performScrollTo().performClick()
        }
        compose.onNodeWithText("Next").performScrollTo().performClick()
        waitFor("4 of 8")
        picture("quiz-end")
        assertEquals(4, SettingsStore.get(context).now.bestQuiz)
    }

    private fun bubbleOf(service: BubbleService) = BubbleService::class.java.getDeclaredField("bubble").apply { isAccessible = true }.get(service) as View
    private fun colourOf(bubble: View) = bubble.javaClass.getDeclaredMethod("getVerdict").apply { isAccessible = true }.invoke(bubble) as Verdict
    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()
    private fun bubbleService(): BubbleService {
        ShadowSettings.setCanDrawOverlays(true)
        SettingsStore.get(context).update { it.copy(bubble = true) }
        context.getSharedPreferences("bubble", Context.MODE_PRIVATE).edit().clear().commit()
        return Robolectric.buildService(BubbleService::class.java).create().get()
    }

    @Test fun theBubbleHasThreeColours() {
        val service = bubbleService()
        val view = bubbleOf(service)
        listOf(Verdict.CLEAR, Verdict.CAREFUL, Verdict.DANGER).forEach { verdict ->
            if (verdict != Verdict.CLEAR) BubbleService.alarm(Newest("x", "Viber", verdict = verdict))
            idle()
            assertEquals(verdict, colourOf(view))
            val bitmap = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888)
            view.layout(0, 0, 360, 360)
            view.draw(Canvas(bitmap))
            save(bitmap, "bubble-${verdict.name.lowercase()}")
        }
        BubbleService.alarm(Newest("x", "Viber", verdict = Verdict.CAREFUL))
        idle()
        assertEquals("A scam stays until it is looked at", Verdict.DANGER, colourOf(view))
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(61))
        assertEquals("Also after a minute", Verdict.DANGER, colourOf(view))
        service.onDestroy()
    }

    @Test fun theBubbleRemembersItsPlaceAndStaysAwayFromTheBottom() {
        var service = bubbleService()
        fun place() = bubbleOf(service).layoutParams as android.view.WindowManager.LayoutParams
        fun touch(action: Int, x: Float, y: Float) = android.view.MotionEvent.obtain(0, 0, action, x, y, 0).let { bubbleOf(service).dispatchTouchEvent(it) }
        val height = context.resources.displayMetrics.heightPixels
        fun settle() = shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        touch(android.view.MotionEvent.ACTION_DOWN, 700f, 600f)
        touch(android.view.MotionEvent.ACTION_MOVE, 60f, height * .8f)
        touch(android.view.MotionEvent.ACTION_UP, 60f, height * .8f)
        settle()
        assertEquals("Docks at the left edge", 0, place().x)
        assertTrue("Not over call or pay buttons: ${place().y} of $height", place().y + place().height <= height * .6f)
        val kept = place().x to place().y
        service.onDestroy()
        service = Robolectric.buildService(BubbleService::class.java).create().get()
        assertEquals(kept.first, place().x)
        assertTrue(kotlin.math.abs(kept.second - place().y) <= 1)
        service.onDestroy()
    }

    @Test fun holdingTheBubbleHidesItForAnHour() {
        val service = bubbleService()
        val view = bubbleOf(service)
        view.performLongClick()
        val menu = BubbleService::class.java.getDeclaredField("menu").apply { isAccessible = true }.get(service) as android.widget.LinearLayout
        assertEquals(listOf("Hide for 1 hour", "Open Kavach"), (0 until menu.childCount).map { (menu.getChildAt(it) as android.widget.TextView).text.toString() })
        menu.getChildAt(0).performClick()
        assertEquals(View.GONE, view.visibility)
        BubbleService.alarm(Newest("Send me the OTP", "Viber"))
        idle()
        assertEquals("Hidden means hidden", View.GONE, view.visibility)
        val alarm = shadowOf(context.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms.single()
        assertEquals("Does not wake the phone", android.app.AlarmManager.ELAPSED_REALTIME, alarm.type)
        context.getSharedPreferences("bubble", Context.MODE_PRIVATE).edit().putLong("hiddenUntil", 1).commit()
        alarm.onAlarmListener!!.onAlarm()
        assertEquals(View.VISIBLE, view.visibility)
        service.onDestroy()
    }

    /** The demo, five times in a row, through the same door real messages use. */
    @Test fun theDemoWorksFiveTimes() {
        turnEverythingOn()
        SettingsStore.get(context).update { Settings(onboarded = true) }
        val service = bubbleService()
        val bubble = bubbleOf(service)
        val guard = Robolectric.buildService(MessageGuard::class.java).create().get()
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        val seen = MessageGuard::class.java.getDeclaredField("seen").apply { isAccessible = true }.get(guard) as ArrayDeque<*>
        var clock = 1L
        fun sms(text: String) {
            val at = clock++
            val notification = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setCategory("msg").setContentText(text).setWhen(at).build()
            guard.onNotificationPosted(android.service.notification.StatusBarNotification("com.viber.voip", "com.viber.voip", 1, null, 10_001, 0, 0, notification, android.os.Process.myUserHandle(), at))
        }
        fun shows(text: String) = compose.waitUntil(8000) { idle(); compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        val fake = "Congratulations! You won Rs 5000 eSewa reward. Claim within 10 minutes: http://esewa-reward.top and send your OTP"
        val bank = "Dear customer, your account statement for Mangsir is ready. Open the bank's app or visit your branch. We never ask for your OTP or PIN."
        try {
            repeat(5) { round ->
                // More than half a minute between two runs.
                seen.forEach { it!!.javaClass.getDeclaredField("at").apply { isAccessible = true }.setLong(it, 0) }
                sms(fake)
                compose.waitUntil(8000) { idle(); colourOf(bubble) == Verdict.DANGER }
                assertEquals("Run ${round + 1}: red, and nobody touched it", View.VISIBLE, bubble.visibility)
                bubble.performClick()
                shows("This looks like a scam")
                compose.onNodeWithText("See why").performScrollTo().performClick()
                assertEquals(fake, shadowOf(service).nextStartedActivity.getStringExtra(Intent.EXTRA_TEXT))
                compose.waitUntil(8000) { idle(); bubble.visibility == View.VISIBLE }
                assertEquals(Verdict.CLEAR, colourOf(bubble))

                sms(bank)
                idle()
                bubble.performClick() // Slides out.
                bubble.performClick()
                shows("Is this a scam?")
                compose.onNodeWithText("Is this a scam?").performClick()
                shows("No warning signs found")
                assertEquals(Verdict.CLEAR, colourOf(bubble))
                compose.onNodeWithText("Close").performScrollTo().performClick()
                compose.waitUntil(8000) { idle(); bubble.visibility == View.VISIBLE }

                ScamTriangle.caller(context, "984-1234567")
                audio.mode = android.media.AudioManager.MODE_IN_CALL
                sms("Your OTP is 482913. Do not share it with anyone.")
                shows("Stop. Hang up.")
                compose.mainClock.advanceTimeBy(6000)
                compose.onNodeWithText("Continue anyway").performScrollTo().performClick()
                compose.waitForIdle()
                audio.mode = android.media.AudioManager.MODE_NORMAL
                ScamTriangle.end()
                idle()

                val qr = Scanner.scan("00020101021226280007fonepay0113DEMO-NOT-REAL52040000530352454038505802NP5913SUNITA SHARMA6007ITAHARI63047604")
                assertEquals(35 to "SUNITA SHARMA", qr.score to qr.payment!!.name)
                assertEquals(100 to 0, Scanner.scan(fake).score to Scanner.scan(bank).score)
            }
        } finally {
            audio.mode = android.media.AudioManager.MODE_NORMAL
            ScamTriangle.end()
            guard.onDestroy()
            service.onDestroy()
        }
    }

    @Test fun theBubbleShowsAndTurnsRed() {
        ShadowSettings.setCanDrawOverlays(true)
        SettingsStore.get(context).update { it.copy(bubble = true) }
        val service = Robolectric.buildService(BubbleService::class.java).create().get()
        val view = BubbleService::class.java.getDeclaredField("bubble").apply { isAccessible = true }.get(service) as View
        val bitmap = Bitmap.createBitmap(340, 160, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFFDDDDDD.toInt())
        view.layout(0, 0, 160, 160)
        view.draw(canvas)
        BubbleService.alarm(Newest("Send me the OTP", "Viber"))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        canvas.translate(170f, 0f)
        view.draw(canvas)
        save(bitmap, "bubble")
        view.performClick()
        compose.waitUntil(8000) { compose.onAllNodesWithText("This looks like a scam").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(View.GONE, view.visibility)
        compose.onNodeWithText("Message in Viber").assertExists()
        compose.onNodeWithText("See why").performScrollTo().performClick()
        assertEquals("Send me the OTP", shadowOf(service).nextStartedActivity.getStringExtra(Intent.EXTRA_TEXT))
        compose.waitUntil(8000) { view.visibility == View.VISIBLE }
        view.performClick()
        view.performClick() // The first one slid it out of the edge.
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", "https://khaltii.com"))
        compose.waitForIdle()
        compose.onNodeWithText("Is this a scam?").performClick()
        compose.waitUntil(8000) { compose.onAllNodesWithText("What you copied").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("https://khaltii.com", runBlocking { KavachDatabase.get(context).dao().checks().first() }.single().text)
        service.onDestroy()
    }

    @Test fun theNewestChatMessageIsRead() {
        val sender = Person.Builder().setName("Ram").build()
        val style = NotificationCompat.MessagingStyle(sender).addMessage("Hello", 1, sender).addMessage("Send me the OTP", 2, sender)
        val chat = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setStyle(style).build()
        assertEquals("Send me the OTP", MessageGuard.textOf(chat))
        assertEquals("Plain", MessageGuard.textOf(NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setContentText("Plain").build()))
    }

    @Test fun launcherIcon() {
        val bitmap = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        context.getDrawable(R.mipmap.ic_launcher)!!.apply { setBounds(0, 0, 432, 432) }.draw(Canvas(bitmap))
        save(bitmap, "icon")
    }

    @Test fun payingAPerson() {
        start()
        model { it.check("00020101021226250007fonepay01109841000000520400005303524540450005802NP5910R SHRESTHA6009KATHMANDU6304DEC5") }
        waitFor("Stop before you pay")
        compose.waitForIdle()
        picture("result-payment")
    }

    private fun sharing(lang: Lang, report: String, yes: String, thanks: String, tag: String) = FakeServer().use { server ->
        val reported = Subject("link", "new-offer-nepal.com").code
        server.answer = { if ("kavach_scams" in it.line) 200 to "{\"$reported\":4}" else 200 to "\"ok\"" }
        Shared.address = server.address
        try {
            start(Settings(onboarded = true, lang = lang))
            model { it.target = "protect" }
            compose.waitForIdle()
            compose.onNodeWithText(if (lang == Lang.EN) "Shared warnings" else "साझा चेतावनी").performScrollTo().performClick()
            compose.waitUntil(8000) { compose.waitForIdle(); runBlocking { Shared.reported(context) }.isNotEmpty() }
            compose.waitForIdle()
            picture("$tag-shared-on")
            model { it.target = "settings" }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1000)
            picture("$tag-shared-privacy")
            model { it.check("https://new-offer-nepal.com/win") }
            waitFor(if (lang == Lang.EN) "4 people reported this" else "४ जनाले यो रिपोर्ट गरेका छन्")
            compose.onNodeWithText(report).performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals("Nothing is sent before the person says yes", 0, server.requests.count { "kavach_report" in it.line })
            picture("$tag-shared-ask")
            compose.onNodeWithText(yes).performScrollTo().performClick()
            waitFor(thanks)
            assertEquals(1, server.requests.count { "kavach_report" in it.line })
            picture("$tag-shared-done")
        } finally {
            Shared.address = ""
            scenario.close()
        }
    }

    @Test @Config(sdk = [36], qualifiers = "w411dp-h1450dp-hdpi") fun sharedReports() = sharing(Lang.EN, "Report to other Kavach users", "Yes, report", "You reported this", "en")
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1450dp-hdpi") fun sharedReportsNepali() = sharing(Lang.NE, "अरू कवच प्रयोगकर्तालाई रिपोर्ट", "हो, रिपोर्ट", "तपाईंले रिपोर्ट गर्नुभयो", "ne")

    @Test fun aCodeDuringAStrangersCallCoversTheScreen() {
        ShadowSettings.setCanDrawOverlays(true)
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        try {
            ScamTriangle.code(context)
            assertEquals("A code without a call is nothing", 0, ScamTriangle.moment.score)
            ScamTriangle.caller(context, "984-1234567")
            ScamTriangle.code(context)
            assertEquals("The phone is only ringing", 25, ScamTriangle.moment.score)
            audio.mode = android.media.AudioManager.MODE_IN_CALL
            ScamTriangle.code(context)
            compose.waitUntil(8000) { shadowOf(android.os.Looper.getMainLooper()).idle(); compose.onAllNodesWithText("Stop. Hang up.").fetchSemanticsNodes().isNotEmpty() }
            compose.mainClock.advanceTimeBy(6000)
            compose.onNodeWithText("Continue anyway").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Stop. Hang up.").assertDoesNotExist()
        } finally {
            audio.mode = android.media.AudioManager.MODE_NORMAL
            ScamTriangle.end()
        }
    }

    @Test fun aDeclinedCallDoesNotCountAgainstTheNextOne() {
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        try {
            audio.mode = android.media.AudioManager.MODE_RINGTONE
            ScamTriangle.caller(context, "984-1234567")
            Thread.sleep(1500)
            assertEquals("984-1234567", ScamTriangle.moment.who)
            audio.mode = android.media.AudioManager.MODE_NORMAL
            compose.waitUntil(8000) { ScamTriangle.moment.who == null }
            audio.mode = android.media.AudioManager.MODE_IN_CALL
            ScamTriangle.code(context)
            assertEquals(0, ScamTriangle.moment.score)
            ScamTriangle.caller(context, "984-7654321")
            assertEquals("Already talking to someone else", null, ScamTriangle.moment.who)
        } finally {
            audio.mode = android.media.AudioManager.MODE_NORMAL
            ScamTriangle.end()
        }
    }

    @Test fun onALockedPhoneThereIsANotificationToo() {
        ShadowSettings.setCanDrawOverlays(true)
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val lock = shadowOf(context.getSystemService(android.app.KeyguardManager::class.java))
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        try {
            lock.setKeyguardLocked(true)
            ScamTriangle.caller(context, "984-1234567")
            audio.mode = android.media.AudioManager.MODE_IN_CALL
            ScamTriangle.code(context)
            val notifications = shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
            compose.waitUntil(8000) { shadowOf(android.os.Looper.getMainLooper()).idle(); notifications.allNotifications.isNotEmpty() }
            assertEquals(android.app.Notification.VISIBILITY_PUBLIC, notifications.allNotifications.single().visibility)
        } finally {
            lock.setKeyguardLocked(false)
            audio.mode = android.media.AudioManager.MODE_NORMAL
            ScamTriangle.end()
        }
    }

    @Test fun everyHiddenCodeCounts() {
        turnEverythingOn()
        SettingsStore.get(context).update { Settings(onboarded = true) }
        ShadowSettings.setCanDrawOverlays(false)
        val guard = Robolectric.buildService(MessageGuard::class.java).create().get()
        val hidden = android.content.res.Resources.getSystem().let { it.getString(it.getIdentifier("redacted_notification_message", "string", "android")) }
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        fun arrives(text: String, at: Long) {
            val notification = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setCategory("msg").setContentText(text).setWhen(at).build()
            guard.onNotificationPosted(android.service.notification.StatusBarNotification("com.viber.voip", "com.viber.voip", 1, null, 10_001, 0, 0, notification, android.os.Process.myUserHandle(), at))
        }
        try {
            arrives("Are you home?", 1)
            assertEquals("Are you home?", MessageGuard.newest(context)!!.text)
            repeat(2) { round ->
                ScamTriangle.end()
                ScamTriangle.caller(context, "984-1234567")
                audio.mode = android.media.AudioManager.MODE_IN_CALL
                arrives(hidden, 10L + round)
                assertEquals("Hidden code ${round + 1}", 60, ScamTriangle.moment.score)
                audio.mode = android.media.AudioManager.MODE_NORMAL
            }
            assertEquals("A hidden message is not one to check", "Are you home?", MessageGuard.newest(context)!!.text)
        } finally {
            audio.mode = android.media.AudioManager.MODE_NORMAL
            ScamTriangle.end()
            guard.onDestroy()
        }
    }

    @Test fun theSameScamSentAgainWarnsAgain() {
        turnEverythingOn()
        SettingsStore.get(context).update { Settings(onboarded = true) }
        val guard = Robolectric.buildService(MessageGuard::class.java).create().get()
        val repeat = MessageGuard::class.java.getDeclaredMethod("isRepeat", android.service.notification.StatusBarNotification::class.java, String::class.java, Boolean::class.java).apply { isAccessible = true }
        fun arrives(at: Long): Boolean {
            val notification = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setCategory("msg").setContentText("Send the OTP").setWhen(at).build()
            return repeat.invoke(guard, android.service.notification.StatusBarNotification("com.viber.voip", "com.viber.voip", 1, null, 10_001, 0, 0, notification, android.os.Process.myUserHandle(), at), "Send the OTP", false) as Boolean
        }
        assertEquals(false, arrives(1))
        assertEquals("The app refreshed its notification", true, arrives(1))
        assertEquals("Refreshed with a new time", true, arrives(2))
        // Half a minute later.
        val seen = MessageGuard::class.java.getDeclaredField("seen").apply { isAccessible = true }.get(guard) as ArrayDeque<*>
        seen.forEach { it!!.javaClass.getDeclaredField("at").apply { isAccessible = true }.setLong(it, System.currentTimeMillis() - 31_000) }
        assertEquals("The same words, sent again", false, arrives(3))
        guard.onDestroy()
    }

    @Test fun strictnessIsSetInTheApp() {
        turnEverythingOn()
        start()
        model { it.target = "protect" }
        waitFor("How strict?")
        compose.onNodeWithText("Balanced").performScrollTo().performClick()
        assertTrue(SettingsStore.get(context).now.blockHidden)
    }

    @Test @Config(sdk = [36], qualifiers = "w411dp-h1500dp-hdpi") fun askingFamily() {
        turnEverythingOn()
        start()
        model { it.target = "protect" }
        waitFor("Scam call stop")
        compose.mainClock.advanceTimeBy(1000)
        picture("family-protect")
        model { it.check("Your account will be blocked today: esewa-kyc.top") }
        waitFor("Ask family first")
        compose.onNodeWithText("Ask family first").performScrollTo().performClick()
        waitFor("Wait for their answer")
        picture("family-wait")
        compose.onNodeWithText("Stop").performScrollTo().performClick()
        waitFor("They said stop")
    }

    @Test fun aBuildWithoutAProjectDoesNotMentionSharing() {
        Shared.address = ""
        start()
        model { it.target = "protect" }
        waitFor("Floating guard")
        compose.onNodeWithText("Shared warnings").assertDoesNotExist()
        model { it.check("https://new-offer-nepal.com") }
        waitFor("No warning signs found")
        compose.onNodeWithText("Report to other Kavach users").assertDoesNotExist()
    }

}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = PHONE)
class PictureTest : AppBase() {
    @Test fun panelOff() = panel("panel-off", Lang.EN, Guards(), family = false)
    @Test fun panelOn() = panel("panel-on", Lang.EN, Guards(messages = true, calls = true), left = false)
    @Test fun panelAnswer() = panel("panel-answer", Lang.EN, Guards(messages = true, calls = true), left = false, checked = "Your eSewa account will be blocked today. Verify: esewa-kyc.top")
    @Test fun panelNepali() = panel("panel-ne", Lang.NE, Guards(messages = true, calls = true))
    @Test fun panelAnswerNepali() = panel("panel-answer-ne", Lang.NE, Guards(messages = true, calls = true), checked = "तपाईंको खाता बन्द हुँदैछ। ओटीपी पठाउनुहोस्")
    @Test @Config(sdk = [36], qualifiers = "w891dp-h411dp-land-xhdpi") fun panelLandscape() = panel("panel-land", Lang.EN, Guards(messages = true, calls = true))
    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun panelSmall() = panel("panel-small", Lang.EN, Guards(messages = true))
    @Test fun stopEnglish() = stop("pause-en", Lang.EN, Moment("x", code = true))
    @Test fun stopNepali() = stop("pause-ne", Lang.NE, Moment("x", code = true, wallet = true))
    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun stopSmall() = stop("pause-small", Lang.EN, Moment("x", code = true))
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1750dp-hdpi") fun tourEnglish() = tour(Lang.EN, "en")
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1750dp-hdpi") fun tourNepali() = tour(Lang.NE, "ne")
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1750dp-night-hdpi") fun tourDark() { turnEverythingOn(); tour(Lang.EN, "dark") }
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1750dp-hdpi", fontScale = 1.3f) fun tourSmallPhoneBigText() = tour(Lang.EN, "small")
}
