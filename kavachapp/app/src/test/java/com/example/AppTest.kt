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
import com.example.data.Mode
import com.example.data.Scanner
import com.example.data.Shared
import com.example.data.Subject
import com.example.guard.Guards
import com.example.guard.Moment
import com.example.guard.ScamTriangle
import com.example.ui.PauseScreen
import com.example.ui.GuardPanel
import com.example.ui.KavachTheme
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
class AppTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before fun fresh() {
        listOf(KavachDatabase::class.java, SettingsStore::class.java).forEach { type ->
            type.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
        Shared.address = ""
        Shared::class.java.getDeclaredField("list").apply { isAccessible = true }.set(Shared, null)
        File(context.filesDir, "shared-scams.json").delete()
        // Robolectric keeps some of the phone's state from one test to the next.
        runBlocking(Dispatchers.IO) { KavachDatabase.get(context).clearAllTables() }
        android.provider.Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "")
        shadowOf(context.getSystemService(RoleManager::class.java)).apply { if (RoleManager.ROLE_CALL_SCREENING in heldRoles()) removeHeldRole(RoleManager.ROLE_CALL_SCREENING) }
    }

    private fun heldRoles() = context.getSystemService(RoleManager::class.java).let { roles -> listOf(RoleManager.ROLE_CALL_SCREENING).filter(roles::isRoleHeld) }

    private fun start(settings: Settings = Settings(onboarded = true), intent: Intent = Intent(context, MainActivity::class.java)) {
        SettingsStore.get(context).update { settings }
        scenario = ActivityScenario.launch(intent)
    }

    private fun model(use: (KavachModel) -> Unit) = scenario.onActivity { use(ViewModelProvider(it)[KavachModel::class.java]) }

    private fun picture(name: String) {
        compose.waitForIdle()
        scenario.onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            save(bitmap, name)
        }
    }

    private fun save(bitmap: Bitmap, name: String) =
        File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun waitFor(text: String) = compose.waitUntil(8000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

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
        BubbleService.alarm("Send me the OTP")
        shadowOf(android.os.Looper.getMainLooper()).idle()
        canvas.translate(170f, 0f)
        view.draw(canvas)
        save(bitmap, "bubble")
        view.performClick()
        compose.waitUntil(8000) { compose.onAllNodesWithText("This looks like a scam").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(View.GONE, view.visibility)
        compose.onNodeWithText("Balanced").performClick()
        assertTrue(SettingsStore.get(context).now.blockHidden)
        compose.onNodeWithText("See why").performClick()
        assertEquals("Send me the OTP", shadowOf(service).nextStartedActivity.getStringExtra(Intent.EXTRA_TEXT))
        compose.waitUntil(8000) { view.visibility == View.VISIBLE }
        view.performClick()
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", "https://khaltii.com"))
        compose.waitForIdle()
        compose.onNodeWithText("Check what I copied").performClick()
        compose.waitUntil(8000) { compose.onAllNodesWithText("Pretends to be Khalti").fetchSemanticsNodes().isNotEmpty() }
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

    private fun panel(name: String, lang: Lang, settings: Settings, guards: Guards, left: Boolean = true, checked: String? = null) {
        start(Settings(onboarded = true))
        scenario.onActivity { activity ->
            activity.setContent {
                KavachTheme(lang, dark = true) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2A6FA8), Color(0xFFE8B7C8), Color(0xFF8CC6E8))))) {
                        val state = PanelState(guards, settings, 5 to 7, 13, 2, checked?.let { it to Scanner.scan(it) })
                        GuardPanel(state, remember { MutableTransitionState(false).apply { targetState = true } }, left, {}, {}, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        compose.waitForIdle()
        picture(name)
    }

    @Test fun panelOff() = panel("panel-off", Lang.EN, Settings(), Guards())
    @Test fun panelOn() = panel("panel-on", Lang.EN, Mode.STRICT.put(Settings()), Guards(messages = true, calls = true), left = false, checked = "Your eSewa account will be blocked today. Verify: esewa-kyc.top")
    @Test fun panelNepali() = panel("panel-ne", Lang.NE, Mode.BALANCED.put(Settings()), Guards(messages = true))
    @Test @Config(sdk = [36], qualifiers = "w891dp-h411dp-land-xhdpi") fun panelLandscape() = panel("panel-land", Lang.EN, Mode.BALANCED.put(Settings()), Guards(messages = true, calls = true))
    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun panelSmall() = panel("panel-small", Lang.EN, Settings(), Guards(messages = true))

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

    private fun stop(name: String, lang: Lang, moment: Moment) {
        start()
        scenario.onActivity { it.setContent { KavachTheme(lang, dark = false) { PauseScreen(moment, {}, {}, {}) } } }
        picture(name)
    }

    @Test fun stopEnglish() = stop("pause-en", Lang.EN, Moment("x", code = true))
    @Test fun stopNepali() = stop("pause-ne", Lang.NE, Moment("x", code = true, wallet = true))
    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun stopSmall() = stop("pause-small", Lang.EN, Moment("x", code = true))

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

    private fun turnEverythingOn() {
        android.provider.Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", MessageGuard.component(context).flattenToString())
        shadowOf(context.getSystemService(RoleManager::class.java)).apply {
            addAvailableRole(RoleManager.ROLE_CALL_SCREENING)
            addHeldRole(RoleManager.ROLE_CALL_SCREENING)
        }
    }

    private fun tour(lang: Lang, tag: String) {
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

    @Test @Config(sdk = [36], qualifiers = "w411dp-h1750dp-hdpi") fun tourEnglish() = tour(Lang.EN, "en")
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1750dp-hdpi") fun tourNepali() = tour(Lang.NE, "ne")
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1750dp-night-hdpi") fun tourDark() { turnEverythingOn(); tour(Lang.EN, "dark") }
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1750dp-hdpi", fontScale = 1.3f) fun tourSmallPhoneBigText() = tour(Lang.EN, "small")
}
