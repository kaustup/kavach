package com.example

import android.app.Notification
import android.media.AudioManager
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.core.app.NotificationCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.CallSign
import com.example.data.Lang
import com.example.data.Mark
import com.example.data.PhoneNumber
import com.example.data.Records
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Subject
import com.example.data.Verdict
import com.example.guard.CallTalk
import com.example.guard.CallWatch
import com.example.guard.Cards
import com.example.guard.MessageGuard
import com.example.guard.ScamTriangle
import com.example.guard.Sound
import com.example.guard.pickTongue
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Duration

// Somebody on the phone asks for the code. From the words to the red screen, on a normal call
// and in a chat app.
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp-xhdpi")
class CallTest : AppBase() {
    private val audio by lazy { context.getSystemService(AudioManager::class.java) }
    private fun pass(seconds: Int) = repeat(seconds) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) }
    private fun sees(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun waits(text: String) = compose.waitUntil(8000) { pass(1); sees(text) }

    @Before fun ready() { ShadowSettings.setCanDrawOverlays(true); SettingsStore.get(context).update { Settings(onboarded = true) } }
    @After fun hangUp() { audio.mode = AudioManager.MODE_NORMAL; ScamTriangle.end(); CallWatch.forget(); CallTalk.forget(); Cards.forget() }

    @Test fun `a caller who asks for the code turns everything red, and the number is remembered`() {
        val number = PhoneNumber.parse("9812345678")!!
        audio.mode = AudioManager.MODE_RINGTONE
        ScamTriangle.caller(context, number.display)
        assertTrue(CallWatch.show(context, CallWatch.who(context, "9812345678", 0)))
        pass(2)
        audio.mode = AudioManager.MODE_IN_CALL
        waits("OTP nadinu")
        CallTalk.hear(context, "namaste hajur bank bata bolya")
        pass(2)
        assertFalse(sees("Stop. Hang up."))
        CallTalk.hear(context, "tapaiko phone ma aako OTP bhandinus na")
        waits("Stop. Hang up.")
        assertEquals(Verdict.DANGER, CallTalk.flow.value.verdict)
        pass(3)
        audio.mode = AudioManager.MODE_NORMAL
        pass(5)
        assertEquals("the next call from there is red at once", Mark.SCAM, Records.get(context).mark(Subject.number(number)))
        assertEquals(Verdict.DANGER, CallWatch.who(context, "9812345678", 0).verdict)
    }

    @Test fun `the warning does not wait for the end of the sentence, but a warning about codes is none`() {
        CallTalk.glimpse(context, "hajur ko OTP")
        assertEquals(Verdict.DANGER, CallTalk.flow.value.verdict)
        assertTrue("half a sentence is not written down", CallTalk.flow.value.lines.isEmpty())
        CallTalk.forget()
        CallTalk.glimpse(context, "OTP kasailai nadinuhos hai")
        assertEquals(Verdict.CLEAR, CallTalk.flow.value.verdict)
    }

    @Test fun `what a Hindi or English voice pack makes of it is understood too`() {
        listOf(
            "आपका ओटीपी बताइए", "ओ टी पी भन्नुहोस्", "मेसेज मा आएको नम्बर भन्नुहोस् न", "o.t.p. batao", "please tell me the O T P", "message ma aako number bhannus", "छ अंकको कोड दिनुहोस्",
            "मोबाइल में एनीडेस्क डाउनलोड करो", "apna pin batao", "tell me the 6 digit number", "police bata ho paisa pathaunus natra warrant",
        ).forEach { assertEquals(it, Verdict.DANGER, CallSign.judge(CallSign.heard(it))) }
        listOf("ओटीपी किसी को मत बताना", "khana khayau", "भोलि भेटौँला", "optical shop ma chu", "ek chin parkha").forEach { assertEquals(it, Verdict.CLEAR, CallSign.judge(CallSign.heard(it))) }
    }

    @Test fun `any call can be coached, but nothing pops up for one nobody asked about`() {
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        CallWatch.began(context, AudioManager.MODE_IN_COMMUNICATION)
        pass(3)
        assertFalse(Cards.isOpen(call = true))
        assertTrue("the tab opens the coach", CallWatch.again())
        waits("OTP nadinu")
        Cards.close(call = true)
        audio.mode = AudioManager.MODE_NORMAL
        pass(4)
        assertFalse(CallWatch.again())
        assertFalse("nobody to ask about afterwards", Cards.isOpen(call = true))
    }

    @Test fun `a WhatsApp call from a number without a name brings the card, one from a friend does not`() {
        val guard = Robolectric.buildService(MessageGuard::class.java).create().get()
        fun rings(title: String) {
            val n = NotificationCompat.Builder(context, "x").setSmallIcon(R.drawable.ic_shield).setCategory(Notification.CATEGORY_CALL).setContentTitle(title).setOngoing(true).build()
            guard.onNotificationPosted(android.service.notification.StatusBarNotification("com.whatsapp", "com.whatsapp", 1, null, 10001, 0, 0, n, android.os.Process.myUserHandle(), 1))
        }
        try {
            rings("Sita Didi"); pass(2)
            assertFalse(Cards.isOpen(call = true))
            rings("+977 981-2345678")
            waits("Unknown call")
        } finally { guard.onDestroy() }
    }

    @Test fun `the best voice pack the phone has is used, and a better one is fetched`() {
        assertEquals("hi-IN" to null, pickTongue(Lang.EN, listOf("en-US", "hi-IN"), listOf("en-US", "hi-IN", "de-DE")))
        assertEquals("en-US" to "hi-IN", pickTongue(Lang.EN, listOf("en-US"), listOf("hi-IN")))
        assertEquals("hi-IN" to "ne-NP", pickTongue(Lang.NE, listOf("hi-IN"), listOf("ne-NP")))
        assertEquals(null to "en-IN", pickTongue(Lang.EN, emptyList(), listOf("de-DE", "en-IN")))
        assertNull(pickTongue(Lang.EN, listOf("de-DE"), emptyList()).first)
    }

    @Test fun `on a phone without a recogniser of its own, Google's works, and only after a yes`() {
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val service = android.content.ComponentName("com.google.android.googlequicksearchbox", "Voice")
        shadowOf(context.packageManager).run { addServiceIfNotPresent(service); addIntentFilterForService(service, android.content.IntentFilter(android.speech.RecognitionService.SERVICE_INTERFACE)) }
        org.robolectric.shadows.ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        assertFalse(CallTalk.available(context)); assertTrue(CallTalk.hasGoogle(context))
        CallTalk.start(context); assertEquals("Nobody said yes", com.example.guard.Mic.NONE, CallTalk.flow.value.mic)
        SettingsStore.get(context).update { it.copy(google = true) }
        CallTalk.start(context); pass(4)
        assertTrue("It listens", CallTalk.flow.value.mic == com.example.guard.Mic.LISTENING || CallTalk.flow.value.mic == com.example.guard.Mic.SILENT)
        val ear = CallTalk::class.java.getDeclaredField("ear").apply { isAccessible = true }.get(CallTalk) as com.example.guard.Ear
        ear.onResults(android.os.Bundle().apply { putStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("tapaiko OTP 482913 bhannus")) })
        assertEquals(listOf("tapaiko OTP **** bhannus"), CallTalk.flow.value.lines); assertEquals(Verdict.DANGER, CallTalk.flow.value.verdict)
        pass(1); CallTalk.rest(); assertEquals(com.example.guard.Mic.OFF, CallTalk.flow.value.mic)
    }

    @Test fun `the coach and the question after a call fold away when nobody touches them`() {
        audio.mode = AudioManager.MODE_RINGTONE
        assertTrue(CallWatch.show(context, CallWatch.who(context, "9812345678", 0))); pass(2)
        audio.mode = AudioManager.MODE_IN_CALL; waits("OTP nadinu")
        audio.mode = AudioManager.MODE_NORMAL; waits("How was it?")
        compose.mainClock.advanceTimeBy(31_000); pass(2)
        assertFalse(Cards.isOpen(call = true))
    }

    @Test fun `silence from Android is told apart from a quiet room`() {
        assertEquals(0, Sound.loudest(ByteArray(3200), 3200))
        assertEquals(300, Sound.loudest(byteArrayOf(1, 0, 0x2C, 1, 5, 0), 6))
        assertEquals(300, Sound.loudest(byteArrayOf(0xD4.toByte(), 0xFE.toByte()), 2))
    }
}
