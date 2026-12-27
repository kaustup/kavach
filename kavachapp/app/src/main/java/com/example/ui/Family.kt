package com.example.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KavachModel
import com.example.data.Family
import com.example.data.FamilyNumber
import com.example.data.FamilyStore
import com.example.data.Member
import com.example.data.Relation
import com.example.data.Saved
import com.example.data.T
import com.example.data.Typed
import com.example.data.familyQuestion
import com.example.data.ne
import kotlinx.coroutines.delay

// What is in the form. [id] is set when somebody is changed, [picked] when it came from the
// contacts.
private data class Draft(val id: Long? = null, val name: String = "", val relation: Relation = Relation.AAMA, val typed: Typed = Typed(FamilyNumber.NEPAL, ""), val picked: Boolean = false) {
    companion object {
        val Saver = listSaver<Draft?, Any>({ d -> if (d == null) listOf() else listOf(d.id ?: -1L, d.name, d.relation.name, d.typed.code, d.typed.digits, d.picked) }, { l ->
            if (l.isEmpty()) null else Draft((l[0] as Long).takeIf { it >= 0 }, l[1] as String, Relation.valueOf(l[2] as String), Typed(l[3] as String, l[4] as String), l[5] as Boolean)
        })
    }
}

internal fun tick(view: View) { view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY) }

// The row on the Protect page. [open] gets true when nobody is saved yet and the choice how to
// add somebody should open.
@Composable
internal fun FamilyCard(open: (Boolean) -> Unit) {
    val family by FamilyStore.get(LocalContext.current).flow.collectAsStateWithLifecycle()
    Panel(if (family.members.isEmpty()) CardTone else SoftSafe, padding = 18.dp) {
        Text(t("Family", "परिवार"), style = Type.head)
        Text(family.primary?.let { t("First call: ${it.name}", "पहिलो फोन: ${it.name}") } ?: t("People you trust", "भरोसाका मान्छे"), style = Type.body, color = LocalTone.current.quiet)
        Gap(12.dp)
        if (family.members.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { family.inOrder.forEach { Avatar(it, 44.dp) } }
            Gap(12.dp)
        }
        Pill(if (family.members.isEmpty()) t("Family add garnu", "परिवार थप्नुहोस्") else t("Family herna", "परिवार हेर्नुहोस्"), { open(family.members.isEmpty()) }, Modifier.fillMaxWidth(), if (family.members.isEmpty()) Glyph.PLUS else Glyph.PEOPLE)
    }
}

@Composable
fun FamilyScreen(model: KavachModel, back: () -> Unit) {
    val context = LocalContext.current
    val store = FamilyStore.get(context)
    val family by store.flow.collectAsStateWithLifecycle()
    var draft by rememberSaveable(stateSaver = Draft.Saver) { mutableStateOf<Draft?>(null) }
    var choose by rememberSaveable { mutableStateOf(false) }
    var joining by remember { mutableStateOf<Long?>(null) }
    var said by remember { mutableStateOf<T?>(null) }
    var leaving by remember { mutableStateOf<Member?>(null) }
    var undo by remember { mutableStateOf<Pair<Member, Boolean>?>(null) }
    var testing by rememberSaveable { mutableStateOf<Long?>(null) }

    val contacts = rememberLauncherForActivityResult(StartActivityForResult()) { result ->
        // Nothing comes back when the person went back without choosing. Then the choice simply stays open.
        val picked = result.data?.data ?: return@rememberLauncherForActivityResult
        val person = readContact(context, picked)
        choose = false
        draft = if (person == null) Draft().also { model.notice = T("Contact padhna milena. Number lekhnu.", "सम्पर्क पढ्न मिलेन। नम्बर लेख्नुहोस्।") }
        else Draft(name = person.first, typed = FamilyNumber.read(person.second), picked = true)
    }
    val add = { if (family.isFull) model.notice = T("5 jana bhayo. Ek jana hatayera add gara.", "५ जना भयो। एक जना हटाएर थप्नुहोस्।") else choose = true }

    LaunchedEffect(model.begin) { if (model.begin == "family/add") { model.begin = null; draft = null; testing = null; add() } }
    LaunchedEffect(undo) { if (undo != null) { delay(7000); undo = null } }

    val test = family.members.find { it.id == testing }
    if (test != null) {
        BackHandler { testing = null }
        return FamilyStop(test, family, demo = true, null, { testing = null }, { testing = null })
    }
    draft?.let { now ->
        BackHandler { draft = null }
        return Form(now, { draft = it }, { draft = null }) {
            val before = family.members.map { it.id }
            store.save(now.name, now.relation, now.typed, now.id).also { answer ->
                if (answer != Saved.OK) return@also
                // Only what is really stored gets here.
                draft = null
                joining = store.now.members.firstOrNull { it.id !in before }?.id
                said = if (now.id == null) T("Family add bhayo", "परिवार थपियो") else T("Save bhayo", "सेभ भयो")
            }
        }
    }

    BackHandler(choose) { choose = false }
    Box(Modifier.fillMaxSize()) {
        Page(t("Family", "परिवार"), back) {
            LaunchedEffect(said) { if (said != null) { delay(4500); said = null } }
            Text(
                said?.get(LocalLang.current) ?: t("People you trust", "भरोसाका मान्छे"), Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = if (said != null) Type.head else Type.lead, color = if (said != null) LocalTheme.current.safe else LocalTone.current.quiet,
            )
            FamilyCircle(family, joining, leaving?.id, add, { context.dial(it.number) }) { joining = null }
            if (family.isFull) Text(t("Circle full", "घेरा पूरा"), Modifier.fillMaxWidth(), style = Type.strong, color = LocalTheme.current.safe, textAlign = TextAlign.Center)
            else Pill(t("Family add garnu", "परिवार थप्नुहोस्"), add, Modifier.fillMaxWidth(), Glyph.PLUS, go = family.members.isEmpty(), quiet = family.members.isNotEmpty())
            family.inOrder.forEach { member ->
                androidx.compose.runtime.key(member.id) {
                    MemberCard(
                        member, member.id == family.primary?.id, leaving?.id == member.id, only = family.members.size == 1,
                        onCall = { if (!context.dial(member.number)) model.notice = NOT_ON_THIS_PHONE },
                        onMessage = { if (!context.message(member, familyHello(it))) model.notice = NOT_ON_THIS_PHONE },
                        onTest = { testing = member.id }, onEdit = { draft = Draft(member.id, member.name, member.relation, FamilyNumber.read(member.number)) },
                        onFirst = { if (!store.makePrimary(member.id)) model.notice = SAVE_FAILED }, onRemove = { leaving = member },
                        onGone = {
                            val first = store.now.primary?.id == member.id
                            if (store.remove(member.id)) undo = member to first else model.notice = SAVE_FAILED
                            leaving = null
                        },
                    )
                }
            }
            Text(t("Saved on this phone only", "यो फोनमा मात्र"), Modifier.padding(horizontal = 4.dp), style = Type.small, color = LocalTone.current.quiet)
            if (undo != null) Gap(76.dp)
        }
        Undo(undo?.first, Modifier.align(Alignment.BottomCenter)) {
            undo?.let { (member, first) -> if (!store.restore(member, first)) model.notice = SAVE_FAILED }
            undo = null
        }
        AddSheet(choose, { choose = false }, {
            if (!context.canPick { contacts.launch(it) }) { choose = false; draft = Draft(); model.notice = T("Contacts khulena. Number lekhnu.", "सम्पर्क खुलेन। नम्बर लेख्नुहोस्।") }
        }) { choose = false; draft = Draft() }
    }
}

private val SAVE_FAILED = T("Save bhayena. Feri gara.", "सेभ भएन। फेरि गर्नुहोस्।")

private fun familyHello(lang: com.example.data.Lang) = T("Namaste! Kavach ma timilai family rakheko chhu. Shanka lagda phone garchhu.", "नमस्ते! कवचमा तपाईंलाई परिवार राखेको छु। शंका लागे फोन गर्नेछु।")[lang]

private inline fun Context.canPick(open: (Intent) -> Unit) = runCatching { open(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }.isSuccess

// Reads the one entry the person chose. The phone's own contact list allows exactly that, so
// Kavach needs no permission.
internal fun readContact(context: Context, uri: Uri): Pair<String, String>? = runCatching {
    context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { row ->
        if (row.moveToFirst()) row.getString(0).orEmpty() to row.getString(1).orEmpty() else null
    }
}.getOrNull()

// Opens a chat with the words already written. The person sends it, or not.
internal fun Context.message(member: Member, text: String): Boolean {
    val whatsapp = Uri.parse("whatsapp://send").buildUpon().appendQueryParameter("phone", FamilyNumber.digits(member.number)).appendQueryParameter("text", text).build()
    if (member.mobile) listOf("com.whatsapp", "com.whatsapp.w4b").forEach { app -> if (launch(Intent(Intent.ACTION_VIEW, whatsapp).setPackage(app))) return true }
    return launch(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", member.number, null)).putExtra("sms_body", text))
}

// How to add

@Composable
private fun AddSheet(shown: Boolean, close: () -> Unit, onContacts: () -> Unit, onType: () -> Unit) {
    val quick = if (isStill()) 0 else 200
    AnimatedVisibility(shown, enter = fadeIn(tween(quick)), exit = fadeOut(tween(quick))) {
        Box(Modifier.fillMaxSize().background(LocalTheme.current.veil).clickable(remember { MutableInteractionSource() }, null, onClickLabel = t("Close", "बन्द"), onClick = close))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(shown, enter = slideInVertically(tween(quick)) { it / 2 } + fadeIn(tween(quick)), exit = slideOutVertically(tween(quick)) { it / 2 } + fadeOut(tween(quick))) {
            Panel(CardTone, Modifier.statusBarsPadding().navigationBarsPadding().padding(14.dp).widthIn(max = 480.dp), padding = 0.dp) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(t("Kasari add garne?", "कसरी थप्ने?"), Modifier.semantics { heading() }, style = Type.title)
                    Pill(t("Contacts bata", "सम्पर्कबाट"), onContacts, Modifier.fillMaxWidth(), Glyph.PERSON, go = true)
                    Pill(t("Number lekhnu", "नम्बर लेख्ने"), onType, Modifier.fillMaxWidth(), Glyph.EDIT)
                    Pill(t("Close", "बन्द"), close, Modifier.fillMaxWidth(), quiet = true, glyph = Glyph.CLOSE)
                }
            }
        }
    }
}

// The form

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Form(draft: Draft, change: (Draft) -> Unit, close: () -> Unit, save: () -> Saved) {
    val theme = LocalTheme.current
    val lang = LocalLang.current
    val view = LocalView.current
    val focus = LocalFocusManager.current
    val still = isStill()
    var wrong by rememberSaveable { mutableStateOf<Saved?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    val number = FamilyNumber.complete(draft.typed)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(tries) { if (tries > 0 && !still) shake.animateTo(0f, keyframes { durationMillis = 320; 6f at 60; -6f at 130; 4f at 200; -3f at 260 }) }
    val press = {
        wrong = save().takeIf { it != Saved.OK }
        if (wrong != null) { tries++; if (Build.VERSION.SDK_INT >= 30) view.performHapticFeedback(HapticFeedbackConstants.REJECT) } else focus.clearFocus()
    }
    val hint = when (wrong) {
        Saved.BAD_NUMBER -> t("Number milena", "नम्बर मिलेन"); Saved.DUPLICATE -> t("Pahilai chha", "पहिल्यै छ")
        Saved.FULL -> t("5 jana bhayo", "५ जना भयो"); Saved.FAILED -> SAVE_FAILED[lang]; else -> null
    }
    // The card grows out of the contact that was chosen.
    val grow = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(.75f, Spring.StiffnessMediumLow)) }

    Surface(PageTone) {
        Column(Modifier.fillMaxSize().page().statusBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundButton(Glyph.BACK, t("Back", "पछाडि"), close)
                    Text(if (draft.id != null) t("Edit", "मिलाउने") else if (draft.picked) t("Thik chha?", "ठीक छ?") else t("Family add garnu", "परिवार थप्ने"), Modifier.weight(1f).semantics { heading() }, style = Type.title)
                }
                Panel(modifier = Modifier.graphicsLayer { scaleX = .92f + .08f * grow.value; scaleY = scaleX; translationY = 60.dp.toPx() * (1 - grow.value) }, padding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Avatar(draft.name, 60.dp, Modifier.graphicsLayer { scaleX = .7f + .3f * grow.value; scaleY = scaleX })
                        Column(Modifier.weight(1f)) {
                            Text(draft.name.ifBlank { t("Naam", "नाम") }, style = Type.head)
                            Text(draft.relation.label[lang], style = Type.body, color = LocalTone.current.quiet)
                        }
                    }
                    Gap(16.dp)
                    Field(draft.name, { change(draft.copy(name = it.take(40))); if (wrong == Saved.NO_NAME) wrong = null }, t("Naam", "नाम"), hint = t("Aama ko naam", "आमाको नाम"),
                        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next))
                    if (wrong == Saved.NO_NAME) Wrong(t("Naam lekhnu", "नाम लेख्नुहोस्"))
                    Gap(16.dp)
                    Text(t("Ko ho?", "को हो?"), style = Type.strong)
                    Gap(8.dp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Relation.entries.forEachIndexed { i, relation ->
                            val spring = remember { Animatable(if (still || !draft.picked) 1f else 0f) }
                            LaunchedEffect(Unit) { delay(if (spring.value == 1f) 0 else 160L + 45 * i); spring.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
                            Chip(relation.label[lang], draft.relation == relation, Modifier.graphicsLayer { scaleX = .5f + .5f * spring.value; scaleY = scaleX; alpha = spring.value.coerceIn(0f, 1f) }) { change(draft.copy(relation = relation)) }
                        }
                    }
                }
                Panel(modifier = Modifier.graphicsLayer { translationX = shake.value * density }, padding = 18.dp) {
                    NumberField(draft.typed, number != null, hint, press) { change(draft.copy(typed = it)); wrong = wrong.takeIf { w -> w == Saved.NO_NAME } }
                    if (hint != null) Wrong(hint)
                }
            }
            val ready = number != null && draft.name.isNotBlank()
            val rise by animateFloatAsState(if (ready || still) 0f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "save")
            // Always answers a tap: it saves, or it says what is missing.
            Pill(t("Save", "सेभ गर्ने"), press, Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp).navigationBarsPadding().graphicsLayer { translationY = 5.dp.toPx() * rise }, Glyph.TICK.takeIf { ready }, quiet = !ready, go = ready)
        }
    }
}

@Composable
private fun Wrong(text: String) = Row(Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Assertive }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    GlyphIcon(Glyph.CLOSE, 18.dp, LocalTheme.current.danger)
    Text(text, style = Type.strong, color = LocalTheme.current.danger)
}

@Composable
private fun Chip(text: String, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tone = LocalTone.current
    Box(modifier.clip(CircleShape).background(if (chosen) tone.button else tone.well).selectable(chosen, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        Text(text, style = Type.strong, color = if (chosen) tone.onButton else tone.text, maxLines = 1, softWrap = false)
    }
}

private val COUNTRIES = listOf("977" to T("Nepal", "नेपाल"), "91" to T("India", "भारत"), "974" to T("Qatar", "कतार"), "971" to T("UAE", "युएई"), "966" to T("Saudi", "साउदी"), "60" to T("Malaysia", "मलेसिया"))

// The country in front, then one box for every digit. Pasted numbers may have +977, spaces and
// dashes.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NumberField(typed: Typed, valid: Boolean, wrong: String?, done: () -> Unit, change: (Typed) -> Unit) {
    val theme = LocalTheme.current
    val tone = LocalTone.current
    val lang = LocalLang.current
    val context = LocalContext.current
    var country by rememberSaveable { mutableStateOf(false) }
    val signal by animateColorAsState(if (valid) theme.safe else if (wrong != null) theme.danger else tone.quiet, label = "valid")
    val label = t("Phone number", "फोन नम्बर")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = Type.strong)
        GlyphIcon(Glyph.SHIELD, 28.dp, signal)
    }
    Gap(8.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val name = COUNTRIES.find { it.first == typed.code }?.second?.get(lang).orEmpty()
        // The country slides in from the side.
        val slide = remember(typed.code) { Animatable(-14f) }
        val still = isStill()
        LaunchedEffect(typed.code) { if (still) slide.snapTo(0f) else slide.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
        Chip("+${typed.code} $name".trim(), country, Modifier.graphicsLayer { translationX = slide.value * density }) { country = !country }
        Chip(t("Paste", "टाँस्ने"), false) {
            val copied = context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (FamilyNumber.digits(copied).isNotEmpty()) change(FamilyNumber.read(copied.take(40), typed.code))
        }
    }
    AnimatedVisibility(country) {
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                COUNTRIES.forEach { (code, name) -> Chip("${name[lang]} +$code", typed.code == code) { change(typed.copy(code = code)); country = false } }
            }
            Field(typed.code, { change(typed.copy(code = FamilyNumber.digits(it).take(3))) }, t("Country code", "देशको कोड"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
        }
    }
    Gap(12.dp)
    val focused = remember { MutableInteractionSource() }
    val active by focused.collectIsFocusedAsState()
    val boxes = typed.code == FamilyNumber.NEPAL && typed.digits.length <= 10
    BasicTextField(
        TextFieldValue(typed.digits, TextRange(typed.digits.length)),
        { next ->
            val now = FamilyNumber.read(next.text, typed.code)
            // One key too many is ignored. A longer number that was pasted stays as it is and is said to be wrong.
            val extra = typed.code == FamilyNumber.NEPAL && now.code == typed.code && typed.digits.length == 10 && now.digits.length == 11 && now.digits.startsWith(typed.digits)
            if (!extra && (now != typed)) change(now)
        },
        Modifier.fillMaxWidth().semantics { contentDescription = label; if (wrong != null) error(wrong) },
        textStyle = Type.head.copy(color = tone.text), singleLine = true, interactionSource = focused,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(tone.accent),
        decorationBox = { inner ->
            val shape = RoundedCornerShape(20.dp)
            Box(Modifier.clip(shape).background(tone.well).border(2.dp, if (valid || wrong != null) signal else if (active) tone.accent else tone.line, shape).padding(horizontal = if (boxes) 10.dp else 18.dp, vertical = 14.dp)) {
                if (!boxes) inner() else {
                    Box(Modifier.alpha(0f)) { inner() }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        repeat(10) { i ->
                            if (i == 3) Box(Modifier.size(8.dp, 1.dp))
                            Digit(typed.digits.getOrNull(i), active && i == typed.digits.length, Modifier.weight(1f))
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun Digit(digit: Char?, next: Boolean, modifier: Modifier) {
    val tone = LocalTone.current
    val still = isStill()
    val pop = remember(digit) { Animatable(if (digit == null || still) 1f else .6f) }
    LaunchedEffect(digit) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // Ten digits next to each other have to fit on a small phone, whatever the size of the letters.
        androidx.compose.foundation.text.BasicText(
            digit?.toString() ?: " ", Modifier.fillMaxWidth().scale(pop.value), Type.head.copy(color = tone.text, textAlign = TextAlign.Center), maxLines = 1, softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp), Type.head.fontSize),
        )
        Box(Modifier.fillMaxWidth(.72f).height(3.dp).clip(CircleShape).background(if (digit != null || next) tone.accent else tone.quiet.copy(alpha = .4f)))
    }
}

// One person

@Composable
private fun MemberCard(
    member: Member, first: Boolean, leaving: Boolean, only: Boolean, onCall: () -> Unit, onMessage: (com.example.data.Lang) -> Unit, onTest: () -> Unit,
    onEdit: () -> Unit, onFirst: () -> Unit, onRemove: () -> Unit, onGone: () -> Unit,
) {
    val lang = LocalLang.current
    val still = isStill()
    var more by rememberSaveable { mutableStateOf(false) }
    var ask by rememberSaveable { mutableStateOf(false) }
    val fold = remember { Animatable(0f) }
    LaunchedEffect(leaving) { if (leaving) { if (!still) fold.animateTo(1f, tween(380)); onGone() } }
    Panel(modifier = Modifier.layout { measurable, limits ->
        val card = measurable.measure(limits)
        layout(card.width, (card.height * (1 - fold.value)).toInt()) { card.place(0, 0) }
    }.graphicsLayer {
        // The card folds away over its upper edge.
        transformOrigin = TransformOrigin(.5f, 0f); cameraDistance = 16f * density
        rotationX = -80f * fold.value; alpha = 1f - fold.value * fold.value; translationX = 40.dp.toPx() * fold.value
    }, padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(member, 56.dp)
            Column(Modifier.weight(1f)) {
                Text(member.name, style = Type.head)
                Text("${member.relation.label[lang]}, ${member.display}", style = Type.body, color = LocalTone.current.quiet)
                if (first) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Filled(Glyph.STAR, 18.dp, Amber)
                    Text(t("Pahilo phone", "पहिलो फोन"), style = Type.strong)
                }
            }
        }
        Gap(14.dp)
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill(t("Phone", "फोन"), onCall, Modifier.weight(1f).fillMaxHeight(), Glyph.PHONE, go = true, narrow = true)
            Pill(if (more) t("Close", "बन्द") else t("Aru", "अरू"), { more = !more; ask = false }, Modifier.weight(1f).fillMaxHeight(), quiet = true, narrow = true, glyph = if (more) Glyph.CLOSE else Glyph.LIST)
        }
        AnimatedVisibility(more) {
            Column(Modifier.padding(top = 8.dp)) {
                if (!first && !only) ActionRow(Glyph.STAR, t("Pahilo phone banaunu", "पहिलो फोन बनाउने"), t("Pahila yo manche", "पहिले यो मान्छे"), onFirst)
                ActionRow(Glyph.MAIL, t("Message", "सन्देश"), t("WhatsApp wa SMS", "ह्वाट्सएप वा एसएमएस"), { onMessage(lang) })
                ActionRow(Glyph.SHIELD, t("Test alert", "जाँच चेतावनी"), t("Demo hera", "डेमो हेर्नुहोस्"), onTest)
                ActionRow(Glyph.EDIT, t("Edit", "मिलाउने"), t("Naam ra number", "नाम र नम्बर"), onEdit)
                ActionRow(Glyph.TRASH, t("Remove", "हटाउने"), t("Circle bata", "घेराबाट"), { ask = true })
                AnimatedVisibility(ask) {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(t("${member.name} lai hataunu?", "${member.name} लाई हटाउने?"), style = Type.head)
                        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Pill(t("Hataunu", "हटाउने"), { if (!leaving) onRemove() }, Modifier.weight(1f).fillMaxHeight(), narrow = true, glyph = Glyph.TRASH)
                            Pill(t("Rakhnu", "राख्ने"), { ask = false }, Modifier.weight(1f).fillMaxHeight(), quiet = true, narrow = true, glyph = Glyph.TICK)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Undo(member: Member?, modifier: Modifier, onUndo: () -> Unit) {
    var last by remember { mutableStateOf(member) }
    if (member != null) last = member
    AnimatedVisibility(member != null, modifier.navigationBarsPadding().padding(14.dp), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        Panel(Hero, Modifier.widthIn(max = 480.dp), padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t("${last?.name} hatyo", "${last?.name} हट्यो"), Modifier.weight(1f).padding(start = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong)
                Pill(t("Undo", "फर्काउने"), onUndo, glyph = Glyph.AGAIN)
            }
        }
    }
}

// Widget

// The family part of a red or yellow answer: one person is called at once, of several the
// person chooses, and with nobody it offers to add one.
@Composable
internal fun FamilyLine(family: Family, onFamily: (Member?) -> Unit) {
    var choose by remember { mutableStateOf(false) }
    val first = family.primary
    val still = isStill()
    val grow = remember { Animatable(if (still) 1f else .8f) }
    LaunchedEffect(Unit) { if (!still) { delay(700); grow.animateTo(1f, spring(.7f, Spring.StiffnessMediumLow)) } }
    Panel(CardTone, padding = 18.dp) {
        FamilyLink(first)
        Gap(8.dp)
        if (choose) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Kaslai phone?", "कसलाई फोन?"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.head)
            family.inOrder.forEach { Pill(it.name, { onFamily(it) }, Modifier.fillMaxWidth(), Glyph.PHONE, go = it == first, quiet = it != first) }
        } else Pill(
            if (first == null) t("Family add garnu", "परिवार थप्नुहोस्") else if (family.members.size > 1) t("Family Lai Sodha", "परिवारलाई सोध्नुहोस्") else t("${first.name} lai phone", "${first.name} लाई फोन"),
            { if (family.members.size > 1) choose = true else onFamily(first) }, Modifier.fillMaxWidth().graphicsLayer { scaleX = grow.value; scaleY = .5f + .5f * grow.value }, if (first == null) Glyph.PLUS else Glyph.PHONE, go = true,
        )
    }
}

// Family Pause

// Asks the family about what was just checked.
@Composable
fun FamilyAsk(model: KavachModel, open: (String) -> Unit, back: () -> Unit) {
    val family by FamilyStore.get(LocalContext.current).flow.collectAsStateWithLifecycle()
    val checked = model.checked
    val first = family.primary
    if (first == null) { LaunchedEffect(Unit) { back() }; return }
    val lang = LocalLang.current
    FamilyStop(first, family, false, checked?.let { familyQuestion(it.text, it.outcome, lang) }, { model.notice = T("Paisa napathaunu. Sender block gara.", "पैसा नपठाउनुहोस्। पठाउनेलाई ब्लक गर्नुहोस्।"); back() }, back)
}

// Stop, and hear one voice you trust. For a minute there is only the call; going on is possible
// afterwards.
@Composable
internal fun FamilyStop(start: Member, family: Family, demo: Boolean, question: String?, onStop: () -> Unit, onGo: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalLang.current
    var left by rememberSaveable { mutableIntStateOf(60) }
    LaunchedEffect(Unit) { while (left > 0) { delay(1000); left-- } }
    var id by rememberSaveable { mutableStateOf(start.id) }
    val person = family.members.find { it.id == id } ?: start
    val theme = LocalTheme.current
    Page(null, onGo) {
        if (demo) Text(t("Demo matra", "डेमो मात्र"), Modifier.clip(CircleShape).background(SoftWarn.surface).padding(horizontal = 16.dp, vertical = 8.dp), style = Type.strong, color = SoftWarn.text)
        Text(t("${person.name} lai sodha", "${person.name} लाई सोध्नुहोस्"), Modifier.padding(horizontal = 4.dp).semantics { heading() }, style = Type.title)
        Panel(padding = 20.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val part by animateFloatAsState(left / 60f, tween(if (isStill()) 0 else 900, easing = androidx.compose.animation.core.LinearEasing), label = "minute")
                val says = t("$left seconds left", "${left.ne} सेकेन्ड बाँकी")
                Box(Modifier.size(150.dp).semantics { contentDescription = says }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val wide = 9.dp.toPx()
                        val box = Size(size.width - wide, size.height - wide)
                        drawArc(theme.off, 0f, 360f, false, Offset(wide / 2, wide / 2), box, style = Stroke(wide))
                        if (part > 0f) drawArc(Amber, -90f, 360f * part, false, Offset(wide / 2, wide / 2), box, style = Stroke(wide, cap = StrokeCap.Round))
                    }
                    Avatar(person, 108.dp)
                }
                Text(if (left > 0) t("$left sec parkhinu", "${left.ne} सेकेन्ड पर्खनुहोस्") else t("Family le ke bhanyo?", "परिवारले के भन्यो?"), style = Type.head, textAlign = TextAlign.Center)
                Text(t("Pahila sodha", "पहिले सोध्नुहोस्"), style = Type.body, color = LocalTone.current.quiet, textAlign = TextAlign.Center)
            }
            Gap(18.dp)
            Pill(t("${person.name} lai phone", "${person.name} लाई फोन"), { context.dial(person.number) }, Modifier.fillMaxWidth().heightIn(min = 68.dp), Glyph.PHONE, go = true)
            Gap(10.dp)
            Pill(t("Message", "सन्देश"), { context.message(person, question ?: familyHello(lang)) }, Modifier.fillMaxWidth(), Glyph.MAIL, quiet = true)
        }
        if (family.members.size > 1) Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            family.inOrder.forEach { other -> Avatar(other, 52.dp, Modifier.then(if (other.id == person.id) Modifier.border(3.dp, theme.go, CircleShape) else Modifier).clip(CircleShape).selectable(other.id == person.id, role = Role.RadioButton) { id = other.id }.semantics { contentDescription = other.name }) }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill(t("Stop", "रोक"), onStop, Modifier.weight(1f).fillMaxHeight(), narrow = true, glyph = Glyph.BLOCK)
            Pill(if (left > 0) t("Go ($left)", "हुन्छ (${left.ne})") else t("Go", "हुन्छ"), onGo, Modifier.weight(1f).fillMaxHeight(), quiet = true, enabled = left == 0, narrow = true, glyph = Glyph.ARROW)
        }
    }
}
