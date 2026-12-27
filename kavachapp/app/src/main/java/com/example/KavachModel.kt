package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Blocked
import com.example.data.Check
import com.example.data.KavachDatabase
import com.example.data.Outcome
import com.example.data.PhoneNumber
import com.example.data.Report
import com.example.data.Sent
import com.example.data.SettingsStore
import com.example.data.say
import com.example.data.Shared
import com.example.data.Subject
import com.example.data.T
import com.example.data.Tally
import com.example.data.Verdict
import com.example.data.forHistory
import com.example.data.judge
import com.example.guard.BubbleService
import com.example.guard.Finding
import com.example.guard.Guards
import com.example.guard.MessageGuard
import com.example.guard.PhoneCheck
import com.example.guard.ScreenGuard
import com.example.guard.WalletWatch
import com.example.guard.readPicture
import com.example.guard.scanPhone
import com.example.ui.isSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class Checked(val text: String, val outcome: Outcome)

class KavachModel(app: Application) : AndroidViewModel(app) {
    private val context: Context get() = getApplication()
    private val dao = KavachDatabase.get(app).dao()
    val settings = SettingsStore.get(app)
    val tally = Tally.get(app)

    private fun <V> Flow<List<V>>.live() = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val checks = dao.checks().live()
    val blocked = dao.blocked().live()
    val reports = dao.reports().live()

    var checked by mutableStateOf<Checked?>(null)
        private set
    var guards by mutableStateOf(Guards())
        private set
    var findings by mutableStateOf<List<Finding>?>(null)
        private set
    // A full phone check is running, and how many were finished since Kavach was opened.
    var scanning by mutableStateOf(false)
        private set
    var scans by mutableStateOf(0)
        private set
    // The person lets Kavach see which app is open.
    var wallets by mutableStateOf(false)
        private set
    var reading by mutableStateOf(false)
        private set
    // The database has answered, so the home page is complete.
    var ready by mutableStateOf(false)
        private set

    // A page to open, set by things that happen outside the screens.
    var target by mutableStateOf<String?>(null)
    private var note by mutableStateOf<Pair<T, Boolean>?>(null)
    // One line at the bottom that goes away by itself.
    var notice: T?
        get() = note?.first
        set(value) { note = value?.let { it to false } }
    val noticeIsGood get() = note?.second == true
    // Something the person asked for has really happened. A tick is drawn beside it.
    fun done(text: T) { note = text to true }
    var draft by mutableStateOf("")

    // Set to "qr" or "picture" to start that as soon as the check page is open.
    var begin by mutableStateOf<String?>(null)

    init {
        viewModelScope.launch { runCatching { tally.begin(dao.checks().first()) }; ready = true }
        // Android connects the guards a moment after Kavach starts, and may drop them at any time.
        viewModelScope.launch { kotlinx.coroutines.flow.combine(ScreenGuard.live, com.example.guard.Access.flow) { _, _ -> }.collect { guards = Guards.now(context) } }
    }

    // Reads the state of the phone again. Settings can change while Kavach is in the
    // background.
    fun refresh() {
        com.example.guard.Access.check(context, "Kavach was opened")
        guards = Guards.now(context)
        wallets = WalletWatch.isAllowed(context)
        ScreenGuard.refresh()
        com.example.guard.FileGuard.sync(context)
        com.example.guard.SafeMode.resume(context)
        MessageGuard.rebind(context)
        viewModelScope.launch { findings = PhoneCheck.run(context) }
        viewModelScope.launch { Shared.sendWaiting(context); Shared.refresh(context) }
    }

    // The full phone check. Its score goes into the history.
    fun scan() {
        if (scanning) return
        scanning = true
        viewModelScope.launch {
            // One turn of the radar at least, so that it can be seen that something happened.
            val turn = launch { kotlinx.coroutines.delay(1100) }
            try { findings = scanPhone(context); turn.join(); scans++ } finally { scanning = false }
        }
    }

    // Checks [text] and opens the result. [save] is off for things that are in the history
    // already.
    fun check(text: String, save: Boolean = true) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val outcome = judge(context, text)
            checked = Checked(text.trim(), outcome)
            if (save && !isSample(text)) tally.checked(text, outcome.verdict)
            if (outcome.verdict == Verdict.CLEAR) BubbleService.checked()
            if (save && settings.now.keepHistory) dao.add(Check(text = forHistory(text), verdict = outcome.verdict))
            target = "result"
        }
    }

    // The person says that the name on the QR is not the shop they stand in.
    fun wrongShop() { checked = checked?.let { Checked(it.text, com.example.data.Shops.mismatch(it.outcome)) } }

    fun checkPicture(picture: Uri) {
        viewModelScope.launch {
            reading = true
            val text = readPicture(context, picture)
            reading = false
            if (text.isNullOrBlank()) notice = T("No words or QR code found.", "अक्षर वा QR भेटिएन।") else check(text)
        }
    }

    fun setScreenGuard(on: Boolean) {
        settings.update { it.copy(screenPaused = !on) }
        refresh()
    }

    fun setBubble(on: Boolean) {
        settings.update { it.copy(bubble = on) }
        BubbleService.sync(context)
        refresh()
    }

    fun signIn(link: android.net.Uri) = viewModelScope.launch {
        if (!Shared.available) return@launch
        // At the first start the login page itself waits for the answer.
        if (settings.now.onboarded && settings.now.asked) target = "account"
        val step = com.example.data.Account.open(context, link)
        val word = step.say(T("Signed in", "साइन इन भयो"))
        if (step == com.example.data.Step.OK) done(word) else notice = word
    }

    fun setShared(on: Boolean) = viewModelScope.launch {
        settings.update { it.copy(shared = on) }
        if (!on) Shared.forget(context)
        else if (!Shared.refresh(context, now = true)) notice = T("ON. List comes with internet.", "चालु। इन्टरनेट आएपछि सूची आउँछ।")
    }

    var reporting by mutableStateOf(false)
        private set

    // Reports [subjects] to other Kavach users. Only their codes are sent.
    fun report(subjects: List<Subject>, then: () -> Unit) = viewModelScope.launch {
        if (reporting) return@launch
        reporting = true
        // Whoever reports a site has it blocked at once in their own Safe Mode. For everybody else it stays a report.
        subjects.filter { it.kind == "link" && '/' !in it.value }.forEach { com.example.data.SafeSites.get(context).block(it.value) }
        val answers = subjects.map { Shared.report(context, it) }
        reporting = false
        val sent = answers.all { it == Sent.OK }
        val said = when {
            Sent.LATER in answers -> T("No internet. Sending later.", "इन्टरनेट छैन। पछि पठाउँछ।")
            Sent.FAILED in answers -> T("Not sent. Try later.", "पठाइएन। पछि प्रयास गर्नुहोस्।")
            Sent.LIMIT in answers -> T("Enough reports today.", "आजलाई पुग्यो।")
            else -> T("Reported. Thank you.", "रिपोर्ट भयो। धन्यवाद।")
        }
        if (sent) done(said) else notice = said
        if (answers.all { it == Sent.OK || it == Sent.LATER }) then()
    }

    fun block(number: PhoneNumber) = viewModelScope.launch {
        dao.block(Blocked(number.key, number.display))
        checked?.takeIf { it.outcome.number?.key == number.key }?.let { checked = Checked(it.text, judge(context, it.text)) }
        if (guards.calls) done(T("Blocked.", "ब्लक भयो।")) else notice = T("Saved. Turn on call blocking.", "राखियो। कल ब्लकिङ चालु गर्नुहोस्।")
    }

    fun unblock(key: String) = viewModelScope.launch {
        dao.unblock(key)
        checked?.takeIf { it.outcome.number?.key == key }?.let { checked = Checked(it.text, judge(context, it.text)) }
    }

    fun deleteCheck(id: Long) = viewModelScope.launch { dao.deleteCheck(id) }
    fun clearChecks() = viewModelScope.launch {
        dao.clearChecks()
        done(T("History deleted.", "इतिहास मेटियो।"))
    }

    fun save(report: Report, then: (Long) -> Unit = {}) = viewModelScope.launch { then(dao.save(report)) }
    fun deleteReport(id: Long) = viewModelScope.launch { dao.deleteReport(id) }
}
