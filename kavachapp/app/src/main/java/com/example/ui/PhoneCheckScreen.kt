package com.example.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.data.HABITS
import com.example.data.PhoneScore
import com.example.data.Records
import com.example.data.ne
import com.example.guard.Finding
import com.example.guard.Health
import com.example.guard.PhoneCheck
import com.example.guard.WeeklyCheck
import kotlinx.coroutines.delay

@Composable
internal fun fixes(findings: List<Finding>?): String = when (val bad = findings?.count(Finding::bad)) {
    null -> t("Looking", "हेर्दैछ"); 0 -> t("Nothing to fix", "सबै ठीक छ"); 1 -> t("1 to fix", "१ मिलाउने"); else -> t("$bad to fix", "${bad.ne} मिलाउने")
}

// The big card at the top of the Protect page.
@Composable
internal fun PhoneCard(model: KavachModel, open: (String) -> Unit) {
    val saved by Records.get(LocalContext.current).flow.collectAsStateWithLifecycle()
    Panel(onClick = { open("phone") }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ScoreRing(Health.phone(model.findings).percent, model.scanning, 104.dp)
            Column(Modifier.weight(1f)) {
                Text(t("Phone Check", "फोन जाँच"), style = Type.head)
                Text(fixes(model.findings), style = Type.strong, color = if (model.findings?.any(Finding::bad) == true) LocalTheme.current.warn else LocalTheme.current.safe)
                Text(saved.scores.firstOrNull()?.let { t("Last scan ${ago(it.time)}", "पछिल्लो जाँच ${ago(it.time)}") } ?: t("Not scanned yet", "जाँच भएको छैन"), style = Type.small, color = LocalTone.current.quiet)
            }
        }
        Gap(16.dp)
        Pill(t("Scan now", "अहिले जाँच्नुहोस्"), { model.scan(); open("phone") }, Modifier.fillMaxWidth(), Glyph.SHIELD)
    }
}

// Shield, line and the icons of the apps this is about.
@Composable
private fun AppLines(apps: List<String>) {
    val context = LocalContext.current
    val icons = remember(apps) { apps.take(4).mapNotNull { name -> runCatching { context.packageManager.getApplicationIcon(name).toBitmap(96, 96).asImageBitmap() to PhoneCheck.label(context, name) }.getOrNull() } }
    if (icons.isEmpty()) return
    val still = isStill()
    val far = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) far.animateTo(1f, tween(700, 200)) }
    val line = LocalTheme.current.warn
    Box(Modifier.fillMaxWidth().height(60.dp).semantics { contentDescription = icons.joinToString { it.second } }) {
        Canvas(Modifier.fillMaxSize()) { drawLine(line, Offset(24.dp.toPx(), size.height / 2), Offset(24.dp.toPx() + (28 + 56 * icons.size - 28).dp.toPx() * far.value, size.height / 2), 3.dp.toPx(), StrokeCap.Round) }
        Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallGuard(Mood.WARN, 46.dp)
            icons.forEach { (icon, _) -> Image(icon, null, Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(LocalTone.current.surface)) }
        }
    }
}

@Composable
private fun CheckRow(finding: Finding, index: Int, scan: Int) {
    val still = isStill()
    val pop = remember(scan) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(scan) { if (!still) { delay(minOf(index, 14) * 55L); pop.animateTo(1f, tween(220)) } }
    val lang = LocalLang.current
    var open by androidx.compose.runtime.saveable.rememberSaveable(finding.title.en) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { open = !open }.heightIn(min = 56.dp).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        val back = when { !finding.known -> LocalTone.current.well; finding.ok -> Emerald; else -> Amber }
        Box(Modifier.size(34.dp).then(if (finding.known && !finding.ok) Modifier.nudge(scan, 1100) else Modifier).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(CircleShape).background(back), contentAlignment = Alignment.Center) {
            when { !finding.known -> Text("?", style = Type.strong); finding.ok -> DrawnSign(true, 19.dp, Color.White, scan, minOf(index, 14) * Motion.STEP + 160); else -> Text("!", style = Type.strong, color = Ink) }
        }
        Column(Modifier.weight(1f)) {
            Text(finding.title[lang], style = Type.strong)
            if (!finding.known) Text(t("Check milena", "जाँच्न मिलेन"), style = Type.small, color = LocalTone.current.quiet)
            androidx.compose.animation.AnimatedVisibility(open) { Text(finding.detail[lang], style = Type.small, color = LocalTone.current.quiet) }
        }
        GlyphIcon(Glyph.INFO, 20.dp, LocalTone.current.quiet)
    }
}

@Composable
fun PhoneScreen(model: KavachModel, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val view = LocalView.current
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val saved by Records.get(context).flow.collectAsStateWithLifecycle()
    val findings = model.findings.orEmpty()
    val busy = model.scanning
    LaunchedEffect(model.scans) { if (model.scans > 0) tick(view) }

    fun fix(finding: Finding) {
        if (finding.page != null) open(finding.page)
        else if (finding.fix?.let(context::launch) != true && !context.launch(Intent(Settings.ACTION_SETTINGS))) model.notice = NOT_ON_THIS_PHONE
    }

    Page(t("Phone Check", "फोन जाँच"), back) {
        Panel(RaisedTone) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ScoreRing(Health.phone(model.findings).percent, busy, 172.dp)
                Gap(14.dp)
                Text(if (busy) t("Checking phone", "फोन जाँच्दै") else fixes(model.findings), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.title, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(saved.scores.firstOrNull()?.let { t("Last scan ${ago(it.time)}", "पछिल्लो जाँच ${ago(it.time)}") } ?: t("Not scanned yet", "जाँच भएको छैन"), style = Type.small, color = LocalTone.current.quiet)
                Gap(16.dp)
                Pill(t("Scan now", "अहिले जाँच्नुहोस्"), model::scan, Modifier.fillMaxWidth(), Glyph.SHIELD, enabled = !busy)
            }
        }
        if (!busy) {
            findings.filter(Finding::bad).forEach { finding ->
                Unfold(finding.id to model.scans) {
                    Panel(SoftWarn) {
                        Text(finding.title[lang], style = Type.head)
                        Gap(6.dp)
                        Details { Fine(finding.detail[lang]) }
                        if (finding.apps.isNotEmpty()) { Gap(10.dp); AppLines(finding.apps) }
                        if (finding.page != null || finding.fix != null) { Gap(14.dp); Pill(t("Fix", "मिलाउने"), { fix(finding) }, Modifier.fillMaxWidth(), Glyph.SETTINGS) }
                    }
                }
            }
            val rest = findings.filter { !it.bad }
            val good = rest.filter { it.weight > 0 && it.known }
            val unknown = rest.filter { !it.known }
            val facts = rest.filter { it.weight == 0 && it.known }
            if (good.isNotEmpty()) Panel {
                Text(t("OK", "ठीक छ"), Modifier.semantics { heading() }, style = Type.head)
                good.forEachIndexed { i, it -> CheckRow(it, i, model.scans) }
            }
            if (facts.isNotEmpty()) Panel {
                Text(t("Good to know", "थाहा पाउनुहोस्"), Modifier.semantics { heading() }, style = Type.head)
                Text(t("Not scored", "अंकमा छैन"), style = Type.small, color = LocalTone.current.quiet)
                facts.forEachIndexed { i, it -> CheckRow(it, good.size + i, model.scans) }
            }
            if (unknown.isNotEmpty()) Panel {
                Text(t("Check milena", "जाँच्न मिलेन"), Modifier.semantics { heading() }, style = Type.head)
                Text(t("Phone does not say", "फोनले बताउँदैन"), style = Type.small, color = LocalTone.current.quiet)
                unknown.forEachIndexed { i, it -> CheckRow(it, i, model.scans) }
            }
        }
        if (saved.scores.size > 1) Panel {
            Text(t("Earlier scans", "पहिलेका जाँच"), Modifier.semantics { heading() }, style = Type.head)
            Gap(12.dp)
            History(saved.scores.take(12).reversed())
        }
        Panel(if (settings.weekly) SoftSafe else CardTone, padding = 18.dp) {
            ActionRow(Glyph.DEVICE, t("Weekly check", "साप्ताहिक जाँच"), t("Once a week", "हप्तामा एक पटक"), { model.settings.update { it.copy(weekly = !it.weekly) }; WeeklyCheck.sync(context) }, settings.weekly)
        }
        Panel {
            Text(t("Ask yourself", "आफैंलाई सोध्नुहोस्"), style = Type.head)
            Gap(6.dp)
            HABITS.forEach { habit ->
                val on = habit.id in settings.habits
                ActionRow(Glyph.SHIELD, habit.title[lang], habit.help[lang], { model.settings.update { it.copy(habits = if (on) it.habits - habit.id else it.habits + habit.id) } }, on)
            }
        }
        Details(t("Not an antivirus", "एन्टिभाइरस होइन")) { Fine(t("Kavach checks settings and which apps have risky permissions. The score is the share of these that is fine. It is not an antivirus.", "कवचले सेटिङ र जोखिमपूर्ण अनुमति भएका एप जाँच्छ। अंक भनेको तीमध्ये ठीक भएको भाग हो। यो एन्टिभाइरस होइन।")) }
    }
}

// One bar for each scan that really happened, the newest on the right.
@Composable
private fun History(scores: List<PhoneScore>) {
    val theme = LocalTheme.current
    val well = LocalTone.current.well
    val says = t("Scores: ", "अंक: ") + scores.joinToString { "${it.percent}%" }
    Canvas(Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = says }) {
        val step = size.width / 12
        scores.forEachIndexed { i, score ->
            val x = size.width - step * (scores.size - i - .5f)
            val r = 5.dp.toPx()
            drawLine(well, Offset(x, r), Offset(x, size.height - r), 2 * r, StrokeCap.Round)
            drawLine(if (score.percent >= 80) theme.safe else if (score.percent >= 50) theme.warn else theme.danger, Offset(x, size.height - r), Offset(x, size.height - r - (size.height - 2 * r) * score.percent / 100), 2 * r, StrokeCap.Round)
        }
    }
    Gap(8.dp)
    Text(t("${scores.first().percent}% then, ${scores.last().percent}% now", "त्यतिबेला ${scores.first().percent.ne}%, अहिले ${scores.last().percent.ne}%"), style = Type.strong)
}
