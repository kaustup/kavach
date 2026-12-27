package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Account
import com.example.data.Lang
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Shared
import com.example.data.Skin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// The login comes up by itself the first time, once, and never stands in the way.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h720dp-xhdpi")
class FirstLoginTest : AppBase() {
    private val server = FakeServer()
    private val site = Account.site
    private val now get() = SettingsStore.get(context).now

    @Before fun connect() { Shared.address = server.address; Account.site = server.address; server.answer = { 200 to """{"external":{"google":false}}""" } }
    @After fun disconnect() { server.close(); Account.site = site; Shared.address = ""; RuntimeEnvironment.setFontScale(1f) }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())
    private fun wait(text: String) = compose.waitUntil(8000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `a new phone is asked after the language, and Skip goes on`() {
        start(Settings(), login = true)
        button("Next").performScrollTo().performClick(); compose.waitForIdle()
        button("Use Google").assertIsDisplayed(); button("Skip").assertIsDisplayed(); picture("login-first")
        button("Log in").performScrollTo().assertIsNotEnabled()
        button("Use Google").performScrollTo().performClick(); wait("Google not ready. Use email.")
        button("Skip").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Three helpers").assertExists()
        assertTrue(now.asked); assertFalse(now.onboarded)
    }

    @Test fun `whoever had Kavach before sees it once and can make an account`() {
        server.extra = "Set-Cookie: kavach_session=key; Path=/\r\n"
        start(Settings(onboarded = true), login = true); compose.waitForIdle()
        button("New account").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithContentDescription("Name").performScrollTo().performTextInput("Asha")
        compose.onNodeWithContentDescription("Email").performScrollTo().performTextInput("asha@example.com")
        compose.onNodeWithContentDescription("Password, 10+ letters").performScrollTo().performTextInput("short")
        button("Create account").performScrollTo().assertIsNotEnabled()
        server.answer = { 409 to "{}" }
        compose.onNodeWithContentDescription("Password, 10+ letters").performScrollTo().performTextInput(" but longer now")
        button("Create account").performScrollTo().assertIsEnabled().performClick(); wait("Email has an account. Log in."); picture("login-new")
        server.answer = { 200 to """{"user":{"email":"asha@example.com"},"checks":[{}],"blocked":[]}""" }
        button("Create account").performScrollTo().performClick()
        compose.waitUntil(8000) { now.asked }; compose.waitForIdle()
        wait("Last checks"); assertEquals("asha@example.com", Account.email.value)
        model { it.target = "account" }; wait("Checks: 1, blocked: 0"); picture("login-account")
    }

    @Test fun `without the internet or a server nobody is stopped`() {
        Shared.address = ""
        start(Settings(), login = true)
        button("Next").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Three helpers").assertExists()
    }

    @Test fun `who skipped it once is not asked again`() {
        start(Settings(onboarded = true)); wait("Last checks")
        assertTrue(compose.onAllNodesWithText("Use Google").fetchSemanticsNodes().isEmpty())
    }

    @Test fun `nothing is cut in Nepali with large letters`() {
        RuntimeEnvironment.setFontScale(1.3f)
        val wrong = mutableListOf<String>()
        start(Settings(onboarded = true, lang = Lang.NE, skin = Skin.DARK), login = true); compose.waitForIdle()
        picture("login-ne"); wrong += cut("first")
        button("नयाँ खाता").performScrollTo().performClick(); compose.waitForIdle(); wrong += cut("new"); picture("login-ne-new")
        button("खाता छ").performScrollTo().performClick(); compose.waitForIdle()
        button("लिंक पठाउने").performScrollTo().performClick(); compose.waitForIdle(); wrong += cut("link"); picture("login-ne-link")
        assertEquals(emptyList<String>(), wrong)
    }
}
