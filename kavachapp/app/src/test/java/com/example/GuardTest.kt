package com.example

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Journal
import com.example.data.Lang
import com.example.data.Scanner
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Tally
import com.example.data.Verdict
import com.example.data.judge
import com.example.guard.BubbleService
import com.example.guard.Guards
import com.example.guard.Health
import com.example.guard.Known
import com.example.guard.MessageGuard
import com.example.guard.Page
import com.example.guard.Piece
import com.example.guard.Place
import com.example.guard.Printed
import com.example.guard.ScreenGuardPipeline
import com.example.guard.Senders
import kotlinx.coroutines.runBlocking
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

private const val DISCORD = "Congratulations! You have won Rs 50,000 eSewa reward. Your account will be blocked within 2 hours. Claim now at esewa-reward.xyz/claim and share the OTP sent to your phone to verify."
private const val BANK = "Dear customer, your account statement for Mangsir is ready. Open the bank's app or visit your branch. We never ask for your OTP or PIN."
private const val CODE = "Your WhatsApp code: 591-059\n\nYou can also tap on this link to verify your phone: v.whatsapp.com/591059\n\nDon't share this code with others"

// Messages that nobody asked Kavach to check, from the notification to the red tab.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class RawMessageTest : AppBase() {
    private lateinit var service: BubbleService
    private lateinit var guard: MessageGuard
    private var id = 0
    private fun field(name: String) = BubbleService::class.java.getDeclaredField(name).apply { isAccessible = true }.get(service)
    private val tab get() = field("bubble") as View
    private val colour get() = tab.javaClass.getDeclaredMethod("getVerdict").apply { isAccessible = true }.invoke(tab) as Verdict
    private val fresh get() = tab.javaClass.getDeclaredMethod("getFresh").apply { isAccessible = true }.invoke(tab) as Boolean
    private fun pass(millis: Long) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    private val entries get() = Journal.get(context).flow.value

    private fun begin(tabRuns: Boolean = true) {
        turnEverythingOn()
        ShadowSettings.setCanDrawOverlays(true)
        SettingsStore.get(context).update { Settings(onboarded = true, bubble = true) }
        context.getSharedPreferences("bubble", Context.MODE_PRIVATE).edit().clear().commit()
        if (tabRuns) service = Robolectric.buildService(BubbleService::class.java).create().get()
        guard = Robolectric.buildService(MessageGuard::class.java).create().get()
        if (tabRuns) pass(4000)
    }

    private fun arrives(app: String, from: String, text: String, time: Long = System.currentTimeMillis()) {
        val me = Person.Builder().setName("me").build()
        val style = NotificationCompat.MessagingStyle(me).addMessage(text, time, Person.Builder().setName(from).build())
        val n = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setCategory(Notification.CATEGORY_MESSAGE).setContentTitle(from).setStyle(style).build()
        val before = entries.size
        guard.onNotificationPosted(android.service.notification.StatusBarNotification(app, app, ++id, null, 10001, 0, 0, n, android.os.Process.myUserHandle(), time))
        compose.waitUntil(8000) { entries.size > before }
        compose.waitUntil(8000) { pass(20); (entries[0].verdict == Verdict.CLEAR) == (colour == Verdict.CLEAR) }
    }

    private fun end() {}
    @org.junit.After fun stopAll() {
        if (::guard.isInitialized) runCatching { guard.onDestroy() }
        if (::service.isInitialized) runCatching { service.onDestroy() }
    }
    private fun view(name: String, view: View, width: Int = View.MeasureSpec.UNSPECIFIED) {
        view.measure(width, View.MeasureSpec.UNSPECIFIED); view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        save(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }, name)
    }

    @Test fun aStrangersScamTurnsTheTabRedAndNobodyTouchedAnything() {
        begin()
        assertFalse("Not green before anything was checked", fresh)
        arrives("com.google.android.apps.messaging", "+977 9812345678", DISCORD)
        assertEquals(Verdict.DANGER, colour)
        assertEquals(100, entries[0].score)
        assertEquals("UNKNOWN", entries[0].sender)
        waitFor("SCAM!")
        assertTrue("It speaks", field("voice") != null)
        compose.onNodeWithText("esewa-reward.xyz").assertExists()
        compose.onNodeWithText("Details").performClick(); pass(300)
        assertEquals("Looked at, so it rests", Verdict.CLEAR, colour)
        end()
    }

    @Test fun aCodeIsAmberAndItsDigitsAreGone() {
        begin()
        arrives("com.whatsapp", "WhatsApp", CODE)
        assertEquals(Verdict.CAREFUL, colour)
        assertEquals("A code is one sign, so only the colour changes", null, field("notice"))
        assertFalse("591" in MessageGuard.newest(context)!!.text)
        tab.performClick()
        waitFor("OTP nadinu")
        compose.onAllNodesWithText("591", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        end()
    }

    @Test fun ordinaryMessagesNeverTurnRed() {
        begin()
        listOf("com.whatsapp" to "Ram", "com.discord" to "new friend", "com.google.android.apps.messaging" to "NIC_ASIA").forEach { (app, from) ->
            listOf("hunxa bhana laidinu na", "Are you coming tonight? Bring the charger", BANK, "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "chhito aau, khana ready").forEach {
                arrives(app, from, "$it ${id + 1}")
                assertEquals("$from: $it", Verdict.CLEAR, colour)
            }
        }
        assertTrue("Green, because it really checked", fresh)
        Thread.sleep(300); pass(300) // The last message is still being written down on another thread.
        pass(61_000)
        assertFalse("And only for a minute", fresh)
        end()
    }

    @Test fun aTabThatAndroidStoppedComesBackRed() {
        begin(tabRuns = false)
        val n = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setContentTitle("+977 9812345678").setContentText(DISCORD).build()
        guard.onNotificationPosted(android.service.notification.StatusBarNotification("com.whatsapp", "com.whatsapp", 1, null, 10001, 0, 0, n, android.os.Process.myUserHandle(), 1))
        val app = shadowOf(context as android.app.Application)
        compose.waitUntil(8000) { app.peekNextStartedService()?.component?.className == BubbleService::class.java.name || app.nextStartedService?.component?.className == BubbleService::class.java.name }
        service = Robolectric.buildService(BubbleService::class.java).create().get()
        assertEquals(Verdict.DANGER, colour)
        end()
    }

    @Test fun severalMessagesInOneNotificationAreAllRead() {
        val now = System.currentTimeMillis()
        val me = Person.Builder().setName("me").build()
        val other = Person.Builder().setName("+977 9812345678").build()
        val style = NotificationCompat.MessagingStyle(me).addMessage("old", now - 3_600_000, other).addMessage(DISCORD, now - 2000, other).addMessage("my answer", now - 1000, null as Person?).addMessage("hello?", now, other)
        val n = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setStyle(style).build()
        assertEquals(listOf(DISCORD, "hello?"), MessageGuard.incoming(n).map { it.text })
        assertEquals("+977 9812345678", MessageGuard.incoming(n)[0].sender)
        val inbox = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setContentTitle("Ram").setStyle(NotificationCompat.InboxStyle().addLine("one").addLine("two")).build()
        assertEquals(listOf("one", "two"), MessageGuard.incoming(inbox).map { it.text })
    }

    @Test fun whoIsAStranger() {
        fun known(app: String, name: String) = Senders.of(context, app, name).known
        val sms = "com.google.android.apps.messaging"
        assertEquals(Known.UNKNOWN, known(sms, "+977 9812345678"))
        assertEquals(Known.UNKNOWN, known("com.whatsapp", "~Lucky Draw"))
        assertEquals(Known.SAVED, known("com.whatsapp", "Ama"))
        assertEquals(Known.SERVICE, known(sms, "NIC_ASIA"))
        assertEquals(Known.UNKNOWN, known("com.discord", "eSewa Support"))
        Senders.remember(context, "com.discord", "L", Verdict.CLEAR)
        assertEquals("Not on the first day", Known.UNKNOWN, known("com.discord", "L"))
        context.getSharedPreferences("senders", Context.MODE_PRIVATE).run { edit().putLong(all.keys.single(), System.currentTimeMillis() - 2 * 86_400_000L).commit() }
        assertEquals(Known.USUAL, known("com.discord", "L"))
        Senders.remember(context, "com.discord", "L", Verdict.DANGER)
        assertEquals("A scam makes a stranger again", Known.UNKNOWN, known("com.discord", "L"))
    }

    @Test fun aStrangerOnlyCountsTogetherWithBait() {
        val signs = Senders.of(context, "com.discord", "eSewa Support").signs
        fun score(text: String) = Scanner.weigh(Scanner.scan(text), text, signs).score
        assertEquals(0, score("hello, how are you"))
        assertEquals(0, score(BANK))
        assertTrue(score("Send me some money") >= 70)
        assertTrue(score("look at my-page.com") in 35..69)
        assertEquals(35, Scanner.weigh(Scanner.scan("00020101021226250007fonepay01109841000000520400005303524540450005802NP5910R SHRESTHA6009KATHMANDU6304DEC5"), "", signs).score)
    }

    @Test fun aCodeCheckedByHandIsAmberToo() = runBlocking { assertEquals(Verdict.CAREFUL, judge(context, CODE).verdict) }

    @Test fun nothingReadableIsKept() {
        begin()
        arrives("com.whatsapp", "WhatsApp", CODE)
        arrives("com.whatsapp", "+977 9812345678", DISCORD)
        listOf("journal", "tally", "senders").forEach { file ->
            // The time something arrived is kept, and a clock has a 591 in it now and then.
            val now = System.currentTimeMillis()
            val kept = Regex("\\b\\d{13}\\b").replace(context.getSharedPreferences(file, Context.MODE_PRIVATE).all.toString()) { if (it.value.toLong() in now - 600_000..now) "" else it.value }
            listOf("591", "esewa", "9812345678", "Congratulations").forEach { assertFalse("$file keeps $it", it in kept) }
        }
        assertEquals(2 to 1, Tally.get(context).now.run { checked to caught })
        end()
    }
}

// What is read from a screen.
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ScreenTest {
    private val reader = ScreenGuardPipeline()
    private val whole = Rect(0, 0, 1000, 2000)
    private fun printed(top: Int, vararg lines: String) = lines.mapIndexed { i, line -> Printed(line, Rect(100, top + i * 50, 900, top + 40 + i * 50)) }
    private fun worst(place: Place, page: Page, lines: List<Printed>, tab: Rect? = null) = reader.pictures(place, page, lines, whole, 60, tab).maxByOrNull { it.outcome.score }
    private val poster = arrayOf("CONGRATULATIONS!", "You won Rs 50,000", "eSewa lucky draw reward", "Claim within 2 hours:", "esewa-reward.xyz/claim", "Send your OTP to verify")

    @Test fun theMessageFromTheOpenChat() {
        val page = Page(listOf(Piece("L 5:26 PM", Rect()), Piece(DISCORD, Rect(0, 900, 1000, 1200)), Piece("Message @x", Rect())), emptyList())
        val found = reader.texts(Place.CHAT, page).maxByOrNull { it.outcome.score }!!
        assertEquals(100, found.outcome.score)
        assertTrue(found.marks.toString(), "esewa-reward.xyz/claim" in found.marks)
    }

    @Test fun aFakeRewardPicture() {
        listOf(Place.CHAT, Place.GALLERY, Place.PAGE).forEach { place ->
            val found = worst(place, Page(emptyList(), listOf(Rect(50, 200, 950, 900))), printed(300, *poster))!!
            assertEquals("$place ${found.outcome.score}", Verdict.DANGER, found.outcome.verdict)
        }
    }

    @Test fun honestPictures() {
        assertEquals(0, worst(Place.GALLERY, Page(emptyList(), emptyList()), printed(300, "Dear customer,", "your account statement for Mangsir", "is ready. Open the bank's app or", "visit your branch.", "We never ask for your OTP or PIN."))!!.outcome.score)
        assertEquals(null, worst(Place.GALLERY, Page(emptyList(), emptyList()), printed(300, "IMG 2041")))
        assertEquals(Verdict.CLEAR, worst(Place.GALLERY, Page(emptyList(), emptyList()), printed(300, "Happy birthday Anmol", "from all of us"))!!.outcome.verdict)
    }

    @Test fun aCodeInAPictureIsAmberWithoutItsDigits() {
        val found = worst(Place.CHAT, Page(emptyList(), listOf(Rect(50, 200, 950, 900))), printed(300, "Your WhatsApp code:", "591-059", "Don't share this code with others"))!!
        assertEquals(Verdict.CAREFUL, found.outcome.verdict)
        assertFalse(found.text, "591" in found.text)
    }

    @Test fun kavachDoesNotReadItself() {
        assertEquals(null, worst(Place.CHAT, Page(emptyList(), emptyList()), printed(300, *poster), Rect(0, 250, 1000, 700)))
    }

    @Test fun twoHarmlessMessagesDoNotAddUp() {
        val page = Page(listOf(Piece("My phone is urgent, call me immediately", Rect()), Piece("Did you see who won the match and the prize?", Rect()), Piece("the parcel is stuck at customs again", Rect())), emptyList())
        assertFalse(reader.texts(Place.CHAT, page).any { it.outcome.verdict == Verdict.DANGER })
    }

    @Test fun aWebPageWithAFakeIpo() {
        val page = Page(listOf(Piece("Your IPO allotment is confirmed.", Rect()), Piece("Verify now to receive shares", Rect())), emptyList(), "meroshare-allotment.xyz")
        assertTrue(reader.texts(Place.PAGE, page).maxOf { it.outcome.score } >= 70)
        val real = Page(listOf(Piece("Login to receive your cashback reward and enter your PIN", Rect())), emptyList(), "esewa.com.np/login")
        assertTrue(reader.texts(Place.PAGE, real).isEmpty())
    }

    @Test fun theShieldIsOnlyFullWhenEverythingIsOn() {
        val all = Guards(messages = true, calls = true, bubble = true, screen = true, pictures = true)
        assertEquals(100, Health.shield(all, true, true).percent)
        assertEquals("Nothing checked yet", 95, Health.shield(all, true, false).percent)
        assertEquals(75, Health.shield(all.copy(messages = false), true, true).percent)
        assertEquals(60, Health.shield(all.copy(screen = false, pictures = false), true, true).percent)
        assertEquals(95, Health.shield(all, false, true).percent)
        assertEquals(0, Health.shield(Guards(), false, false).percent)
    }
}
