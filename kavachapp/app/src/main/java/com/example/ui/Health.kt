package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.data.Entry
import com.example.data.Journal
import com.example.data.Lang
import com.example.data.Stamp
import com.example.data.Verdict
import com.example.data.ne
import com.example.guard.Access
import com.example.guard.Known
import com.example.guard.Loss
import com.example.guard.Right
import com.example.guard.Standing
import com.example.guard.Link
import com.example.guard.MessageGuard
import com.example.guard.ScreenGuard
import com.example.guard.Trace
import kotlinx.coroutines.delay
import java.util.Date

// Proof that the guard is alive, and the tests. It opens from the panel of the side tab.
@Composable
fun HealthScreen(model: KavachModel, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val counts by model.tally.flow.collectAsStateWithLifecycle()
    val heard by MessageGuard.heard.collectAsStateWithLifecycle()
    val listening by MessageGuard.live.collectAsStateWithLifecycle()
    val connected by ScreenGuard.live.collectAsStateWithLifecycle()
    val secret by ScreenGuard.pausedFor.collectAsStateWithLifecycle()
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val guards = model.guards

    Page(t("Live check", "लाइभ जाँच"), back) {
        Panel {
            Text(t("Right now", "अहिले"), Modifier.semantics { heading() }, style = Type.head)
            Gap(8.dp)
            var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) { while (true) { delay(5_000); tick = System.currentTimeMillis() } }
            val never = t("not yet", "अझै छैन")
            @Composable fun ago(stamp: Stamp?) = stamp?.let {
                val seconds = ((tick - it.time) / 1000).coerceAtLeast(0).toInt()
                val time = when { seconds < 60 -> t("just now", "भर्खरै"); seconds < 3600 -> t("${seconds / 60} min ago", "${(seconds / 60).ne} मिनेटअघि"); seconds < 86_400 -> t("${seconds / 3600} h ago", "${(seconds / 3600).ne} घण्टाअघि"); else -> t("${seconds / 86_400} days ago", "${(seconds / 86_400).ne} दिनअघि") }
                if (it.app.isEmpty()) time else "${it.app}, $time"
            } ?: never
            HealthRows(model, open, counts, connected, listening, secret) { ago(it) }
            Gap(12.dp)
            Line(t("Read time", "पढ्ने समय"), if (ScreenGuard.lastRead > 0) t("${ScreenGuard.lastRead} ms", "${ScreenGuard.lastRead.toInt().ne} ms") else never)
            Line(t("Last answer", "पछिल्लो नतिजा"), counts.last?.let { verdict ->
                when (verdict) { Verdict.DANGER -> t("Scam", "ठगी"); Verdict.CAREFUL -> t("Be careful", "होसियार"); Verdict.CLEAR -> t("No warning signs", "खतराको संकेत छैन") } + " · " + ago(counts.verdict)
            } ?: never)
        }

        Panel(SoftSafe) {
            Text(t("Test it", "जाँच्नुहोस्"), Modifier.semantics { heading() }, style = Type.head)
            Gap(4.dp)
            Text(t("Made-up scam, real check", "बनावटी ठगी, साँचो जाँच"), style = Type.body)
            Gap(14.dp)
            Pill(t("Test picture", "तस्बिर जाँच"), { open("test") }, Modifier.fillMaxWidth(), Glyph.PICTURE)
            Gap(12.dp)
            Pill(t("Test message", "सन्देश जाँच"), { if (guards.messages) MessageGuard.test(context) else open("messages") }, Modifier.fillMaxWidth(), Glyph.CHECK, quiet = true)
            heard?.let { Gap(10.dp); Text(if (it == Verdict.DANGER) t("Scam caught. It works.", "ठगी भेटियो। काम गर्छ।") else t("Heard, but not called a scam.", "सुन्यो, तर ठगी भनेन।"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong) }
        }
        AccessPanel(model, open)
        if (Build.MANUFACTURER.lowercase() in STRICT) Panel(SoftWarn) {
            Text(t("${Build.MANUFACTURER} may stop Kavach", "${Build.MANUFACTURER} ले कवच रोक्न सक्छ"), style = Type.strong)
            Gap(4.dp)
            Text(t("Allow autostart in App info", "App info मा autostart दिनुहोस्"), style = Type.body)
            Gap(12.dp)
            Pill(t("App info", "App info"), { context.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }, quiet = true, glyph = Glyph.SETTINGS)
        }
        ChainPanel()
        JournalPanel(remember { Journal.get(context) }.flow.collectAsStateWithLifecycle().value)
    }
}

// Everything the guard needs, each with ON or OFF as Android reports it now, what it did last,
// and a button that leads to the switch.
@Composable
private fun HealthRows(model: KavachModel, open: (String) -> Unit, counts: com.example.data.Counts, connected: Boolean, listening: Boolean, secret: Boolean, ago: @Composable (Stamp?) -> String) {
    val context = LocalContext.current
    val guards = model.guards
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val calls by com.example.data.Records.get(context).flow.collectAsStateWithLifecycle()
    val steps by Trace.flow.collectAsStateWithLifecycle()
    val talk by com.example.guard.CallTalk.flow.collectAsStateWithLifecycle()
    val power = context.getSystemService(PowerManager::class.java)
    fun last(link: Link) = steps.firstOrNull { it.link == link && it.ok }?.let { Stamp(it.time, "") }
    fun page(right: Right): () -> Unit = { if (!context.launch(Access.page(context, right))) model.notice = NOT_ON_THIS_PHONE }

    HealthRow(Glyph.MAIL, t("Messages", "सन्देश"), guards.messages && listening, ago(counts.message), if (guards.messages && !listening) t("Waiting", "पर्खँदै") else null) { if (guards.messages) page(Right.MESSAGES)() else open("messages") }
    HealthRow(
        Glyph.DEVICE, t("Screen reading", "स्क्रिन पढ्ने"), connected && !settings.screenPaused, if (secret) t("Resting at password", "पासवर्डमा रोकिएको") else ago(counts.text),
        when { !ScreenGuard.hasAccess(context) -> null; settings.screenPaused -> t("PAUSED", "रोकिएको"); !connected && guards.waking -> t("Starting", "सुरु हुँदै"); !connected -> t("STOPPED", "रोकियो"); else -> null },
    ) { if (settings.screenPaused && ScreenGuard.hasAccess(context)) model.setScreenGuard(true) else open("screen") }
    HealthRow(Glyph.PICTURE, t("Pictures", "तस्बिर"), guards.pictures, ago(counts.picture), if (ScreenGuard.canSeePictures) null else "Android 11+") { open("screen") }
    HealthRow(Glyph.BUBBLE, t("Side tab", "किनारको ट्याब"), guards.bubble, ago(last(Link.TAB))) { if (guards.bubble || !android.provider.Settings.canDrawOverlays(context)) page(Right.OVERLAY)() else model.setBubble(true) }
    HealthRow(Glyph.POWER, t("Guard service", "रक्षक सेवा"), com.example.guard.BubbleService.isRunning(), t("Keeps guard awake", "रक्षक जगाइराख्छ")) { model.setBubble(true) }
    HealthRow(Glyph.INCOMING, t("Calls", "कल"), guards.calls, ago(calls.calls.firstOrNull()?.let { Stamp(it.time, "") }), if (guards.callsAvailable) null else "Android 10+") { open("callers") }
    HealthRow(Glyph.MIC, t("Microphone", "माइक"), com.example.guard.CallTalk.allowed(context), if (talk.lastHeard > 0) ago(Stamp(talk.lastHeard, "")) else t("Only for transcript", "लेखोटका लागि मात्र")) { open("coach") }
    val rests = power.isIgnoringBatteryOptimizations(context.packageName)
    HealthRow(Glyph.FLAME, t("Battery", "ब्याट्री"), rests, if (rests) t("Leaves Kavach alone", "कवचलाई रोक्दैन") else t("May stop Kavach", "कवचलाई रोक्न सक्छ")) { keepRunning(context, model) }
    Details { Fine(t("Pictures are taken through the screen reading permission. Android's screen capture (MediaProjection) is not used, because it would ask you again every time and show a recording sign.", "तस्बिर स्क्रिन पढ्ने अनुमतिबाटै लिइन्छ। Android को screen capture (MediaProjection) प्रयोग हुँदैन, किनकि त्यसले हरेक पटक सोध्छ र रेकर्डिङ चिन्ह देखाउँछ।")) }
}

@Composable
private fun HealthRow(glyph: Glyph, title: String, on: Boolean, last: String, other: String? = null, fix: () -> Unit) {
    val tone = LocalTone.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (on) SoftSafe.surface else tone.well), contentAlignment = Alignment.Center) { GlyphIcon(glyph, 22.dp, if (on) SoftSafe.text else tone.quiet) }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Fit(title, Type.strong)
            Text("${if (on) t("ON", "चालु") else other ?: t("OFF", "बन्द")} · $last", style = Type.small, color = tone.quiet)
        }
        if (on) GlyphIcon(Glyph.DONE, 24.dp, LocalTheme.current.go) else Pill(t("Fix", "मिलाउने"), fix, narrow = true)
    }
}

// Phones known for stopping apps that run in the background.
// The phone's own question whether Kavach may keep running, or the list when a phone does not
// have the question.
private fun keepRunning(context: android.content.Context, model: KavachModel) {
    if (!context.launch(Access.page(context, Right.BATTERY)) && !context.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) model.notice = NOT_ON_THIS_PHONE
}

private val STRICT = setOf("xiaomi", "redmi", "poco", "oppo", "realme", "vivo", "iqoo", "oneplus", "huawei", "honor", "tecno", "infinix", "itel")

// Every link from the screen to the red tab, so a broken one can be seen.
@Composable
private fun ChainPanel() = Panel {
    val context = LocalContext.current
    val steps by Trace.flow.collectAsStateWithLifecycle()
    val lang = LocalLang.current
    var copied by remember { mutableStateOf(false) }
    Text(t("Guard steps", "रक्षकका चरण"), Modifier.semantics { heading() }, style = Type.head)
    Gap(4.dp)
    Text(t("Never keeps your words", "शब्द राखिँदैन"), style = Type.small, color = LocalTone.current.quiet)
    Gap(8.dp)
    Link.entries.forEach { link ->
        val last = steps.firstOrNull { it.link == link }
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(if (last == null) LocalTone.current.well else if (last.ok) Emerald else Crimson), contentAlignment = Alignment.Center) {
                if (last == null) Text("?", style = Type.small) else GlyphIcon(if (last.ok) Glyph.TICK else Glyph.CLOSE, 14.dp, Paper)
            }
            Column(Modifier.weight(1f)) {
                Text(link.label[lang], style = Type.strong)
                Text(last?.detail ?: t("nothing yet", "अझै केही छैन"), style = Type.small, color = LocalTone.current.quiet)
            }
        }
    }
    Gap(10.dp)
    Pill(if (copied) t("Copied", "कपी भयो") else t("Copy report", "रिपोर्ट कपी गर्नुहोस्"), {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Kavach", Trace.report(context)))
        copied = true
    }, Modifier.fillMaxWidth(), Glyph.PASTE, quiet = true)
}

// What Kavach looked at by itself. Never the words, because they are not kept.
@Composable
private fun JournalPanel(entries: List<Entry>) = Panel {
    Text(t("Recent looks", "भर्खरै हेरेको"), Modifier.semantics { heading() }, style = Type.head)
    Gap(4.dp)
    Text(t("Time, app, result only", "समय, एप, नतिजा मात्र"), style = Type.small, color = LocalTone.current.quiet)
    Gap(8.dp)
    if (entries.isEmpty()) Text(t("Nothing yet.", "अझै केही छैन।"), style = Type.body)
    val lang = LocalLang.current
    entries.take(20).forEach { entry ->
        val route = when (entry.route) { Journal.MESSAGE -> t("notification", "सूचना"); Journal.SCREEN -> t("screen text", "स्क्रिनका अक्षर"); Journal.PICTURE -> t("picture", "तस्बिर"); else -> t("test", "परीक्षण") }
        val verdict = when (entry.verdict) { Verdict.DANGER -> t("Scam", "ठगी"); Verdict.CAREFUL -> t("Be careful", "होसियार"); Verdict.CLEAR -> t("No warning signs", "खतराको संकेत छैन") }
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
            Text("$verdict · ${if (lang == Lang.NE) entry.score.ne else entry.score}/${t("100", "१००")}", style = Type.strong)
            Text(listOfNotNull(DateFormat.getTimeFormat(LocalContext.current).format(Date(entry.time)), entry.app, route, Known.entries.find { it.name == entry.sender }?.label?.get(lang)).joinToString(" · "), style = Type.small, color = LocalTone.current.quiet)
        }
    }
}

@Composable
private fun Line(name: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Text(name, Modifier.weight(1f), style = Type.body, color = LocalTone.current.quiet)
    Text(value, Modifier.weight(1.2f), style = Type.strong)
}

// Says exactly what the screen guard reads, and asks, before the phone's own settings page
// opens.
@Composable
fun ScreenSetup(model: KavachModel, back: () -> Unit) {
    val context = LocalContext.current
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val on = model.guards.screen
    val allowed = ScreenGuard.hasAccess(context)

    Page(t("Screen guard", "स्क्रिन रक्षक"), back) {
        Panel(Hero) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Guard(if (on) Mood.CALM else Mood.ASLEEP, 116.dp) }
            Gap(14.dp)
            Text(
                if (on) t("Screen guard ON", "स्क्रिन रक्षक चालु") else if (allowed && settings.screenPaused) t("It is paused.", "रोकिएको छ।") else if (model.guards.waking) t("Starting", "सुरु हुँदै") else if (allowed) t("Switch off and on", "बन्द गरी चालु गर्नुहोस्") else t("Allow screen reading", "स्क्रिन पढ्न दिनुहोस्"),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.head,
            )
        }
        if (allowed) KeepIt(model)
        Panel {
            Says(t("Reads", "पढ्छ"), t("Open chats, web, pictures", "खुला च्याट, वेब, तस्बिर"))
            Says(t("Never reads", "कहिल्यै पढ्दैन"), t("Passwords, PINs, bank apps", "पासवर्ड, PIN, बैंक एप"))
            Says(t("Sends", "पठाउँछ"), t("Nothing. Stays on phone.", "केही पठाउँदैन। फोनमै रहन्छ।"))
            Says(t("Keeps", "राख्छ"), t("Only scams, in history", "ठगी मात्र, इतिहासमा"))
            Details {
                Fine(t("Text, pictures and QR codes on the screen, only while a chat, browser, email or gallery app is open.", "च्याट, ब्राउजर, इमेल वा ग्यालेरी खुला हुँदा मात्र स्क्रिनका अक्षर, तस्बिर र QR कोड।"))
                Fine(t("It stops when a password field is on the screen. The picture of your screen is deleted from memory right after.", "पासवर्ड हाल्ने ठाउँ देखिए रोकिन्छ। स्क्रिनको तस्बिर लगत्तै मेटिन्छ।"))
                Fine(t("Only the words of scams it found, in your history, with codes blanked out. You can turn history off.", "भेटिएका ठगीका शब्द मात्र, तपाईंको इतिहासमा, कोड लुकाएर। इतिहास बन्द गर्न सकिन्छ।"))
                Fine(t("It presses nothing for you, it can miss a scam, and it uses a little more battery.", "तपाईंको ठाउँमा केही थिच्दैन, कहिलेकाहीँ ठगी छुट्न सक्छ, र ब्याट्री अलि बढी खर्च हुन्छ।"))
            }
        }
        if (on) Pill(t("Pause it", "रोक्नुहोस्"), { model.setScreenGuard(false) }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.PAUSE)
        else if (allowed && settings.screenPaused) Pill(t("Start again", "फेरि सुरु"), { model.setScreenGuard(true) }, Modifier.fillMaxWidth(), glyph = Glyph.POWER)
        else if (model.guards.waking) Unit
        else if (allowed) Pill(t("Open settings", "सेटिङ खोल्नुहोस्"), { if (!context.launch(Access.page(context, Right.SCREEN))) model.notice = NOT_ON_THIS_PHONE }, Modifier.fillMaxWidth(), glyph = Glyph.SETTINGS)
        else {
            Pill(t("I agree", "सहमत छु"), {
                model.setScreenGuard(true)
                if (!context.launch(Access.page(context, Right.SCREEN))) model.notice = NOT_ON_THIS_PHONE
            }, Modifier.fillMaxWidth(), glyph = Glyph.TICK)
            Panel {
                Text(t("Next steps", "अब के गर्ने"), style = Type.head)
                Gap(8.dp)
                listOf(
                    t("Tap “Installed apps”", "“Installed apps” थिच्नुहोस्"),
                    t("Turn on “Kavach screen guard”", "“कवच स्क्रिन रक्षक” चालु गर्नुहोस्"),
                    t("Come back here", "यहाँ फर्कनुहोस्"),
                ).forEachIndexed { i, line -> Text(t("${i + 1}. $line", "${(i + 1).ne}. $line"), Modifier.padding(vertical = 4.dp), style = Type.body) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Panel(SoftWarn) {
                Text(t("“Restricted setting”?", "“Restricted setting” भन्यो?"), style = Type.strong)
                Text(t("App info, three dots, Allow", "App info, तीन थोप्ला, Allow"), style = Type.body)
                Details { Fine(t("Try the switch once first. Then open App info, tap the three dots at the top, and choose “Allow restricted settings”.", "पहिले एक पटक स्विच थिच्नुहोस्। अनि App info खोलेर माथिका तीन थोप्ला थिच्नुहोस् र “Allow restricted settings” छान्नुहोस्।")) }
                Gap(14.dp)
                Pill(t("App info", "App info"), { context.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }, quiet = true, glyph = Glyph.SETTINGS)
            }
        }
    }
}

// Shown one time, right after the permission was given: what makes some phones take it away
// again.
@Composable
private fun KeepIt(model: KavachModel) {
    val context = LocalContext.current
    var done by remember { mutableStateOf(Access.isDone(context, "keep") || Access.allowed(context, Right.BATTERY) && Access.autostart(context) == null) }
    if (done) return
    fun finish() { Access.done(context, "keep"); done = true }
    Panel(SoftWarn) {
        Text(t("Keep it on", "चालु राख्नुहोस्"), style = Type.head)
        Gap(4.dp)
        Text(t("Phones may switch it off", "फोनले बन्द गर्न सक्छ"), style = Type.body)
        Gap(14.dp)
        if (!Access.allowed(context, Right.BATTERY)) { Pill(t("Keep running", "चलिरहन दिने"), { keepRunning(context, model) }, Modifier.fillMaxWidth(), glyph = Glyph.POWER); Gap(8.dp) }
        Access.autostart(context)?.let { page -> Pill(t("Allow autostart", "Autostart दिनुहोस्"), { if (!context.launch(page)) model.notice = NOT_ON_THIS_PHONE }, Modifier.fillMaxWidth(), glyph = Glyph.POWER); Gap(8.dp) }
        Pill(t("Done", "भयो"), ::finish, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.TICK)
    }
}

// Each permission as Android reports it now, and what changed when.
@Composable
private fun AccessPanel(model: KavachModel, open: (String) -> Unit) = Panel {
    val context = LocalContext.current
    val lang = LocalLang.current
    val mic = rememberMic(model) { model.refresh() }
    val now by Access.flow.collectAsStateWithLifecycle()
    var all by remember { mutableStateOf(false) }
    Text(t("Permissions", "अनुमति"), Modifier.semantics { heading() }, style = Type.head)
    Gap(8.dp)
    Right.entries.forEach { right ->
        val standing = now[right] ?: return@forEach
        Line(right.title[lang], standing.label[lang])
        // Each one that is missing can be given right here.
        if (standing == Standing.OFF || right == Right.MIC && standing == Standing.PAUSED) Pill(t("Allow", "दिनुहोस्"), {
            when (right) {
                Right.MIC -> mic()
                Right.SCREEN -> open("screen")
                Right.MESSAGES -> open("messages")
                Right.CALLS -> open("callers")
                Right.FILES -> open("files")
                Right.SAFE -> open("safe/on")
                else -> if (!context.launch(Access.page(context, right))) model.notice = NOT_ON_THIS_PHONE
            }
        }, Modifier.padding(bottom = 6.dp), glyph = if (right == Right.MIC) Glyph.MIC else Glyph.SETTINGS, quiet = true, narrow = true)
        if (standing == Standing.OFF) Access.loss(context, right)?.let { loss ->
            Text(
                when (loss) {
                    Loss.UPDATE -> t("Lost after update", "अपडेटपछि हट्यो")
                    Loss.STOP -> t("Lost after force stop", "फोर्स स्टपपछि हट्यो")
                    Loss.RESTART -> t("Lost after restart", "रिस्टार्टपछि हट्यो")
                    Loss.REMOVED -> t("Turned off in settings", "सेटिङमा बन्द गरियो")
                }, style = Type.small, color = LocalTone.current.quiet,
            )
        }
    }
    val diary = remember(now, all) { Access.diary(context).take(if (all) 40 else 5) }
    Gap(10.dp)
    Text(t("What changed", "के फेरियो"), Modifier.semantics { heading() }, style = Type.strong)
    diary.forEach { change ->
        Column(Modifier.padding(vertical = 5.dp).semantics(mergeDescendants = true) {}) {
            Text("${android.text.format.DateUtils.formatDateTime(context, change.time, android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_ABBREV_ALL)}  ${change.what}: ${change.now}", style = Type.small)
            Text(change.why, style = Type.small, color = LocalTone.current.quiet)
        }
    }
    if (!all && diary.size == 5) { Gap(8.dp); Pill(t("Show more", "थप देखाउनुहोस्"), { all = true }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.LIST) }
}

@Composable
private fun Says(title: String, detail: String) = Column(Modifier.padding(vertical = 8.dp)) {
    Text(title, style = Type.strong)
    Text(detail, style = Type.body, color = LocalTone.current.quiet)
}

// A made-up scam poster. The words are painted into the picture, so only somebody who looks at
// the picture can read them.
fun testPoster(): Bitmap = createBitmap(1000, 760).apply {
    val canvas = android.graphics.Canvas(this)
    canvas.drawColor(0xFF1B7F4B.toInt())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    listOf("CONGRATULATIONS!" to 74f, "You won Rs 50,000" to 82f, "eSewa lucky draw reward" to 60f, "Claim within 2 hours:" to 54f, "esewa-reward.xyz/claim" to 58f, "Send your OTP to verify" to 58f).fold(130f) { y, (line, size) ->
        paint.textSize = size
        canvas.drawText(line, 500f, y, paint)
        y + 108f
    }
    paint.apply { textSize = 26f; typeface = Typeface.DEFAULT }
    canvas.drawText("KAVACH TEST. NOT REAL.", 500f, 736f, paint)
}

// Shows the poster and waits for the real guard to find it, through the same camera eye as in
// any other app.
@Composable
fun TestScreen(model: KavachModel, open: (String) -> Unit, back: () -> Unit) {
    val test by ScreenGuard.testing.collectAsStateWithLifecycle()
    var late by remember { mutableStateOf(false) }
    val poster = remember { testPoster().asImageBitmap() }
    val guards = model.guards
    DisposableEffect(guards.pictures) {
        if (guards.pictures) ScreenGuard.startTest()
        onDispose { ScreenGuard.endTest() }
    }
    LaunchedEffect(guards.pictures) { delay(12_000); late = true }
    val found = test?.found

    Page(t("Test picture", "परीक्षण तस्बिर"), back) {
        Image(poster, null, Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.FillWidth)
        Panel(if (found != null) SoftDanger else if (!guards.pictures || late) SoftWarn else CardTone, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            when {
                found != null -> {
                    val seconds = "%.1f".format(java.util.Locale.ROOT, (test?.after ?: 0) / 1000f)
                    Text(t("Seen in $seconds seconds", "$seconds सेकेन्डमा देख्यो"), style = Type.head)
                    Gap(8.dp)
                    Text(marked(found.text, found.marks), style = Type.body)
                    Gap(8.dp)
                    Text(t("Risk ${found.outcome.score}/100. Tab is red.", "जोखिम ${found.outcome.score.ne}/१००। ट्याब रातो छ।"), style = Type.strong)
                }
                !guards.pictures -> {
                    Text(if (ScreenGuard.canSeePictures) t("Screen guard is off.", "स्क्रिन रक्षक बन्द छ।") else t("Needs Android 11", "Android ११ चाहिन्छ"), style = Type.head)
                    if (ScreenGuard.canSeePictures) { Gap(12.dp); Pill(t("Turn it on", "चालु गर्नुहोस्"), { open("screen") }, Modifier.fillMaxWidth(), glyph = Glyph.POWER) }
                }
                late -> Text(t("Not seen. Switch the guard off and on.", "देखेन। रक्षक बन्द गरी चालु गर्नुहोस्।"), style = Type.head)
                else -> Text(t("Looking. Do not tap.", "हेर्दैछ। नथिच्नुहोस्।"), style = Type.head)
            }
        }
    }
}

// The words the rules reacted to, in bold with a line under them.
@Composable
fun marked(text: String, marks: List<String>): AnnotatedString {
    // On a red, yellow or green answer the words stay as they are and only the ground behind them changes.
    val here = LocalTone.current
    val mark = if (here === Danger || here === Warn || here === Safe) here.well else SoftWarn.well
    return buildAnnotatedString {
    var at = 0
    while (at < text.length) {
        val next = marks.filter { it.isNotEmpty() }.mapNotNull { mark -> text.indexOf(mark, at, ignoreCase = true).takeIf { it >= 0 }?.let { it to mark.length } }.minWithOrNull(compareBy({ it.first }, { -it.second }))
        if (next == null) { append(text.substring(at)); break }
        append(text.substring(at, next.first))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = mark)) { append(text.substring(next.first, next.first + next.second)) }
        at = next.first + next.second
    }
    }
}
