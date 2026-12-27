package com.example.guard

import android.content.Context
import android.provider.Settings
import com.example.data.SettingsStore
import com.example.data.T

// What is switched on right now, as the phone reports it.
data class Guards(val messages: Boolean = false, val calls: Boolean = false, val callsAvailable: Boolean = true, val bubble: Boolean = false, val screen: Boolean = false, val pictures: Boolean = false, val waking: Boolean = false, val files: Boolean = false) {
    val on get() = listOf(messages, calls).count { it }
    val all get() = messages && (calls || !callsAvailable)

    companion object {
        fun now(context: Context): Guards {
            val settings = SettingsStore.get(context).now
            val standing = Access.now(context, Right.SCREEN)
            val screen = standing == Standing.ON
            return Guards(
                messages = settings.messageGuard && MessageGuard.hasAccess(context),
                calls = CallBlocking.isOn(context),
                callsAvailable = CallBlocking.isAvailable(context),
                bubble = settings.bubble && Settings.canDrawOverlays(context),
                screen = screen,
                pictures = screen && ScreenGuard.canSeePictures,
                waking = standing == Standing.WAKING,
                files = settings.files && FileGuard.hasAccess(context),
            )
        }
    }
}

// What the guard cannot do without, and the page of Kavach that explains it.
enum class Need(val right: Right, val title: T, val page: String) {
    SCREEN(Right.SCREEN, T("Screen padhne", "स्क्रिन पढ्ने"), "screen"),
    MESSAGES(Right.MESSAGES, T("Notification padhne", "सूचना पढ्ने"), "messages"),
    // Only when the person has switched Download Guard on.
    FILES(Right.FILES, T("File check", "फाइल जाँच"), "files"),
    // Only when the person wants Safe Mode and it is not running, for example after a restart.
    SAFE(Right.SAFE, T("Safe Mode", "Safe Mode"), "safe/on"),
}

// A need that is not met right now, and how so.
class Missing(val need: Need, val standing: Standing, val loss: Loss? = null, val known: Boolean = false) {
    companion object {
        // Empty when the guard is allowed to work and Android runs it, or is just about to.
        // Android needs a moment to connect the guards after every start, and asking for a
        // permission then that was given long ago would be wrong.
        fun now(context: Context): List<Missing> = Need.entries.filter { it != Need.FILES && it != Need.SAFE || it == Need.FILES && SettingsStore.get(context).now.files || it == Need.SAFE && SettingsStore.get(context).now.safe }.mapNotNull { need ->
            val standing = Access.now(context, need.right)
            if (standing == Standing.ON || standing == Standing.WAKING) null
            else Missing(need, standing, Access.loss(context, need.right).takeIf { standing == Standing.OFF }, Access.hadIt(context, need.right))
        }

        // Allowed, but not connected yet.
        fun waking(context: Context) = Need.entries.any { Access.now(context, it.right) == Standing.WAKING }
    }
}
