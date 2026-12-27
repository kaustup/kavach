package com.example.guard

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// What Kavach thinks of the message or screen it read last. Null means it has read nothing, and
// nothing may then be shown as safe. A screen is forgotten as soon as it is gone, a message
// after ten minutes.
object Live {
    private const val OLD = 10 * 60_000L
    private val state = MutableStateFlow<Newest?>(null)
    val flow: StateFlow<Newest?> = state.asStateFlow()
    val now get() = state.value?.takeIf { System.currentTimeMillis() - it.time < OLD }
    // The same, but only while it is still on the screen.
    val onScreen get() = now?.takeIf { it.seen == Route.TEXT || it.seen == Route.PICTURE }

    fun show(found: Newest) {
        state.value = found
        BubbleService.repaint()
    }

    // The screen changed, or can no longer be read.
    fun gone() {
        if (state.value?.seen == Route.MESSAGE) return
        state.value = null
        BubbleService.repaint()
    }

    fun clear() {
        state.value = null
        BubbleService.repaint()
    }
}
