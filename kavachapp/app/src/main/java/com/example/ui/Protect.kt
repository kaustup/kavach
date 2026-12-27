package com.example.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.data.Mode
import com.example.data.PhoneNumber
import com.example.data.Records
import com.example.data.Shared
import com.example.data.T
import com.example.data.ne
import com.example.guard.CallBlocking
import com.example.guard.LeakCheck
import com.example.guard.Access
import com.example.guard.MessageGuard
import com.example.guard.Right
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun Protect(model: KavachModel, open: (String) -> Unit) {
    val context = LocalContext.current
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val blocked by model.blocked.collectAsStateWithLifecycle()
    val guards = model.guards
    val calls = rememberLauncherForActivityResult(StartActivityForResult()) { model.refresh() }
    val overlayForPause = rememberLauncherForActivityResult(StartActivityForResult()) { model.refresh() }
    val overlay = rememberLauncherForActivityResult(StartActivityForResult()) { if (Settings.canDrawOverlays(context)) model.setBubble(true) }

    val saved by Records.get(context).flow.collectAsStateWithLifecycle()
    val turnFiles = rememberFileSwitch(model)
    val mic = rememberMic(model) { model.refresh() }

    Page(t("Protect", "सुरक्षा"), tabs = true) {
        PhoneCard(model, open)
        val safe by com.example.guard.SafeMode.flow.collectAsStateWithLifecycle()
        val switchSafe = rememberSafeSwitch(open)
        Panel(if (safe.shields) SoftSafe else CardTone, padding = 18.dp) {
            ActionRow(Glyph.SHIELD, "Safe Mode", if (safe.shields) t("Scam site block", "ठगी साइट ब्लक") else safe.hitch?.let { "OFF. " + it.label[LocalLang.current] } ?: t("Scam site block", "ठगी साइट ब्लक"), switchSafe, safe.shields)
            ActionRow(Glyph.BLOCK, t("Blocked sites", "रोकिएका साइट"), t("History and test", "इतिहास र जाँच"), { open("safe") })
        }
        Panel(if (guards.files) SoftSafe else CardTone, padding = 18.dp) {
            ActionRow(Glyph.DOWNLOAD, t("Download Guard", "डाउनलोड रक्षक"), if (guards.files) t("Checks new files", "नयाँ फाइल जाँच्छ") else if (settings.files) t("OFF. Permission chainchha.", "बन्द। अनुमति चाहिन्छ।") else t("Checks new files", "नयाँ फाइल जाँच्छ"), { turnFiles(!guards.files) }, guards.files)
            saved.files.take(2).forEach { FileRow(it) { open("file/${it.time}") } }
            ActionRow(Glyph.SEARCH, t("Check a file", "फाइल जाँच्नुहोस्"), t("Pick any file", "फाइल छान्नुहोस्"), { open("files") })
        }
        Panel(if (guards.messages) SoftSafe else CardTone, padding = 18.dp) {
            ActionRow(
                Glyph.MAIL, t("Message warnings", "सन्देशको चेतावनी"), t("SMS and chats", "SMS र च्याट"),
                { if (guards.messages) { model.settings.update { it.copy(messageGuard = false) }; model.refresh() } else open("messages") }, guards.messages,
            )
        }
        Panel(if (guards.screen) SoftSafe else CardTone, padding = 18.dp) {
            ActionRow(
                Glyph.PICTURE, t("Screen guard", "स्क्रिन रक्षक"), t("Chats, web, pictures", "च्याट, वेब, तस्बिर"),
                { if (guards.screen || guards.waking) model.setScreenGuard(false) else open("screen") }, guards.screen || guards.waking,
            )
        }
        Panel(if (guards.calls) SoftSafe else CardTone, padding = 18.dp) {
            if (guards.callsAvailable) {
                ActionRow(
                    Glyph.PHONE, t("Call blocking", "कल ब्लकिङ"), t("Stops blocked numbers", "ब्लक नम्बर रोक्छ"),
                    {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !guards.calls) calls.launch(CallBlocking.request(context))
                        // Android only lets the person hand this job back, in its own settings.
                        else if (!context.launch(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))) model.notice = NOT_ON_THIS_PHONE
                    },
                    guards.calls,
                )
                if (guards.calls) {
                    ActionRow(Glyph.BLOCK, t("Hidden numbers", "लुकेका नम्बर"), t("Block them", "रोक्नुहोस्"), { model.settings.update { it.copy(blockHidden = !it.blockHidden) } }, settings.blockHidden)
                    ActionRow(Glyph.PHONE, t("Foreign numbers", "विदेशी नम्बर"), t("Silent, stays in log", "मौन, सूचीमा रहन्छ"), { model.settings.update { it.copy(silenceForeign = !it.silenceForeign) } }, settings.silenceForeign)
                }
            } else {
                Text(t("Needs Android 10", "Android १० चाहिन्छ"), style = Type.body)
            }
            val stranger = saved.calls.firstOrNull { it.kind != com.example.data.CallKind.SAVED && it.kind != com.example.data.CallKind.FAMILY }
            ActionRow(Glyph.INCOMING, t("Caller check", "कलर जाँच"), stranger?.let { t("Last unknown: ${it.number?.display ?: "hidden"}, ${ago(it.time)}", "पछिल्लो अपरिचित: ${it.number?.display ?: "लुकेको"}, ${ago(it.time)}") } ?: t("Who is calling", "कसले फोन गर्‍यो"), { open("callers") })
            val hears = settings.listens && com.example.guard.CallTalk.allowed(context)
            ActionRow(
                Glyph.MIC, t("Call transcript", "कल लेखोट"), if (hears) t("Speaker ON, tap Transcript", "स्पिकर खोली लेखोट थिच्नुहोस्") else if (settings.listens) t("OFF. Permission chainchha.", "बन्द। अनुमति चाहिन्छ।") else t("Needs microphone", "माइक चाहिन्छ"),
                { if (hears) model.settings.update { it.copy(listens = false) } else mic() }, hears,
            )
            ActionRow(Glyph.PHONE, t("Call coach", "कल सहायक"), t("Words to catch", "पक्रने शब्द"), { open("coach") })
            ActionRow(Glyph.BLOCK, t("Blocked numbers", "ब्लक गरिएका नम्बर"), if (blocked.isEmpty()) t("None yet", "अहिले छैन") else t("${blocked.size} blocked", "${blocked.size.ne} ब्लक"), { open("blocked") })
        }
        Panel(if (settings.pause && guards.messages && guards.calls) SoftSafe else CardTone, padding = 18.dp) {
            val ready = guards.messages && guards.calls
            ActionRow(
                Glyph.SIREN, t("Scam call stop", "ठगी कल रोक"),
                if (ready) t("Protects your OTP", "OTP जोगाउँछ") else t("Messages and calls first", "पहिले सन्देश र कल"),
                { if (ready) model.settings.update { it.copy(pause = !it.pause) } else model.notice = T("Messages and calls first", "पहिले सन्देश र कल") }, settings.pause && ready,
            )
            if (ready && settings.pause) {
                if (!Settings.canDrawOverlays(context)) ActionRow(Glyph.BUBBLE, t("Full screen", "पूरा स्क्रिन"), t("Allow it", "अनुमति दिनुहोस्"), { overlayForPause.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null))) })
                ActionRow(
                    Glyph.DEVICE, t("Wallet apps", "वालेट एप"), t("Only during stranger calls", "अपरिचित कलमा मात्र"),
                    { if (!context.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))) model.notice = NOT_ON_THIS_PHONE }, model.wallets,
                )
            }
        }
        val panic by com.example.guard.Panic.until.collectAsStateWithLifecycle()
        Panel(SoftDanger, padding = 18.dp) {
            val on = panic > System.currentTimeMillis()
            ActionRow(Glyph.SIREN, t("Panic", "प्यानिक"), if (on) t("ON now", "अहिले चालु") else t("Covers wallets 10 min", "१० मिनेट वालेट ढाक्छ"), { if (on) open("panic") else com.example.guard.Panic.start(context) })
            ActionRow(Glyph.SOUND, t("Volume keys", "भोल्युम बटन"), t("Up, down, up", "माथि, तल, माथि"), { model.settings.update { it.copy(panicKeys = !it.panicKeys) } }, settings.panicKeys)
            Details { Fine(PANIC_LIMITS[LocalLang.current]); Fine(t("The volume keys only work while the screen guard is on.", "स्क्रिन रक्षक चालु हुँदा मात्र भोल्युम बटनले काम गर्छ।")) }
        }
        FamilyCard { if (it) model.begin = "family/add"; open("family") }
        if (guards.on > 0) Panel(padding = 18.dp) { Modes(settings) { mode -> model.settings.update(mode::put) } }
        Panel(if (guards.bubble) SoftSafe else CardTone, padding = 18.dp) {
            ActionRow(
                Glyph.BUBBLE, t("Floating guard", "तैरिने रक्षक"), t("Side tab", "किनारको ट्याब"),
                {
                    if (guards.bubble) model.setBubble(false)
                    else if (Settings.canDrawOverlays(context)) model.setBubble(true)
                    else overlay.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null)))
                },
                guards.bubble,
            )
        }
        if (Shared.available) Panel(if (settings.shared) SoftSafe else CardTone, padding = 18.dp) {
            ActionRow(
                Glyph.PEOPLE, t("Shared warnings", "साझा चेतावनी"), t("Community reports", "समुदायका रिपोर्ट"),
                { model.setShared(!settings.shared) }, settings.shared,
            )
        }
        Panel(padding = 18.dp) { ActionRow(Glyph.KEY, t("Password leaks", "पासवर्ड चुहावट"), t("Is yours leaked?", "तपाईंको चुहियो?"), { open("password") }) }
    }
}

// How strict the guard is, in three steps.
@Composable
private fun Modes(settings: com.example.data.Settings, onMode: (Mode) -> Unit) {
    val lang = LocalLang.current
    val tone = LocalTone.current
    val current = Mode.of(settings)
    Text(t("How strict?", "कति कडा?"), style = Type.head)
    Gap(12.dp)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(tone.well).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Mode.entries.forEach { mode ->
            val chosen = mode == current
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (chosen) tone.button else Color.Transparent).selectable(chosen, role = Role.RadioButton) { onMode(mode) }.padding(vertical = 15.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { BasicText(mode.label[lang], style = Type.strong.copy(color = if (chosen) tone.onButton else tone.text), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(9.sp, 16.sp, .5.sp)) }
        }
    }
    Gap(10.dp)
    Text(current?.detail?.get(lang) ?: t("Your own mix", "आफ्नै छनोट"), style = Type.small, color = tone.quiet)
}

// Says plainly what the permission allows before the phone asks for it.
@Composable
fun MessagesSetup(model: KavachModel, back: () -> Unit) {
    val context = LocalContext.current
    fun openAccess() {
        if (!context.launch(Access.page(context, Right.MESSAGES)) && !context.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) model.notice = NOT_ON_THIS_PHONE
    }
    fun turnOn() {
        model.settings.update { it.copy(messageGuard = true) }
        model.refresh()
        if (!MessageGuard.hasAccess(context)) openAccess()
    }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { turnOn() }
    val on = model.guards.messages

    Page(t("Message warnings", "सन्देशको चेतावनी"), back) {
        Panel(Hero) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Guard(if (on) Mood.CALM else Mood.ASLEEP, 116.dp) }
            Gap(14.dp)
            Text(
                if (on) t("Messages ON", "सन्देश चालु") else t("Allow notifications", "सूचना हेर्न दिनुहोस्"),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.head,
            )
        }
        Panel {
            Fact(t("Reads", "पढ्छ"), t("New SMS and chats", "नयाँ SMS र च्याट"))
            Fact(t("Sends", "पठाउँछ"), t("Nothing. Stays on phone.", "केही पठाउँदैन। फोनमै रहन्छ।"))
            Fact(t("Keeps", "राख्छ"), t("Only scams, in history", "ठगी मात्र, इतिहासमा"))
            Details { Fine(t("Messages that look like scams, in your history. You can turn that off. The newest message is remembered for up to an hour, so you can ask about it, and is not saved unless you do.", "ठगी जस्ता सन्देश, तपाईंको इतिहासमा। त्यो बन्द गर्न सकिन्छ। सोध्न मिलोस् भनेर सबैभन्दा नयाँ सन्देश बढीमा एक घण्टा सम्झन्छ, तपाईंले नजाँचे कतै राख्दैन।")); Fine(t("New notifications from SMS, WhatsApp, Messenger, Viber, Telegram, Instagram and email.", "SMS, WhatsApp, Messenger, Viber, Telegram, Instagram र इमेलका नयाँ सूचना।")) }
        }
        if (!on) {
            Pill(t("Turn it on", "चालु गर्नुहोस्"), {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else turnOn()
            }, Modifier.fillMaxWidth(), glyph = Glyph.POWER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Panel(SoftWarn) {
                Text(t("“Restricted setting”?", "“Restricted setting” भन्यो?"), style = Type.strong)
                Text(t("App info, three dots, Allow", "App info, तीन थोप्ला, Allow"), style = Type.body)
                Details { Fine(t("That happens when Kavach was not installed from the Play Store. Open App info, tap the three dots at the top, and choose “Allow restricted settings”.", "कवच Play Store बाट नराखेको भए यस्तो हुन्छ। App info खोल्नुहोस्, माथिका तीन थोप्ला थिच्नुहोस् र “Allow restricted settings” छान्नुहोस्।")) }
                Gap(14.dp)
                Pill(t("App info", "App info"), { context.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }, quiet = true, glyph = Glyph.SETTINGS)
            }
        }
    }
}

@Composable
private fun Fact(title: String, detail: String) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(title, style = Type.strong)
        Text(detail, style = Type.body, color = LocalTone.current.quiet)
    }
}

@Composable
fun PasswordScreen(back: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<Int?>(null) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Page(t("Password leaks", "पासवर्ड चुहावट"), back) {
        Panel {
            Field(password, { password = it.take(200); answer = null; failed = false }, t("Password to check", "जाँच्ने पासवर्ड"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), look = PasswordVisualTransformation())
            Gap(14.dp)
            Pill(if (busy) t("Checking", "जाँच्दैछ") else t("Check it", "जाँच्नुहोस्"), {
                busy = true
                scope.launch {
                    val times = LeakCheck.timesLeaked(password)
                    answer = times
                    failed = times == null
                    busy = false
                }
            }, Modifier.fillMaxWidth(), enabled = password.isNotEmpty() && !busy, glyph = Glyph.SEARCH)
        }
        if (failed) Panel(SoftWarn) { Text(t("No internet. Try again.", "इन्टरनेट छैन। फेरि प्रयास गर्नुहोस्।"), style = Type.strong) }
        answer?.let { times ->
            Panel(if (times > 0) SoftDanger else SoftSafe, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Guard(if (times > 0) Mood.CROSS else Mood.TICK, 84.dp)
                Gap(12.dp)
                val count = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN")).format(times)
                Text(if (times > 0) t("Leaked $count times", "$count पटक चुहिएको") else t("Not leaked", "चुहिएको छैन"), style = Type.title)
                Gap(6.dp)
                Text(if (times > 0) t("Change it now", "अहिल्यै फेर्नुहोस्") else t("Use it once only", "एक ठाउँमा मात्र राख्नुहोस्"), style = Type.body)
            }
        }
        Panel(padding = 18.dp) { Details(t("Password stays here", "पासवर्ड यहीँ रहन्छ"), Glyph.LOCK) { Fine(t("Your password stays on this phone. Kavach scrambles it and sends only the first 5 characters of the scrambled code to Have I Been Pwned, a public list of leaked passwords.", "तपाईंको पासवर्ड यही फोनमा रहन्छ। कवचले यसलाई कोडमा बदल्छ र त्यो कोडका पहिला ५ अक्षर मात्र चुहिएका पासवर्डको सार्वजनिक सूची Have I Been Pwned मा पठाउँछ।")) } }
    }
}

@Composable
fun BlockedScreen(model: KavachModel, back: () -> Unit) {
    val blocked by model.blocked.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }

    Page(t("Blocked numbers", "ब्लक गरिएका नम्बर"), back) {
        Panel {
            Field(input, { input = it.take(24) }, t("Phone number", "फोन नम्बर"), hint = "98XXXXXXXX", keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
            Gap(14.dp)
            Pill(t("Block it", "ब्लक गर्नुहोस्"), {
                val number = PhoneNumber.parse(input)
                if (number == null || number.type == PhoneNumber.Type.SHORT) model.notice = T("Not a full number.", "नम्बर पूरा छैन।")
                else {
                    model.block(number)
                    input = ""
                }
            }, Modifier.fillMaxWidth(), Glyph.BLOCK, enabled = input.isNotBlank())
        }
        if (!model.guards.calls) Panel(SoftWarn) { Text(t("Call blocking is OFF", "कल ब्लकिङ बन्द छ"), style = Type.strong) }
        if (blocked.isNotEmpty()) Panel {
            blocked.forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(row.display, Modifier.weight(1f), style = Type.lead)
                    RoundButton(Glyph.TRASH, t("Unblock ${row.display}", "${row.display} अनब्लक गर्नुहोस्"), { model.unblock(row.key) })
                }
            }
        }
        Text(t("Your contacts can always call", "सम्पर्कको फोन सधैं आउँछ"), Modifier.padding(horizontal = 4.dp), style = Type.small, color = LocalTone.current.quiet)
    }
}
