package com.example.ui

import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Account
import com.example.data.FamilyStore
import com.example.data.Step
import com.example.data.say
import com.example.data.T
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.example.KavachModel
import com.example.data.ne
import kotlinx.coroutines.launch

private val SIGN = listOf(
    "M45.1 24.5c0-1.600-.1-3.100-.4-4.500H24v8.500h11.800a10 10 0 0 1-4.400 6.600v5.500h7.100c4.200-3.800 6.600-9.500 6.600-16.100Z", "M24 46c5.900 0 10.900-2 14.500-5.400l-7.100-5.500c-2 1.300-4.500 2.100-7.400 2.100-5.700 0-10.500-3.900-12.300-9H4.300v5.700A22 22 0 0 0 24 46Z",
    "M11.700 28.200a13 13 0 0 1 0-8.400v-5.700H4.300a22 22 0 0 0 0 19.800Z", "M24 10.800c3.200 0 6.100 1.100 8.400 3.300l6.300-6.300A22 22 0 0 0 4.300 14.100l7.400 5.700c1.800-5.200 6.600-9 12.300-9Z",
).map { PathParser().parsePathString(it).toPath() }

@Composable
private fun GoogleButton(enabled: Boolean, onClick: () -> Unit) {
    val tone = LocalTone.current
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).border(1.5.dp, tone.quiet.copy(alpha = .5f), CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 56.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(22.dp)) { withTransform({ scale(size.width / 48f, size.width / 48f, Offset.Zero) }) { SIGN.forEachIndexed { i, path -> drawPath(path, GoogleSign[i]) } } }
        Fit(t("Use Google", "Google बाट"), Type.strong, Modifier.weight(1f, fill = false))
    }
}

private enum class Way { PASSWORD, NEW, LINK, CODE }

// Every way in: Google, the account of the website with a password, or an emailed link.
@Composable
private fun SignIn(notice: T? = null) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val scope = rememberCoroutineScope()
    var way by rememberSaveable { mutableStateOf(Way.PASSWORD) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") } // Not saved anywhere, also not for a turned phone.
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var word by remember { mutableStateOf<T?>(null) }
    val real = Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+").matches(email.trim())

    fun go(to: Way) { way = to; word = null; password = ""; code = "" }
    fun run(done: T, step: suspend () -> Step, after: () -> Unit = {}) {
        busy = true
        word = null
        scope.launch {
            val answer = step()
            busy = false
            word = answer.say(done)
            if (answer == Step.OK) after()
        }
    }

    Panel {
        if (way != Way.CODE) {
            GoogleButton(!busy) {
                busy = true
                word = null
                scope.launch {
                    if (!Account.hasGoogle()) word = T("Google not ready. Use email.", "Google तयार छैन। इमेल चलाउनुहोस्।")
                    else if (runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Account.google(context))) }.isFailure) word = Step.REFUSED.say(T("", ""))
                    busy = false
                }
            }
            Gap(18.dp)
            if (way == Way.NEW) { Field(name, { name = it.take(60) }, t("Name", "नाम")); Gap(12.dp) }
            Field(email, { email = it.take(254) }, t("Email", "इमेल"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false))
        }
        when (way) {
            Way.PASSWORD, Way.NEW -> {
                Gap(12.dp)
                Field(password, { password = it.take(200) }, if (way == Way.NEW) t("Password, 10+ letters", "पासवर्ड, १०+ अक्षर") else t("Password", "पासवर्ड"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), look = PasswordVisualTransformation())
                Gap(16.dp)
                if (way == Way.NEW) Pill(t("Create account", "खाता बनाउने"), { run(T("Signed in", "साइन इन भयो"), { Account.password(context, email, password, name) }) }, Modifier.fillMaxWidth(), Glyph.TICK, go = true, enabled = !busy && real && name.isNotBlank() && password.length >= 10)
                else Pill(t("Log in", "लग इन"), { run(T("Signed in", "साइन इन भयो"), { Account.password(context, email, password) }) }, Modifier.fillMaxWidth(), Glyph.ARROW, go = true, enabled = !busy && real && password.isNotEmpty())
                Gap(12.dp)
                Pill(if (way == Way.NEW) t("Have an account", "खाता छ") else t("New account", "नयाँ खाता"), { go(if (way == Way.NEW) Way.PASSWORD else Way.NEW) }, Modifier.fillMaxWidth(), if (way == Way.NEW) Glyph.PERSON else Glyph.PLUS, quiet = true, enabled = !busy)
                if (way == Way.PASSWORD) { Gap(12.dp); Pill(t("Email a link", "लिंक पठाउने"), { go(Way.LINK) }, Modifier.fillMaxWidth(), Glyph.MAIL, quiet = true, enabled = !busy) }
            }
            Way.LINK -> {
                Gap(16.dp)
                Pill(t("Send link", "लिंक पठाउने"), { run(T("Sent. Check email.", "पठाइयो। इमेल हेर्नुहोस्।"), { Account.send(context, email) }) { way = Way.CODE } }, Modifier.fillMaxWidth(), Glyph.MAIL, go = true, enabled = !busy && real)
                Gap(12.dp)
                Pill(t("Use password", "पासवर्डबाट"), { go(Way.PASSWORD) }, Modifier.fillMaxWidth(), Glyph.BACK, quiet = true, enabled = !busy)
            }
            Way.CODE -> {
                Field(code, { typed -> code = typed.filter { it.isDigit() }.take(10) }, t("Code from email", "इमेलको कोड"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                Gap(14.dp)
                Pill(t("Sign in", "साइन इन"), { run(T("Signed in", "साइन इन भयो"), { Account.enter(context, email, code) }) }, Modifier.fillMaxWidth(), Glyph.TICK, go = true, enabled = !busy && code.length >= 6)
                Gap(12.dp)
                Pill(t("Other email", "अर्को इमेल"), { go(Way.LINK) }, Modifier.fillMaxWidth(), Glyph.BACK, quiet = true, enabled = !busy)
            }
        }
        (word ?: notice)?.let { Gap(12.dp); Text(it[lang], Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong) }
    }
}

// What is kept where, for both pages.
@Composable
private fun Kept() = Panel {
    Details {
        Fine(t("With a password it is the same account as on the Kavach website. The website keeps your name, your email and a scrambled form of the password.", "पासवर्डबाट गर्दा कवच वेबसाइटकै खाता हो। वेबसाइटमा नाम, इमेल र पासवर्डको लुकाइएको रूप रहन्छ।"))
        Fine(t("Messages, codes and contacts stay on this phone.", "सन्देश, कोड र सम्पर्क यही फोनमा रहन्छ।"))
        Fine(t("With an emailed link or Google, Kavach's Supabase server keeps your email, your language, this phone's Android version and, when you press Save family, the names with the last 2 digits of their numbers. Never tell anyone the code.", "लिंक वा Google बाट गर्दा कवचको Supabase सर्भरमा इमेल, भाषा, यो फोनको Android संस्करण र 'परिवार राख्ने' थिचेपछि नाम र नम्बरका अन्तिम २ अङ्क रहन्छ। कोड कसैलाई नभन्नुहोस्।"))
        Fine(t("With Google, the name and picture of your Google account are kept there too. Kavach never sees your Google password.", "Google बाट आउँदा तपाईंको Google खाताको नाम र तस्बिर पनि त्यहीँ रहन्छ। Google को पासवर्ड कवचले कहिल्यै देख्दैन।"))
        Fine(t("The names cannot bring the numbers back on a new phone. Add those again by hand.", "नयाँ फोनमा नामबाट नम्बर फर्किँदैन। नम्बर आफैं फेरि राख्नुपर्छ।"))
    }
}

// The login at the first start. One tap goes past it, because Kavach protects everybody, with
// an account or without.
@Composable
fun SignInFirst(model: KavachModel, next: () -> Unit) {
    val context = LocalContext.current
    val who by Account.email.collectAsStateWithLifecycle()
    fun done() { model.settings.update { it.copy(asked = true) }; model.notice = null; next() }
    BarIcons(LocalDark.current)
    LaunchedEffect(Unit) { Account.load(context) }
    LaunchedEffect(who) { if (who != null) done() }
    Page {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Guard(Mood.CALM, 58.dp)
            Fit(t("Log in", "लग इन"), Type.huge, Modifier.weight(1f).semantics { heading() })
            Pill(t("Skip", "पछि"), { done() }, quiet = true, glyph = Glyph.ARROW, narrow = true)
        }
        Text(t("Kavach works without it.", "यसबिना पनि कवच चल्छ।"), style = Type.body, color = LocalTone.current.quiet)
        SignIn(model.notice)
        Kept()
    }
}

// The account in the settings. Nothing in Kavach needs it, and the page says so first.
@Composable
fun AccountScreen(back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val scope = rememberCoroutineScope()
    val who by Account.email.collectAsStateWithLifecycle()
    val web by Account.web.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var word by remember { mutableStateOf<T?>(null) }
    var held by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(Unit) { Account.load(context) }
    LaunchedEffect(who, web) { word = null; held = if (web) Account.onWebsite(context) else null }

    Page(t("Account", "खाता"), back) {
        Panel(Hero) {
            Text(who ?: t("Optional", "चाहिए मात्र"), style = Type.head)
            Gap(4.dp)
            Text(if (who != null) t("Signed in", "साइन इन छ") else t("Kavach works without it.", "यसबिना पनि कवच चल्छ।"), style = Type.body)
        }
        if (who == null) SignIn()
        else Panel {
            if (web) {
                Text(t("Same login on website", "वेबसाइटमा पनि यही लग इन"), style = Type.strong)
                held?.let { (checks, numbers) -> Gap(4.dp); Text(t("Checks: $checks, blocked: $numbers", "त्यहाँ: ${checks.ne} जाँच, ${numbers.ne} रोकिएको"), style = Type.small, color = LocalTone.current.quiet) }
                Gap(14.dp)
                Pill(t("Open website", "वेबसाइट खोल्ने"), { context.browse("https://kavach.zectra.app/dashboard") }, Modifier.fillMaxWidth(), Glyph.OUT)
            } else Pill(t("Save family", "परिवार राख्ने"), {
                busy = true
                scope.launch { word = Account.sync(context, FamilyStore.get(context).now, lang).say(T("Saved. Names only.", "राखियो। नाम मात्र।")); busy = false }
            }, Modifier.fillMaxWidth(), Glyph.PEOPLE, enabled = !busy)
            Gap(12.dp)
            Pill(t("Sign out", "साइन आउट"), { word = null; scope.launch { Account.leave(context) } }, Modifier.fillMaxWidth(), Glyph.CLOSE, quiet = true, enabled = !busy)
            word?.let { Gap(12.dp); Text(it[lang], Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong) }
        }
        Kept()
    }
}
