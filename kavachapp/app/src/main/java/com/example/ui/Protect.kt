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
import com.example.data.HABITS
import com.example.data.Mode
import com.example.data.PhoneNumber
import com.example.data.Shared
import com.example.data.T
import com.example.data.Verdict
import com.example.data.ne
import com.example.guard.CallBlocking
import com.example.guard.LeakCheck
import com.example.guard.MessageGuard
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

    Page(t("Protect", "सुरक्षा"), tabs = true) {
        Panel(if (guards.messages) Sky else CardTone, padding = 16.dp) {
            ActionRow(
                Glyph.CHECK, t("Message warnings", "सन्देशको चेतावनी"), t("Warns you when a new SMS or chat looks like a scam.", "नयाँ SMS वा च्याट ठगी जस्तो देखिए सचेत गराउँछ।"),
                { if (guards.messages) { model.settings.update { it.copy(messageGuard = false) }; model.refresh() } else open("messages") }, guards.messages,
            )
        }
        Panel(if (guards.calls) Sky else CardTone, padding = 16.dp) {
            if (guards.callsAvailable) {
                ActionRow(
                    Glyph.PHONE, t("Call blocking", "कल ब्लकिङ"), t("Stops calls from numbers you block.", "तपाईंले ब्लक गरेका नम्बरको फोन रोक्छ।"),
                    {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !guards.calls) calls.launch(CallBlocking.request(context))
                        // Android only lets the person hand this job back, in its own settings.
                        else if (!context.launch(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))) model.notice = NOT_ON_THIS_PHONE
                    },
                    guards.calls,
                )
                if (guards.calls) {
                    ActionRow(Glyph.BLOCK, t("Block hidden numbers", "लुकाइएका नम्बर रोक्ने"), t("Callers who hide who they are.", "नम्बर लुकाएर गर्नेहरू।"), { model.settings.update { it.copy(blockHidden = !it.blockHidden) } }, settings.blockHidden)
                    ActionRow(Glyph.PHONE, t("Silence foreign numbers", "विदेशी नम्बर मौन गर्ने"), t("They do not ring, but stay in your call log. Keep this off if family calls from abroad.", "घण्टी बज्दैन तर कल सूचीमा रहन्छ। परिवार विदेशमा भए बन्द राख्नुहोस्।"), { model.settings.update { it.copy(silenceForeign = !it.silenceForeign) } }, settings.silenceForeign)
                }
            } else {
                Text(t("Call blocking needs Android 10 or newer.", "कल ब्लकिङका लागि Android १० वा नयाँ चाहिन्छ।"), style = Type.body)
            }
            ActionRow(Glyph.BLOCK, t("Blocked numbers", "ब्लक गरिएका नम्बर"), if (blocked.isEmpty()) t("None yet", "अहिले छैन") else t("${blocked.size} on your list", "सूचीमा ${blocked.size.ne}"), { open("blocked") })
        }
        Panel(if (settings.pause && guards.messages && guards.calls) Sky else CardTone, padding = 16.dp) {
            val ready = guards.messages && guards.calls
            ActionRow(
                Glyph.SHIELD, t("Scam call stop", "ठगी कल रोक"),
                if (ready) t("Covers the screen if a code arrives while a stranger is on the phone.", "अपरिचित फोनमा हुँदा कोड आए स्क्रिन ढाकेर रोक्छ।") else t("Turn on message warnings and call blocking first.", "पहिले सन्देश चेतावनी र कल ब्लकिङ चालु गर्नुहोस्।"),
                { if (ready) model.settings.update { it.copy(pause = !it.pause) } else model.notice = T("Turn on message warnings and call blocking first.", "पहिले सन्देश चेतावनी र कल ब्लकिङ चालु गर्नुहोस्।") }, settings.pause && ready,
            )
            if (ready && settings.pause) {
                if (!Settings.canDrawOverlays(context)) ActionRow(Glyph.BUBBLE, t("Allow the full screen", "पूरा स्क्रिन अनुमति"), t("Without it you only get a notification.", "नभए सूचना मात्र आउँछ।"), { overlayForPause.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null))) })
                ActionRow(
                    Glyph.DEVICE, t("Notice wallet apps too", "वालेट एप पनि हेर्ने"), t("Sees which app is open, only during and just after a stranger's call.", "अपरिचितको कलको बेला र लगत्तै मात्र कुन एप खुला छ हेर्छ।"),
                    { if (!context.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))) model.notice = NOT_ON_THIS_PHONE }, model.wallets,
                )
            }
        }
        Panel(padding = 18.dp) {
            Text(t("Family number", "परिवारको नम्बर"), style = Type.head)
            Text(t("The person to ask when something feels wrong. Kavach puts them one tap away.", "शंका लाग्दा सोध्ने मान्छे। कवचले एक थिचाइमै फोन गर्न दिन्छ।"), style = Type.small, color = LocalTone.current.quiet)
            Gap(12.dp)
            Field(settings.family, { typed -> model.settings.update { it.copy(family = typed.filter { c -> c.isDigit() || c == '+' }.take(16)) } }, t("Family number to call", "परिवारको फोन नम्बर"), hint = "98XXXXXXXX", showLabel = false, keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
        }
        if (guards.on > 0) Panel(padding = 18.dp) { Modes(settings) { mode -> model.settings.update(mode::put) } }
        Panel(if (guards.bubble) Sky else CardTone, padding = 16.dp) {
            ActionRow(
                Glyph.BUBBLE, t("Floating guard", "तैरिने रक्षक"), t("Sits on top of other apps. Tap it for three big buttons, drag it down to remove it.", "अरू एपमाथि बस्छ। तीन ठूला बटनका लागि थिच्नुहोस्, हटाउन तल तान्नुहोस्।"),
                {
                    if (guards.bubble) model.setBubble(false)
                    else if (Settings.canDrawOverlays(context)) model.setBubble(true)
                    else overlay.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null)))
                },
                guards.bubble,
            )
        }
        if (Shared.available) Panel(if (settings.shared) Sky else CardTone, padding = 16.dp) {
            ActionRow(
                Glyph.SHARE, t("Shared warnings", "साझा चेतावनी"), t("Warns you about scams other people reported. What you check stays on your phone.", "अरूले रिपोर्ट गरेका ठगीबारे सचेत गराउँछ। तपाईंले जाँचेको कुरा फोनमै रहन्छ।"),
                { model.setShared(!settings.shared) }, settings.shared,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val problems = model.findings?.count { !it.ok }
            Panel(if (problems == 0) Sky else Butter, Modifier.weight(1f), { open("phone") }, 18.dp) {
                GlyphIcon(Glyph.DEVICE, 28.dp)
                Gap(26.dp)
                Text(t("Phone check-up", "फोन जाँच"), style = Type.lead)
                Text(
                    when (problems) { null -> t("Looking", "हेर्दैछ"); 0 -> t("Nothing to fix", "सबै ठीक छ"); 1 -> t("1 thing to look at", "१ कुरा हेर्नुहोस्"); else -> t("$problems things to look at", "${problems.ne} कुरा हेर्नुहोस्") },
                    style = Type.small, color = LocalTone.current.quiet,
                )
            }
            Panel(Blue, Modifier.weight(1f), { open("password") }, 18.dp) {
                GlyphIcon(Glyph.KEY, 28.dp)
                Gap(26.dp)
                Text(t("Password leaks", "पासवर्ड चुहावट"), style = Type.lead)
                Text(t("Is yours on a list?", "तपाईंको सूचीमा छ?"), style = Type.small, color = LocalTone.current.quiet)
            }
        }
    }
}

/** How strict the guard is, in three steps. */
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
    Text(current?.detail?.get(lang) ?: t("Your own mix of switches.", "तपाईंको आफ्नै छनोट।"), style = Type.small, color = tone.quiet)
}

/** Says plainly what the permission allows before the phone asks for it. */
@Composable
fun MessagesSetup(model: KavachModel, back: () -> Unit) {
    val context = LocalContext.current
    fun openAccess() {
        val direct = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, MessageGuard.component(context).flattenToString())
        } else null
        if ((direct == null || !context.launch(direct)) && !context.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) model.notice = NOT_ON_THIS_PHONE
    }
    fun turnOn() {
        model.settings.update { it.copy(messageGuard = true) }
        model.refresh()
        if (!MessageGuard.hasAccess(context)) openAccess()
    }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { turnOn() }
    val on = model.guards.messages

    Page(t("Message warnings", "सन्देशको चेतावनी"), back) {
        Panel(Night) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Guard(if (on) Mood.CALM else Mood.ASLEEP, 116.dp) }
            Gap(14.dp)
            Text(
                if (on) t("It is on. Kavach will warn you.", "चालु छ। कवचले सचेत गराउँछ।") else t("Kavach needs to see your notifications.", "कवचलाई तपाईंका सूचना हेर्न दिनुपर्छ।"),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.head,
            )
        }
        Panel {
            Fact(t("What it reads", "के पढ्छ"), t("New notifications from SMS, WhatsApp, Messenger, Viber, Telegram, Instagram and email.", "SMS, WhatsApp, Messenger, Viber, Telegram, Instagram र इमेलका नयाँ सूचना।"))
            Fact(t("Where it goes", "कहाँ जान्छ"), t("Nowhere. The check runs on this phone.", "कतै जाँदैन। जाँच यही फोनमा हुन्छ।"))
            Fact(t("What it keeps", "के राख्छ"), t("Messages that look like scams, in your history. You can turn that off. The newest message is remembered for up to an hour, so you can ask about it, and is not saved unless you do.", "ठगी जस्ता सन्देश, तपाईंको इतिहासमा। त्यो बन्द गर्न सकिन्छ। सोध्न मिलोस् भनेर सबैभन्दा नयाँ सन्देश बढीमा एक घण्टा सम्झन्छ, तपाईंले नजाँचे कतै राख्दैन।"))
        }
        if (!on) {
            Pill(t("Turn it on", "चालु गर्नुहोस्"), {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else turnOn()
            }, Modifier.fillMaxWidth())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Panel(Butter) {
                Text(t("Does the phone say “Restricted setting”?", "फोनले “Restricted setting” भन्यो?"), style = Type.strong)
                Gap(4.dp)
                Text(t("That happens when Kavach was not installed from the Play Store. Open App info, tap the three dots at the top, and choose “Allow restricted settings”.", "कवच Play Store बाट नराखेको भए यस्तो हुन्छ। App info खोल्नुहोस्, माथिका तीन थोप्ला थिच्नुहोस् र “Allow restricted settings” छान्नुहोस्।"), style = Type.body)
                Gap(14.dp)
                Pill(t("Open App info", "App info खोल्नुहोस्"), { context.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }, quiet = true)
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
fun PhoneScreen(model: KavachModel, back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val findings = model.findings.orEmpty()

    Page(t("Phone check-up", "फोन जाँच"), back) {
        findings.filter { !it.ok }.forEach { finding ->
            Panel(Butter) {
                Text(finding.title[lang], style = Type.head)
                Gap(6.dp)
                Text(finding.detail[lang], style = Type.body)
                finding.fix?.let { fix ->
                    Gap(16.dp)
                    Pill(t("Open settings", "सेटिङ खोल्नुहोस्"), { if (!context.launch(fix) && !context.launch(Intent(Settings.ACTION_SETTINGS))) model.notice = NOT_ON_THIS_PHONE })
                }
            }
        }
        val fine = findings.filter { it.ok }
        if (fine.isNotEmpty()) Panel {
            Text(t("All good", "सबै ठीक"), style = Type.head)
            Gap(6.dp)
            fine.forEach {
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    VerdictTile(Verdict.CLEAR)
                    Column {
                        Text(it.title[lang], style = Type.strong)
                        Text(it.detail[lang], style = Type.small, color = LocalTone.current.quiet)
                    }
                }
            }
        }
        Panel {
            Text(t("Only you know these", "यी तपाईंलाई मात्र थाहा छ"), style = Type.head)
            Gap(6.dp)
            HABITS.forEach { habit ->
                val on = habit.id in settings.habits
                ActionRow(Glyph.SHIELD, habit.title[lang], habit.help[lang], { model.settings.update { it.copy(habits = if (on) it.habits - habit.id else it.habits + habit.id) } }, on)
            }
        }
        Text(t("Kavach checks settings and apps with an icon. It is not an antivirus.", "कवचले सेटिङ र आइकन भएका एप मात्र जाँच्छ। यो एन्टिभाइरस होइन।"), Modifier.padding(horizontal = 8.dp), style = Type.small, color = LocalTone.current.quiet)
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
            }, Modifier.fillMaxWidth(), enabled = password.isNotEmpty() && !busy)
        }
        if (failed) Panel(Butter) { Text(t("Could not reach the list. Check your internet and try again.", "सूचीसम्म पुग्न सकिएन। इन्टरनेट जाँचेर फेरि प्रयास गर्नुहोस्।"), style = Type.strong) }
        answer?.let { times ->
            Panel(if (times > 0) Coral else Sky, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Guard(if (times > 0) Mood.CROSS else Mood.TICK, 84.dp, fill = Paper)
                Gap(12.dp)
                val count = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN")).format(times)
                Text(if (times > 0) t("Leaked $count times", "$count पटक चुहिएको") else t("Not in any known leak", "कुनै थाहा भएको चुहावटमा छैन"), style = Type.title)
                Gap(6.dp)
                Text(if (times > 0) t("Stop using it everywhere, starting with your email.", "सबैतिर प्रयोग गर्न छोड्नुहोस्, पहिले इमेलबाट सुरु गर्नुहोस्।") else t("Good. Still use it in one place only.", "राम्रो। तैपनि एउटै ठाउँमा मात्र प्रयोग गर्नुहोस्।"), style = Type.body)
            }
        }
        Text(
            t("Your password stays on this phone. Kavach scrambles it and sends only the first 5 characters of the scrambled code to Have I Been Pwned, a public list of leaked passwords.", "तपाईंको पासवर्ड यही फोनमा रहन्छ। कवचले यसलाई कोडमा बदल्छ र त्यो कोडका पहिला ५ अक्षर मात्र चुहिएका पासवर्डको सार्वजनिक सूची Have I Been Pwned मा पठाउँछ।"),
            Modifier.padding(horizontal = 8.dp), style = Type.small, color = LocalTone.current.quiet,
        )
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
                if (number == null || number.type == PhoneNumber.Type.SHORT) model.notice = T("That is not a full phone number.", "यो पूरा फोन नम्बर होइन।")
                else {
                    model.block(number)
                    input = ""
                }
            }, Modifier.fillMaxWidth(), Glyph.BLOCK, enabled = input.isNotBlank())
        }
        if (!model.guards.calls) Panel(Butter) { Text(t("Call blocking is off, so these numbers can still ring. Turn it on under Protect.", "कल ब्लकिङ बन्द छ, त्यसैले यी नम्बरबाट फोन आउन सक्छ। सुरक्षा पृष्ठमा चालु गर्नुहोस्।"), style = Type.strong) }
        if (blocked.isNotEmpty()) Panel {
            blocked.forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(row.display, Modifier.weight(1f), style = Type.lead)
                    RoundButton(Glyph.TRASH, t("Unblock ${row.display}", "${row.display} अनब्लक गर्नुहोस्"), { model.unblock(row.key) })
                }
            }
        }
        Text(t("Your contacts always get through. Android does not ask Kavach about them.", "तपाईंका कन्ट्याक्टको फोन सधैं आउँछ। Android ले तिनबारे कवचलाई सोध्दैन।"), Modifier.padding(horizontal = 8.dp), style = Type.small, color = LocalTone.current.quiet)
    }
}
