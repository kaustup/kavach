package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AdList
import com.example.data.Lang
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Skin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// The ad card on the Safe Mode page.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h720dp-xhdpi")
class AdPageTest : AppBase() {
    private fun open(settings: Settings) { start(settings); model { it.target = "safe" }; compose.waitForIdle() }

    @Test fun `the switch really switches`() {
        open(Settings(onboarded = true, skin = Skin.LIGHT))
        val switch = compose.onNode(hasText("Block ads") and isToggleable())
        switch.performScrollTo().assertIsOn()
        compose.onNodeWithText("Full list, 1 MB").performScrollTo().assertIsDisplayed(); picture("ads-light")
        switch.performScrollTo().performClick(); compose.waitForIdle(); switch.assertIsOff()
        assertFalse(SettingsStore.get(context).now.ads)
        compose.onNodeWithText("Ad servers").assertDoesNotExist()
    }

    @Test fun `nothing is cut in Nepali with large letters`() {
        RuntimeEnvironment.setFontScale(1.3f)
        open(Settings(onboarded = true, skin = Skin.DARK, lang = Lang.NE))
        repeat(3) { AdList.stopped(context, "ad$it.example") }
        compose.onNodeWithText("पूरा सूची, १ MB").performScrollTo(); picture("ads-ne-dark")
        assertEquals(emptyList<String>(), cut("ads-ne"))
        RuntimeEnvironment.setFontScale(1f)
    }
}
