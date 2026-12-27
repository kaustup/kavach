package com.example.ui

import android.Manifest
import android.os.Build
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.GetContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.data.FileCheck
import com.example.data.Mark
import com.example.data.Records
import com.example.data.SavedFile
import com.example.data.Shared
import com.example.data.T
import com.example.data.Verdict
import com.example.data.ne
import com.example.guard.FileGuard
import kotlinx.coroutines.launch

// "5 minutes ago", from the phone itself.
internal fun ago(time: Long): String = DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

// One checked file in a list.
@Composable
internal fun FileRow(saved: SavedFile, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    VerdictTile(saved.report.verdict)
    Column(Modifier.weight(1f)) {
        Text(saved.report.facts.name, style = Type.strong, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Text(listOf(saved.report.headline[LocalLang.current], if (saved.gone) t("deleted", "मेटियो") else saved.report.facts.source, ago(saved.time)).filter(String::isNotBlank).joinToString(", "), style = Type.small, color = LocalTone.current.quiet)
    }
    GlyphIcon(Glyph.NEXT, 20.dp, LocalTone.current.quiet)
}

// Switches Download Guard on, and asks the phone for what it needs.
@Composable
internal fun rememberFileSwitch(model: KavachModel): (Boolean) -> Unit {
    val context = LocalContext.current
    fun done() { model.refresh(); FileGuard.sync(context) }
    val page = rememberLauncherForActivityResult(StartActivityForResult()) { done() }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { done() }
    return { on ->
        model.settings.update { it.copy(files = on) }
        if (on && !FileGuard.hasAccess(context)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching { page.launch(FileGuard.page(context)) }.onFailure { model.notice = NOT_ON_THIS_PHONE }
            else ask.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
        }
        done()
    }
}

@Composable
fun FilesScreen(model: KavachModel, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val saved by Records.get(context).flow.collectAsStateWithLifecycle()
    val scan by FileGuard.shown.collectAsStateWithLifecycle()
    val turn = rememberFileSwitch(model)
    val pick = rememberLauncherForActivityResult(GetContent()) { it?.let { uri -> FileGuard.open(context, uri) } }
    val on = model.guards.files

    Page(t("Download Guard", "डाउनलोड रक्षक"), back) {
        scan?.let { now ->
            Panel(now.saved?.report?.verdict?.tone ?: RaisedTone) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ScanShield((now.step.ordinal + 1) / 4f, now.saved?.report?.verdict, 76.dp, busy = now.saved == null && now.failed == null)
                    Column(Modifier.weight(1f)) {
                        Text(now.saved?.report?.headline?.get(lang) ?: t("File check", "फाइल जाँच"), style = Type.title)
                        Text(now.name, style = Type.small, color = LocalTone.current.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Gap(14.dp)
                val done = now.saved
                when {
                    now.failed != null -> { Text(now.failed[lang], style = Type.body); Gap(12.dp); Pill(t("Close", "बन्द"), FileGuard::cancel, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.CLOSE) }
                    done == null -> { Rail(now.step); Gap(14.dp); Pill(t("Cancel", "रद्द"), FileGuard::cancel, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.CLOSE) }
                    else -> Unfold(done) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (done.report.reasons.isNotEmpty()) Chips(done.report.reasons.take(5).map { it.title })
                            Text(done.report.advice[lang], style = Type.lead)
                            ButtonRow(t("Details", "विवरण") to { open("file/${done.time}"); FileGuard.cancel() }, t("Close", "बन्द") to FileGuard::cancel)
                        }
                    }
                }
            }
        }
        Panel(if (on) SoftSafe else CardTone, padding = 18.dp) {
            ActionRow(Glyph.DOWNLOAD, t("Auto check", "आफैं जाँच"), if (on) t("ON", "चालु") else if (settings.files) t("OFF. Permission chainchha.", "बन्द। अनुमति चाहिन्छ।") else t("Scans every download", "हरेक डाउनलोड जाँच्छ"), { turn(!on) }, on)
            Gap(12.dp)
            Pill(t("Pick file", "फाइल छान्ने"), { runCatching { pick.launch("*/*") }.onFailure { model.notice = NOT_ON_THIS_PHONE } }, Modifier.fillMaxWidth(), Glyph.FILE)
        }
        if (saved.files.isNotEmpty()) Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Last checked", "पछिल्लो जाँच"), Modifier.weight(1f).semantics { heading() }, style = Type.head)
                RoundButton(Glyph.TRASH, t("Clear the list", "सूची खाली गर्नुहोस्"), { Records.get(context).clearFiles() })
            }
            Gap(6.dp)
            saved.files.take(15).forEach { FileRow(it) { open("file/${it.time}") } }
        }
        if (on) Panel(SoftNavy) {
            Text(t("Try a demo", "डेमो जाँच"), style = Type.head)
            Gap(4.dp)
            Text(t("Harmless file, real check", "हानि नगर्ने फाइल"), style = Type.body)
            Gap(14.dp)
            val failed = T("Could not save the demo.", "डेमो राख्न सकिएन।")
            Pill(t("Scam demo", "ठगी डेमो"), { if (!FileGuard.demo(context, true)) model.notice = failed }, Modifier.fillMaxWidth(), glyph = Glyph.FILE)
            Gap(12.dp)
            Pill(t("Normal demo", "साधारण डेमो"), { if (!FileGuard.demo(context, false)) model.notice = failed }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.FILE)
        }
        Panel(padding = 18.dp) {
            Text(t("Cannot block install", "इन्स्टल रोक्न सक्दैन"), style = Type.strong)
            Details {
                Fine(t("The check runs on this phone. No file is uploaded.", "जाँच यही फोनमा हुन्छ। कुनै फाइल पठाइँदैन।"))
                Fine(t("Kavach cannot stop an install. It warns you, and you tap Cancel or Delete.", "कवचले इन्स्टल रोक्न सक्दैन। सचेत गराउँछ, अनि तपाईं Cancel वा Delete थिच्नुहुन्छ।"))
                Fine(t("It compares files with written rules. It is not an antivirus and can miss things.", "फाइललाई नियमसँग दाँज्छ। यो एन्टिभाइरस होइन र केही छुट्न सक्छ।"))
            }
        }
    }
}

@Composable
private fun Detail(name: String, value: String) = Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
    Text(name, style = Type.small, color = LocalTone.current.quiet)
    Text(value, style = Type.strong)
}

@Composable
fun FileScreen(model: KavachModel, time: Long, back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val records = Records.get(context)
    val all by records.flow.collectAsStateWithLifecycle()
    val saved = all.files.find { it.time == time }
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var marked by remember { mutableStateOf(records.mark(saved?.report?.subject)) }

    Page(t("File check", "फाइल जाँच"), back) {
        if (saved == null) { Panel { Text(t("Check not saved.", "जाँच राखिएको छैन।"), style = Type.body) }; return@Page }
        val report = saved.report
        val facts = report.facts
        Panel(report.verdict.tone) {
            ScanShield(1f, report.verdict, 92.dp)
            Gap(14.dp)
            Text(report.headline[lang], style = Type.huge)
            Text(facts.name, style = Type.body, color = LocalTone.current.quiet)
            Gap(8.dp)
            Text(report.advice[lang], style = Type.lead)
            Gap(8.dp)
            Text(t("Risk ${report.score}/100", "जोखिम ${report.score.ne}/१००"), style = Type.strong)
        }
        when {
            saved.gone -> Panel(SoftSafe) { Text(t("File deleted", "फाइल मेटियो"), style = Type.head) }
            asking -> Panel(SoftDanger) {
                Text(t("Delete file?", "फाइल मेट्ने?"), style = Type.head)
                Gap(12.dp)
                ButtonRow(t("Yes, delete", "हो, मेट्ने") to { asking = false; model.notice = if (FileGuard.delete(context, saved)) T("Deleted.", "मेटियो।") else T("Not deleted. Use the Files app.", "मेटिएन। Files एप प्रयोग गर्नुहोस्।") }, t("No", "होइन") to { asking = false })
            }
            saved.path.isNotEmpty() -> Pill(t("Delete", "मेट्नुहोस्"), { asking = true }, Modifier.fillMaxWidth(), Glyph.TRASH, quiet = report.verdict == Verdict.CLEAR)
            report.verdict != Verdict.CLEAR -> Panel(SoftWarn) { Text(t("Delete it in its own app.", "आएको एपमै मेट्नुहोस्।"), style = Type.body) }
        }
        if (report.reasons.isNotEmpty()) Panel {
            Text(t("Why", "किन"), Modifier.semantics { heading() }, style = Type.head)
            Gap(12.dp)
            Chips(report.reasons.take(3).map { it.title })
            Gap(6.dp)
            Details { report.reasons.forEach { why -> Column { Text(why.title[lang], style = Type.strong); Fine(why.detail[lang]) } } }
        }
        facts.app?.let { app ->
            val asks = FileCheck.permissions(app)
            if (asks.isNotEmpty()) Panel {
                Text(t("App wants", "एपले माग्ने"), Modifier.semantics { heading() }, style = Type.head)
                Gap(6.dp)
                asks.forEach { ask ->
                    val theme = LocalTheme.current
                    Row(Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(LocalTone.current.well), contentAlignment = Alignment.Center) {
                            GlyphIcon(when (ask.risk) { 2 -> Glyph.CLOSE; 1 -> Glyph.HELP; else -> Glyph.TICK }, 19.dp, when (ask.risk) { 2 -> theme.danger; 1 -> theme.warn; else -> LocalTone.current.quiet })
                        }
                        Text(ask.words[lang], Modifier.weight(1f), style = Type.body)
                    }
                }
            }
        }
        Panel {
            Details(t("File info", "फाइल विवरण"), Glyph.FILE) {
            Detail(t("Real type", "साँचो प्रकार"), facts.kind.label[lang])
            Detail(t("Size", "आकार"), Formatter.formatShortFileSize(context, facts.size))
            if (facts.source.isNotEmpty()) Detail(t("Folder", "फोल्डर"), facts.source)
            facts.site?.let { Detail(t("Downloaded from", "कहाँबाट आयो"), it) }
            facts.app?.let { app ->
                Detail(t("App name", "एपको नाम"), app.label)
                Detail(t("App id", "एपको आईडी"), app.name)
                Detail(t("Signed as", "हस्ताक्षर"), app.signedAs ?: t("Cannot read", "पढ्न मिलेन"))
                app.signer?.let { Detail(t("Certificate (SHA-256)", "प्रमाणपत्र (SHA-256)"), it.chunked(16).joinToString(" ")) }
            }
            if (facts.sha256.isNotEmpty()) Detail(t("Fingerprint (SHA-256)", "फाइलको छाप (SHA-256)"), facts.sha256.chunked(16).joinToString(" "))
            }
        }
        report.subject?.let { subject ->
            if (marked == Mark.SCAM) Panel(SoftDanger) { Text(t("Reported as scam", "ठगी भनियो"), style = Type.strong) }
            else Panel {
                Text(t("Scam?", "ठगी हो?"), style = Type.head)
                Gap(4.dp)
                Text(if (Shared.available) t("Hash only. File stays here.", "ह्यास मात्र। फाइल यहीँ रहन्छ।") else t("Saved on this phone.", "यही फोनमा राखिन्छ।"), style = Type.body)
                Gap(14.dp)
                Pill(t("Report", "रिपोर्ट"), {
                    records.mark(subject, Mark.SCAM)
                    marked = Mark.SCAM
                    if (Shared.available) model.report(listOf(subject)) {} else model.notice = T("Saved on this phone.", "यही फोनमा राखियो।")
                }, Modifier.fillMaxWidth(), Glyph.REPORT, quiet = true)
            }
        }
        Text(t("Not an antivirus", "एन्टिभाइरस होइन"), Modifier.padding(horizontal = 4.dp), style = Type.small, color = LocalTone.current.quiet)
    }
}
