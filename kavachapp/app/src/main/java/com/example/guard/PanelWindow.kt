package com.example.guard

import android.annotation.SuppressLint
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
import com.example.data.FamilyStore
import com.example.data.KavachDatabase
import com.example.data.Scanner
import com.example.data.SettingsStore
import com.example.data.T
import com.example.data.Tally
import com.example.data.Verdict
import com.example.data.forHistory
import com.example.data.judge
import com.example.ui.GuardPanel
import com.example.ui.KavachTheme
import com.example.ui.PanelResult
import com.example.ui.PanelState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// The panel that slides out of the floating guard, on top of whatever app is open. [caught] is
// a scam to show at once.
@SuppressLint("ViewConstructor")
class PanelWindow(private val service: Context, private val left: Boolean, private val caught: Newest?, onGone: () -> Unit) : OverlayWindow(service, onGone) {
    private val settings = SettingsStore.get(service)
    private val dao = KavachDatabase.get(service).dao()
    private val shown = MutableTransitionState(false)
    private var result by mutableStateOf<PanelResult?>(null)
    private var guards by mutableStateOf(Guards.now(service))
    private var missing by mutableStateOf(Missing.now(service))
    private var waking by mutableStateOf(Missing.waking(service))
    private var findings by mutableStateOf<List<Finding>?>(null)
    private var voice: Voice? = null
    private val page = caught?.page

    init {
        attach()
        shown.targetState = true
        lifecycleScope.launch { findings = PhoneCheck.run(service) }
        if (caught?.outcome != null) result = PanelResult(caught.text, caught.outcome, caught.app, caught.seen, Scanner.marks(caught.text), caught.sender, caught.time)
        else if (caught != null) show(caught.text, caught.app, save = false)
    }

    @androidx.compose.runtime.Composable
    override fun Body() {
        val now by settings.flow.collectAsState()
        val family by FamilyStore.get(service).flow.collectAsState()
        val counts by Tally.get(service).flow.collectAsState()
        val screen by ScreenGuard.live.collectAsState()
        val messages by MessageGuard.live.collectAsState()
        val standing by Access.flow.collectAsState()
        val safe by SafeMode.flow.collectAsState()
        LaunchedEffect(screen, messages, now, standing, safe) { guards = Guards.now(service); missing = Missing.now(service); waking = Missing.waking(service) }
        LaunchedEffect(Unit) { snapshotFlow { shown.isIdle && !shown.currentState && !shown.targetState }.first { it }; remove() }
        KavachTheme(now.lang, com.example.ui.isDark(now.skin), now.calm) {
            GuardPanel(
                PanelState(
                    guards, family, result, counts, missing,
                    Health.shield(guards, family.members.isNotEmpty(), counts.checked > 0), Health.phone(findings), waking, safe, mic = now.listens && CallTalk.allowed(service),
                ),
                shown, left,
                onClose = ::close, onCheck = ::check,
                onListen = ::listen,
                onWhy = { result?.let { go(if (page != null && it.outcome === caught?.outcome) MainActivity.open(service, page) else MainActivity.check(service, it.text)) } },
                onFamily = { person -> if (person == null) go(MainActivity.open(service, "family/add")) else if (dialFrom(service, person.number)) close() },
                onGive = { miss ->
                    // The first time Kavach explains itself. Who has allowed it before goes straight to the phone's switch.
                    if (miss.known) go(Access.page(service, miss.need.right)) else go(MainActivity.open(service, miss.need.page))
                },
                onSafe = {
                    if (safe.on && safe.hitch == Hitch.PAUSED) SafeMode.pause(service, false)
                    else if (safe.shields || safe.starting) SafeMode.stop(service)
                    else if (!safe.on && SafeMode.consent(service) == null && !SafeMode.otherVpn(service)) SafeMode.start(service)
                    else go(MainActivity.open(service, "safe/on"))
                },
                onLater = { Access.later(service); close() },
                onOpen = { page -> go(MainActivity.open(service, page)) },
                onFix = { part -> part.page?.let { go(MainActivity.open(service, it)) } ?: part.fix?.let(::go) },
                onLook = { settings.update { it.copy(screenPaused = false, messageGuard = true) }; close() }, // The screen is read again as soon as the panel is gone.
            )
        }
    }

    // Checks what was copied. The panel has the focus while it is open, so Android lets it read
    // the clipboard. If a phone refuses, the app tries.
    private fun check() = copiedText(service).let { if (it.isBlank()) go(MainActivity.checkCopied(service)) else show(it, null, save = true) }

    private fun show(text: String, from: String?, save: Boolean) {
        lifecycleScope.launch {
            val outcome = judge(service, text)
            result = PanelResult(forHistory(text), outcome, from)
            if (save) Tally.get(service).checked(text, outcome.verdict, from.orEmpty())
            if (outcome.verdict == Verdict.CLEAR) BubbleService.checked()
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
        // Not every phone has every settings page.
        if (runCatching { service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) runCatching { service.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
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
}
