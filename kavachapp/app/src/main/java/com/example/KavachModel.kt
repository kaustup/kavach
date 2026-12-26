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
import com.example.data.Shared
import com.example.data.Subject
import com.example.data.T
import com.example.data.forHistory
import com.example.data.judge
import com.example.guard.BubbleService
import com.example.guard.Finding
import com.example.guard.Guards
import com.example.guard.PhoneCheck
import com.example.guard.WalletWatch
import com.example.guard.readPicture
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
    /** The person lets Kavach see which app is open. */
    var wallets by mutableStateOf(false)
        private set
    var reading by mutableStateOf(false)
        private set
    /** The database has answered, so the home page is complete. */
    var ready by mutableStateOf(false)
        private set

    /** A page to open, set by things that happen outside the screens. */
    var target by mutableStateOf<String?>(null)
    var notice by mutableStateOf<T?>(null)
    var draft by mutableStateOf("")

    /** Set to "qr" or "picture" to start that as soon as the check page is open. */
    var begin by mutableStateOf<String?>(null)

    init {
        viewModelScope.launch { runCatching { dao.checks().first() }; ready = true }
    }

    /** Reads the state of the phone again. Settings can change while Kavach is in the background. */
    fun refresh() {
        guards = Guards.now(context)
        wallets = WalletWatch.isAllowed(context)
        viewModelScope.launch { findings = PhoneCheck.run(context) }
        viewModelScope.launch { Shared.sendWaiting(context); Shared.refresh(context) }
    }

    /** Checks [text] and opens the result. [save] is off for things that are in the history already. */
    fun check(text: String, save: Boolean = true) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val outcome = judge(context, text)
            checked = Checked(text.trim(), outcome)
            if (save && settings.now.keepHistory) dao.add(Check(text = forHistory(text), verdict = outcome.verdict))
            target = "result"
        }
    }

    fun checkPicture(picture: Uri) {
        viewModelScope.launch {
            reading = true
            val text = readPicture(context, picture)
            reading = false
            if (text.isNullOrBlank()) notice = T("No words or QR code found in that picture.", "त्यो तस्बिरमा शब्द वा QR कोड भेटिएन।") else check(text)
        }
    }

    fun setBubble(on: Boolean) {
        settings.update { it.copy(bubble = on) }
        BubbleService.sync(context)
        refresh()
    }

    fun setShared(on: Boolean) = viewModelScope.launch {
        settings.update { it.copy(shared = on) }
        if (!on) Shared.forget(context)
        else if (!Shared.refresh(context, now = true)) notice = T("On. The list will come when the internet is back.", "चालु भयो। इन्टरनेट आएपछि सूची आउँछ।")
    }

    var reporting by mutableStateOf(false)
        private set

    /** Reports [subjects] to other Kavach users. Only their codes are sent. */
    fun report(subjects: List<Subject>, then: () -> Unit) = viewModelScope.launch {
        if (reporting) return@launch
        reporting = true
        val answers = subjects.map { Shared.report(context, it) }
        reporting = false
        notice = when {
            Sent.LATER in answers -> T("No internet. Kavach will send it later.", "इन्टरनेट छैन। कवचले पछि पठाउँछ।")
            Sent.FAILED in answers -> T("Not sent. Please try again later.", "पठाइएन। पछि फेरि प्रयास गर्नुहोस्।")
            Sent.LIMIT in answers -> T("That is enough reports from here for today.", "आजका लागि यहाँबाट पुग्यो।")
            else -> T("Reported. Thank you.", "रिपोर्ट भयो। धन्यवाद।")
        }
        if (answers.all { it == Sent.OK || it == Sent.LATER }) then()
    }

    fun block(number: PhoneNumber) = viewModelScope.launch {
        dao.block(Blocked(number.key, number.display))
        checked?.takeIf { it.outcome.number?.key == number.key }?.let { checked = Checked(it.text, judge(context, it.text)) }
        notice = if (guards.calls) T("Blocked. Their calls will not ring.", "ब्लक भयो। अब फोन बज्ने छैन।") else T("Saved. Turn on call blocking to stop their calls.", "राखियो। कल रोक्न कल ब्लकिङ चालु गर्नुहोस्।")
    }

    fun unblock(key: String) = viewModelScope.launch {
        dao.unblock(key)
        checked?.takeIf { it.outcome.number?.key == key }?.let { checked = Checked(it.text, judge(context, it.text)) }
    }

    fun deleteCheck(id: Long) = viewModelScope.launch { dao.deleteCheck(id) }
    fun clearChecks() = viewModelScope.launch {
        dao.clearChecks()
        notice = T("History deleted.", "इतिहास मेटियो।")
    }

    fun save(report: Report, then: (Long) -> Unit = {}) = viewModelScope.launch { then(dao.save(report)) }
    fun deleteReport(id: Long) = viewModelScope.launch { dao.deleteReport(id) }
}
