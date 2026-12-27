package com.example.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// After the phone restarts, or Kavach is updated, the guards come back without anybody opening
// the app.
class Awake : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        runCatching { BubbleService.sync(context) }
        runCatching { SafeMode.awake(context) }
        MessageGuard.rebind(context)
        Access.knock(context)
    }
}
