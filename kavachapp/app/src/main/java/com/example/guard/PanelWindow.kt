package com.example.guard

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import com.example.MainActivity
import com.example.copiedText
import com.example.data.Check
import com.example.data.KavachDatabase
import com.example.data.SettingsStore
import com.example.data.T
import com.example.data.forHistory
import com.example.data.judge
import com.example.ui.GuardPanel
import com.example.ui.KavachTheme
import com.example.ui.PanelResult
import com.example.ui.PanelState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The panel that slides out of the floating guard, on top of whatever app is open. [caught] is a scam to show at once. */
@SuppressLint("ViewConstructor")
class PanelWindow(private val service: Context, private val left: Boolean, caught: Newest?, onGone: () -> Unit) : OverlayWindow(service, onGone) {
    private val settings = SettingsStore.get(service)
    private val dao = KavachDatabase.get(service).dao()
    private val shown = MutableTransitionState(false)
    private var result by mutableStateOf<PanelResult?>(null)
    private val guards = Guards.now(service)
    private var voice: Voice? = null

    init {
        attach()
        shown.targetState = true
        if (caught != null) show(caught.text, caught.app, save = false)
    }

    @androidx.compose.runtime.Composable
    override fun Body() {
        val now by settings.flow.collectAsState()
        LaunchedEffect(Unit) { snapshotFlow { shown.isIdle && !shown.currentState && !shown.targetState }.first { it }; remove() }
        KavachTheme(now.lang, dark = true) {
            GuardPanel(
                PanelState(guards, now.family.isNotBlank(), result),
                shown, left,
                onClose = ::close, onCheck = ::check,
                onClear = { voice?.stop(); result = null },
                onListen = ::listen,
                onWhy = { result?.let { go(MainActivity.check(service, it.text)) } },
                onFamily = { if (now.family.isBlank()) go(MainActivity.open(service, "protect")) else if (dialFrom(service, now.family)) close() },
                onOpen = { page -> go(MainActivity.open(service, page)) },
            )
        }
    }

    /**
     * Checks what was copied, or the newest message when that arrived later, so nobody has to know how to copy.
     * The panel has the focus while it is open, so Android lets it read the clipboard. If a phone refuses, the app tries.
     */
    private fun check() {
        val copied = copiedText(service)
        val copiedAt = service.getSystemService(ClipboardManager::class.java).primaryClipDescription?.timestamp ?: 0
        val message = MessageGuard.newest(service)
        when {
            message != null && (copied.isBlank() || useMessage(copiedAt, message.time)) -> show(message.text, message.app, save = true)
            copied.isNotBlank() -> show(copied, null, save = true)
            else -> go(MainActivity.checkCopied(service))
        }
    }

    private fun show(text: String, from: String?, save: Boolean) {
        lifecycleScope.launch {
            val outcome = judge(service, text)
            result = PanelResult(text, outcome, from)
            if (save && settings.now.keepHistory) dao.add(Check(text = forHistory(text), verdict = outcome.verdict, source = from.orEmpty()))
        }
    }

    private fun listen() {
        val outcome = result?.outcome ?: return
        val words = listOfNotNull(outcome.headline, outcome.advice.firstOrNull())
        voice?.stop()
        voice = Voice(service, settings.now.lang, T(words.joinToString(". ") { it.en }, words.joinToString("। ") { it.ne }))
    }

    private fun go(intent: Intent) {
        service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        close()
    }

    fun close() {
        shown.targetState = false
    }

    override fun back() = close()

    override fun remove() {
        voice?.stop()
        super.remove()
    }

    companion object {
        /** Something copied in the two minutes before a message came in is still what the person means. */
        fun useMessage(copiedAt: Long, messageAt: Long) = messageAt - copiedAt > 2 * 60_000
    }
}
