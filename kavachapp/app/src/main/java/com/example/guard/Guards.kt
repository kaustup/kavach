package com.example.guard

import android.content.Context
import android.provider.Settings
import com.example.data.SettingsStore

/** What is switched on right now, as the phone reports it. */
data class Guards(val messages: Boolean = false, val calls: Boolean = false, val callsAvailable: Boolean = true, val bubble: Boolean = false) {
    val on get() = listOf(messages, calls).count { it }
    val all get() = messages && (calls || !callsAvailable)

    companion object {
        fun now(context: Context): Guards {
            val settings = SettingsStore.get(context).now
            return Guards(
                messages = settings.messageGuard && MessageGuard.hasAccess(context),
                calls = CallBlocking.isOn(context),
                callsAvailable = CallBlocking.isAvailable(context),
                bubble = settings.bubble && Settings.canDrawOverlays(context),
            )
        }
    }
}
