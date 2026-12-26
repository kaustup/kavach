package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.KavachModel
import com.example.data.CyberBureau
import com.example.data.HELPLINES
import com.example.data.INCIDENT_TYPES
import com.example.data.Lang
import com.example.data.QUESTIONS
import com.example.data.Report
import com.example.data.Shared
import com.example.data.T
import com.example.data.complaint
import com.example.data.ne

@Composable
fun Help(model: KavachModel, open: (String) -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val reports by model.reports.collectAsStateWithLifecycle()

    Page(t("Get help", "मद्दत"), tabs = true) {
        Step("1", t("Stop the money", "पैसा रोक्नुहोस्"), t("Call your bank or wallet now, using the number inside its official app. Ask them to freeze the account. Then change your PIN.", "आधिकारिक एपभित्रको नम्बरबाट अहिल्यै बैंक वा वालेटमा फोन गर्नुहोस्। खाता रोक्का गर्न भन्नुहोस्। त्यसपछि PIN फेर्नुहोस्।"), Coral)
        Step("2", t("Keep the proof", "प्रमाण जोगाउनुहोस्"), t("Screenshot the chat, the number, the link and the receipt before you block anyone.", "ब्लक गर्नुअघि च्याट, नम्बर, लिंक र रसिदको स्क्रिनसट लिनुहोस्।"), Butter)
        Step("3", t("Tell the police", "प्रहरीलाई भन्नुहोस्"), t("Kavach writes the complaint from your answers. You send it.", "तपाईंका उत्तरबाट कवचले उजुरी लेख्छ। पठाउने तपाईंले हो।"), Sky) {
            Gap(16.dp)
            Pill(t("Write my complaint", "मेरो उजुरी लेख्नुहोस्"), { open("report") }, Modifier.fillMaxWidth(), Glyph.REPORT)
        }

        if (reports.isNotEmpty()) Panel {
            Text(t("My complaints", "मेरा उजुरी"), style = Type.head)
            reports.forEach { report ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { open("report/${report.id}") }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tile(Glyph.REPORT)
                    Column(Modifier.weight(1f)) {
                        Text(INCIDENT_TYPES.first { it.id == report.type }.label[lang], style = Type.strong)
                        Text(if (report.sent) t("You marked it as sent", "पठाइयो भनी चिन्ह लगाइएको") else t("Not sent yet", "अझै पठाइएको छैन"), style = Type.small, color = LocalTone.current.quiet)
                    }
                    GlyphIcon(Glyph.NEXT, 20.dp, LocalTone.current.quiet)
                }
            }
        }

        Panel(Night) {
            Text(t("Who to call", "कसलाई फोन गर्ने"), style = Type.head)
            Gap(6.dp)
            CyberBureau.phones.forEach { Line(t("Cyber Bureau", "साइबर ब्युरो"), t("Online crime", "अनलाइन अपराध"), it) { context.dial(it) } }
            HELPLINES.forEach { Line(it.name[lang], it.note[lang], it.number) { context.dial(it.number) } }
        }
        Text(t("Kavach is not part of the police or any bank.", "कवच प्रहरी वा कुनै बैंकको होइन।"), Modifier.padding(horizontal = 8.dp), style = Type.small, color = LocalTone.current.quiet)
    }
}

@Composable
private fun Step(number: String, title: String, detail: String, tone: Tone, more: @Composable () -> Unit = {}) {
    Panel(tone) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(number, style = Type.huge.copy(fontSize = Type.huge.fontSize * 1.7f, lineHeight = Type.huge.fontSize * 1.6f))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, style = Type.head)
                Text(detail, style = Type.body)
            }
        }
        more()
    }
}

@Composable
private fun Line(name: String, note: String, number: String, onClick: () -> Unit) {
    val label = t("Call $name, $number", "$name लाई फोन, $number")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = label }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = Type.strong)
            Text(note, style = Type.small, color = LocalTone.current.quiet)
        }
        Text(number, Modifier.clip(CircleShape).background(LocalTone.current.well).padding(horizontal = 16.dp, vertical = 10.dp), style = Type.strong, color = SkyBlue)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportForm(model: KavachModel, back: () -> Unit, onSaved: (Long) -> Unit) {
    val lang = LocalLang.current
    // A message that was just checked is most likely what the complaint is about.
    val start = model.checked?.takeIf { it.outcome.reasons.isNotEmpty() }?.text.orEmpty().take(300)
    var type by rememberSaveable { mutableStateOf("") }
    var what by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf(start) }
    var evidence by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }

    Page(t("What happened?", "के भयो?"), back) {
        Panel {
            Text(t("Kind of incident", "घटनाको प्रकार"), style = Type.strong)
            Gap(10.dp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                INCIDENT_TYPES.forEach { kind ->
                    val chosen = kind.id == type
                    Text(
                        kind.label[lang],
                        Modifier.clip(CircleShape).background(if (chosen) LocalTone.current.button else LocalTone.current.well).selectable(chosen, role = Role.RadioButton) { type = kind.id }.padding(horizontal = 16.dp, vertical = 13.dp),
                        style = Type.strong, color = if (chosen) LocalTone.current.onButton else LocalTone.current.text,
                    )
                }
            }
        }
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Field(what, { what = it.take(4000) }, t("Tell it in order", "क्रमैसँग लेख्नुहोस्"), hint = t("Who contacted you, what they said, what you did", "कसले सम्पर्क गर्‍यो, के भन्यो, तपाईंले के गर्नुभयो"), lines = 5)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field(date, { date = it.take(30) }, t("Date", "मिति"), Modifier.weight(1f), hint = t("e.g. 12 Poush", "जस्तै १२ पुस"))
                    Field(amount, { amount = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(14) }, t("Money lost, NPR", "गुमेको रकम, रु."), Modifier.weight(1f), hint = "0", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Field(contact, { contact = it.take(300) }, t("Their number, account or link", "उनीहरूको नम्बर, खाता वा लिंक"), lines = 2)
                Field(evidence, { evidence = it.take(1000) }, t("Proof you have", "तपाईंसँग भएको प्रमाण"), hint = t("Screenshots, receipt, call log", "स्क्रिनसट, रसिद, कल सूची"))
            }
        }
        Panel {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Field(name, { name = it.take(80) }, t("Your name", "तपाईंको नाम"))
                Field(phone, { phone = it.take(24) }, t("Your phone number", "तपाईंको फोन नम्बर"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
                Text(t("This stays on your phone until you send it. Never write a PIN, password or OTP.", "तपाईंले नपठाएसम्म यो फोनमै रहन्छ। PIN, पासवर्ड वा OTP कहिल्यै नलेख्नुहोस्।"), style = Type.small, color = LocalTone.current.quiet)
            }
        }
        Pill(t("Write my complaint", "मेरो उजुरी लेख्नुहोस्"), {
            if (type.isEmpty() || what.isBlank()) model.notice = T("Choose the kind of incident and tell what happened.", "घटनाको प्रकार छान्नुहोस् र के भयो लेख्नुहोस्।")
            else model.save(Report(type = type, what = what.trim(), date = date.trim(), amount = amount, contact = contact.trim(), evidence = evidence.trim(), name = name.trim(), phone = phone.trim()), onSaved)
        }, Modifier.fillMaxWidth())
    }
}

@Composable
fun ReportScreen(model: KavachModel, id: Long, back: () -> Unit) {
    val reports by model.reports.collectAsStateWithLifecycle()
    val report = reports.find { it.id == id }
    val context = LocalContext.current
    var sure by remember { mutableStateOf(false) }

    Page(t("Your complaint", "तपाईंको उजुरी"), back) {
        if (report == null) return@Page
        val text = report.complaint(LocalLang.current)
        Panel { SelectionContainer { Text(text, style = Type.body) } }
        Panel(Night) {
            Text(t("Send it to the Cyber Bureau", "साइबर ब्युरोमा पठाउनुहोस्"), style = Type.head)
            Gap(6.dp)
            Text(t("Kavach does not send it for you.", "कवचले आफैं पठाउँदैन।"), style = Type.body, color = LocalTone.current.quiet)
            Gap(16.dp)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(t("Email it", "इमेल गर्नुहोस्"), {
                    val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${CyberBureau.EMAIL}")).putExtra(Intent.EXTRA_EMAIL, arrayOf(CyberBureau.EMAIL)).putExtra(Intent.EXTRA_SUBJECT, text.lines()[1].substringAfter(": ")).putExtra(Intent.EXTRA_TEXT, text)
                    if (!context.launch(mail)) model.notice = T("No email app found. Copy the text instead.", "इमेल एप भेटिएन। पाठ कपी गर्नुहोस्।")
                }, Modifier.fillMaxWidth(), Glyph.MAIL)
                Pill(t("Copy and open the police form", "कपी गरेर प्रहरीको फारम खोल्नुहोस्"), {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Kavach", text))
                    if (!context.browse(CyberBureau.REPORT_URL)) model.notice = T("Copied.", "कपी भयो।")
                }, Modifier.fillMaxWidth(), Glyph.OUT, quiet = true)
                Pill(t("Share", "सेयर गर्नुहोस्"), { context.shareText(text) }, Modifier.fillMaxWidth(), Glyph.SHARE, quiet = true)
            }
        }
        Pill(if (report.sent) t("Marked as sent", "पठाइयो भनी चिन्ह लगाइयो") else t("I sent it", "मैले पठाएँ"), { model.save(report.copy(sent = !report.sent)) }, Modifier.fillMaxWidth(), Glyph.TICK.takeIf { report.sent }, quiet = report.sent)
        Pill(if (sure) t("Delete for good?", "सधैंका लागि मेट्ने?") else t("Delete", "मेट्नुहोस्"), {
            if (sure) {
                model.deleteReport(id)
                back()
            } else sure = true
        }, Modifier.fillMaxWidth(), Glyph.TRASH, quiet = !sure)
    }
}

@Composable
fun Quiz(model: KavachModel, back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    var at by rememberSaveable { mutableIntStateOf(0) }
    var score by rememberSaveable { mutableIntStateOf(0) }
    var said by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val question = QUESTIONS.getOrNull(at)
    val right = question != null && said == question.scam

    Surface(if (question == null) Sky else if (said == null) Blue else if (right) Sky else Coral) {
        Page(onBack = back) {
            if (question == null) {
                Guard(if (score >= QUESTIONS.size - 1) Mood.TICK else Mood.CALM, 150.dp, Modifier.padding(8.dp), fill = Paper)
                Text(t("$score of ${QUESTIONS.size}", "${QUESTIONS.size.ne} मा ${score.ne}"), Modifier.padding(horizontal = 8.dp), style = Type.huge)
                Text(
                    if (score == QUESTIONS.size) t("Nobody is fooling you. Now test your family.", "तपाईंलाई कसैले झुक्याउन सक्दैन। अब परिवारलाई सोध्नुहोस्।") else t("The ones you missed are exactly what scammers count on.", "तपाईंले छुटाएका कुरामै ठगहरू भर पर्छन्।"),
                    Modifier.padding(horizontal = 8.dp), style = Type.lead,
                )
                Gap(6.dp)
                Pill(t("Play again", "फेरि खेल्नुहोस्"), { at = 0; score = 0 }, Modifier.fillMaxWidth())
                val dare = t("I got $score of ${QUESTIONS.size} in Kavach's “Scam or real?”. Can you beat me?", "कवचको “ठगी कि साँचो?” मा मैले ${QUESTIONS.size.ne} मा ${score.ne} ल्याएँ। तपाईं कति ल्याउनुहुन्छ?")
                Pill(t("Challenge someone", "अरूलाई चुनौती दिनुहोस्"), { context.shareText(dare) }, Modifier.fillMaxWidth(), Glyph.SHARE, quiet = true)
                return@Page
            }
            Text(t("${at + 1} / ${QUESTIONS.size}", "${(at + 1).ne} / ${QUESTIONS.size.ne}"), Modifier.padding(horizontal = 8.dp), style = Type.strong, color = LocalTone.current.quiet)
            Text(if (said == null) t("Scam or real?", "ठगी कि साँचो?") else if (right) t("Right!", "सही!") else t("Not quite", "मिलेन"), Modifier.padding(horizontal = 8.dp), style = Type.huge)
            Panel {
                Text(question.sender[lang], style = Type.small, color = LocalTone.current.quiet)
                Gap(6.dp)
                Text(question.message[lang], style = Type.head)
            }
            if (said == null) {
                fun answer(scam: Boolean) {
                    said = scam
                    if (scam == question.scam) score++
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Panel(Coral, Modifier.weight(1f), { answer(true) }) { SmallGuard(Mood.CROSS, 58.dp, fill = Paper); Gap(18.dp); Text(t("Scam", "ठगी"), style = Type.title) }
                    Panel(Sky, Modifier.weight(1f), { answer(false) }) { SmallGuard(Mood.TICK, 58.dp, fill = Paper); Gap(18.dp); Text(t("Real", "साँचो"), style = Type.title) }
                }
            } else {
                Panel(Night) {
                    Text(if (question.scam) t("It is a scam", "यो ठगी हो") else t("It is real", "यो साँचो हो"), style = Type.head)
                    Gap(6.dp)
                    Text(question.why[lang], style = Type.body)
                }
                Pill(t("Next", "अर्को"), {
                    said = null
                    at++
                    if (at == QUESTIONS.size) model.settings.update { it.copy(bestQuiz = maxOf(it.bestQuiz, score)) }
                }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun SettingsScreen(model: KavachModel, back: () -> Unit) {
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    var sure by remember { mutableStateOf(false) }

    Page(t("Settings", "सेटिङ"), back) {
        Panel {
            Text(t("Language", "भाषा"), style = Type.head)
            Gap(14.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Lang.entries.forEach { lang ->
                    Pill(if (lang == Lang.EN) "English" else "नेपाली", { model.settings.update { it.copy(lang = lang) } }, Modifier.weight(1f), Glyph.TICK.takeIf { settings.lang == lang }, quiet = settings.lang != lang)
                }
            }
        }
        Panel {
            Text(t("History", "इतिहास"), style = Type.head)
            Gap(4.dp)
            ActionRow(Glyph.CHECK, t("Keep what I check", "जाँचेका कुरा राख्ने"), t("Also keeps scams caught in your messages.", "सन्देशमा भेटिएका ठगी पनि राख्छ।"), { model.settings.update { it.copy(keepHistory = !it.keepHistory) } }, settings.keepHistory)
            Gap(8.dp)
            Pill(if (sure) t("Delete for good?", "सधैंका लागि मेट्ने?") else t("Delete history", "इतिहास मेट्नुहोस्"), { if (sure) model.clearChecks(); sure = !sure }, Modifier.fillMaxWidth(), Glyph.TRASH, quiet = !sure)
        }
        Panel(Night) {
            Text(t("What leaves your phone", "फोनबाट के बाहिर जान्छ"), style = Type.head)
            Gap(8.dp)
            Text(t("Not your messages, pictures, contacts or complaints. Kavach has no account.", "सन्देश, तस्बिर, सम्पर्क वा उजुरी जाँदैन। कवचमा खाता चाहिँदैन।"), style = Type.body)
            if (Shared.available) {
                Gap(8.dp)
                Text(t("If you report a scam, a scrambled code of its address or number goes to Kavach's Supabase server. Phone number codes can be worked back by trying every number. To count each connection once, the report keeps your internet address as a code for 90 days. Supabase can also see the address in its own logs.", "ठगी रिपोर्ट गर्दा त्यसको ठेगाना वा नम्बरको कोड कवचको Supabase सर्भरमा जान्छ। सबै नम्बर मिलाएर हेरे फोन नम्बरको कोड खुल्न सक्छ। एउटै जडानलाई एक पटक मात्र गन्न रिपोर्टमा तपाईंको इन्टरनेट ठेगाना कोडका रूपमा ९० दिन रहन्छ। Supabase ले आफ्नो लगमा पनि त्यो ठेगाना देख्न सक्छ।"), style = Type.body)
                Gap(8.dp)
                Text(t("Shared warnings download the whole list, so the server never learns what you check.", "साझा चेतावनीले पूरै सूची ल्याउँछ, त्यसैले तपाईंले के जाँच्नुभयो सर्भरले थाहा पाउँदैन।"), style = Type.body, color = LocalTone.current.quiet)
            }
            Gap(8.dp)
            Text(t("The password check sends 5 characters of a scrambled code. Google's picture and QR reader works on the phone, but may send Google usage statistics.", "पासवर्ड जाँचले कोडका ५ अक्षर पठाउँछ। तस्बिर र QR पढ्ने Google को साधन फोनमै चल्छ, तर त्यसले Google लाई प्रयोगको तथ्याङ्क पठाउन सक्छ।"), style = Type.body, color = LocalTone.current.quiet)
        }
        Text("Kavach ${BuildConfig.VERSION_NAME}", Modifier.padding(horizontal = 8.dp), style = Type.small, color = LocalTone.current.quiet)
    }
}
