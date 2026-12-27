package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.NOTHING_COPIED
import com.example.copiedText
import com.example.data.Lang
import com.example.data.QUESTIONS
import com.example.data.Verdict
import com.example.data.ne

// Checks what was copied, or says that nothing was.
@Composable
fun rememberPaste(model: KavachModel): () -> Unit {
    val context = LocalContext.current
    return {
        val copied = copiedText(context)
        if (copied.isBlank()) model.notice = NOTHING_COPIED else model.check(copied)
    }
}

@Composable
fun Home(model: KavachModel, open: (String) -> Unit) {
    val checks by model.checks.collectAsStateWithLifecycle()
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val guards = model.guards
    val paste = rememberPaste(model)
    val picture = rememberPicturePicker(model)

    Page(tabs = true) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallGuard(Mood.TICK, 34.dp, fill = LocalTone.current.text, face = LocalTone.current.surface)
            // With large letters on a small phone the name gets smaller before it would break.
            androidx.compose.foundation.text.BasicText(
                t("Kavach", "कवच"), Modifier.weight(1f).padding(start = 9.dp, end = 4.dp), Type.head.copy(color = LocalTone.current.text), maxLines = 1, softWrap = false,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(androidx.compose.ui.unit.TextUnit(9f, androidx.compose.ui.unit.TextUnitType.Sp), Type.head.fontSize),
            )
            LanguageSwitch(settings.lang) { lang -> model.settings.update { it.copy(lang = lang) } }
            SkinButton(Modifier.padding(start = 6.dp))
            RoundButton(Glyph.SETTINGS, t("Settings", "सेटिङ"), { open("settings") }, Modifier.padding(start = 6.dp), CardTone.surface)
        }

        SafeCard(open, Modifier.arrive(0))

        Surface(Hero) {
            Box(Modifier.arrive(1).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(LocalTone.current.surface).heightIn(min = 440.dp), contentAlignment = Alignment.Center) {
                RibbonScene(Modifier.matchParentSize())
                Column(Modifier.widthIn(max = 300.dp).padding(vertical = 76.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Guard(if (guards.all) Mood.CALM else if (guards.on > 0) Mood.WORRIED else Mood.ASLEEP, 92.dp)
                    Text(
                        if (guards.all) t("Guard ON", "रक्षक चालु") else if (guards.on > 0) t("Almost ready", "लगभग तयार") else t("Guard OFF", "रक्षक बन्द"),
                        Modifier.semantics { heading() }, style = Type.huge, textAlign = TextAlign.Center,
                    )
                    if (guards.all) Pill(t("Check copied", "कपी जाँच्ने"), paste, glyph = Glyph.PASTE)
                    else {
                        Pill(t("Turn ON", "चालु गर्ने"), { open("protect") }, glyph = Glyph.POWER)
                        Pill(t("Check copied", "कपी जाँच्ने"), paste, glyph = Glyph.PASTE, quiet = true)
                    }
                }
            }
        }

        Row(Modifier.arrive(2), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Quick(Glyph.MAIL, t("Message", "सन्देश"), SoftSafe, Modifier.weight(1f)) { open("check") }
            Quick(Glyph.UPLOAD, t("Screenshot", "स्क्रिनसट"), SoftWarn, Modifier.weight(1f), picture)
            Quick(Glyph.QR, t("QR code", "QR कोड"), SoftNavy, Modifier.weight(1f)) { open("qr") }
        }

        Panel(modifier = Modifier.arrive(3)) {
            val caught = checks.count { it.verdict == Verdict.DANGER }
            Text(t("Last checks", "पछिल्ला जाँच"), style = Type.head)
            Gap(16.dp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0 until 8) {
                        val check = checks.getOrNull(row * 8 + i)
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(30)).background(check?.verdict?.tone?.surface ?: LocalTone.current.well), contentAlignment = Alignment.Center) {
                            when (check?.verdict) {
                                Verdict.DANGER -> GlyphIcon(Glyph.CLOSE, 20.dp, Danger.text)
                                Verdict.CLEAR -> GlyphIcon(Glyph.TICK, 20.dp, Safe.text)
                                Verdict.CAREFUL -> Text("!", style = Type.lead, color = Warn.text)
                                null -> {}
                            }
                        }
                    }
                }
            }
            Gap(14.dp)
            Text(
                if (checks.isEmpty()) t("No checks yet", "अझै जाँच छैन")
                else t("${checks.size} checked, $caught scams", "${checks.size.ne} जाँच, ${caught.ne} ठगी"),
                style = Type.small, color = LocalTone.current.quiet,
            )
        }

        Panel(SoftDanger, Modifier.arrive(4), onClick = { open("help") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t("Scammed?", "ठगिनुभयो?"), style = Type.title)
                    Text(t("Do this now", "अहिले यो गर्नुहोस्"), style = Type.body)
                }
                Guard(Mood.WORRIED, 78.dp)
            }
        }

        Panel(Safe, Modifier.arrive(5), onClick = { open("quiz") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t("Scam or real?", "ठगी कि साँचो?"), style = Type.title)
                    Text(
                        if (settings.bestQuiz > 0) t("Best: ${settings.bestQuiz}/${QUESTIONS.size}", "उत्कृष्ट: ${settings.bestQuiz.ne}/${QUESTIONS.size.ne}")
                        else t("Play ${QUESTIONS.size} questions", "${QUESTIONS.size.ne} प्रश्न खेल्नुहोस्"),
                        style = Type.body,
                    )
                }
                Guard(Mood.WARN, 78.dp, fill = Amber, face = Ink)
            }
        }

        Panel(SoftNavy, Modifier.arrive(6), onClick = { open("plus") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t("Kavach Plus", "कवच प्लस"), style = Type.title)
                    Text(t("Demo, safety stays free", "डेमो, सुरक्षा निःशुल्क"), style = Type.body)
                }
                GlyphIcon(Glyph.STAR, 46.dp)
            }
        }
    }
}

@Composable
private fun Quick(glyph: Glyph, label: String, tone: Tone, modifier: Modifier, onClick: () -> Unit) {
    Panel(tone, modifier, onClick, 16.dp) {
        GlyphIcon(glyph, 28.dp)
        Gap(20.dp)
        BasicText(label, style = Type.strong.copy(color = tone.text), maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 16.sp, stepSize = .5.sp))
    }
}

@Composable
fun LanguageSwitch(lang: Lang, onChange: (Lang) -> Unit) {
    val card = CardTone
    val label = t("Change to Nepali", "अंग्रेजीमा बदल्नुहोस्")
    Row(
        Modifier.clip(CircleShape).background(card.surface).clickable(role = Role.Button) { onChange(if (lang == Lang.EN) Lang.NE else Lang.EN) }
            .semantics(mergeDescendants = true) { contentDescription = label }.padding(4.dp),
    ) {
        Lang.entries.forEach { option ->
            val chosen = option == lang
            Text(
                if (option == Lang.EN) "EN" else "ने",
                Modifier.clip(CircleShape).background(if (chosen) card.button else Color.Transparent).padding(horizontal = 13.dp, vertical = 10.dp),
                style = Type.strong, color = if (chosen) card.onButton else card.quiet,
            )
        }
    }
}

private const val LOGIN = 3

// The first start: language, the login, what Kavach does, and turning it on.
@Composable
fun Welcome(model: KavachModel) {
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var after by rememberSaveable { mutableStateOf<String?>(null) }
    val done = { model.settings.update { it.copy(onboarded = true) } }
    if (step == LOGIN) return SignInFirst(model) { step = 1 }

    BarIcons(true)
    Surface(Hero) {
        Box(Modifier.fillMaxSize().background(LocalTone.current.surface)) {
            RibbonScene(Modifier.fillMaxWidth().aspectRatio(if (step == 0) .82f else 1.5f))
            AnimatedContent(step, transitionSpec = { (slideInHorizontally { it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut()) }, label = "step") { now ->
                Column(Modifier.fillMaxSize().then(if (now == 0) Modifier else Modifier.flip(now))) {
                    Box(Modifier.fillMaxWidth().aspectRatio(if (now == 0) .82f else 1.5f), contentAlignment = Alignment.Center) {
                        Guard(if (now == 0) Mood.ASLEEP else Mood.CALM, if (now == 0) 150.dp else 104.dp)
                    }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (now == 0) {
                            Text(t("Shanka lagyo? Check gara.", "शंका लाग्यो? चेक गर।"), Modifier.semantics { heading() }, style = Type.huge)
                            Text(t("Spots scams before you tap.", "थिच्नुअघि नै ठगी चिन्छ।"), style = Type.lead, color = LocalTone.current.quiet)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Lang.entries.forEach { lang ->
                                    Pill(if (lang == Lang.EN) "English" else "नेपाली", { model.settings.update { it.copy(lang = lang) } }, Modifier.weight(1f), quiet = settings.lang != lang, glyph = Glyph.TICK.takeIf { settings.lang == lang }, narrow = true)
                                }
                            }
                            Gap(2.dp)
                            Pill(t("Next", "अर्को"), { step = if (com.example.data.Shared.available && !settings.asked) LOGIN else 1 }, Modifier.fillMaxWidth(), glyph = Glyph.ARROW)
                        } else if (now == 2) {
                            Text(t("Who helps you?", "कसले मद्दत गर्छ?"), Modifier.semantics { heading() }, style = Type.title)
                            Text(t("Family, one tap away.", "परिवार, एक थिचाइमै।"), style = Type.lead, color = LocalTone.current.quiet)
                            Text(t("Saved on this phone only", "यो फोनमा मात्र"), style = Type.body, color = LocalTone.current.quiet)
                            Pill(t("Family add garnu", "परिवार थप्नुहोस्"), { done(); model.begin = "family/add"; model.target = "family" }, Modifier.fillMaxWidth(), Glyph.PLUS)
                            Pill(t("Skip", "पछि"), { done(); model.target = after }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.ARROW)
                        } else {
                            Text(t("Three helpers", "तीन मद्दत"), Modifier.semantics { heading() }, style = Type.title)
                            Column {
                                Promise(Glyph.CHECK, t("Check", "जाँच"), t("Messages, links, QR", "सन्देश, लिंक, QR"))
                                Promise(Glyph.SHIELD, t("Guard", "रक्षक"), t("Warns you by itself", "आफैं सचेत गराउँछ"))
                                Promise(Glyph.HELP, t("Help", "मद्दत"), t("If you were scammed", "ठगिनुभयो भने"))
                            }
                            Text(t("Messages stay on this phone.", "सन्देश यही फोनमा रहन्छ।"), style = Type.strong)
                            Pill(t("Turn ON", "चालु गर्ने"), { after = "protect"; step = 2 }, Modifier.fillMaxWidth(), glyph = Glyph.POWER)
                            Pill(t("Look first", "पहिले हेर्छु"), { after = null; step = 2 }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.SEARCH)
                        }
                        Gap(12.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Promise(glyph: Glyph, title: String, detail: String) {
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile(glyph, LocalTone.current.accent, LocalTone.current.onAccent)
        Column {
            Text(title, style = Type.strong)
            Text(detail, style = Type.small, color = LocalTone.current.quiet)
        }
    }
}
