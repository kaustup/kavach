package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Verdict
import com.example.guard.BubbleService
import com.example.guard.Newest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import java.io.File
import java.time.Duration

private const val SAYS = "Kavach. Shanka lagyo? Check gara."

/** The sheet of paper at the start. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class OpeningTest : AppBase() {
    private val icon get() = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
    private fun animations(scale: Float) { android.animation.ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, scale) }
    private fun lying() = compose.onAllNodesWithContentDescription(SAYS).fetchSemanticsNodes().isNotEmpty()
    private fun shot(): Bitmap {
        lateinit var bitmap: Bitmap
        scenario.onActivity { activity ->
            val view = activity.window.decorView
            bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
        }
        return bitmap
    }

    /** How many milliseconds the sheet lies there. [each] sees every frame. */
    private fun time(each: (Int) -> Unit = {}): Int {
        var frame = 0
        while (lying()) {
            each(frame++)
            compose.mainClock.advanceTimeByFrame()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue("The sheet never goes away", frame < 400)
        }
        return frame * 16
    }

    private fun film(name: String, settings: Settings): Int {
        File("build/frames/$name").apply { deleteRecursively(); mkdirs() }
        compose.mainClock.autoAdvance = false
        start(settings, icon)
        val took = time { if (name == "normal" || it % 4 == 0) save(shot(), "../frames/$name/%03d".format(it)) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        save(shot(), "../frames/$name/end")
        return took
    }

    @Test fun thePaperTurnsAndHomeIsUnderIt() {
        val took = film("normal", Settings(onboarded = true))
        assertTrue("$took ms", took in 800..1200)
        compose.onNodeWithText("Wake your guard").assertIsDisplayed()
    }

    @Test fun theVeryFirstStartShowsWhatIsReallyOn() {
        val took = film("first", Settings())
        assertTrue("$took ms", took in 1300..1900)
        compose.onNodeWithText("Next").assertIsDisplayed()
    }

    @Test fun homeIsTheSameWithAndWithoutThePaper() {
        start(Settings(onboarded = true), icon)
        compose.waitUntil(8000) { !lying() }
        compose.mainClock.advanceTimeBy(5000)
        compose.waitForIdle()
        val after = shot()
        scenario.close()
        start()
        compose.mainClock.advanceTimeBy(5000)
        compose.waitForIdle()
        assertTrue(after.sameAs(shot()))
    }

    @Test fun aTapTakesThePaperAway() {
        compose.mainClock.autoAdvance = false
        start(Settings(onboarded = true), icon)
        compose.mainClock.advanceTimeBy(64)
        assertTrue(lying())
        compose.onNodeWithContentDescription(SAYS).performTouchInput { down(center); up() }
        compose.mainClock.advanceTimeBy(64)
        assertTrue(!lying())
    }

    @Test fun withoutAnimationsItFades() {
        animations(0f)
        try {
            assertTrue(film("fade", Settings(onboarded = true)) < 800)
        } finally {
            animations(1f)
        }
    }

    @Test fun aSharedMessageDoesNotWaitForIt() {
        start(Settings(onboarded = true), Intent(context, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Your OTP is needed"))
        assertTrue(!lying())
    }
}

/** The paper tab at the side of the screen. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class TabTest : AppBase() {
    private lateinit var service: BubbleService
    private val tab get() = field("bubble") as View
    private val at get() = tab.layoutParams as WindowManager.LayoutParams
    private val wide get() = context.resources.displayMetrics.widthPixels
    private val high get() = context.resources.displayMetrics.heightPixels
    private fun field(name: String) = BubbleService::class.java.getDeclaredField(name).apply { isAccessible = true }.get(service)
    private fun pass(millis: Long) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    private fun dp(px: Int) = px / context.resources.displayMetrics.density
    /** How much of the tab is on the screen, in dp. */
    private fun seen() = dp(minOf(at.x + at.width, wide) - maxOf(at.x, 0))
    private fun touch(action: Int, x: Float, y: Float) = MotionEvent.obtain(0, 0, action, x, y, 0).let { tab.dispatchTouchEvent(it) }
    private fun tap() { touch(MotionEvent.ACTION_DOWN, at.x + 20f, at.y + 40f); touch(MotionEvent.ACTION_UP, at.x + 20f, at.y + 40f) }

    private fun begin() {
        ShadowSettings.setCanDrawOverlays(true)
        SettingsStore.get(context).update { Settings(onboarded = true, bubble = true) }
        context.getSharedPreferences("bubble", Context.MODE_PRIVATE).edit().clear().commit()
        service = Robolectric.buildService(BubbleService::class.java).create().get()
    }

    @Test fun itTucksItselfAwayAndComesOutWhenTapped() {
        begin()
        assertEquals(70f, seen(), 1f)
        pass(3500)
        assertEquals("Only a strip is left", 36f, seen(), 1f)
        tap(); pass(400)
        assertEquals("The first tap slides it out", 70f, seen(), 1f)
        assertEquals(null, field("panel"))
        pass(3500)
        assertEquals("And back again by itself", 36f, seen(), 1f)
        tap(); pass(400); tap()
        assertTrue("The second tap opens the panel", field("panel") != null)
        service.onDestroy()
    }

    @Test fun nothingMovesWhileItRests() {
        begin()
        pass(4000)
        val rest = at.x to at.y
        val next = shadowOf(android.os.Looper.getMainLooper()).nextScheduledTaskTime
        assertTrue("Nothing is planned: $next", next == Duration.ZERO)
        pass(60_000)
        assertEquals(rest, at.x to at.y)
        service.onDestroy()
    }

    @Test fun aScamSlidesItOutAndItStaysOut() {
        begin()
        pass(4000)
        BubbleService.alarm(Newest("Send me the OTP", "Viber")); pass(400)
        assertEquals(70f, seen(), 1f)
        pass(10 * 60_000)
        assertEquals("Still out after ten minutes", 70f, seen(), 1f)
        tap()
        assertTrue("One tap opens it", field("panel") != null)
        service.onDestroy()
    }

    @Test fun carefulComesOutForAMomentOnly() {
        begin()
        pass(4000)
        BubbleService.alarm(Newest("x", "Viber", verdict = Verdict.CAREFUL)); pass(400)
        assertEquals(70f, seen(), 1f)
        pass(3500)
        assertEquals(36f, seen(), 1f)
        service.onDestroy()
    }

    @Test fun aScamDuringADragStaysOutAfterwards() {
        begin()
        touch(MotionEvent.ACTION_DOWN, 790f, 600f)
        touch(MotionEvent.ACTION_MOVE, 500f, 700f)
        BubbleService.alarm(Newest("Send me the OTP", "Viber")); pass(400)
        touch(MotionEvent.ACTION_MOVE, 90f, 700f)
        touch(MotionEvent.ACTION_UP, 90f, 700f); pass(5000)
        assertEquals(0, at.x)
        assertEquals(70f, seen(), 1f)
        service.onDestroy()
    }

    /** Films the real tab for the proof video. Each frame is the tab and where it is on the screen. */
    @Test fun film() {
        val folder = File("build/frames/tab").apply { deleteRecursively(); mkdirs() }
        val log = StringBuilder()
        var frame = 0
        var finger: Pair<Int, Int>? = null
        fun shoot(step: String) {
            tab.layout(0, 0, at.width, at.height)
            val bitmap = Bitmap.createBitmap(at.width, at.height, Bitmap.Config.ARGB_8888)
            tab.draw(Canvas(bitmap))
            save(bitmap, "../frames/tab/%03d".format(frame))
            log.append("$frame,${at.x},${at.y},${finger?.first ?: -1},${finger?.second ?: -1},$step\n")
            frame++
        }
        fun roll(millis: Int, step: String) = repeat(millis / 33) { pass(33); shoot(step) }
        begin()
        roll(700, "It sits at the edge like a paper tab")
        pass(2100)
        roll(1500, "After 3 seconds it tucks itself in")
        tap(); roll(700, "Tap: it slides out")
        var x = at.x + 60; var y = at.y + 70
        touch(MotionEvent.ACTION_DOWN, x.toFloat(), y.toFloat())
        val fromX = x; val fromY = y
        for (i in 1..24) {
            val p = i / 24f; val s = p * p * (3 - 2 * p)
            x = (fromX - (wide * .62f) * s).toInt(); y = (fromY + high * .22f * s).toInt(); finger = x to y
            touch(MotionEvent.ACTION_MOVE, x.toFloat(), y.toFloat()); pass(33); shoot("Drag it to the other side")
        }
        touch(MotionEvent.ACTION_UP, x.toFloat(), y.toFloat()); finger = null
        roll(900, "Let go: it slides to the nearest edge")
        assertEquals(0, at.x)
        pass(2000)
        roll(1300, "Tucked away on the left")
        BubbleService.alarm(Newest("Congratulations! You won Rs 5000 eSewa reward. Claim within 10 minutes: http://esewa-reward.example and send your OTP", "Messages"))
        roll(1800, "Scam message: red, X, one vibration, stays out")
        File(folder, "log.csv").writeText(log.toString())
        tap()
        compose.waitUntil(8000) { compose.onAllNodesWithText("This looks like a scam").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1500); compose.waitForIdle()
        val panel = field("panel") as View
        panel.measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(high, View.MeasureSpec.EXACTLY))
        val bitmap = Bitmap.createBitmap(maxOf(panel.width, 1), maxOf(panel.height, 1), Bitmap.Config.ARGB_8888)
        panel.draw(Canvas(bitmap))
        save(bitmap, "../frames/tab/panel")
        service.onDestroy()
    }
}
