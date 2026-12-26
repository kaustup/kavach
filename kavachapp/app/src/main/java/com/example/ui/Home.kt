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

/** Checks what was copied, or says that nothing was. */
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
    val qr = rememberQrScanner(model)

    Page(tabs = true) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallGuard(Mood.TICK, 34.dp, fill = LocalTone.current.text, face = LocalTone.current.surface)
            Text(t("Kavach", "कवच"), Modifier.weight(1f).padding(start = 9.dp), style = Type.head)
            LanguageSwitch(settings.lang) { lang -> model.settings.update { it.copy(lang = lang) } }
            RoundButton(Glyph.SETTINGS, t("Settings", "सेटिङ"), { open("settings") }, Modifier.padding(start = 8.dp), CardTone.surface)
        }

        Surface(Night) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Ink).heightIn(min = 440.dp), contentAlignment = Alignment.Center) {
                RibbonScene(Modifier.matchParentSize())
                Column(Modifier.widthIn(max = 300.dp).padding(vertical = 76.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Guard(if (guards.all) Mood.CALM else if (guards.on > 0) Mood.WORRIED else Mood.ASLEEP, 92.dp)
                    Text(
                        if (guards.all) t("Your guard is up", "तपाईंको रक्षक जागै छ") else if (guards.on > 0) t("Almost covered", "लगभग सुरक्षित") else t("Wake your guard", "रक्षकलाई जगाउनुहोस्"),
                        Modifier.semantics { heading() }, style = Type.huge, textAlign = TextAlign.Center,
                    )
                    if (guards.all) Pill(t("Check what I copied", "कपी गरेको जाँच्नुहोस्"), paste, glyph = Glyph.PASTE)
                    else {
                        Pill(t("Turn on protection", "सुरक्षा चालु गर्नुहोस्"), { open("protect") }, glyph = Glyph.SHIELD)
                        Pill(t("Check what I copied", "कपी गरेको जाँच्नुहोस्"), paste, quiet = true)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Quick(Glyph.CHECK, t("Message", "सन्देश"), Sky, Modifier.weight(1f)) { open("check") }
            Quick(Glyph.PICTURE, t("Screenshot", "स्क्रिनसट"), Butter, Modifier.weight(1f), picture)
            Quick(Glyph.QR, t("QR code", "QR कोड"), Coral, Modifier.weight(1f), qr)
        }

        Panel {
            val caught = checks.count { it.verdict == Verdict.DANGER }
            Text(t("Your last checks", "पछिल्ला जाँच"), style = Type.head)
            Gap(16.dp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0 until 8) {
                        val check = checks.getOrNull(row * 8 + i)
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(30)).background(check?.verdict?.tone?.surface ?: LocalTone.current.well), contentAlignment = Alignment.Center) {
                            when (check?.verdict) {
                                Verdict.DANGER -> GlyphIcon(Glyph.CLOSE, 20.dp, Ink)
                                Verdict.CLEAR -> GlyphIcon(Glyph.TICK, 20.dp, Ink)
                                Verdict.CAREFUL -> Text("!", style = Type.lead, color = Ink)
                                null -> {}
                            }
                        }
                    }
                }
            }
            Gap(14.dp)
            Text(
                if (checks.isEmpty()) t("Nothing yet. Each check fills one square.", "अहिलेसम्म केही छैन। हरेक जाँचले एउटा कोठा भर्छ।")
                else t("${checks.size} checked, $caught looked like scams.", "${checks.size.ne} जाँच, ${caught.ne} ठगी जस्तो देखियो।"),
                style = Type.small, color = LocalTone.current.quiet,
            )
        }

        Panel(Coral, onClick = { open("help") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t("Already scammed?", "ठगीमा परिसक्नुभयो?"), style = Type.title)
                    Text(t("What to do in the next 10 minutes.", "अबको १० मिनेटमा के गर्ने।"), style = Type.body)
                }
                Guard(Mood.WORRIED, 78.dp, fill = Paper)
            }
        }

        Panel(Blue, onClick = { open("quiz") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t("Scam or real?", "ठगी कि साँचो?"), style = Type.title)
                    Text(
                        if (settings.bestQuiz > 0) t("Your best: ${settings.bestQuiz} of ${QUESTIONS.size}.", "तपाईंको उत्कृष्ट: ${QUESTIONS.size.ne} मा ${settings.bestQuiz.ne}।")
                        else t("${QUESTIONS.size} messages. Can you tell?", "${QUESTIONS.size.ne} सन्देश। चिन्न सक्नुहुन्छ?"),
                        style = Type.body,
                    )
                }
                Guard(Mood.WARN, 78.dp, fill = ButterYellow)
            }
        }
    }
}

@Composable
private fun Quick(glyph: Glyph, label: String, tone: Tone, modifier: Modifier, onClick: () -> Unit) {
    Panel(tone, modifier, onClick, 14.dp) {
        GlyphIcon(glyph, 27.dp)
        Gap(18.dp)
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

/** The first start: language, what Kavach does, and turning it on. */
@Composable
fun Welcome(model: KavachModel) {
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    val done = { model.settings.update { it.copy(onboarded = true) } }

    Surface(Night) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            RibbonScene(Modifier.fillMaxWidth().aspectRatio(if (step == 0) .82f else 1.5f))
            AnimatedContent(step, transitionSpec = { (slideInHorizontally { it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut()) }, label = "step") { now ->
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().aspectRatio(if (now == 0) .82f else 1.5f), contentAlignment = Alignment.Center) {
                        Guard(listOf(Mood.ASLEEP, Mood.CALM)[now], if (now == 0) 150.dp else 104.dp)
                    }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (now == 0) {
                            Text(t("Shanka lagyo? Check gara.", "शंका लाग्यो? चेक गर।"), Modifier.semantics { heading() }, style = Type.huge)
                            Text(t("Something feels off? Kavach spots the scams going around in Nepal, before you tap.", "नेपालमा हुने ठगी, तपाईंले थिच्नुअघि नै कवचले चिन्छ।"), style = Type.lead, color = LocalTone.current.quiet)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Lang.entries.forEach { lang ->
                                    Pill(if (lang == Lang.EN) "English" else "नेपाली", { model.settings.update { it.copy(lang = lang) } }, Modifier.weight(1f), quiet = settings.lang != lang, glyph = Glyph.TICK.takeIf { settings.lang == lang })
                                }
                            }
                            Gap(2.dp)
                            Pill(t("Next", "अर्को"), { step = 1 }, Modifier.fillMaxWidth())
                        } else {
                            Text(t("Three ways it helps", "तीन तरिकाले मद्दत"), Modifier.semantics { heading() }, style = Type.title)
                            Column {
                                Promise(Glyph.CHECK, t("Checks what you ask", "सोधेको जाँच्छ"), t("Messages, links, screenshots, QR codes and numbers.", "सन्देश, लिंक, स्क्रिनसट, QR कोड र नम्बर।"))
                                Promise(Glyph.SHIELD, t("Warns you by itself", "आफैं सचेत गराउँछ"), t("Reads new message alerts on this phone, if you let it.", "अनुमति दिनुभयो भने नयाँ सन्देश यही फोनमा पढ्छ।"))
                                Promise(Glyph.HELP, t("Helps when it went wrong", "बिग्रिए मद्दत गर्छ"), t("Who to call, and a complaint you can send.", "कसलाई फोन गर्ने, र पठाउन मिल्ने उजुरी।"))
                            }
                            Text(t("No account. Your messages never leave this phone.", "खाता चाहिँदैन। तपाईंका सन्देश यो फोनबाट बाहिर जाँदैनन्।"), style = Type.strong)
                            Pill(t("Turn on protection", "सुरक्षा चालु गर्नुहोस्"), { done(); model.target = "protect" }, Modifier.fillMaxWidth())
                            Pill(t("Look around first", "पहिले हेर्छु"), { done() }, Modifier.fillMaxWidth(), quiet = true)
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
        Tile(glyph, SkyBlue, Ink)
        Column {
            Text(title, style = Type.strong)
            Text(detail, style = Type.small, color = LocalTone.current.quiet)
        }
    }
}
