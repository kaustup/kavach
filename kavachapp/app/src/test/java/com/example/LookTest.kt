package com.example

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.FamilyStore
import com.example.data.Lang
import com.example.data.Relation
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Skin
import com.example.data.Typed
import com.example.guard.Guards
import com.example.learn.Course
import com.example.learn.LearnStore
import com.example.learn.Learned
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SMALL = "w360dp-h720dp-xhdpi"
private const val LARGE = "w430dp-h932dp-xhdpi"

// Every screen in both themes, on a small phone with large letters and on a large phone. No
// word may be cut.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class LookBase : AppBase() {
    protected fun look(tag: String, skin: Skin, lang: Lang = Lang.EN, scale: Float = 1f, people: Boolean = true) {
        RuntimeEnvironment.setFontScale(scale)
        val wrong = mutableListOf<String>()
        fun shot(name: String) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); picture("look-$tag-$name"); wrong += cut("$tag-$name") }
        LearnStore.today = { 20_000 }
        if (people) FamilyStore.get(context).apply { save("Sita Devi Shrestha", Relation.AAMA, Typed("977", "9841000001")); save("Ram", Relation.DAI, Typed("977", "9801000002")) }
        LearnStore.get(context).update { Learned(stars = Course.lessons.take(8).associate { it.id to 3 }, xp = 163, streak = 4, best = 4, lastDay = 20_000, dayXp = 14) }
        if (people) turnEverythingOn()
        start(Settings(onboarded = true, skin = skin, lang = lang))
        shot("home")
        listOf("check", "learn", "protect", "help", "family", "messages", "phone", "password", "blocked", "report", "quiz", "settings", "account", "plus", "plus/pay/FAMILY", "health", "screen", "test", "learn/options", "pause", "coach", "qr", "panic", "files", "callers", "safe", "safe/on", "safe/apps").forEach { page -> model { it.target = page }; shot(page.replace('/', '-')) }
        listOf("Dear customer, your eSewa account will be blocked today. Verify: http://esewa-kyc.top/login", "https://bit.ly/3xYz", "https://esewa.com.np/login").forEachIndexed { i, text -> model { it.check(text) }; compose.waitUntil(8000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }; shot("result-$i") }
        if (people) { model { it.target = "family/ask" }; shot("family-ask") }
        model { it.begin = "family/add"; it.target = "family" }; shot("family-sheet")
        compose.onAllNodes(hasText(if (lang == Lang.EN) "Number lekhnu" else "नम्बर लेख्ने") and hasClickAction()).onLast().performScrollTo().performClick(); shot("family-form")
        RuntimeEnvironment.setFontScale(1f)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}

@Config(sdk = [36], qualifiers = SMALL) class LookSmallTest : LookBase() {
    @Test fun light() = look("small-light", Skin.LIGHT, scale = 1.3f)
    @Test fun dark() = look("small-dark", Skin.DARK, scale = 1.3f)
}
@Config(sdk = [36], qualifiers = LARGE) class LookLargeTest : LookBase() {
    @Test fun light() = look("large-light", Skin.LIGHT)
    @Test fun dark() = look("large-dark", Skin.DARK)
}
@Config(sdk = [36], qualifiers = SMALL) class LookOtherTest : LookBase() {
    @Test fun nepali() = look("ne-light", Skin.LIGHT, Lang.NE, 1.3f)
    @Test fun emptyDark() = look("empty-dark", Skin.DARK, scale = 1f, people = false)
}

@Config(sdk = [36], qualifiers = LARGE) class ThemeTest : LookBase() {
    private fun shade(): Int { compose.waitForIdle(); compose.mainClock.advanceTimeBy(500); var colour = 0; scenario.onActivity { val view = it.window.decorView; val picture = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888); view.draw(android.graphics.Canvas(picture)); colour = picture.getPixel(6, view.height / 2) }; return colour }
    private fun bright() = android.graphics.Color.luminance(shade()) > .5f

    @Test fun oneTapChangesEverythingAtOnceAndItStays() {
        // Work left over from an earlier test can build the store on that test's storage. This one has to use its own.
        SettingsStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        start(Settings(onboarded = true, skin = Skin.LIGHT))
        assertEquals("The choice goes to this app's storage", "LIGHT", context.getSharedPreferences("kavach", 0).getString("skin", null))
        var same: Any? = null; scenario.onActivity { same = it }
        model { it.target = "protect" }; assertTrue(bright())
        model { it.target = "home" }; compose.waitForIdle()
        compose.onNodeWithContentDescription("Dark theme").performClick()
        model { it.target = "protect" }; assertTrue(!bright())
        assertEquals("DARK", context.getSharedPreferences("kavach", 0).getString("skin", null))
        scenario.onActivity { assertTrue("No restart", it === same); assertEquals(false, androidx.core.view.WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars) }
        scenario.close(); SettingsStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        assertEquals(Skin.DARK, SettingsStore.get(context).now.skin)
        start(SettingsStore.get(context).now); model { it.target = "settings" }; assertTrue(!bright())
        compose.onNodeWithText("Light").performScrollTo().performClick(); assertTrue(bright())
        scenario.onActivity { assertEquals(true, androidx.core.view.WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars) }
        compose.onNodeWithText("Auto").performScrollTo().performClick(); compose.waitForIdle(); assertEquals(Skin.SYSTEM, SettingsStore.get(context).now.skin)
        model { it.target = "learn" }; compose.waitForIdle()
        compose.onNodeWithContentDescription("Dark theme").performClick(); assertTrue(!bright())
    }

    private val on = Guards(messages = true, calls = true, bubble = true, screen = true, pictures = true)
    private val scam = "Your eSewa account will be blocked today. Verify: esewa-kyc.top"
    @Test fun panelLight() { panel("look-panel-light", Lang.EN, on, checked = scam, dark = false); assertEquals(emptyList<String>(), cut("panel")) }
    @Test fun panelDark() { panel("look-panel-dark", Lang.EN, on, checked = scam); assertEquals(emptyList<String>(), cut("panel")) }
    @Test fun panelNobody() { panel("look-panel-nobody", Lang.EN, on, checked = scam, family = false, dark = false); assertEquals(emptyList<String>(), cut("panel")) }
    @Test fun panelOffLight() { panel("look-panel-off", Lang.EN, Guards(), family = false, missing = com.example.guard.Missing.now(context), dark = false); assertEquals(emptyList<String>(), cut("panel")) }
}
