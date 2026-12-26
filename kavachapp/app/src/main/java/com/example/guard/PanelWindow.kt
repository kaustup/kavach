package com.example.guard

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import com.example.MainActivity
import com.example.copiedText
import com.example.data.Check
import com.example.data.KavachDatabase
import com.example.data.Mode
import com.example.data.Outcome
import com.example.data.Scanner
import com.example.data.SettingsStore
import com.example.data.judge
import com.example.ui.GuardPanel
import com.example.ui.KavachTheme
import com.example.ui.PanelState
import com.example.ui.PanelSwitch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The panel that slides out of the floating guard, on top of whatever app is open. [caught] is a scam to show at once. */
@SuppressLint("ViewConstructor")
class PanelWindow(private val service: Context, private val left: Boolean, caught: String?, onGone: () -> Unit) : OverlayWindow(service, onGone) {
    private val settings = SettingsStore.get(service)
    private val dao = KavachDatabase.get(service).dao()
    private val shown = MutableTransitionState(false)
    private var result by mutableStateOf<Pair<String, Outcome>?>(null)
    private var guards by mutableStateOf(Guards.now(service))

    init {
        attach()
        shown.targetState = true
        if (caught != null) show(caught, save = false)
    }

    @androidx.compose.runtime.Composable
    override fun Body() {
        val now by settings.flow.collectAsState()
        val checks by remember { dao.checks() }.collectAsState(emptyList())
        var findings by remember { mutableStateOf<List<Finding>?>(null) }
        LaunchedEffect(Unit) { findings = PhoneCheck.run(service) }
        LaunchedEffect(Unit) { snapshotFlow { shown.isIdle && !shown.currentState && !shown.targetState }.first { it }; remove() }
        KavachTheme(now.lang, dark = true) {
            GuardPanel(
                PanelState(guards, now, findings?.let { list -> list.count { it.ok } to list.size }, checks.size, checks.count { it.verdict == com.example.data.Verdict.DANGER }, result),
                shown, left,
                onClose = ::close, onCheck = ::checkCopied, onClear = { result = null },
                onOpen = { page -> go(MainActivity.open(service, page)) },
                onWhy = { result?.let { go(MainActivity.check(service, it.first)) } },
                onMode = { mode: Mode -> settings.update(mode::put) },
                onSwitch = ::toggle,
            )
        }
    }

    private fun toggle(which: PanelSwitch) {
        when (which) {
            PanelSwitch.MESSAGES -> if (MessageGuard.hasAccess(service)) settings.update { it.copy(messageGuard = !it.messageGuard) } else return go(MainActivity.open(service, "messages"))
            // Android only lets the app itself ask for this one, or its own settings take it back.
            PanelSwitch.CALLS -> return go(MainActivity.open(service, "protect"))
            PanelSwitch.HIDDEN -> if (guards.calls) settings.update { it.copy(blockHidden = !it.blockHidden) } else return go(MainActivity.open(service, "protect"))
            PanelSwitch.FOREIGN -> if (guards.calls) settings.update { it.copy(silenceForeign = !it.silenceForeign) } else return go(MainActivity.open(service, "protect"))
        }
        guards = Guards.now(service)
    }

    /** The panel has the focus while it is open, so Android lets it read the clipboard. If a phone refuses, the app tries. */
    private fun checkCopied() {
        val copied = copiedText(service)
        if (copied.isBlank()) go(MainActivity.checkCopied(service)) else show(copied, save = true)
    }

    private fun show(text: String, save: Boolean) {
        lifecycleScope.launch {
            val outcome = judge(service, text)
            result = text to outcome
            if (save && settings.now.keepHistory) dao.add(Check(text = text.trim().take(Scanner.MAX_LENGTH), verdict = outcome.verdict))
        }
    }

    private fun go(intent: Intent) {
        service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        close()
    }

    fun close() {
        shown.targetState = false
    }

    override fun back() = close()
}
