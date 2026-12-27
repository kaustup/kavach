package com.example.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.data.CallSign
import com.example.data.FamilyStore
import com.example.data.Member
import com.example.data.T
import com.example.data.Verdict
import com.example.data.ne
import com.example.guard.CallTalk
import com.example.guard.Cover
import com.example.guard.Mic
import com.example.guard.Panic
import com.example.guard.Talk
import com.example.guard.showCall
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// What the coach on top of the call can do.
class CoachActions(val family: () -> Unit = {}, val transcript: () -> Unit = {}, val tap: (CallSign) -> Unit = {})

// The caller card once somebody has answered a stranger: what never to say, and three words to
// tap when they are heard.
@Composable
fun CoachCard(talk: Talk, actions: CoachActions, onClose: () -> Unit, demo: Boolean = false) {
    var tip by remember { mutableStateOf(false) }
    val danger = talk.verdict == Verdict.DANGER
    SideCard(if (danger) Crimson else Amber) {
        CardHead(
            if (danger) t("ROKNUHOS!", "रोक्नुहोस्!") else t("OTP nadinu", "OTP नदिनुहोस्"),
            if (tip) t("Speaker ON. Family lai sunaunu.", "स्पिकर खोल्नुहोस्। परिवारलाई सुनाउनुहोस्।") else if (danger) t("Phone katnuhos.", "फोन काट्नुहोस्।") else t("Paisa nadinu.", "पैसा नदिनुहोस्।"),
            onClose, demo,
        ) { CardSign(if (danger) Verdict.DANGER else Verdict.CAREFUL) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(CallSign.OTP, CallSign.MONEY, CallSign.REMOTE).forEach { sign -> Heard(sign, sign in talk.signs, Modifier.weight(1f), 44) { actions.tap(sign) } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Small(Glyph.PEOPLE, t("Family", "परिवार"), actions.family, Modifier.weight(1f), filled = true)
            Small(Glyph.SOUND, t("Speaker", "स्पिकर"), { tip = !tip }, Modifier.weight(1f))
            Small(Glyph.MIC, t("Transcript", "लेखोट"), actions.transcript, Modifier.weight(1f))
            Small(Glyph.CLOSE, t("Bandha", "बन्द"), onClose, Modifier.weight(1f))
        }
    }
}

// An icon over its word, for four buttons side by side on a narrow card.
@Composable
private fun Small(glyph: Glyph, word: String, onClick: () -> Unit, modifier: Modifier, filled: Boolean = false) {
    val tone = LocalTone.current
    val source = remember { MutableInteractionSource() }
    val front = if (filled) tone.onButton else tone.text
    Column(
        modifier.press(source).height(56.dp).clip(RoundedCornerShape(16.dp)).background(if (filled) tone.button else tone.well).clickable(source, ripple(), role = Role.Button, onClick = onClick).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        GlyphIcon(glyph, 19.dp, front)
        BasicText(word, style = Type.strong.copy(color = front, textAlign = TextAlign.Center), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, 13.sp, .5.sp))
    }
}

// A word that can be tapped when the caller says it, and tapped again to take it back.
@Composable
private fun Heard(sign: CallSign, on: Boolean, modifier: Modifier, tall: Int = 56, onTap: () -> Unit) {
    val tone = LocalTone.current
    val shape = RoundedCornerShape(16.dp)
    val back = if (on) (if (sign.stop) Crimson else Amber) else tone.well
    val front = if (!on) tone.text else if (sign.stop) Color.White else Ink
    Row(
        modifier.height(tall.dp).clip(shape).background(back).then(if (on) Modifier else Modifier.border(1.dp, tone.line, shape)).toggleable(on, role = Role.Checkbox) { onTap() }.padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) GlyphIcon(Glyph.TICK, 16.dp, front)
        BasicText(sign.label[LocalLang.current], Modifier.weight(1f, fill = false), style = Type.strong.copy(color = front, textAlign = TextAlign.Center), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, 16.sp, .5.sp))
    }
}

// The coach with room: the words to tap, and the transcript for those who want one.
@Composable
fun CoachScreen(model: KavachModel, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val talk by CallTalk.flow.collectAsStateWithLifecycle()
    val family by FamilyStore.get(context).flow.collectAsStateWithLifecycle()
    var call by remember { mutableStateOf(CallTalk.talking(context)) }
    LaunchedEffect(Unit) { while (true) { call = CallTalk.talking(context); delay(1_000) } }
    // Without a call this was only practice, and nothing of it stays. The microphone never listens after the page is left.
    DisposableEffect(Unit) { onDispose { if (CallTalk.talking(context) || CallTalk.flow.value.over) CallTalk.rest() else CallTalk.forget() } }
    val verdict = talk.verdict
    val listen = rememberMic(model) { CallTalk.start(context) }
    // Whoever came for the transcript finds it first.
    var first by rememberSaveable { mutableStateOf(model.begin == "listen") }
    // Transcript was tapped on the card during a call. Whoever agreed before does not have to agree again.
    LaunchedEffect(model.begin) { if (model.begin == "listen") { model.begin = null; first = true; if (model.settings.now.listens && CallTalk.talking(context) && CallTalk.ready(context)) listen() } }
    val view = androidx.compose.ui.platform.LocalView.current
    val listening = talk.mic == Mic.LISTENING || talk.mic == Mic.SILENT || talk.mic == Mic.FETCHING
    DisposableEffect(listening) { view.keepScreenOn = listening; onDispose { view.keepScreenOn = false } }

    Page(t("Call coach", "कल सहायक"), back) {
        if (first) Transcript(model, talk, call, listen, open)
        Panel(when (verdict) { Verdict.DANGER -> Danger; Verdict.CAREFUL -> Warn; Verdict.CLEAR -> Hero }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Assertive }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Fit(when (verdict) { Verdict.DANGER -> t("Hang up now", "फोन काट्नुहोस्"); Verdict.CAREFUL -> t("Be careful", "होसियार"); Verdict.CLEAR -> t("Never give OTP", "OTP नदिनुहोस्") }, Type.title, Modifier.semantics { heading() })
                    Text(when (verdict) { Verdict.DANGER -> t("This is a scam sign.", "यो ठगीको संकेत हो।"); Verdict.CAREFUL -> t("Do not pay.", "पैसा नदिनुहोस्।"); Verdict.CLEAR -> t("Never pay a caller.", "फोनमा पैसा नदिनुहोस्।") }, style = Type.body)
                }
                Guard(when (verdict) { Verdict.DANGER -> Mood.CROSS; Verdict.CAREFUL -> Mood.WARN; Verdict.CLEAR -> Mood.CALM }, 78.dp)
            }
            if (verdict != Verdict.CLEAR) {
                Gap(18.dp)
                if (call) { Pill(t("Hang up", "फोन काट्ने"), { showCall(context) }, Modifier.fillMaxWidth(), Glyph.PHONE); Gap(12.dp) }
                Pill(family.primary?.let { t("Call ${it.name}", "${it.name} लाई फोन") } ?: t("Add family", "परिवार थप्ने"), { family.primary?.let { context.dial(it.number) } ?: open("family") }, Modifier.fillMaxWidth(), Glyph.PEOPLE, quiet = call)
                if (verdict == Verdict.DANGER) { Gap(12.dp); Pill(t("Panic", "प्यानिक"), { Panic.start(context) }, Modifier.fillMaxWidth(), Glyph.SIREN, quiet = true) }
            }
        }

        Panel {
            Text(t("They said?", "के भने?"), Modifier.semantics { heading() }, style = Type.head)
            Gap(4.dp)
            Text(if (call) t("Tap what you hear", "सुनेको शब्द थिच्नुहोस्") else t("No call. Practice only.", "कल छैन। अभ्यास मात्र।"), style = Type.body, color = LocalTone.current.quiet)
            Gap(16.dp)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CallSign.TAPS.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { sign -> Heard(sign, sign in talk.signs, Modifier.weight(1f)) { CallTalk.tap(context, sign) } } }
                }
            }
            val others = talk.signs - CallSign.TAPS.toSet()
            if (others.isNotEmpty()) { Gap(14.dp); Chips(others.map { it.label }) }
        }

        if (!first) Transcript(model, talk, call, listen, open)
    }
}

// Agrees to listening and asks Android for the microphone. A phone that does not ask any more
// opens its own page for it.
@Composable
internal fun rememberMic(model: KavachModel, then: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(RequestPermission()) { given ->
        com.example.guard.Access.check(context, "Kavach asked for the microphone")
        if (given) return@rememberLauncherForActivityResult then()
        val again = (context as? android.app.Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == true
        model.notice = if (again) T("Mic not allowed. Tap words.", "माइक अनुमति छैन। शब्द थिच्नुहोस्।") else T("Allow Microphone in App info.", "App info मा माइक दिनुहोस्।")
        if (!again) context.launch(com.example.guard.Access.page(context, com.example.guard.Right.MIC))
    }
    return {
        model.settings.update { it.copy(listens = true) }
        if (CallTalk.allowed(context)) then() else ask.launch(Manifest.permission.RECORD_AUDIO)
    }
}

// What was said, and everything the phone needs for that.
@Composable
private fun Transcript(model: KavachModel, talk: Talk, call: Boolean, listen: () -> Unit, open: (String) -> Unit) = Panel {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val listening = talk.mic == Mic.LISTENING || talk.mic == Mic.SILENT || talk.mic == Mic.FETCHING
    val ready = CallTalk.ready(context)
    val muted = CallTalk.muted(context)
    // Only when the phone cannot do it by itself, and only after a clear yes.
    val google = CallTalk.hasGoogle(context) && !settings.google && (!ready || talk.mic == Mic.NONE)
    Text(t("Transcript", "लेखोट"), Modifier.semantics { heading() }, style = Type.head)
    Gap(4.dp)
    Text(
        when {
            talk.over -> t("Call over. Deletes soon.", "कल सकियो। छिट्टै मेटिन्छ।")
            listening && muted -> t("Turn on Screen guard first", "पहिले स्क्रिन रक्षक खोल्नुहोस्")
            listening && call && !CallTalk.hearsCalls -> t("Calls need Android 13. Tap words.", "कलमा Android १३ चाहिन्छ। शब्द थिच्नुहोस्।")
            talk.mic == Mic.LISTENING -> t("Listening. Keep speaker ON.", "सुन्दै छ। स्पिकर खुला राख्नुहोस्।")
            talk.mic == Mic.FETCHING -> t("Getting voice pack. Needs internet.", "आवाज प्याक आउँदैछ। इन्टरनेट चाहिन्छ।")
            talk.mic == Mic.SILENT -> t("No sound. Turn speaker ON.", "आवाज आएन। स्पिकर खोल्नुहोस्।")
            google -> t("No offline voice here", "यहाँ अफलाइन आवाज छैन")
            talk.mic == Mic.NONE || !ready -> t("Not on this phone. Tap words.", "यो फोनमा छैन। शब्द थिच्नुहोस्।")
            settings.google -> t("Google voice, may use internet", "Google आवाज, इन्टरनेट चल्न सक्छ")
            else -> t("Stays on phone, no upload", "फोनमै बस्छ, अपलोड हुँदैन")
        },
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body, color = LocalTone.current.quiet,
    )
    if (talk.lines.isNotEmpty()) {
        Gap(14.dp)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LocalTone.current.well).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { talk.lines.takeLast(12).forEach { Text(it, style = Type.body) } }
        Gap(14.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill(t("Save", "राख्ने"), { scope.launch { CallTalk.keep(context); model.done(T("Saved on this phone.", "यही फोनमा राखियो।")) } }, Modifier.weight(1f), Glyph.TICK, quiet = true)
            Pill(t("Delete", "मेट्ने"), { CallTalk.forget() }, Modifier.weight(1f), Glyph.TRASH, quiet = true)
        }
    }
    if (!talk.over) {
        if (muted) { Gap(16.dp); Pill(t("Screen guard", "स्क्रिन रक्षक"), { open("screen") }, Modifier.fillMaxWidth(), Glyph.POWER) }
        if (google) {
            Gap(12.dp)
            Text(t("Google may get the sound", "आवाज Google मा जान सक्छ"), style = Type.strong)
            Gap(12.dp)
            Pill(t("Use Google voice", "Google आवाज चलाउने"), { model.settings.update { it.copy(google = true) }; listen() }, Modifier.fillMaxWidth(), Glyph.MIC)
        } else if (listening) { Gap(16.dp); Pill(t("Stop listening", "सुन्न रोक्ने"), { CallTalk.rest() }, Modifier.fillMaxWidth(), Glyph.PAUSE, quiet = muted) }
        else if (ready) {
            Gap(16.dp)
            Step(1, t("Turn speaker ON", "स्पिकर खोल्नुहोस्"))
            Step(2, t("I agree to listening", "सुन्न सहमत छु"))
            Gap(12.dp)
            Pill(t("Agree, start", "सहमत, सुरु"), listen, Modifier.fillMaxWidth(), Glyph.MIC)
        }
        if (settings.google) { Gap(12.dp); Pill(t("Stop Google voice", "Google आवाज रोक्ने"), { CallTalk.rest(); model.settings.update { it.copy(google = false) } }, Modifier.fillMaxWidth(), Glyph.CLOSE, quiet = true) }
    }
    Gap(8.dp)
    Details {
        Fine(t("No app can tap a call. Kavach listens through the microphone, so the speaker has to be ON, this page open and Screen guard ON. During calls it needs Android 13 or newer. Some phones still give no sound during a call. Then tap the words yourself.", "एपले कल सिधै सुन्न सक्दैन। कवचले माइकबाट सुन्छ, त्यसैले स्पिकर खुला, यही पृष्ठ खुला र स्क्रिन रक्षक चालु हुनुपर्छ। कलमा Android १३ वा नयाँ चाहिन्छ। केही फोनले कलमा आवाज दिँदैनन्। त्यस्तोमा शब्द आफैं थिच्नुहोस्।"))
        Fine(t("Kavach uses the phone's own offline recogniser, and then nothing is uploaded. Many phones have none. Only if you choose Google voice, Google turns the speech into words and may receive the sound over the internet. Kavach itself records no sound. Numbers and codes are blanked out. The words are deleted two minutes after the call unless you save them.", "कवचले फोनकै अफलाइन प्रणाली चलाउँछ, त्यसमा केही अपलोड हुँदैन। धेरै फोनमा यो हुँदैन। तपाईंले Google आवाज छाने मात्र Google ले बोली अक्षरमा बदल्छ र आवाज इन्टरनेटबाट पाउन सक्छ। कवच आफैंले आवाज रेकर्ड गर्दैन। अङ्क र कोड लुकाइन्छ। नराखे कल सकिएको दुई मिनेटमा मेटिन्छ।"))
        Fine(t("It can mishear, above all in Nepali. Tell the other person if the law where you are asks for it.", "यसले गलत सुन्न सक्छ, विशेष गरी नेपालीमा। कानुनले मागे अर्को पक्षलाई भन्नुहोस्।"))
    }
}

@Composable
private fun Step(number: Int, words: String) = Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(LocalTone.current.accent).padding(horizontal = 10.dp, vertical = 2.dp), contentAlignment = Alignment.Center) { Text(t("$number", number.ne), style = Type.strong, color = LocalTone.current.onAccent) }
    Text(words, style = Type.body)
}

// Ten minutes of calm: what to do now, and a few seconds before anything else is possible.
@Composable
fun PanicScreen(what: Cover, family: Member?, onFamily: () -> Unit, onHelp: () -> Unit, onContinue: () -> Unit, onEnd: () -> Unit) {
    var wait by remember { mutableIntStateOf(Panic.WAIT) }
    LaunchedEffect(Unit) { while (wait > 0) { delay(1000); wait-- } }
    val until by Panic.until.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); now = System.currentTimeMillis() } }
    val left = ((until - now + 59_999) / 60_000).toInt().coerceIn(0, 10)
    Surface(Danger) {
        Column(Modifier.fillMaxSize().background(Danger.surface).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Guard(Mood.CROSS, 120.dp)
                Fit(when (what) { Cover.START -> t("Stop. Breathe.", "रोकिनुहोस्।"); Cover.WALLET -> t("Do not pay", "नतिर्नुहोस्"); Cover.INSTALL -> t("Do not install", "इन्स्टल नगर्नुहोस्") }, Type.huge, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive })
                Text(t("Hang up. Give no OTP.", "फोन काट्नुहोस्। OTP नदिनुहोस्।"), style = Type.lead)
                if (left > 0) Text(t("$left min left", "${left.ne} मिनेट बाँकी"), style = Type.strong)
                Pill(family?.let { t("Call ${it.name}", "${it.name} लाई फोन") } ?: t("Add family", "परिवार थप्ने"), onFamily, Modifier.fillMaxWidth(), Glyph.PEOPLE)
                Pill(t("Get help", "मद्दत"), onHelp, Modifier.fillMaxWidth(), Glyph.HELP, quiet = true)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill(if (wait > 0) t("Wait $wait", "पर्ख ${wait.ne}") else t("Continue", "अघि बढ्ने"), onContinue, Modifier.weight(1f), Glyph.ARROW, quiet = true, enabled = wait == 0, narrow = true)
                    Pill(t("End panic", "अन्त्य"), onEnd, Modifier.weight(1f), Glyph.CLOSE, quiet = true, enabled = wait == 0, narrow = true)
                }
                Panel { Details { Fine(PANIC_LIMITS[LocalLang.current]) } }
            }
        }
    }
}

internal val PANIC_LIMITS = T(
    "For 10 minutes Kavach covers wallet, bank and install pages with this page. It needs the screen guard or usage access to notice them. It cannot freeze a bank, stop a payment or mute all calls. If money is gone, call your bank and the police.",
    "१० मिनेटसम्म कवचले वालेट, बैंक र इन्स्टल पृष्ठ यसैले ढाक्छ। थाहा पाउन स्क्रिन रक्षक वा usage access चाहिन्छ। यसले बैंक रोक्का गर्न, भुक्तानी रोक्न वा सबै कल मौन गर्न सक्दैन। पैसा गइसकेको भए बैंक र प्रहरीलाई फोन गर्नुहोस्।",
)

// Three ways to the same check. The camera only opens after "Scan".
@Composable
fun QrScreen(model: KavachModel, back: () -> Unit) {
    val scan = rememberQrScanner(model)
    val upload = rememberPicturePicker(model)
    val paste = rememberPaste(model)
    Page(t("QR check", "QR जाँच"), back) {
        Panel(Hero) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { GlyphIcon(Glyph.QR, 104.dp) }
            Gap(14.dp)
            Text(t("See who gets paid", "पैसा कसले पाउँछ?"), Modifier.fillMaxWidth(), style = Type.head, textAlign = TextAlign.Center)
        }
        Pill(t("Scan QR", "QR स्क्यान"), scan, Modifier.fillMaxWidth(), Glyph.QR)
        Pill(t("Upload QR", "QR अपलोड"), upload, Modifier.fillMaxWidth(), Glyph.UPLOAD, quiet = true)
        Pill(t("Paste QR text", "QR अक्षर टाँस्ने"), paste, Modifier.fillMaxWidth(), Glyph.PASTE, quiet = true)
        if (model.reading) Panel(SoftWarn) { Text(t("Reading picture", "तस्बिर पढ्दैछ"), style = Type.strong) }
        Panel { Details {
            Fine(t("All three ways use the same check, so the same QR gives the same answer. Pinch to zoom in the scanner. If a photo is blurred, take a closer one in good light.", "तीनै तरिकाले एउटै जाँच गर्छ, त्यसैले नतिजा उस्तै हुन्छ। स्क्यानरमा दुई औंलाले ठूलो पार्नुहोस्। फोटो धमिलो भए उज्यालोमा नजिकबाट खिच्नुहोस्।"))
            Fine(t("Kavach cannot know every shop. Always compare the name on the screen with the shop.", "कवचले सबै पसल चिन्दैन। स्क्रिनको नाम पसलसँग सधैं दाँज्नुहोस्।"))
        } }
    }
}
