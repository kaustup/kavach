package com.example.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.data.CallKind
import com.example.data.Caller
import com.example.data.Directory
import com.example.data.Mark
import com.example.data.PhoneNumber
import com.example.data.Records
import com.example.data.SavedCall
import com.example.data.T
import com.example.data.Verdict
import com.example.guard.CallActions
import com.example.guard.CallBlocking
import com.example.guard.CallWatch
import com.example.guard.Phase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

private fun SavedCall.caller() = Caller(number, kind, name, Directory.find(number), people, mark)

@Composable
internal fun CallRow(call: SavedCall, onClick: () -> Unit) {
    val lang = LocalLang.current
    val caller = call.caller()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        VerdictTile(caller.verdict)
        Column(Modifier.weight(1f)) {
            Text(call.name ?: call.number?.display ?: caller.title[lang], style = Type.strong)
            Text(listOfNotNull(call.mark?.label?.get(lang) ?: caller.title[lang], call.topic?.label?.get(lang), if (call.blocked) t("blocked", "ब्लक") else null, ago(call.time)).joinToString(", "), style = Type.small, color = LocalTone.current.quiet)
        }
        GlyphIcon(Glyph.REPORT, 20.dp, LocalTone.current.quiet)
    }
}

@Composable
fun CallersScreen(model: KavachModel, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val records = Records.get(context)
    val saved by records.flow.collectAsStateWithLifecycle()
    val guards = model.guards
    val role = rememberLauncherForActivityResult(StartActivityForResult()) { model.refresh() }
    var contacts by remember { mutableStateOf(CallWatch.seesContacts(context)) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { contacts = it; if (!it) model.notice = T("Not allowed.", "अनुमति छैन।") }
    var chosen by remember { mutableStateOf<PhoneNumber?>(null) }
    var typed by remember { mutableStateOf("") }
    var demo by remember { mutableStateOf<MutableStateFlow<Phase>?>(null) }

    Page(t("Caller check", "कलर जाँच"), back) {
        Panel(if (guards.calls && settings.callers) SoftSafe else CardTone, padding = 18.dp) {
            if (!guards.callsAvailable) Text(t("Needs Android 10", "Android १० चाहिन्छ"), style = Type.body)
            else if (!guards.calls) ActionRow(Glyph.PHONE, t("Show caller", "कसको फोन"), t("OFF. Permission chainchha.", "बन्द। अनुमति चाहिन्छ।"), {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) runCatching { role.launch(CallBlocking.request(context)) }.onFailure { model.notice = NOT_ON_THIS_PHONE }
            }, false)
            else {
                ActionRow(Glyph.PHONE, t("Show caller", "कसको फोन"), if (Settings.canDrawOverlays(context)) t("While it rings", "घण्टी बज्दा") else t("Notification only", "सूचना मात्र"), { model.settings.update { it.copy(callers = !it.callers) } }, settings.callers)
                ActionRow(Glyph.PERSON, t("Show saved names", "राखेका नाम देखाउने"), t("Contacts never leave phone", "सम्पर्क फोनमै रहन्छ"), { if (!contacts) ask.launch(Manifest.permission.READ_CONTACTS) else model.notice = T("Change it in App info.", "App info मा फेर्नुहोस्।") }, contacts)
            }
        }
        chosen?.let { number ->
            Panel(RaisedTone) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Who was it?", "को थियो?"), style = Type.head)
                        Text(number.display, style = Type.body, color = LocalTone.current.quiet)
                    }
                    RoundButton(Glyph.CLOSE, t("Close", "बन्द"), { chosen = null })
                }
                Gap(12.dp)
                androidx.compose.runtime.key(number.key) { AfterCall(number, CallWatch.actions(context, Caller(number, CallKind.UNKNOWN)) {}) { chosen = null } }
            }
        }
        if (saved.calls.isNotEmpty()) Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Last calls", "पछिल्ला कल"), Modifier.weight(1f).semantics { heading() }, style = Type.head)
                RoundButton(Glyph.TRASH, t("Clear the list", "सूची खाली गर्नुहोस्"), { records.clearCalls() })
            }
            Gap(6.dp)
            saved.calls.take(15).forEach { call -> CallRow(call) { if (call.number != null) chosen = call.number else model.notice = T("Hidden number.", "लुकेको नम्बर।") } }
        }
        Panel {
            Text(t("Report a number", "नम्बर रिपोर्ट"), Modifier.semantics { heading() }, style = Type.head)
            Gap(10.dp)
            Field(typed, { typed = it.take(24) }, t("Phone number", "फोन नम्बर"), hint = "98XXXXXXXX", keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
            Gap(12.dp)
            Pill(t("Report", "रिपोर्ट"), {
                val number = PhoneNumber.parse(typed)
                if (number == null || number.type == PhoneNumber.Type.SHORT) model.notice = T("Not a full number.", "नम्बर पूरा छैन।") else { chosen = number; typed = "" }
            }, Modifier.fillMaxWidth(), Glyph.REPORT, enabled = typed.isNotBlank())
        }
        Panel(padding = 18.dp) {
            ActionRow(Glyph.BLOCK, t("Blocked in Kavach", "कवचमा ब्लक"), t("Kavach list", "कवचको सूची"), { open("blocked") })
            ActionRow(Glyph.DEVICE, t("Blocked in phone", "फोनमा ब्लक"), t("Phone list", "फोनको सूची"), { if (CallWatch.phoneList(context)?.let(context::launch) != true) model.notice = NOT_ON_THIS_PHONE })
        }
        Panel(SoftNavy) {
            Text(t("See a warning", "चेतावनी हेर्नुहोस्"), style = Type.head)
            Gap(4.dp)
            Text(t("Demo. Nobody is calling.", "डेमो। फोन आएको होइन।"), style = Type.body)
            Gap(12.dp)
            val now = demo
            if (now == null) Pill(t("Show the demo", "डेमो हेर्नुहोस्"), { demo = MutableStateFlow(Phase.RINGING) }, Modifier.fillMaxWidth(), glyph = Glyph.INCOMING)
            else {
                LaunchedEffect(now) { delay(6000); now.value = Phase.OVER }
                CallCard(DEMO_CALLER, now, CallActions(), { demo = null }, demo = true)
            }
        }
        Panel {
            Details(t("About names", "नामबारे")) { Fine(t("Only from your contacts, your family list and a short list of official numbers. Kavach has no list of people and never guesses a name.", "तपाईंका सम्पर्क, परिवार र आधिकारिक नम्बरको छोटो सूचीबाट मात्र। कवचसँग मान्छेको सूची छैन र नाम कहिल्यै अनुमान गर्दैन।")) }
            Text(t("Numbers can be faked. Never tell an OTP.", "नम्बर नक्कली हुन सक्छ। OTP नदिनुहोस्।"), style = Type.strong)
        }
    }
}
