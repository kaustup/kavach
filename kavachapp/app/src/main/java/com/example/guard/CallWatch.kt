package com.example.guard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.Blocked
import com.example.data.CallKind
import com.example.data.Caller
import com.example.data.Directory
import com.example.data.FamilyStore
import com.example.data.KavachDatabase
import com.example.data.Mark
import com.example.data.PhoneNumber
import com.example.data.Records
import com.example.data.SavedCall
import com.example.data.Sent
import com.example.data.SettingsStore
import com.example.data.Shared
import com.example.data.Subject
import com.example.data.T
import com.example.data.Topic
import com.example.data.Verdict
import com.example.ui.CallCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class Phase { RINGING, TALKING, OVER }

// The caller card. [CallGuard] hears of a call before the phone rings; from then on the state
// of the phone's sound says whether it is ringing, answered or over. Only [CallTalk] can hear
// words, and only when asked to. Names come from this phone only.
object CallWatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching: Job? = null

    fun seesContacts(context: Context) = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    // The name in the phone's own contacts, if the person lets Kavach look there.
    private fun contact(context: Context, raw: String): String? = if (raw.isBlank() || !seesContacts(context)) null else runCatching {
        context.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(raw)), arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    fun who(context: Context, raw: String, people: Int): Caller {
        val number = PhoneNumber.parse(raw)
        val records = Records.get(context)
        val family = number?.let { FamilyStore.get(context).now.members.find { member -> PhoneNumber.parse(member.number)?.key == it.key } }
        val saved = if (family == null) contact(context, raw) else null
        val official = Directory.find(number)
        val day = System.currentTimeMillis() - 86_400_000
        return Caller(
            number,
            when {
                family != null -> CallKind.FAMILY
                saved != null -> CallKind.SAVED
                raw.isBlank() -> CallKind.HIDDEN
                official != null -> CallKind.OFFICIAL
                number?.type == PhoneNumber.Type.FOREIGN -> CallKind.FOREIGN
                else -> CallKind.UNKNOWN
            },
            family?.name ?: saved, official, people, records.mark(number?.let(Subject::number)),
            1 + (if (number == null) 0 else records.now.calls.count { it.time > day && it.number?.key == number.key }),
        )
    }

    fun note(context: Context, caller: Caller, blocked: Boolean) = Records.get(context).add(SavedCall(System.currentTimeMillis(), caller.number, caller.name, caller.kind, caller.people, caller.mark, blocked = blocked))

    // Folds the side tab out to a card that says who is calling. False when only a notification
    // is possible.
    fun show(context: Context, caller: Caller): Boolean {
        val app = context.applicationContext
        if (!SettingsStore.get(app).now.callers || !Settings.canDrawOverlays(app)) return false
        watching?.cancel()
        shy = false
        watching = scope.launch { follow(app, caller) }
        return true
    }

    private var shy = false
    private var told = false

    // Hears from Android whenever a call begins, also one in WhatsApp or Viber and also when
    // Kavach has not been given the job of screening calls. Nobody knows who that is, so
    // nothing pops up. The tab opens the coach when it is tapped.
    fun listen(context: Context) {
        if (android.os.Build.VERSION.SDK_INT < 31 || told) return
        told = true
        val app = context.applicationContext
        runCatching { app.getSystemService(AudioManager::class.java).addOnModeChangedListener(app.mainExecutor) { mode -> began(app, mode) } }
    }

    internal fun began(context: Context, mode: Int) {
        if (mode != AudioManager.MODE_IN_CALL && mode != AudioManager.MODE_IN_COMMUNICATION) return
        if (watching?.isActive == true || !SettingsStore.get(context).now.callers || !Settings.canDrawOverlays(context)) return
        shy = true
        Trace.note(Link.CALL, true, "a call began, mode $mode")
        watching = scope.launch { follow(context, Caller(null, CallKind.SOMEBODY), quietly = true) }
    }

    // A chat app shows who is calling. A number instead of a name means nobody saved them.
    fun app(context: Context, title: String) {
        val number = PhoneNumber.parse(title) ?: return
        if (watching?.isActive == true && !shy) return
        scope.launch {
            val people = Subject.number(number)?.let { Shared.reported(context)[it.code] } ?: 0
            val caller = who(context, title, people)
            Trace.note(Link.CALL, true, "chat app call, ${caller.kind}")
            if (!caller.stranger || watching?.isActive == true && !shy) return@launch
            ScamTriangle.caller(context, number.display)
            show(context, caller)
        }
    }

    private suspend fun follow(context: Context, caller: Caller, quietly: Boolean = false) {
        val phase = MutableStateFlow(Phase.RINGING)
        if (!quietly) card(context, caller, phase)
        if (caller.verdict == Verdict.DANGER) BubbleService.alarm(context, found(context, caller))
        val audio = context.getSystemService(AudioManager::class.java)
        var rang = false
        var talked = false
        var quiet = 0
        var seconds = 0
        var warned = false
        while (true) {
            delay(1000)
            seconds++
            when (audio.mode) {
                AudioManager.MODE_NORMAL -> quiet++
                AudioManager.MODE_RINGTONE -> { quiet = 0; rang = true }
                else -> { quiet = 0; if (!talked) { talked = true; phase.value = Phase.TALKING; seconds = 0 } }
            }
            // The card of a known caller goes away. For a stranger it turns into the coach, and rests in the tab after a while.
            if (talked && seconds == (if (caller.verdict == Verdict.CLEAR) 5 else COACH) && phase.value == Phase.TALKING) Cards.close(call = true)
            // Also for a name you know: phones get stolen and accounts taken over.
            coached = if (talked) { { card(context, caller, phase, coach = true) } } else null
            if (talked && !warned && CallTalk.flow.value.verdict == Verdict.DANGER) { warned = true; BubbleService.alarm(context, heard(context, caller)) }
            if (quiet >= 2 && (rang || talked) || !talked && seconds > 90) break
        }
        coached = null
        // Remembered on this phone, so the next call from there is red at once. The card afterwards can take it back.
        if (warned && caller.stranger && CallTalk.flow.value.verdict == Verdict.DANGER) caller.number?.let(Subject::number)?.let { Records.get(context).mark(it, Mark.SCAM, Topic.OTP.takeIf { com.example.data.CallSign.OTP in CallTalk.flow.value.signs }) }
        CallTalk.over()
        if (talked && caller.stranger && caller.number != null && caller.mark == null) {
            phase.value = Phase.OVER
            if (!Cards.isOpen(call = true)) card(context, caller, phase)
        } else Cards.close(call = true)
    }

    // Seconds the coach stays open by itself after somebody has answered.
    private const val COACH = 30
    private var coached: (() -> Unit)? = null

    // Opens the coach again from the tab, while the stranger is still on the line.
    fun again(): Boolean = coached?.let { it(); true } == true

    private fun found(context: Context, caller: Caller): Newest {
        val lang = SettingsStore.get(context).now.lang
        val outcome = com.example.data.Scanner.scan(caller.number?.key).copy(verdict = caller.verdict, score = 80, headline = caller.title, reasons = caller.chips.map { com.example.data.Reason(40, it, it) })
        return Newest(caller.number?.display ?: caller.title[lang], T("Call", "कल")[lang], verdict = caller.verdict, seen = Route.CALL, outcome = outcome, page = "callers")
    }

    private fun heard(context: Context, caller: Caller): Newest {
        val signs = CallTalk.flow.value.signs.sortedByDescending { it.stop }
        val lang = SettingsStore.get(context).now.lang
        val outcome = com.example.data.Scanner.scan("").copy(verdict = Verdict.DANGER, score = 90, headline = T("Scam call", "ठगी कल"), reasons = signs.map { com.example.data.Reason(40, it.label, it.label) })
        return Newest(caller.number?.display ?: T("Caller", "फोन गर्ने")[lang], T("Call", "कल")[lang], verdict = Verdict.DANGER, seen = Route.CALL, outcome = outcome, page = "coach")
    }

    private fun card(context: Context, caller: Caller, phase: MutableStateFlow<Phase>, coach: Boolean = false) = Cards.show(context, call = true) { window ->
        val actions = com.example.ui.CoachActions(
            family = { actions(context, caller, window::remove).family() },
            transcript = { runCatching { context.startActivity(MainActivity.open(context, "coach/listen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; window.remove() },
            tap = { CallTalk.tap(context, it) },
        )
        // Opened again from the tab, or the question after the call: nobody touches it for a while, so it folds away.
        val now by phase.collectAsState()
        if (coach || now == Phase.OVER) LaunchedEffect(now) { delay(COACH * 1000L); window.rest() }
        CallCard(caller, phase, actions(context, caller, window::remove), window::remove, coach = actions, always = coach)
    }

    internal fun actions(context: Context, caller: Caller, close: () -> Unit) = CallActions(
        block = { block(context, caller.number) },
        family = {
            val person = FamilyStore.get(context).now.primary
            if (person == null || !dialFrom(context, person.number)) runCatching { context.startActivity(MainActivity.open(context, "family/add").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            close()
        },
        mark = { mark, topic -> caller.number?.let(Subject::number)?.let { Records.get(context).mark(it, mark, topic) } != null },
        share = if (Shared.available) { topic -> caller.number?.let(Subject::number)?.let { Shared.report(context, it, topic) } ?: Sent.FAILED } else null,
    )

    // True when the number is on the list, and Kavach has the job of rejecting it.
    private suspend fun block(context: Context, number: PhoneNumber?): Boolean? {
        if (number == null || number.type == PhoneNumber.Type.SHORT) return null
        val dao = KavachDatabase.get(context).dao()
        dao.block(Blocked(number.key, number.display))
        val saved = withTimeoutOrNull(2000) { dao.blocked().first { list -> list.any { it.key == number.key } } } != null
        return if (saved) CallBlocking.isOn(context) else null
    }

    @SuppressLint("QueryPermissionsNeeded")
    fun phoneList(context: Context): Intent? = runCatching { context.getSystemService(android.telecom.TelecomManager::class.java).createManageBlockedNumbersIntent() }.getOrNull()

    internal fun forget() { watching?.cancel(); watching = null; coached = null; shy = false }
}

// What the caller card can do. [block] gives null when it failed, false when it is only saved
// because call blocking is off.
class CallActions(
    val block: suspend () -> Boolean? = { true }, val family: () -> Unit = {}, val mark: (Mark, Topic?) -> Boolean = { _, _ -> true }, val share: (suspend (Topic?) -> Sent)? = null,
)
