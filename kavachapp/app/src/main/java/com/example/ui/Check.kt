package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.data.Engine
import com.example.data.FamilyStore
import com.example.data.Kind
import com.example.data.Lang
import com.example.data.PhoneNumber
import com.example.data.Scanner
import com.example.data.Shared
import com.example.data.Subject
import com.example.data.T
import com.example.data.defused
import com.example.data.Verdict
import com.example.data.ne
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

@Composable
fun rememberPicturePicker(model: KavachModel): () -> Unit {
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { picture -> picture?.let(model::checkPicture) }
    return { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
}

// Google's own scanner does the looking, so Kavach needs no camera permission.
@Composable
fun rememberQrScanner(model: KavachModel): () -> Unit {
    val context = LocalContext.current
    return {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { code -> code.rawValue?.let(model::check) }
            .addOnFailureListener { model.notice = T("Scanner not ready. Use a screenshot.", "स्क्यानर तयार छैन। स्क्रिनसट लिनुहोस्।") }
    }
}

private val SAMPLES = listOf(
    T("KYC text", "KYC सन्देश") to T("Dear customer, your eSewa KYC has expired. Your account will be blocked today. Update now: http://esewa-kyc.top/verify", "प्रिय ग्राहक, तपाईंको eSewa KYC सकियो। खाता आजै बन्द हुन्छ। तुरुन्त अपडेट गर्नुहोस्: http://esewa-kyc.top/verify"),
    T("Job offer", "जागिर") to T("Part time job! Earn Rs 5000 daily from home. Registration fee Rs 500. Message us on Telegram.", "घरमै बसेर दैनिक कमाइ रु ५०००! दर्ता दस्तुर रु ५०० मात्र। Message us on Telegram."),
    T("Real one", "साँचो") to T("Your OTP is 482913. Do not share it with anyone.", "तपाईंको OTP 482913 हो। कसैलाई नदिनुहोस्।"),
)

// The examples on the check page. Trying one is not counted as a real check.
fun isSample(text: String) = SAMPLES.any { (_, sample) -> text.trim() == sample.en || text.trim() == sample.ne }

@Composable
fun CheckScreen(model: KavachModel, open: (String) -> Unit) {
    val checks by model.checks.collectAsStateWithLifecycle()
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val lang = LocalLang.current
    val picture = rememberPicturePicker(model)
    val qr = rememberQrScanner(model)
    val paste = rememberPaste(model)
    LaunchedEffect(model.begin) {
        val begin = model.begin?.takeIf { it == "qr" || it == "picture" } ?: return@LaunchedEffect
        model.begin = null
        if (begin == "qr") qr() else picture()
    }

    Page(t("Check it", "जाँच्नुहोस्"), tabs = true) {
        Panel(padding = 18.dp) {
            Field(
                model.draft, { model.draft = it.take(Scanner.MAX_LENGTH) }, t("Message, link or number", "सन्देश, लिंक वा नम्बर"),
                hint = t("Message, link or number", "सन्देश, लिंक वा नम्बर"), lines = 5, showLabel = false,
            )
            Gap(12.dp)
            if (model.draft.isBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill(t("Paste", "टाँस्ने"), paste, Modifier.weight(1f), Glyph.PASTE)
                    RoundButton(Glyph.UPLOAD, t("Check a screenshot", "स्क्रिनसट जाँच्नुहोस्"), picture, Modifier.padding(5.dp))
                    RoundButton(Glyph.QR, t("Check a QR code", "QR कोड जाँच्नुहोस्"), { open("qr") }, Modifier.padding(5.dp))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill(t("Check it", "जाँच्नुहोस्"), { model.check(model.draft) }, Modifier.weight(1f), glyph = Glyph.SEARCH)
                    Pill(t("Clear", "मेट्नुहोस्"), { model.draft = "" }, quiet = true, glyph = Glyph.CLOSE)
                }
            }
        }
        if (model.reading) {
            Panel(SoftWarn) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Ink)
                    Text(t("Reading picture", "तस्बिर पढ्दैछ"), style = Type.strong)
                }
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(t("Try one:", "नमुना:"), style = Type.small, color = LocalTone.current.quiet)
            SAMPLES.forEach { (name, text) ->
                Text(name[lang], Modifier.clip(CircleShape).background(LocalTone.current.well).clickable(role = Role.Button) { model.draft = text[lang] }.padding(horizontal = 16.dp, vertical = 12.dp), style = Type.strong)
            }
        }

        Panel(padding = 18.dp) {
            Text(t("History", "इतिहास"), Modifier.padding(start = 4.dp), style = Type.head)
            Gap(6.dp)
            if (checks.isEmpty()) {
                Text(
                    if (settings.keepHistory) t("No checks yet.", "अझै जाँच छैन।") else t("History is off.", "इतिहास बन्द छ।"),
                    Modifier.padding(4.dp), style = Type.body, color = LocalTone.current.quiet,
                )
            }
            val clock = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.forLanguageTag(if (lang == Lang.NE) "ne" else "en"))
            checks.take(30).forEach { check ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { model.check(check.text, save = false) }.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    VerdictTile(check.verdict)
                    Column(Modifier.weight(1f)) {
                        Text(check.text.replace('\n', ' '), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (check.source.isEmpty()) clock.format(Date(check.time)) else t("Caught in ${check.source}", "${check.source} मा भेटियो"), style = Type.small, color = LocalTone.current.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    RoundButton(Glyph.TRASH, t("Delete", "मेट्नुहोस्"), { model.deleteCheck(check.id) }, back = LocalTone.current.surface)
                }
            }
        }
    }
}

// The risk score as a bar, with the points where it turns suspicious and dangerous.
@Composable
private fun RiskBar(score: Int) {
    val tone = LocalTone.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("Risk $score/100", "जोखिम ${score.ne}/१००"), style = Type.strong)
        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(tone.well, cornerRadius = round)
            drawRoundRect(tone.text, size = Size(maxOf(size.height, size.width * score / 100f), size.height), cornerRadius = round)
            listOf(Engine.SUSPICIOUS, Engine.SCAM).forEach { drawCircle(if (score >= it) tone.surface else tone.text, size.height * .18f, Offset(size.width * it / 100f, size.height / 2)) }
        }
    }
}

// Reports what was checked to other Kavach users, after showing exactly what is sent.
@Composable
private fun WarnOthers(model: KavachModel, subjects: List<Subject>) {
    val context = LocalContext.current
    var asking by remember(subjects) { mutableStateOf(false) }
    var done by remember(subjects) { mutableStateOf(subjects.all { Shared.hasReported(context, it) }) }
    if (done) return Pill(t("Reported", "रिपोर्ट भयो"), {}, Modifier.fillMaxWidth(), Glyph.TICK, quiet = true, enabled = false)
    if (!asking) return Pill(t("Report scam", "ठगी रिपोर्ट"), { asking = true }, Modifier.fillMaxWidth(), Glyph.FLAG, quiet = true)
    Panel {
        Text(t("Is this a scam?", "यो ठगी हो?"), Modifier.semantics { heading() }, style = Type.head)
        Gap(10.dp)
        subjects.forEach { Text(defused(it.value.removePrefix("+977")), style = Type.strong) }
        Gap(10.dp)
        Text(t("Hash only. Never your message.", "ह्यास मात्र। सन्देश जाँदैन।"), style = Type.body, color = LocalTone.current.quiet)
        Details { Fine(t("Kavach sends a scrambled code of this. Not your message, name or number. Others are warned once enough people report the same thing.", "कवचले यसको कोड मात्र पठाउँछ। तपाईंको सन्देश, नाम वा नम्बर होइन। धेरैले उही कुरा रिपोर्ट गरेपछि अरूलाई चेतावनी जान्छ।")) }
        Gap(16.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill(if (model.reporting) t("Sending", "पठाउँदै") else t("Yes, report", "हो, रिपोर्ट"), { model.report(subjects) { done = true } }, Modifier.weight(1f), enabled = !model.reporting, glyph = Glyph.FLAG)
            Pill(t("Cancel", "रद्द"), { asking = false }, quiet = true, glyph = Glyph.CLOSE)
        }
    }
}

@Composable
fun Result(model: KavachModel, open: (String) -> Unit, back: () -> Unit) {
    val checked = model.checked ?: return back()
    val outcome = checked.outcome
    val context = LocalContext.current
    val lang = LocalLang.current
    val number = outcome.number
    val official = outcome.official != null

    Surface(outcome.verdict.tone) {
        val tone = LocalTone.current
        Page(onBack = back) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Fit(outcome.headline[lang], Type.huge, Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Assertive }, lines = 2)
                Guard(when (outcome.verdict) { Verdict.DANGER -> Mood.CROSS; Verdict.CAREFUL -> Mood.WARN; Verdict.CLEAR -> Mood.TICK }, 112.dp)
            }
            outcome.payment?.let { payment ->
                Panel(modifier = Modifier.flip(checked, 120)) {
                    Text(t("This QR pays", "यो QR ले तिर्छ"), style = Type.small, color = LocalTone.current.quiet)
                    Text(payment.name?.ifBlank { null } ?: t("No name", "नाम छैन"), style = Type.title)
                    Gap(10.dp)
                    val amount = payment.amount?.let { NumberFormat.getInstance(Locale.forLanguageTag("en-IN")).format(it) }
                    Text(amount?.let { t("Rs $it", "रु. $it") } ?: t("No amount set", "रकम तोकिएको छैन"), style = if (amount != null) Type.title else Type.strong)
                    val account = payment.account?.takeLast(4)?.let { t("account ending $it", "खाताको अन्त्य $it") }
                    Text(listOfNotNull(payment.city, payment.network, account).joinToString(", "), style = Type.small, color = LocalTone.current.quiet)
                    if (outcome.verdict != Verdict.DANGER && !payment.name.isNullOrBlank()) {
                        Gap(16.dp)
                        Text(t("Is this the shop?", "पसल यही हो?"), style = Type.strong)
                        Gap(10.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Pill(t("Yes", "हो"), { model.notice = T("Good. Check amount too.", "ठीक। रकम पनि हेर्नुहोस्।") }, Modifier.weight(1f), Glyph.TICK, quiet = true)
                            Pill(t("No", "होइन"), { model.wrongShop() }, Modifier.weight(1f), Glyph.CLOSE, quiet = true)
                        }
                    }
                }
            }
            if (outcome.score > 0) RiskBar(outcome.score)
            if (outcome.payment == null) Text(
                number?.display ?: checked.text, Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(tone.well).padding(18.dp),
                style = if (number != null) Type.head else Type.body, maxLines = 5, overflow = TextOverflow.Ellipsis,
            )
            if (official && number == null) {
                Panel { Text(t("Real ${outcome.official} link", "साँचो ${outcome.official} लिंक"), style = Type.strong) }
            }
            if (outcome.reasons.isNotEmpty()) Panel {
                Text(if (outcome.verdict == Verdict.CLEAR) t("Good to know", "जान्नुहोस्") else t("Why", "किन"), style = Type.head)
                Gap(12.dp)
                Chips(outcome.reasons.take(3).map { it.title })
                Gap(6.dp)
                Details { outcome.reasons.forEach { reason -> Column { Text(reason.title[lang], style = Type.strong); Fine(reason.detail[lang]) } } }
            }
            Panel(Hero) {
                Text(if (outcome.verdict == Verdict.CLEAR) t("Keep in mind", "याद राख्नुहोस्") else t("What to do", "के गर्ने"), style = Type.head)
                outcome.advice.take(3).forEachIndexed { i, line ->
                    Gap(14.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.clip(CircleShape).background(LocalTone.current.accent).padding(horizontal = 9.dp, vertical = 1.dp)) { Text(t("${i + 1}", (i + 1).ne), style = Type.strong, color = LocalTone.current.onAccent) }
                        Text(line[lang], style = Type.body)
                    }
                }
            }
            if (number != null && !official) {
                if (outcome.blocked) Pill(t("Unblock", "अनब्लक"), { model.unblock(number.key) }, Modifier.fillMaxWidth(), glyph = Glyph.TICK)
                else if (number.type != PhoneNumber.Type.SHORT) Pill(t("Block", "ब्लक"), { model.block(number) }, Modifier.fillMaxWidth(), Glyph.BLOCK)
            }
            if (outcome.kind == Kind.PAYMENT || outcome.verdict != Verdict.CLEAR && outcome.kind != Kind.NUMBER) {
                val family by FamilyStore.get(context).flow.collectAsStateWithLifecycle()
                if (family.members.isNotEmpty()) Pill(t("Ask family", "परिवारलाई सोध्ने"), { open("family/ask") }, Modifier.fillMaxWidth(), Glyph.PHONE)
                else {
                    FamilyPause(checked.text, outcome)
                    Pill(t("Family add garnu", "परिवार थप्नुहोस्"), { model.begin = "family/add"; open("family") }, Modifier.fillMaxWidth(), Glyph.PLUS, quiet = true)
                }
            }
            if (outcome.verdict != Verdict.CLEAR && outcome.kind != Kind.NUMBER && outcome.kind != Kind.PAYMENT) {
                val warning = t("Watch out, Kavach says this looks like a scam:", "होसियार, कवचले यो ठगी जस्तो देखिन्छ भन्छ:")
                Pill(t("Warn family", "परिवारलाई सचेत गराउनुहोस्"), { context.shareText("$warning\n\n${defused(checked.text)}") }, Modifier.fillMaxWidth(), Glyph.SHARE, quiet = true)
                Pill(t("I was scammed", "म ठगिएँ"), { open("help") }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.SIREN)
            }
            if (Shared.available && outcome.subjects.isNotEmpty()) WarnOthers(model, outcome.subjects)
            if (outcome.kind != Kind.NUMBER) Text(t("Not a guarantee. Kavach can be wrong.", "ग्यारेन्टी होइन। कवच गलत हुन सक्छ।"), Modifier.padding(horizontal = 4.dp), style = Type.small, color = tone.quiet)
        }
    }
}
