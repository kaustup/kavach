package com.example

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.provider.Settings.Secure
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.guard.Access
import com.example.guard.Loss
import com.example.guard.MessageGuard
import com.example.guard.Missing
import com.example.guard.Right
import com.example.guard.ScreenGuard
import com.example.guard.Standing
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivityManager
import org.robolectric.shadows.ShadowSettings
import java.time.Duration

// Permission given once stays given: what Kavach says after a restart, an update, a kill and a
// real loss.
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class AccessTest : AppBase() {
    private fun allow(on: Boolean) {
        Secure.putString(context.contentResolver, "enabled_accessibility_services", if (on) ScreenGuard.component(context).flattenToString() else "")
        Secure.putString(context.contentResolver, "enabled_notification_listeners", if (on) MessageGuard.component(context).flattenToString() else "")
    }
    @Suppress("UNCHECKED_CAST")
    private fun runs(on: Boolean) {
        (ScreenGuard::class.java.getDeclaredField("state").apply { isAccessible = true }.get(null) as MutableStateFlow<Boolean>).value = on
        MessageGuard.live.value = on
    }
    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
    private fun screen() = Access.now(context, Right.SCREEN)
    // Android starts Kavach again: nothing in memory is left, and the services are not
    // connected yet.
    private fun restart(exit: Int? = null, text: String? = null) {
        Access.forget(); runs(false)
        exit?.let {
            shadowOf(context.getSystemService(ActivityManager::class.java)).addApplicationExitInfo(
                ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder().setReason(it).setDescription(text).setTimestamp(System.currentTimeMillis()).build())
        }
        Access.begin(context)
    }
    private fun given() { SettingsStore.get(context).update { Settings(onboarded = true) }; allow(true); runs(true); Access.begin(context) }

    @Test fun givenOnceIsNotAskedForAgainAfterARestart() {
        given()
        assertEquals(Standing.ON, screen())
        repeat(3) {
            restart(ApplicationExitInfo.REASON_LOW_MEMORY)
            assertEquals(Standing.WAKING, screen())
            assertTrue("It must not ask while Android is still connecting", Missing.now(context).isEmpty())
            assertTrue(Missing.waking(context))
            pass(5)
            assertTrue(Missing.now(context).isEmpty())
            runs(true)
            assertEquals(Standing.ON, screen())
        }
        assertTrue(Access.diary(context).any { it.what == "KAVACH" && "LOW_MEMORY" in it.why })
    }

    @Test fun neverConnectedIsSaidAfterAWhile() {
        given(); restart()
        assertTrue(Missing.now(context).isEmpty())
        pass(25)
        assertEquals(listOf(Standing.STOPPED, Standing.STOPPED), Missing.now(context).map { it.standing })
        assertTrue(Access.diary(context).any { it.now == "STOPPED" && "20 seconds" in it.why })
        runs(true)
        assertTrue("It comes back by itself", Missing.now(context).isEmpty())
    }

    @Test fun revokedAndGivenIsSeenAtOnce() {
        given()
        allow(false); context.contentResolver.notifyChange(Secure.getUriFor("enabled_accessibility_services"), null); pass(0)
        assertEquals(Standing.OFF, Access.flow.value[Right.SCREEN])
        assertEquals(Loss.REMOVED, Access.loss(context, Right.SCREEN))
        assertTrue(Missing.now(context).all { it.known })
        allow(true); context.contentResolver.notifyChange(Secure.getUriFor("enabled_accessibility_services"), null); pass(0)
        assertEquals(Standing.ON, Access.flow.value[Right.SCREEN])
        assertNull(Access.loss(context, Right.SCREEN))
    }

    @Test fun aForceStopIsNamedAsTheCause() {
        given()
        allow(false)
        restart(ApplicationExitInfo.REASON_USER_REQUESTED, "stop by cleaner")
        assertEquals(Loss.STOP, Access.loss(context, Right.SCREEN))
        val change = Access.diary(context).first { it.what == "SCREEN" && it.now == "OFF" }
        assertTrue(change.why, "force-stopped" in change.why)
        assertTrue(Access.diary(context).any { "stop by cleaner" in it.why })
    }

    @Test fun anUpdateIsNamedAsTheCause() {
        given()
        allow(false)
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).lastUpdateTime = 77
        restart()
        assertEquals(listOf(Loss.UPDATE, Loss.UPDATE), Missing.now(context).map { it.loss })
        // An update that takes nothing away asks for nothing.
        allow(true); runs(true); Access.check(context, "Test")
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).lastUpdateTime = 78
        restart()
        assertTrue(Missing.now(context).isEmpty())
    }

    @Test fun laterKeepsQuietButStaysOff() {
        given(); allow(false); Access.check(context, "Test")
        assertTrue(Access.mayRemind(context))
        Access.later(context)
        assertFalse(Access.mayRemind(context))
        assertEquals("Still off", 2, Missing.now(context).size)
        allow(true); Access.check(context, "Test")
        assertTrue("The next loss is announced again", Access.mayRemind(context))
    }

    @Test fun pausedByThePersonIsNotAMissingPermission() {
        given()
        SettingsStore.get(context).update { it.copy(screenPaused = true) }
        assertEquals(listOf(Standing.PAUSED), Missing.now(context).map { it.standing })
    }

    @Test fun nothingOpensTheSettingsByItself() {
        given(); allow(false)
        start()
        compose.waitForIdle(); pass(60)
        val opened = generateSequence { shadowOf(context as android.app.Application).nextStartedActivity }.mapNotNull(Intent::getAction).filter { "settings" in it }.toList()
        assertEquals(emptyList<String>(), opened)
    }

    @Test fun anOldServiceThatEndsLateDoesNotSwitchOffTheNewOne() {
        given()
        fun service() = org.robolectric.Robolectric.buildService(ScreenGuard::class.java).create().get().also { ScreenGuard::class.java.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(it) }
        val old = service(); val new = service()
        old.onDestroy()
        assertTrue(ScreenGuard.live.value)
        new.onUnbind(null)
        assertFalse(ScreenGuard.live.value)
        new.onDestroy()
        assertTrue(Access.diary(context).any { it.now == "SERVICE" && "still allowed" in it.why })
    }

    @Test fun theDiaryIsInTheReportAndHoldsNoPrivateWords() {
        given()
        val report = com.example.guard.Trace.report(context)
        assertTrue(report, "Permissions: SCREEN=ON, MESSAGES=ON" in report && "not used by Kavach" in report)
        assertTrue(Access.diary(context).size <= 80)
    }

    @Test @Config(sdk = [36], qualifiers = "w411dp-h2900dp-hdpi") fun theLiveCheckTellsWhy() {
        given(); allow(false)
        restart(ApplicationExitInfo.REASON_USER_REQUESTED, "stop by cleaner")
        start(); model { it.target = "health" }
        waitFor("What changed")
        compose.onNodeWithText("Permissions").performScrollTo()
        assertTrue(compose.onAllNodesWithText("Lost after force stop", substring = true).fetchSemanticsNodes().isNotEmpty())
        picture("access-log")
    }

    @Test fun theHintToKeepRunningComesOnce() {
        given(); runs(true)
        start(); model { it.target = "screen" }
        waitFor("Keep it on")
        picture("access-keep")
        compose.onNodeWithText("Done").performScrollTo()
        Access.done(context, "keep")
        model { it.target = "home" }; compose.waitForIdle(); model { it.target = "screen" }; compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithText("Keep it on").fetchSemanticsNodes().size)
    }
}
