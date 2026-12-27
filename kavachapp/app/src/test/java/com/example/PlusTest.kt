package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Plan
import com.example.data.Plus
import com.example.data.Tally
import com.example.data.Verdict
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

// Kavach Plus is a demo: it says so, it charges nothing, and nothing that protects anybody
// looks at it.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class PlusTest : AppBase() {
    @Before @After fun none() = Plus.end(context)

    @Test fun `a fake page cannot be paid, the real one leads to a demo receipt`() {
        start(); model { it.target = "plus" }; compose.waitForIdle(); picture("plus")
        compose.onNodeWithText("Safety stays free").assertIsDisplayed()
        compose.onNodeWithText("Try demo payment").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Demo. No real money.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Try fake page").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Fake page!").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Blocked").performScrollTo().assertIsNotEnabled(); picture("plus-fake")
        assertNull(Plus.flow.value)
        compose.onNodeWithText("Try fake page").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Pay Rs 99, demo").performScrollTo().performClick()
        compose.waitUntil(8000) { compose.onAllNodesWithText("Plus demo is ON").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Rs 0").performScrollTo().assertIsDisplayed(); picture("plus-done")
        assertTrue(Regex("DEMO-[0-9A-F]{8}").matches(Plus.flow.value!!.number))
        compose.onNodeWithText("Done").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Share report").performScrollTo().assertIsDisplayed(); picture("plus-on")
        compose.onNodeWithText("End demo").performScrollTo().performClick(); compose.waitForIdle()
        assertNull(Plus.flow.value)
    }

    @Test fun `the scanner itself judges both pages`() {
        assertEquals(Verdict.CLEAR to Verdict.DANGER, Plus.judge(Plus.REAL) to Plus.judge(Plus.FAKE))
    }

    @Test fun `the report holds real counts and no words`() {
        Tally.get(context).reset()
        Tally.get(context).checked("Your eSewa is blocked, send OTP to 9841000001", Verdict.DANGER)
        val report = Plus.report(context)
        assertTrue(report, "Checked: 1" in report && "Scams caught: 1" in report && "demo" in report)
        assertFalse("eSewa" in report || "9841000001" in report)
        Tally.get(context).reset()
    }

    @Test fun `it is kept over a restart`() {
        val receipt = Plus.pay(context, Plan.FAMILY)
        Plus.load(context)
        assertEquals(receipt, Plus.flow.value)
    }

    @Test fun `no protection looks at Plus`() {
        val sources = File("src/main/java/com/example").walk().filter { it.extension == "kt" }.filter { Regex("""\bPlus\.|data\.Plus\b""").containsMatchIn(it.readText()) }.map { it.name }.toSet()
        assertEquals(setOf("PlusScreen.kt"), sources - "Plus.kt")
    }
}
