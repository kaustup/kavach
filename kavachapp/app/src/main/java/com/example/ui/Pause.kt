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
import com.example.data.Outcome
import com.example.data.familyQuestion
import com.example.data.ne
import com.example.guard.Moment
import kotlinx.coroutines.delay

/** The full-screen stop: what is happening, what to do, and a few seconds before it can be waved away. [onFamily] is null without a number. */
@Composable
fun PauseScreen(moment: Moment, onCall: () -> Unit, onFamily: (() -> Unit)?, onHelp: () -> Unit, onContinue: () -> Unit) {
    var wait by remember { mutableIntStateOf(5) }
    LaunchedEffect(Unit) { while (wait > 0) { delay(1000); wait-- } }
    Surface(Coral) {
        Column(Modifier.fillMaxSize().background(Coral.surface).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Guard(Mood.CROSS, 132.dp, fill = Paper)
                Text(t("Stop. Hang up.", "रोकिनुहोस्। फोन काट्नुहोस्।"), Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive }, style = Type.huge)
                Text(
                    if (moment.code) t("A stranger is on the phone and a secret code just arrived. If they ask for it, they are stealing from you.", "अपरिचित फोनमा छ र भर्खरै गोप्य कोड आयो। त्यो कोड मागे उसले तपाईंको पैसा चोर्दैछ।")
                    else t("A stranger is on the phone and you opened a wallet. Do not pay because a caller told you to.", "अपरिचित फोनमा छ र तपाईंले वालेट खोल्नुभयो। फोन गर्नेले भनेको भरमा पैसा नतिर्नुहोस्।"),
                    style = Type.lead,
                )
                Panel {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sign(Glyph.PHONE, t("Stranger calling", "अपरिचितको फोन"), moment.who != null)
                        Sign(Glyph.KEY, t("Secret code arrived", "गोप्य कोड आयो"), moment.code)
                        Sign(Glyph.DEVICE, t("Wallet or bank app open", "वालेट वा बैंक एप खुला"), moment.wallet)
                    }
                }
                Pill(t("Go to the call and hang up", "कलमा गएर फोन काट्नुहोस्"), onCall, Modifier.fillMaxWidth(), Glyph.PHONE)
                if (onFamily != null) Pill(t("Call family", "परिवारलाई फोन गर्नुहोस्"), onFamily, Modifier.fillMaxWidth(), Glyph.PHONE, quiet = true)
                Pill(t("I already told them the code", "मैले कोड भनिसकेँ"), onHelp, Modifier.fillMaxWidth(), Glyph.HELP, quiet = true)
                Pill(
                    if (wait > 0) t("Continue anyway ($wait)", "जे भए पनि अघि बढ्ने (${wait.ne})") else t("Continue anyway", "जे भए पनि अघि बढ्ने"),
                    onContinue, Modifier.fillMaxWidth(), quiet = true, enabled = wait == 0,
                )
            }
        }
    }
}

@Composable
private fun Sign(glyph: Glyph, text: String, on: Boolean) {
    val tone = LocalTone.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) CoralRed else tone.well).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(glyph, 22.dp, if (on) Ink else tone.quiet)
        Text(text, Modifier.weight(1f), style = Type.strong, color = if (on) Ink else tone.quiet)
        if (on) GlyphIcon(Glyph.TICK, 20.dp, Ink)
    }
}

/** Family Pause: ask someone you trust, and wait for their word before paying. */
@Composable
fun FamilyPause(text: String, outcome: Outcome) {
    val context = LocalContext.current
    val lang = LocalLang.current
    var asked by remember(text) { mutableStateOf(false) }
    var answer by remember(text) { mutableStateOf<Boolean?>(null) }
    if (!asked) return Pill(t("Ask family first", "पहिले परिवारलाई सोध्नुहोस्"), { asked = context.shareText(familyQuestion(text, outcome, lang)) }, Modifier.fillMaxWidth(), Glyph.SHARE)
    Panel(when (answer) { true -> Sky; false -> Coral; null -> CardTone }) {
        Text(
            when (answer) { true -> t("They said go", "उनीहरूले हुन्छ भने"); false -> t("They said stop", "उनीहरूले रोक भने"); null -> t("Wait for their answer", "जवाफ पर्खनुहोस्") },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.head,
        )
        Gap(4.dp)
        Text(
            when (answer) {
                true -> t("Still check the name before you pay, and never share a code.", "तैपनि तिर्नुअघि नाम हेर्नुहोस्, कोड कसैलाई नदिनुहोस्।")
                false -> t("Do not pay. Delete the message and block the sender.", "पैसा नतिर्नुहोस्। सन्देश मेटेर पठाउनेलाई ब्लक गर्नुहोस्।")
                null -> t("Do not pay, tap or reply until they do. A real offer can wait.", "नआएसम्म नतिर्नुहोस्, नथिच्नुहोस्, जवाफ नदिनुहोस्। साँचो कुराले पर्खन्छ।")
            },
            style = Type.body,
        )
        if (answer == null) {
            Gap(16.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(t("Stop", "रोक"), { answer = false }, Modifier.weight(1f))
                Pill(t("Go", "हुन्छ"), { answer = true }, Modifier.weight(1f), quiet = true)
            }
        }
    }
}
