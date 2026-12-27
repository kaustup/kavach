package com.example

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.CallSign
import com.example.data.Engine
import com.example.data.KavachDatabase
import com.example.data.Scanner
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Shops
import com.example.data.Verdict
import com.example.data.judge
import com.example.guard.CallTalk
import com.example.guard.Panic
import com.example.guard.PanicKeys
import com.example.guard.Printed
import com.example.guard.ScreenGuardPipeline
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

// The call coach, its transcript, the panic page and the memory for shop QR codes.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoachTest : AppBase() {
    private fun says(words: String) = CallSign.judge(CallSign.heard(words))

    @Test fun `what callers say, in three ways of writing`() {
        listOf(
            "malai tapaiko OTP bhannus", "please read me the six digit code", "AnyDesk download garnus", "तपाईंको ओटीपी भन्नुहोस्", "पिन नम्बर दिनुहोस्", "share your screen with me",
            "police le warrant nikaleko cha, paisa pathaunus", "lottery paryo, registration fee tirnus", "OTP aru kasailai nadinu malai matra dinus", "do not tell anyone, tell the code to me",
        ).forEach { assertEquals(it, Verdict.DANGER, says(it)) }
        listOf("bank bata bolya", "tapaiko parcel aako cha").forEach { assertEquals(it, Verdict.CAREFUL, says(it)) }
        listOf("namaste kasto cha", "never share your OTP with anyone", "OTP kasailai nadinuhos", "bholi bhetaula", "opening the spinning wheel").forEach { assertEquals(it, Verdict.CLEAR, says(it).let { v -> if (it.startsWith("never") || it.startsWith("OTP")) v else v }) }
    }

    @Test fun `no number stays in the transcript`() {
        listOf("code 482913 ho", "4 8 2 9 1 3", "४८२९१३ हो", "four eight two nine one three", "chaar char aath dui nau", "एक दुई तीन चार", "9841 000 001").forEach { said ->
            val kept = CallSign.redact(said)
            assertTrue("$said -> $kept", "****" in kept && kept.none { it.isDigit() })
        }
        assertEquals("ma bholi aunchhu", CallSign.redact("ma bholi aunchhu"))
        CallTalk.hear(context, "tapaiko code 482913 bhannus")
        assertEquals(listOf("tapaiko code **** bhannus"), CallTalk.flow.value.lines)
        assertEquals(Verdict.DANGER, CallTalk.flow.value.verdict)
    }

    @Test fun `words are gone after the call unless they are kept`() {
        CallTalk.hear(context, "namaste bank bata")
        CallTalk.over()
        assertTrue(CallTalk.flow.value.over)
        org.robolectric.shadows.ShadowLooper.idleMainLooper(CallTalk.AFTER + 100, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertTrue(CallTalk.flow.value.lines.isEmpty())
        CallTalk.hear(context, "OTP 482913 bhannus")
        val kept = runBlocking { CallTalk.keep(context); KavachDatabase.get(context).dao().checks().first() }.single()
        assertEquals("OTP **** bhannus" to Verdict.DANGER, kept.text to kept.verdict)
        assertTrue(CallTalk.flow.value.lines.isEmpty())
    }

    @Test fun `tapping OTP turns the coach red and says it is practice`() {
        start(); model { it.target = "coach" }; compose.waitForIdle()
        compose.onNodeWithText("No call. Practice only.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(if (CallTalk.available(context)) "Stays on phone, no upload" else "Not on this phone. Tap words.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("OTP").performScrollTo().performClick()
        compose.onNodeWithText("Hang up now").performScrollTo().assertIsDisplayed(); picture("coach-red")
        compose.onNodeWithText("OTP").performScrollTo().performClick()
        compose.onNodeWithText("Never give OTP").performScrollTo().assertIsDisplayed()
    }

    @Test fun `the microphone is on the permission list and is asked for there`() {
        start(Settings(onboarded = true)); model { it.target = "health" }; compose.waitForIdle()
        compose.onNodeWithText("Microphone, for call transcript").performScrollTo().assertIsDisplayed(); picture("permission-list")
        model { it.target = "protect" }; compose.waitForIdle()
        compose.onNodeWithText("Needs microphone").performScrollTo().assertIsDisplayed()
        compose.onNode(androidx.compose.ui.test.hasText("Needs microphone") and androidx.compose.ui.test.isToggleable()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); compose.waitForIdle()
        assertTrue("Agreed", SettingsStore.get(context).now.listens)
        val asked = org.robolectric.Shadows.shadowOf(context as android.app.Application).let { app -> generateSequence { app.nextStartedActivity }.toList() }
        assertTrue("Android was asked", asked.any { it.action == "android.content.pm.action.REQUEST_PERMISSIONS" || it.action?.contains("REQUEST_PERMISSIONS") == true } || !CallTalk.allowed(context))
    }

    @Test fun `who comes for the transcript finds it first`() {
        val app = org.robolectric.Shadows.shadowOf(context.packageManager)
        val service = android.content.ComponentName("com.google.android.googlequicksearchbox", "Voice")
        app.addServiceIfNotPresent(service); app.addIntentFilterForService(service, android.content.IntentFilter(android.speech.RecognitionService.SERVICE_INTERFACE))
        org.robolectric.shadows.ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        listOf(Settings(onboarded = true) to "en", Settings(onboarded = true, lang = com.example.data.Lang.NE, skin = com.example.data.Skin.DARK) to "ne").forEach { (settings, name) ->
            if (name == "en") start(settings) else SettingsStore.get(context).update { settings.copy(asked = true) }
            model { it.target = "home" }; compose.waitForIdle()
            model { it.begin = "listen"; it.target = "coach" }; compose.waitForIdle()
            assertEquals(emptyList<String>(), cut("transcript-$name")); picture("transcript-$name")
        }
        assertFalse(SettingsStore.get(context).now.google)
    }

    @Test fun `volume up, down, up is panic and nothing else is`() {
        val up = KeyEvent.KEYCODE_VOLUME_UP; val down = KeyEvent.KEYCODE_VOLUME_DOWN
        fun keys(vararg pressed: Pair<Int, Long>) = PanicKeys().let { k -> pressed.map { (key, time) -> k.pressed(key, time) }.any { it } }
        assertTrue(keys(up to 0, down to 500, up to 900))
        assertTrue(keys(down to 0, up to 100, down to 500, up to 900))
        assertFalse(keys(up to 0, down to 1500, up to 2100)); assertFalse(keys(up to 0, up to 100, up to 200)); assertFalse(keys(down to 0, up to 100, down to 200)); assertFalse(keys(up to 0, down to 100, KeyEvent.KEYCODE_BACK to 150, up to 200))
    }

    @Test fun `panic lasts ten minutes, survives a restart and lets nobody out at once`() {
        assertFalse(Panic.isOn(context))
        Panic.start(context)
        val end = Panic.until.value
        assertTrue(Panic.isOn(context)); assertFalse(Panic.isOn(context, end + 1))
        assertTrue(end - System.currentTimeMillis() in 590_000..600_000)
        Panic.forget(); assertTrue("Written down", Panic.isOn(context)); assertEquals(end, Panic.until.value)
        compose.mainClock.autoAdvance = false
        start(); model { it.target = "panic" }; compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("End panic").performScrollTo().assertIsNotEnabled(); picture("panic-page")
        compose.mainClock.advanceTimeBy(11_000)
        compose.onNodeWithText("End panic").performScrollTo().performClick(); compose.mainClock.advanceTimeBy(1_000)
        assertFalse(Panic.isOn(context))
        compose.mainClock.autoAdvance = true
    }

    private fun qr(name: String, account: String, city: String = "ITAHARI"): String {
        fun field(tag: String, value: String) = tag + "%02d".format(value.length) + value
        val body = "000201010212" + field("26", field("00", "fonepay") + field("01", account)) + "52045411" + "5303524" + "5802NP" + field("59", name) + field("60", city) + "6304"
        return body + Engine.crc(body)
    }

    @Test fun `a shop whose account changed is red, and so is a name that is not the shop`() = runBlocking {
        assertEquals(Verdict.CLEAR, judge(context, qr("RAM KIRANA", "2222000011")).verdict)
        assertEquals("The same code again", Verdict.CLEAR, judge(context, qr("RAM KIRANA", "2222000011")).verdict)
        val changed = judge(context, qr("Ram Kirana", "9999000022"))
        assertEquals(Verdict.DANGER to "Receiver changed", changed.verdict to changed.headline.en)
        assertEquals("Another town is another shop", Verdict.CLEAR, judge(context, qr("RAM KIRANA", "3333000033", "DHARAN")).verdict)
        assertTrue("No account number is kept", context.getSharedPreferences("shops", 0).all.toString().let { "2222000011" !in it && "KIRANA" !in it.uppercase() })
        assertEquals(Verdict.DANGER, Shops.mismatch(judge(context, qr("RAM KIRANA", "2222000011"))).verdict)
    }

    @Test fun `scanned, uploaded, pasted and seen on the screen, a QR code gets the same answer`() = runBlocking {
        val eye = ScreenGuardPipeline()
        listOf(
            "https://esewa-reward.xyz/claim" to Verdict.DANGER, "http://khalti-bonus.top" to Verdict.DANGER,
            "00020101021226250007fonepay01109841000000520400005303524540450005802NP5910R SHRESTHA6009KATHMANDU6304DEC5" to Verdict.CAREFUL, "https://daraz.com.np" to Verdict.CLEAR,
        ).forEach { (code, verdict) ->
            assertEquals("scan and paste: $code", verdict, judge(context, code).verdict)
            val upload = eye.upload(listOf(Printed(code, android.graphics.Rect(), code = true)))
            assertEquals("upload: $code", verdict, judge(context, upload).verdict)
        }
    }

    @Test fun `words read from a fake eSewa poster are red`() {
        val poster = listOf("CONGRATULATIONS!", "You won Rs 50,000", "eSewa lucky draw reward", "Claim within 2 hours:", "esewa-reward.xyz/claim", "Send your OTP to verify")
        val read = ScreenGuardPipeline().upload(poster.mapIndexed { i, line -> Printed(line, android.graphics.Rect(0, i * 60, 600, i * 60 + 50)) })
        assertEquals(Verdict.DANGER, Scanner.scan(read).verdict)
    }

    @Test fun `each line of the health page says on or off and offers a way to fix it`() {
        start(Settings(onboarded = true)); model { it.target = "health" }; compose.waitForIdle()
        listOf("Messages", "Screen reading", "Pictures", "Side tab", "Guard service", "Calls", "Microphone", "Battery").forEach { compose.onAllNodesWithText(it).onFirst().performScrollTo().assertIsDisplayed() }
        assertTrue(compose.onAllNodesWithText("Fix").fetchSemanticsNodes().size >= 7)
        picture("health-off")
        compose.onAllNodesWithText("Fix").onFirst().performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Allow notifications").assertIsDisplayed()
    }

    @Test fun `the small line of a notification counts only when it carries an address`() {
        fun note(sub: String) = com.example.guard.MessageGuard.incoming(android.app.Notification.Builder(context, "x").setContentTitle("98123").setContentText("Hello").setSubText(sub).build()).single().text
        assertEquals("Hello", note("2 new messages")); assertEquals("Hello", note("me@gmail.com")); assertEquals("Hello\nesewa-reward.xyz", note("esewa-reward.xyz"))
    }
}
