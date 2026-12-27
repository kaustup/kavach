package com.example.guard

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.annotation.RequiresApi
import com.example.MainActivity
import com.example.data.CallKind
import com.example.data.KavachDatabase
import com.example.data.PhoneNumber
import com.example.data.Settings
import com.example.data.SettingsStore
import com.example.data.Shared
import com.example.data.Subject
import com.example.data.T
import com.example.data.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

enum class CallAction { ALLOW, SILENCE, BLOCK }

// Decides what happens to a call. A null [number] means the caller hid it.
fun callAction(number: PhoneNumber?, hidden: Boolean, isBlocked: Boolean, settings: Settings) = when {
    isBlocked -> CallAction.BLOCK
    hidden && settings.blockHidden -> CallAction.BLOCK
    number?.type == PhoneNumber.Type.FOREIGN && settings.silenceForeign -> CallAction.SILENCE
    else -> CallAction.ALLOW
}

// Android asks this service about every call from someone who is not in the contacts, before
// the phone rings.
@RequiresApi(Build.VERSION_CODES.Q)
class CallGuard : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) return
        val raw = details.handle?.schemeSpecificPart.orEmpty()
        val number = PhoneNumber.parse(raw)
        val settings = SettingsStore.get(this).now
        // Android waits five seconds at most. If the list cannot be read in time the call goes through.
        val blocked = number != null && runBlocking(Dispatchers.IO) {
            withTimeoutOrNull(2000) { KavachDatabase.get(this@CallGuard).dao().isBlocked(number.key) }
        } == true
        val people = number?.let(Subject::number)?.let { subject ->
            runBlocking(Dispatchers.IO) { withTimeoutOrNull(1000) { Shared.reported(this@CallGuard)[subject.code] } }
        } ?: 0
        val caller = CallWatch.who(this, raw, people)
        val saved = caller.kind == CallKind.SAVED || caller.kind == CallKind.FAMILY
        // Family abroad still rings, now that Android also asks about saved contacts.
        val action = callAction(number, raw.isBlank(), blocked, if (saved) settings.copy(silenceForeign = false) else settings)
        respondToCall(
            details,
            CallResponse.Builder()
                .setDisallowCall(action == CallAction.BLOCK)
                .setRejectCall(action == CallAction.BLOCK)
                .setSilenceCall(action == CallAction.SILENCE)
                .build(),
        )
        // A bank's number can be faked, so only public helplines count as no stranger.
        if (action != CallAction.BLOCK && !saved && caller.official?.helpline != true) ScamTriangle.caller(this, number?.display.orEmpty())
        // Reports can be false, so they never stop a call. They only warn while it rings.
        CallWatch.note(this, caller, action == CallAction.BLOCK)
        if (action == CallAction.ALLOW && (CallWatch.show(this, caller) || caller.verdict != Verdict.DANGER)) return
        val who = number?.display ?: T("a hidden number", "लुकाइएको नम्बर")[settings.lang]
        Alerts.show(
            this, who.hashCode(),
            when (action) {
                CallAction.BLOCK -> T("Blocked a call", "एउटा कल रोकियो")
                CallAction.SILENCE -> T("Silenced a foreign call", "विदेशी कल मौन गरियो")
                CallAction.ALLOW -> if (people > 0) T("People reported this caller", "यो नम्बर रिपोर्ट गरिएको छ") else T("You reported this caller", "तपाईंले यो नम्बर रिपोर्ट गर्नुभएको छ")
            }[settings.lang],
            who,
            number?.let { MainActivity.check(this, it.display) } ?: Intent(this, MainActivity::class.java),
        )
    }
}

// Whether Kavach has the job of screening calls. Kept apart from the service so older phones
// never load it.
object CallBlocking {
    private fun roles(context: Context) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.getSystemService(RoleManager::class.java) else null

    // Call screening needs Android 10, and a few phones leave it out.
    fun isAvailable(context: Context) =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roles(context)?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true

    fun isOn(context: Context) =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roles(context)?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true

    @RequiresApi(Build.VERSION_CODES.Q)
    fun request(context: Context): Intent = roles(context)!!.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
}
