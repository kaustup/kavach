package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.Plan
import com.example.data.Plus
import com.example.data.T
import com.example.data.Verdict
import com.example.data.ne
import kotlin.math.abs

@Composable
private fun rupees(plan: Plan) = t("Rs ${plan.price}", "रु ${plan.price.ne}")

// The member card, with Dhaka cloth on its right side: stepped diamonds, woven in row by row
// when the page opens. The words lie still on it from the start.
@Composable
internal fun MemberCard(plan: Plan?, number: String?, modifier: Modifier = Modifier) {
    val part = drawn(plan, Motion.PARTY)
    Surface(Hero) {
        val tone = LocalTone.current
        Box(modifier.fillMaxWidth().aspectRatio(1.62f).clip(RoundedCornerShape(28.dp)).background(tone.surface)) {
            Canvas(Modifier.fillMaxSize()) {
                val rows = 28
                val cell = size.height / rows
                val columns = (size.width / cell).toInt()
                for (row in 0 until rows) {
                    // Each thread comes in a little after the one above, once from the left and once from the right.
                    val here = ((part() * 1.6f - row / rows.toFloat() * .6f)).coerceIn(0f, 1f)
                    if (here == 0f) continue
                    val shift = (1 - here) * cell * 16 * if (row % 2 == 0) 1 else -1
                    for (column in 0 until columns) {
                        val fade = ((column / columns.toFloat() - .42f) / .34f).coerceIn(0f, 1f)
                        if (fade == 0f) continue
                        val ring = abs((columns - column) % 14 - 7) + abs((row + 7) % 14 - 7)
                        val color = when (ring) { 0, 13, 14 -> Scene.tile; 2, 3 -> Scene.ribbon; 5, 10 -> Scene.grey; 7, 8 -> Scene.glow; else -> null } ?: continue
                        drawRect(color, Offset(column * cell + shift, row * cell), Size(cell * .88f, cell * .88f), alpha = fade * here)
                    }
                }
            }
            Column(Modifier.fillMaxSize().padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    SmallGuard(Mood.TICK, 28.dp, fill = tone.text, face = tone.surface)
                    Text(t("Kavach", "कवच"), style = Type.lead)
                }
                Box(Modifier.weight(1f))
                Fit((plan?.label ?: T("Plus", "प्लस"))[LocalLang.current], Type.huge, Modifier.fillMaxWidth(.6f))
                Text(number ?: t("Demo card", "डेमो कार्ड"), style = Type.small, color = tone.quiet)
            }
        }
    }
}

// What Plus would be. Nothing here protects anybody, and the page says first that protection is
// free.
@Composable
fun PlusScreen(open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val member by Plus.flow.collectAsState()
    var chosen by rememberSaveable { mutableStateOf(Plan.PLUS) }
    LaunchedEffect(Unit) { Plus.load(context) }
    val plan = member?.plan ?: chosen

    Page(t("Kavach Plus", "कवच प्लस"), back) {
        MemberCard(plan, member?.number)
        Panel(SoftSafe, padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GlyphIcon(Glyph.SHIELD, 30.dp, LocalTone.current.accent)
                Column {
                    Text(t("Safety stays free", "सुरक्षा सधैं निःशुल्क"), style = Type.lead)
                    Text(t("Every warning, always", "सबै चेतावनी, सधैं"), style = Type.small, color = LocalTone.current.quiet)
                }
            }
        }
        Panel {
            if (member == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Plan.entries.forEach { one -> Pill(one.label[LocalLang.current], { chosen = one }, Modifier.weight(1f), Glyph.TICK.takeIf { plan == one }, quiet = plan != one, narrow = true) }
                }
                Gap(20.dp)
            }
            Fit(rupees(plan), Type.huge, Modifier.semantics { heading() })
            Text(t("A month, planned price", "महिनाको, योजना मूल्य"), style = Type.small, color = LocalTone.current.quiet)
            Gap(14.dp)
            plan.gifts.forEach { gift ->
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlyphIcon(if (gift.ready) Glyph.TICK else Glyph.STAR, 22.dp, if (gift.ready) LocalTheme.current.safe else LocalTone.current.quiet)
                    Text(gift.label[LocalLang.current], Modifier.weight(1f), style = Type.strong)
                    Text(if (gift.ready) t("In demo", "डेमोमा") else t("Planned", "योजनामा"), style = Type.small, color = LocalTone.current.quiet)
                }
            }
            Gap(14.dp)
            if (member == null) Pill(t("Try demo payment", "डेमो भुक्तानी"), { open("plus/pay/${plan.name}") }, Modifier.fillMaxWidth(), Glyph.WALLET, go = true)
            else {
                Pill(t("Share report", "रिपोर्ट पठाउने"), { context.shareText(Plus.report(context)) }, Modifier.fillMaxWidth(), Glyph.SHARE, go = true)
                Gap(12.dp)
                Pill(t("End demo", "डेमो अन्त्य"), { Plus.end(context) }, Modifier.fillMaxWidth(), Glyph.CLOSE, quiet = true)
            }
        }
        Panel { Details {
            Fine(t("This is a demo for the hackathon. No money moves and nothing is charged. The prices are a plan, not an offer.", "यो ह्याकाथनको डेमो हो। पैसा जाँदैन, केही काटिँदैन। मूल्य योजना मात्र हो।"))
            Fine(t("Scam checks, Safe Mode, call help, Learn and family numbers are free and stay free. The report holds only counts from this phone.", "ठगी जाँच, सेफ मोड, कल सहायता, सिक्ने र परिवारका नम्बर निःशुल्क छन् र रहन्छन्। रिपोर्टमा यो फोनको गणना मात्र हुन्छ।"))
        } }
    }
}

private enum class Stage { ASK, WAIT, DONE }
private val WAYS = listOf(T("Wallet", "वालेट"), T("Bank", "बैंक"), T("Card", "कार्ड"))

// The demo checkout. Kavach judges the payment page first, with the same scanner as everywhere,
// and a fake one cannot be paid.
@Composable
fun PayScreen(plan: Plan, back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    var stage by rememberSaveable { mutableStateOf(Stage.ASK) }
    var fake by rememberSaveable { mutableStateOf(false) }
    var way by rememberSaveable { mutableStateOf(0) }
    val page = if (fake) Plus.FAKE else Plus.REAL
    val verdict = remember(page) { Plus.judge(page) }
    val bad = verdict == Verdict.DANGER

    if (stage == Stage.DONE) {
        val receipt = Plus.flow.collectAsState().value
        return Page(t("Demo done", "डेमो भयो"), back) {
            MemberCard(plan, receipt?.number)
            Panel(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DrawnSign(true, 34.dp, LocalTheme.current.safe, receipt?.number)
                    Text(t("Plus demo is ON", "प्लस डेमो चालु"), style = Type.head)
                }
                Gap(14.dp)
                Line(t("Receipt", "रसिद"), receipt?.number.orEmpty())
                Line(t("Plan", "योजना"), "${plan.label[lang]}, ${rupees(plan)}")
                Line(t("Paid with", "तिरेको"), t("Demo ${WAYS[way].en.lowercase()}", "डेमो ${WAYS[way].ne}"))
                Line(t("Charged", "काटिएको"), t("Rs 0", "रु ०"))
            }
            Pill(t("Done", "भयो"), back, Modifier.fillMaxWidth(), Glyph.TICK, go = true)
        }
    }

    Page(t("Pay", "भुक्तानी"), back) {
        Panel(SoftNavy, padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlyphIcon(Glyph.INFO, 24.dp)
                Text(t("Demo. No real money.", "डेमो। साँचो पैसा होइन।"), style = Type.strong)
            }
        }
        if (stage == Stage.WAIT) {
            Waiting { Plus.pay(context, plan); stage = Stage.DONE }
            return@Page
        }
        Panel {
            Fit(rupees(plan), Type.huge)
            Text(t("Kavach ${plan.label.en}, one month", "कवच ${plan.label.ne}, एक महिना"), style = Type.body, color = LocalTone.current.quiet)
        }
        Panel(if (bad) Danger else SoftSafe, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                VerdictTile(verdict, 50.dp)
                Column(Modifier.weight(1f)) {
                    Fit(if (bad) t("Fake page!", "नक्कली पृष्ठ!") else t("No red flags", "खतरा भेटिएन"), Type.head)
                    Text(page.removePrefix("https://").substringBefore('/'), style = Type.strong)
                    Text(if (bad) t("Not Khalti. Do not pay.", "Khalti होइन। नतिर्नुहोस्।") else t("Paid to Kavach (demo)", "कवचलाई (डेमो)"), style = Type.small, color = LocalTone.current.quiet)
                }
            }
        }
        Panel(padding = 18.dp) { ActionRow(Glyph.SIREN, t("Try fake page", "नक्कली हेर्ने"), t("See it blocked", "रोकिएको हेर्नुहोस्"), { fake = !fake }, fake) }
        Panel {
            Text(t("Pay with", "केबाट तिर्ने?"), style = Type.head)
            Gap(14.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WAYS.forEachIndexed { i, one -> Pill(one[lang], { way = i }, Modifier.weight(1f), quiet = way != i, narrow = true) }
            }
            Gap(12.dp)
            Text(t("No PIN. No OTP. Ever.", "PIN होइन। OTP होइन।"), style = Type.small, color = LocalTone.current.quiet)
        }
        Pill(if (bad) t("Blocked", "रोकियो") else t("Pay ${rupees(plan)}, demo", "${rupees(plan)} तिर्ने, डेमो"), { stage = Stage.WAIT }, Modifier.fillMaxWidth(), if (bad) Glyph.LOCK else Glyph.WALLET, enabled = !bad, go = true)
    }
}

@Composable
private fun Line(what: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(what, style = Type.body, color = LocalTone.current.quiet)
    Text(value, Modifier.weight(1f), style = Type.strong, textAlign = TextAlign.End)
}

// One ring that fills, and then it is over. There is nobody to wait for, so it is short.
@Composable
private fun Waiting(onDone: () -> Unit) {
    val part = remember { Animatable(0f) }
    val still = isStill()
    LaunchedEffect(Unit) { part.animateTo(1f, tween(if (still) 300 else 1500, easing = Motion.Even)); onDone() }
    Panel {
        Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            val go = LocalTheme.current.go
            val well = LocalTone.current.well
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(112.dp).clip(CircleShape).padding(6.dp)) {
                    drawArc(well, 0f, 360f, false, style = Stroke(9.dp.toPx()))
                    drawArc(go, -90f, 360f * part.value, false, style = Stroke(9.dp.toPx(), cap = StrokeCap.Round))
                }
                GlyphIcon(Glyph.SHIELD, 42.dp, go)
            }
            Text(t("Checking", "जाँच्दै"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.head)
        }
    }
}
