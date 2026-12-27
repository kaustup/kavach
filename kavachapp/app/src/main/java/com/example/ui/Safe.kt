package com.example.ui

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.data.AdList
import com.example.data.BlockedBy
import com.example.data.BlockedSite
import com.example.data.Blocklist
import com.example.data.Lang
import com.example.data.Reason
import com.example.data.SafeSites
import com.example.data.Source
import com.example.data.Shared
import com.example.data.Subject
import com.example.data.T
import com.example.data.Update
import com.example.data.Verdict
import com.example.guard.Hitch
import com.example.guard.PhoneCheck
import com.example.guard.SafeMode
import com.example.guard.SafeState
import com.example.guard.SiteActions
import com.example.guard.SiteUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress
import java.util.Date

// One tap switches Safe Mode. Only when the phone has to ask something first the page with the
// explanation opens.
@Composable
internal fun rememberSafeSwitch(open: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    return {
        val now = SafeMode.now
        when {
            now.on && now.hitch == Hitch.PAUSED -> SafeMode.pause(context, false)
            now.on && now.hitch == Hitch.PRIVATE_DNS -> open("safe/on")
            now.on || now.starting -> SafeMode.stop(context)
            SafeMode.consent(context) == null && !SafeMode.otherVpn(context) -> SafeMode.start(context)
            else -> open("safe/on")
        }
    }
}

// The first card of Kavach. Everything on it is real: the state comes from Android, the numbers
// from the list and from what was stopped.
@Composable
internal fun SafeCard(open: (String) -> Unit, modifier: Modifier = Modifier, page: Boolean = false) {
    val context = LocalContext.current
    val view = LocalView.current
    val lang = LocalLang.current
    val state by SafeMode.flow.collectAsStateWithLifecycle()
    val list by Blocklist.flow.collectAsStateWithLifecycle()
    val update by Blocklist.update.collectAsStateWithLifecycle()
    val sites by SafeSites.get(context).flow.collectAsStateWithLifecycle()
    val switch = rememberSafeSwitch(open)
    val theme = LocalTheme.current
    LaunchedEffect(Unit) { Blocklist.load(context); SafeSites.get(context).newDay() }
    var was by remember { mutableStateOf(state.shields) }
    LaunchedEffect(state.shields) { if (state.shields != was) { was = state.shields; tick(view) } }

    Panel(CardTone, modifier, if (page) null else ({ open("safe") }), 18.dp) {
        val tight = LocalDensity.current.fontScale > 1.4f
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("SAFE MODE", Modifier.semantics { heading() }, style = Type.strong, color = LocalTone.current.quiet, maxLines = 1, softWrap = false)
                val color by animateColorAsState(if (state.shields) theme.safe else if (state.hitch != null) theme.warn else LocalTone.current.text, tween(Motion.DRAW), label = "state")
                Text(if (state.shields) t("ON", "चालु") else if (state.starting) "..." else if (state.on) t("Waiting", "पर्खँदै") else t("OFF", "बन्द"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.title, color = color)
                Text(state.hitch?.label?.get(lang) ?: t("Scam site block", "ठगी साइट ब्लक"), style = Type.strong)
            }
        }
        if (tight) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) { SafeShield(state, update, 132.dp); words(Modifier.fillMaxWidth()) }
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { SafeShield(state, update, 136.dp); words(Modifier.weight(1f)) }
        Gap(12.dp)
        val since = state.since.takeIf { it > 0 } // Only going on counts up again.
        val today = counted(sites.today, since)
        val count = counted(list.count, since)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat(grouped(today(), lang), t("Blocked today", "आज रोकिएको"), Modifier.weight(.8f).pop(sites.today))
            Stat(if (list.count == 0) "–" else grouped(count(), lang), t("Scam domains", "ठगी डोमेन"), Modifier.weight(1.2f))
        }
        Gap(12.dp)
        AnimatedContent(state.on || state.starting, transitionSpec = { fadeIn(tween(Motion.MOVE)) togetherWith fadeOut(tween(Motion.QUICK)) }, label = "button") { on ->
            Pill(
                when { on && state.hitch == Hitch.PAUSED -> t("Start again", "फेरि चलाउने"); on && state.hitch == Hitch.PRIVATE_DNS -> t("Fix it", "मिलाउने"); on -> t("OFF Garnu", "बन्द गर्नुहोस्"); else -> t("ON Garnu", "चालु गर्नुहोस्") },
                switch, Modifier.fillMaxWidth(), Glyph.POWER, quiet = on && state.hitch == null, go = !on || state.hitch != null,
            )
        }
        if (list.lists.isNotEmpty()) {
            Gap(10.dp)
            Text(age(list), style = Type.small, color = LocalTone.current.quiet)
            if (page) Details(t("Sources", "स्रोत")) { Fine(list.lists.joinToString(", ") { it.source.title }) }
        }
    }
}

@Composable
private fun age(list: Blocklist.Info): String =
    if (list.checked > 0) t("Updated ${ago(list.checked)}.", "अपडेट: ${ago(list.checked)}।")
    else DateFormat.getMediumDateFormat(LocalContext.current).format(Date(list.lists.maxOf { it.listed })).let { t("List of $it.", "$it को सूची।") }

@Composable
private fun Stat(number: String, words: String, modifier: Modifier) = Column(modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(LocalTone.current.well).padding(horizontal = 14.dp, vertical = 11.dp).semantics(mergeDescendants = true) {}) {
    BasicText(number, style = Type.head.copy(color = LocalTone.current.text), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(11.sp, Type.head.fontSize, .5.sp))
    Text(words, style = Type.small, color = LocalTone.current.quiet)
}

// What Safe Mode does, before Android asks its own question. This also explains what stands in
// the way when something does.
@Composable
fun SafeAsk(open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val state by SafeMode.flow.collectAsStateWithLifecycle()
    var other by remember { mutableStateOf(SafeMode.otherVpn(context)) }
    LifecycleResumeEffect(Unit) { other = SafeMode.otherVpn(context); onPauseOrDispose {} }
    fun begin() { if (SafeMode.start(context)) { back(); open("safe") } }
    val ask = rememberLauncherForActivityResult(StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK || VpnService.prepare(context) == null) begin() else SafeMode.refused(context) }
    Page("Safe Mode", back) {
        if (state.hitch == Hitch.PRIVATE_DNS) {
            Panel(SoftWarn) {
                Text(t("Private DNS chha", "Private DNS छ"), style = Type.title)
                Gap(8.dp)
                Text(t("Settings, Network, Private DNS, Off", "Settings, Network, Private DNS, Off"), style = Type.lead)
                Details { Fine(t("Your phone asks a server of its own where sites are, so Kavach cannot see scam sites. In the phone's settings open Network, then Private DNS, and choose Automatic or Off.", "तपाईंको फोनले साइटको ठेगाना आफ्नै सर्भरलाई सोध्छ, त्यसैले कवचले ठगी साइट देख्दैन। फोनको सेटिङमा Network, त्यसपछि Private DNS खोलेर Automatic वा Off छान्नुहोस्।")) }
                Gap(14.dp)
                Pill(t("Open settings", "सेटिङ खोल्नुहोस्"), { context.launch(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }, Modifier.fillMaxWidth(), glyph = Glyph.SETTINGS)
                Gap(12.dp)
                Pill(t("OFF Garnu", "बन्द गर्नुहोस्"), { SafeMode.stop(context); back() }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.POWER)
            }
            return@Page
        }
        if (state.hitch == Hitch.PERMISSION || state.hitch == Hitch.FAILED) Panel(SoftWarn, padding = 18.dp) {
            Text(if (state.hitch == Hitch.PERMISSION) t("OFF. Permission chainchha.", "बन्द। अनुमति चाहिन्छ।") else t("Did not start. Try again.", "सुरु भएन। फेरि गर्नुहोस्।"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.lead)
        }
        if (other) Panel(SoftWarn, padding = 18.dp) {
            Text(t("Arko VPN chha", "अर्को VPN छ"), style = Type.head)
            Gap(4.dp)
            Text(t("It will stop", "त्यो बन्द हुन्छ"), style = Type.body)
        }
        Panel(Hero) {
            Text(t("Scam site block", "ठगी साइट ब्लक"), style = Type.head)
            Gap(16.dp)
            listOf(
                Glyph.GLOBE to T("Checks site names", "साइटको नाम जाँच्छ"),
                Glyph.LOCK to T("Never sees passwords", "पासवर्ड देख्दैन"),
                Glyph.KEY to T("Phone asks for VPN", "फोनले VPN सोध्छ"),
            ).forEach { (glyph, words) ->
                Row(Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) { GlyphIcon(glyph, 24.dp, LocalTone.current.accent); Text(words[LocalLang.current], Modifier.weight(1f), style = Type.body) }
            }
            Gap(6.dp)
            Details {
                Fine(t("When an app looks up a site, Kavach compares the name with a list on this phone. It sees only site names, never pages, passwords or messages.", "कुनै एपले साइट खोज्दा कवचले त्यसको नाम यही फोनको सूचीसँग दाँज्छ। नाम मात्र देख्छ, पेज, पासवर्ड वा सन्देश होइन।"))
                Fine(t("Android will ask to allow a VPN. That is how Kavach gets the names. Nothing goes to a server of ours, and nothing is sold.", "Android ले VPN को अनुमति माग्छ। कवचले नाम यसैबाट पाउँछ। हाम्रो कुनै सर्भरमा केही जाँदैन, केही बेचिँदैन।"))
            }
            Gap(12.dp)
            Pill(t("ON Garnu", "चालु गर्नुहोस्"), {
                val wish = SafeMode.consent(context)
                if (wish == null) begin() else runCatching { ask.launch(wish) }.onFailure { SafeMode.refused(context) }
            }, Modifier.fillMaxWidth(), Glyph.SHIELD, go = true)
            Gap(12.dp)
            Pill(t("Not now", "अहिले होइन"), { if (!state.on) SafeMode.stop(context); back() }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.CLOSE)
        }
        Limits()
    }
}

@Composable
private fun Limits() = Panel(padding = 18.dp) {
    Details(t("Cannot block all", "सबै रोक्दैन")) {
        Fine(t("Scam sites that are not on the list yet. No list has all of them.", "सूचीमा अझै नपरेका ठगी साइट। कुनै सूचीमा सबै हुँदैनन्।"))
        Fine(t("Sites opened by a bare number instead of a name, and apps that look up names in their own hidden way.", "नामको सट्टा नम्बरले खोलिएका साइट, र आफ्नै लुकेको तरिकाले नाम खोज्ने एप।"))
        Fine(t("Files that are already on the phone, and scam calls. Guard, Download Guard and call blocking are for those.", "फोनमा आइसकेका फाइल र ठगी कल। तिनका लागि रक्षक, डाउनलोड रक्षक र कल ब्लकिङ छन्।"))
    }
}

@Composable
fun SafeScreen(model: KavachModel, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val scope = rememberCoroutineScope()
    val store = SafeSites.get(context)
    val state by SafeMode.flow.collectAsStateWithLifecycle()
    val sites by store.flow.collectAsStateWithLifecycle()
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    Page("Safe Mode", back) {
        SafeCard(open, page = true)
        if (state.shields) Panel(CardTone, padding = 18.dp) {
            ActionRow(Glyph.PAUSE, t("Pause 10 min", "१० मिनेट रोक्ने"), t("Starts again itself", "आफैं फेरि चल्छ"), { SafeMode.pause(context, true) })
        }
        Ads(model, state)
        Proof(state)
        Lists()
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Stopped sites", "रोकिएका साइट"), Modifier.weight(1f).semantics { heading() }, style = Type.head)
                if (sites.history.isNotEmpty()) RoundButton(Glyph.TRASH, t("Clear the list", "सूची खाली गर्नुहोस्"), store::clear)
            }
            if (sites.history.isEmpty()) Text(t("Nothing blocked yet", "अझै केही रोकिएको छैन"), Modifier.padding(top = 6.dp), style = Type.body, color = LocalTone.current.quiet)
            sites.history.take(20).forEach { site -> SiteRow(site) { open("site/${site.time}") } }
            if (sites.history.isNotEmpty()) Text(t("Only on this phone", "यही फोनमा मात्र"), Modifier.padding(top = 8.dp), style = Type.small, color = LocalTone.current.quiet)
        }
        Rules(model, store)
        Panel(padding = 18.dp) {
            ActionRow(Glyph.DEVICE, t("Auto start", "आफैं सुरु"), t("After restart", "रिस्टार्टपछि"), { model.settings.update { it.copy(safeBoot = !it.safeBoot) } }, settings.safeBoot)
            ActionRow(Glyph.DOWNLOAD, t("Daily list", "दैनिक सूची"), t("Wi-Fi, 13 MB", "Wi-Fi, १३ MB"), { model.settings.update { it.copy(safeUpdate = !it.safeUpdate) }; SiteUpdate.sync(context) }, settings.safeUpdate)
            ActionRow(Glyph.KEY, t("Encrypted DNS", "इन्क्रिप्टेड DNS"), t("By Cloudflare 1.1.1.1", "Cloudflare 1.1.1.1 बाट"), { model.settings.update { it.copy(safeDns = !it.safeDns) } }, settings.safeDns)
            ActionRow(Glyph.OUT, t("Skipped apps", "छोडिएका एप"), if (sites.around.isEmpty()) t("None", "कुनै छैन") else sites.around.joinToString(", ") { PhoneCheck.label(context, it) }, { open("safe/apps") })
        }
        Limits()
    }
}

// Ads and tracking, apart from the scams. The numbers are what this phone really stopped and
// what is really on the list.
@Composable
private fun Ads(model: KavachModel, state: SafeState) = Panel(padding = 18.dp) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val ads by AdList.flow.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { AdList.load(context) }
    ActionRow(Glyph.CLOSE, t("Block ads", "विज्ञापन रोक्ने"), if (state.shields) t("Working now", "अहिले चल्दैछ") else t("Waits for Safe Mode", "Safe Mode पर्खँदै"), { model.settings.update { it.copy(ads = !it.ads) } }, settings.ads)
    if (settings.ads) {
        Gap(10.dp)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat(grouped(ads.today, lang), t("Stopped today", "आज रोकिएको"), Modifier.weight(1f).pop(ads.today))
            Stat(grouped(ads.count, lang), t("Ad servers", "विज्ञापन सर्भर"), Modifier.weight(1f))
        }
        if (ads.starter || ads.busy) {
            Gap(12.dp)
            Pill(if (ads.busy) t("Getting it", "ल्याउँदै") else t("Full list, 1 MB", "पूरा सूची, १ MB"), { UpdateScope.launch { AdList.refresh(context.applicationContext) } }, Modifier.fillMaxWidth(), Glyph.DOWNLOAD, quiet = true, enabled = !ads.busy)
        }
        ads.why?.let { Gap(8.dp); Text(it[lang], Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.small, color = LocalTheme.current.warn) }
        Gap(8.dp)
        Details {
            Fine(t("Stops many ads and trackers in apps and on websites. It cannot remove ads that come from the same place as the content, such as on YouTube, Facebook or TikTok.", "एप र वेबसाइटका धेरै विज्ञापन र ट्र्याकर रोक्छ। YouTube, Facebook वा TikTok जस्तै सामग्रीसँगै आउने विज्ञापन हटाउन सक्दैन।"))
            Fine(t("If something stops working, switch this off or allow the site below.", "केही नचलेमा यो बन्द गर्नुहोस् वा तल साइट खोल्न दिनुहोस्।"))
            Fine(t("Full list: ${Source.ANUDEEP.title}, ${Source.ANUDEEP.terms.en}, not our partner.", "पूरा सूची: ${Source.ANUDEEP.title}, ${Source.ANUDEEP.terms.ne}, साझेदार होइन।"))
        }
    }
}

// A real test anybody can do, with a harmless site that is kept for examples.
@Composable
private fun Proof(state: SafeState) = Panel(SoftNavy) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var good by remember { mutableStateOf<Boolean?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t("Test it", "जाँच्नुहोस्"), Modifier.weight(1f).semantics { heading() }, style = Type.head)
        Text(t("Demo", "डेमो"), style = Type.small, color = LocalTone.current.quiet)
    }
    Gap(4.dp)
    Details { Fine(t("${SafeSites.DEMO} is a real, harmless site that is kept for examples. With Safe Mode OFF it opens. With Safe Mode ON it does not. It is not counted as a blocked scam.", "${SafeSites.DEMO} उदाहरणका लागि राखिएको साँचो, हानि नगर्ने साइट हो। Safe Mode बन्द हुँदा खुल्छ, चालु हुँदा खुल्दैन। यो रोकिएको ठगीमा गनिँदैन।")) }
    Gap(14.dp)
    if (state.shields) {
        Pill(if (busy) t("Testing...", "जाँच्दै...") else t("Test now", "अहिले जाँच्नुहोस्"), {
            busy = true; good = null
            scope.launch {
                val begin = System.currentTimeMillis()
                // A new name each time, so that no old answer is remembered anywhere.
                launch(Dispatchers.IO) { runCatching { InetAddress.getByName("kavach$begin.${SafeSites.DEMO}") } }
                good = withTimeoutOrNull(5_000) { SafeMode.proved.first { it >= begin } } != null
                busy = false
            }
        }, Modifier.fillMaxWidth(), enabled = !busy, glyph = Glyph.SEARCH)
        Gap(8.dp)
    }
    good?.let {
        Row(Modifier.padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DrawnSign(it, 26.dp, if (it) LocalTheme.current.safe else LocalTheme.current.danger)
            Text(if (it) t("Blocked. It works.", "रोकियो। काम गर्छ।") else t("Not blocked. Switch it off and on.", "रोकिएन। बन्द गरी चालु गर्नुहोस्।"), Modifier.weight(1f), style = Type.strong)
        }
    }
    Pill(t("Open browser", "ब्राउजर खोल्ने"), { context.browse("http://${SafeSites.DEMO}") }, Modifier.fillMaxWidth(), Glyph.OUT, quiet = true)
}

// Where the names come from, how many, how old, and a button for new ones.
@Composable
private fun Lists() = Panel {
    val context = LocalContext.current
    val lang = LocalLang.current
    val scope = rememberCoroutineScope()
    val list by Blocklist.flow.collectAsStateWithLifecycle()
    val update by Blocklist.update.collectAsStateWithLifecycle()
    Text(t("The list", "सूची"), Modifier.semantics { heading() }, style = Type.head)
    list.lists.forEach { one ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { context.browse(one.source.page) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Tile(Glyph.GLOBE)
            Column(Modifier.weight(1f)) {
                Text(one.source.title, style = Type.strong)
                Text(t("${grouped(one.codes.size, lang)} domains, ${one.source.terms.en}", "${grouped(one.codes.size, lang)} डोमेन, ${one.source.terms.ne}"), style = Type.small, color = LocalTone.current.quiet)
                Text(DateFormat.getMediumDateFormat(context).format(Date(one.listed)), style = Type.small, color = LocalTone.current.quiet)
            }
            GlyphIcon(Glyph.OUT, 18.dp, LocalTone.current.quiet)
        }
    }
    Text(if (list.starter) t("This list came with the app and also works offline.", "यो सूची एपसँगै आएको हो, इन्टरनेट बिना पनि चल्छ।") else age(list), Modifier.padding(vertical = 6.dp), style = Type.body)
    when (val now = update) {
        Update.Idle -> {}
        is Update.Loading -> { Text(t("Getting ${now.source.title}", "${now.source.title} ल्याउँदै"), style = Type.strong); Gap(8.dp); Bar(now.part) }
        is Update.Done -> Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DrawnSign(true, 24.dp, LocalTheme.current.safe, now)
            Text(if (now.now == now.before) t("Newest list", "नयाँ सूची नै छ") else t("${grouped(now.before, lang)} before, ${grouped(now.now, lang)} now.", "पहिले ${grouped(now.before, lang)}, अहिले ${grouped(now.now, lang)}।"), Modifier.weight(1f), style = Type.strong)
        }
        is Update.Failed -> Text(t("Update failed. ", "अपडेट भएन। ") + now.why[lang] + t(" The list on the phone still works.", " फोनमा भएको सूची चलिरहेको छ।"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong, color = LocalTheme.current.warn)
    }
    Gap(10.dp)
    Pill(t("Update, 12 MB", "अपडेट, १२ MB"), { UpdateScope.launch { Blocklist.refresh(context.applicationContext) } }, Modifier.fillMaxWidth(), Glyph.DOWNLOAD, quiet = true, enabled = update !is Update.Loading)
    Gap(8.dp)
    Text(t("Free lists, not our partners", "खुला सूची, साझेदार होइन"), style = Type.small, color = LocalTone.current.quiet)
    var licence by rememberSaveable { mutableStateOf(false) }
    val words = remember { runCatching { context.assets.open("licences/phishing-database.txt").bufferedReader().readText().trim() }.getOrDefault("") }
    Pill(if (licence) t("Close licence", "लाइसेन्स बन्द") else t("Licence", "लाइसेन्स"), { licence = !licence }, quiet = true, narrow = true, glyph = Glyph.LIST)
    if (licence) Text(words, Modifier.arrive(0), style = Type.small, color = LocalTone.current.quiet)
}

// An update goes on when the page is left.
private val UpdateScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)

@Composable
private fun SiteRow(site: BlockedSite, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    VerdictTile(Verdict.DANGER)
    Column(Modifier.weight(1f)) {
        Text(site.domain, style = Type.strong, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Text(listOfNotNull(site.by.label[LocalLang.current], site.app, ago(site.time)).joinToString(", "), style = Type.small, color = LocalTone.current.quiet)
    }
    GlyphIcon(Glyph.NEXT, 20.dp, LocalTone.current.quiet)
}

// Sites the person decides about: blocked by them, or trusted by them.
@Composable
private fun Rules(model: KavachModel, store: SafeSites) = Panel {
    val sites by store.flow.collectAsStateWithLifecycle()
    var typed by rememberSaveable { mutableStateOf("") }
    Text(t("Your own rules", "तपाईंका आफ्नै नियम"), Modifier.semantics { heading() }, style = Type.head)
    Gap(10.dp)
    Field(typed, { typed = it.take(200) }, t("Block a site", "साइट रोक्ने"), hint = "scam-site.com")
    Gap(10.dp)
    val host = typed.trim().substringAfter("://").substringBefore('/').let(Blocklist::name)
    Pill(t("Block", "ब्लक"), { host?.let { store.block(it); typed = ""; model.done(T("Blocked on this phone.", "यही फोनमा ब्लक भयो।")) } }, Modifier.fillMaxWidth(), quiet = true, enabled = host != null, glyph = Glyph.BLOCK)
    @Composable
    fun rule(site: String, words: String) = Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(site, style = Type.strong, maxLines = 1, overflow = TextOverflow.MiddleEllipsis); Text(words, style = Type.small, color = LocalTone.current.quiet) }
        RoundButton(Glyph.TRASH, t("Remove the rule", "नियम हटाउनुहोस्"), { store.forget(site) })
    }
    sites.mine.forEach { rule(it, t("You blocked it", "तपाईंले रोकेको")) }
    sites.allowed.forEach { rule(it, t("Always opens", "सधैं खुल्छ")) }
}

// One stopped site, why, and what the person can do if the list is wrong.
@Composable
fun SiteScreen(model: KavachModel, id: Long, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    val scope = rememberCoroutineScope()
    val store = SafeSites.get(context)
    val site = remember(id) { store.now.history.find { it.time == id } }
    LaunchedEffect(site) { if (site == null) { back(); open("safe") } }
    if (site == null) return
    var asking by rememberSaveable { mutableStateOf(false) }
    val fake = SafeSites.fake(site.host)
    val reports by produceState(0) { value = if (Shared.available && model.settings.now.shared) runCatching { Subject.link(site.domain, "")?.let { Shared.reported(context)[it.code] } }.getOrNull() ?: 0 else 0 }
    Page(null, back) {
        Panel(Danger) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SmallGuard(Mood.CROSS, 58.dp)
                Text(t("Site block", "साइट ब्लक"), Modifier.weight(1f).semantics { heading() }, style = Type.title)
            }
            Gap(14.dp)
            TornSlip(site.domain, Modifier.fillMaxWidth())
            Gap(12.dp)
            Chips(listOfNotNull(fake?.first, site.by.label))
        }
        Panel {
            Text(t("Why", "किन"), style = Type.head)
            Gap(6.dp)
            Text(
                when (site.by) {
                    BlockedBy.LIST -> t("It is on a list of scam sites: ${site.sources.joinToString(", ")}.", "यो ठगी साइटको सूचीमा छ: ${site.sources.joinToString(", ")}।")
                    BlockedBy.YOU -> t("Blocked by you", "तपाईंले रोक्नुभएको")
                    BlockedBy.DEMO -> t("Demo site, harmless", "डेमो साइट, हानि छैन")
                }, style = Type.body,
            )
            fake?.let { Text(t("Real: ${it.second}", "साँचो: ${it.second}"), Modifier.padding(top = 8.dp), style = Type.strong) }
            if (reports > 0) Text(t("${grouped(reports, lang)} community reports", "${grouped(reports, lang)} समुदाय रिपोर्ट"), Modifier.padding(top = 8.dp), style = Type.strong)
            Text(listOfNotNull(site.app?.let { t("Asked by $it", "$it ले खोजेको") }, DateUtils.formatDateTime(context, site.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)).joinToString(", "), Modifier.padding(top = 8.dp), style = Type.small, color = LocalTone.current.quiet)
        }
        if (Shared.available && site.by != BlockedBy.DEMO) Panel(padding = 18.dp) {
            ActionRow(Glyph.SHARE, t("Report scam", "ठगी रिपोर्ट"), t("Hash only", "ह्यास मात्र"), { Subject.link(site.domain, "")?.let { model.report(listOf(it)) {} } })
        }
        Panel {
            Text(t("Wrong block?", "गल्तीले रोकियो?"), style = Type.head)
            Gap(6.dp)
            Text(t("Not sure? Do not open.", "पक्का छैन? नखोल्नुहोस्।"), style = Type.body)
            Gap(14.dp)
            if (!asking) Pill(t("Yo thik chha", "यो ठिक छ"), { asking = true }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.TICK)
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("It may steal. Never log in.", "चोर्न सक्छ। लगइन नगर्नुहोस्।"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong, color = LocalTheme.current.danger)
                Pill(t("Keep blocked", "ब्लकै राख्ने"), { asking = false }, Modifier.fillMaxWidth(), go = true, glyph = Glyph.SHIELD)
                Pill(t("Open 10 min", "१० मिनेट खोल्ने"), { store.once(site.domain); model.done(T("Open for 10 minutes.", "१० मिनेट खुल्छ।")); back() }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.OUT)
                if (site.by != BlockedBy.DEMO) Pill(t("Always allow", "सधैं खोल्न दिने"), { store.allow(site.domain); model.done(T("Always opens now.", "अब सधैं खुल्छ।")); back() }, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.TICK)
            }
        }
    }
}

// Apps that may go around Safe Mode, for the rare one that does not work with it.
@Composable
fun SafeApps(back: () -> Unit) {
    val context = LocalContext.current
    val store = SafeSites.get(context)
    val sites by store.flow.collectAsStateWithLifecycle()
    val apps by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0) }.getOrDefault(emptyList())
                .map { it.activityInfo.packageName }.distinct().filter { it != context.packageName }.map { it to PhoneCheck.label(context, it) }.sortedBy { it.second.lowercase() }
        }
    }
    Page(t("Skipped apps", "छोडिएका एप"), back) {
        Panel(SoftWarn, padding = 18.dp) { Text(t("Not protected in these apps", "यी एपमा सुरक्षा छैन"), style = Type.strong) }
        Panel(padding = 18.dp) { apps?.forEach { (name, label) -> ActionRow(Glyph.DEVICE, label, name, { store.around(name, name !in sites.around) }, name in sites.around) } }
    }
}

// The side tab folded out, when a site was stopped.
@Composable
fun SiteCard(site: BlockedSite, actions: SiteActions) {
    val view = LocalView.current
    LaunchedEffect(Unit) { tick(view) }
    WarnCard(Warned.of(com.example.guard.siteFound(site)), actions, onIdle = actions.rest, demo = site.by == BlockedBy.DEMO)
}
