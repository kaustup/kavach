package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.Member
import com.example.data.Outcome
import com.example.data.familyQuestion
import com.example.data.ne
import com.example.guard.Moment
import kotlinx.coroutines.delay

// The full-screen stop: what is happening, what to do, and a few seconds before it can be waved
// away. [onFamily] is null without a number.
@Composable
fun PauseScreen(moment: Moment, onCall: () -> Unit, onFamily: (() -> Unit)?, onHelp: () -> Unit, onContinue: () -> Unit, family: Member? = null, onPanic: (() -> Unit)? = null) {
    var wait by remember { mutableIntStateOf(5) }
    LaunchedEffect(Unit) { while (wait > 0) { delay(1000); wait-- } }
    Surface(Danger) {
        Column(Modifier.fillMaxSize().background(Danger.surface).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Guard(Mood.CROSS, 132.dp)
                Text(t("Stop. Hang up.", "रोकिनुहोस्। फोन काट्नुहोस्।"), Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive }, style = Type.huge)
                Text(
                    if (moment.code || moment.said) t("Never tell the code.", "कोड नभन्नुहोस्।")
                    else t("Do not pay a caller.", "फोनमा भनेकोमा नतिर्नुहोस्।"),
                    style = Type.lead,
                )
                Panel {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sign(Glyph.PHONE, t("Stranger calling", "अपरिचितको फोन"), moment.who != null)
                        Sign(Glyph.KEY, if (moment.said && !moment.code) t("Asked for code", "कोड मागियो") else t("Secret code arrived", "गोप्य कोड आयो"), moment.code || moment.said)
                        Sign(Glyph.DEVICE, t("Wallet open", "वालेट खुला"), moment.wallet)
                    }
                }
                Pill(t("Hang up", "फोन काट्ने"), onCall, Modifier.fillMaxWidth(), Glyph.PHONE)
                if (onFamily != null) Pill(family?.let { t("Call ${it.name}", "${it.name} लाई फोन गर्नुहोस्") } ?: t("Call family", "परिवारलाई फोन गर्नुहोस्"), onFamily, Modifier.fillMaxWidth(), Glyph.PHONE, quiet = true)
                if (onPanic != null) Pill(t("Panic, 10 min", "प्यानिक, १० मिनेट"), onPanic, Modifier.fillMaxWidth(), Glyph.PAUSE, quiet = true)
                Pill(t("I told the code", "कोड भनिसकें"), onHelp, Modifier.fillMaxWidth(), Glyph.HELP, quiet = true)
                Pill(
                    if (wait > 0) t("Continue anyway ($wait)", "जे भए पनि अघि बढ्ने (${wait.ne})") else t("Continue anyway", "जे भए पनि अघि बढ्ने"),
                    onContinue, Modifier.fillMaxWidth(), Glyph.ARROW, quiet = true, enabled = wait == 0,
                )
            }
        }
    }
}

@Composable
private fun Sign(glyph: Glyph, text: String, on: Boolean) {
    val tone = LocalTone.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) Danger.surface else tone.well).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(glyph, 22.dp, if (on) Danger.text else tone.quiet)
        Text(text, Modifier.weight(1f), style = Type.strong, color = if (on) Danger.text else tone.quiet)
        if (on) GlyphIcon(Glyph.TICK, 20.dp, Danger.text)
    }
}

// Family Pause: ask someone you trust, and wait for their word before paying.
@Composable
fun FamilyPause(text: String, outcome: Outcome) {
    val context = LocalContext.current
    val lang = LocalLang.current
    var asked by remember(text) { mutableStateOf(false) }
    var answer by remember(text) { mutableStateOf<Boolean?>(null) }
    if (!asked) return Pill(t("Ask family", "परिवारलाई सोध्ने"), { asked = context.shareText(familyQuestion(text, outcome, lang)) }, Modifier.fillMaxWidth(), Glyph.SHARE)
    Panel(when (answer) { true -> SoftSafe; false -> SoftDanger; null -> CardTone }) {
        Text(
            when (answer) { true -> t("They said go", "उनीहरूले हुन्छ भने"); false -> t("They said stop", "उनीहरूले रोक भने"); null -> t("Wait for answer", "उत्तर पर्खनुहोस्") },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.head,
        )
        Gap(4.dp)
        Text(
            when (answer) {
                true -> t("Check the name. Never share codes.", "नाम हेर्नुहोस्। कोड नदिनुहोस्।")
                false -> t("Do not pay. Block them.", "नतिर्नुहोस्। ब्लक गर्नुहोस्।")
                null -> t("Do not pay yet.", "अहिले नतिर्नुहोस्।")
            },
            style = Type.body,
        )
        if (answer == null) {
            Gap(16.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill(t("Stop", "रोक"), { answer = false }, Modifier.weight(1f), glyph = Glyph.BLOCK)
                Pill(t("Go", "हुन्छ"), { answer = true }, Modifier.weight(1f), quiet = true, glyph = Glyph.ARROW)
            }
        }
    }
}
