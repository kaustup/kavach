package com.example.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.KavachModel
import com.example.guard.ScamTriangle
import com.example.guard.showCall
import com.example.data.FamilyStore
import com.example.data.Shared
import com.example.data.T
import kotlinx.coroutines.delay

private enum class Tab(val route: String, val glyph: Glyph, val label: T) {
    HOME("home", Glyph.HOME, T("Home", "होम")),
    CHECK("check", Glyph.CHECK, T("Check", "जाँच")),
    LEARN("learn", Glyph.LEARN, T("Learn", "सिक्ने")),
    PROTECT("protect", Glyph.SHIELD, T("Protect", "सुरक्षा")),
    HELP("help", Glyph.RESCUE, T("Help", "मद्दत")),
}

@Composable
fun KavachApp(model: KavachModel) {
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    val dark = isDark(settings.skin)
    KavachTheme(settings.lang, dark, settings.calm) {
        BarIcons(dark)
        // Someone who shares a message to Kavach gets the answer first and the introduction later.
        // Whoever had Kavach before there was a login sees it once, unless they came for something else.
        var login by rememberSaveable { mutableStateOf(settings.onboarded && !settings.asked && Shared.available && model.target == null && model.checked == null && !model.reading) }
        if (login) SignInFirst(model) { login = false }
        else if (!settings.onboarded && model.target == null && model.checked == null && !model.reading) {
            Welcome(model)
        } else {
            Reveal { Screens(model) }
        }
    }
}

@Composable
private fun Screens(model: KavachModel) {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val back: () -> Unit = { if (!nav.popBackStack()) nav.navigate("home") }

    fun open(to: String) {
        val tab = Tab.entries.any { it.route == to }
        nav.navigate(to) {
            launchSingleTop = true
            if (tab) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                restoreState = true
            }
        }
    }

    LaunchedEffect(model.target) {
        model.target?.let {
            open(it)
            model.target = null
        }
    }

    val still = isStill()
    Box(Modifier.fillMaxSize().page()) {
        NavHost(
            nav, "home",
            // From tab to tab the pages lie side by side. Other pages come up like a sheet that is laid on top.
            enterTransition = { val side = side(initialState.destination.route, targetState.destination.route); fadeIn(tween(Motion.MOVE)) + if (still) fadeIn() else if (side != 0) slideInHorizontally(tween(Motion.MOVE, easing = Motion.Out)) { side * it / 10 } else slideInVertically(tween(Motion.MOVE, easing = Motion.Out)) { it / 24 } },
            exitTransition = { fadeOut(tween(Motion.QUICK)) },
            popEnterTransition = { val side = side(initialState.destination.route, targetState.destination.route); fadeIn(tween(Motion.MOVE)) + if (still || side == 0) fadeIn() else slideInHorizontally(tween(Motion.MOVE, easing = Motion.Out)) { side * it / 10 } },
            popExitTransition = { fadeOut(tween(Motion.QUICK)) + if (still || side(initialState.destination.route, targetState.destination.route) != 0) fadeOut() else slideOutVertically(tween(Motion.MOVE)) { it / 24 } },
        ) {
            composable("home") { Home(model, ::open) }
            composable("check") { CheckScreen(model, ::open) }
            composable("learn") { LearnScreen(::open) }
            composable("learn/options") { LearnOptions(back) }
            composable("lesson/{id}") { entry -> LessonScreen(entry.arguments?.getString("id"), { nav.popBackStack(); open("lesson/$it") }, back) }
            composable("protect") { Protect(model, ::open) }
            composable("help") { Help(model, ::open) }
            composable("result") { Result(model, ::open, back) }
            composable("messages") { MessagesSetup(model, back) }
            composable("phone") { PhoneScreen(model, ::open, back) }
            composable("files") { FilesScreen(model, ::open, back) }
            composable("file/{id}") { entry -> FileScreen(model, entry.arguments?.getString("id")?.toLongOrNull() ?: 0, back) }
            composable("safe") { SafeScreen(model, ::open, back) }
            composable("safe/on") { SafeAsk(::open, back) }
            composable("safe/apps") { SafeApps(back) }
            composable("site/{id}") { entry -> SiteScreen(model, entry.arguments?.getString("id")?.toLongOrNull() ?: 0, ::open, back) }
            composable("callers") { CallersScreen(model, ::open, back) }
            composable("coach") { CoachScreen(model, ::open, back) }
            composable("qr") { QrScreen(model, back) }
            composable("panic") {
                val context = LocalContext.current
                val person = FamilyStore.get(context).now.primary
                PanicScreen(com.example.guard.Cover.START, person, { person?.let { context.dial(it.number) } ?: open("family") }, { nav.popBackStack(); open("help") }, { back() }, { com.example.guard.Panic.end(context); back() })
            }
            composable("password") { PasswordScreen(back) }
            composable("blocked") { BlockedScreen(model, back) }
            composable("report") { ReportForm(model, back) { id -> nav.popBackStack(); open("report/$id") } }
            composable("report/{id}") { entry -> ReportScreen(model, entry.arguments?.getString("id")?.toLongOrNull() ?: 0, back) }
            composable("quiz") { Quiz(model, back) }
            composable("pause") {
                val context = LocalContext.current
                val moment = remember { ScamTriangle.moment }
                val person = FamilyStore.get(context).now.primary
                PauseScreen(moment, { back(); showCall(context) }, person?.let { { context.dial(it.number) } }, { nav.popBackStack(); open("help") }, { back() }, person, { com.example.guard.Panic.start(context); nav.popBackStack(); open("panic") })
            }
            composable("health") { HealthScreen(model, ::open, back) }
            composable("screen") { ScreenSetup(model, back) }
            composable("test") { TestScreen(model, ::open, back) }
            composable("family") { FamilyScreen(model, back) }
            composable("family/ask") { FamilyAsk(model, ::open, back) }
            composable("settings") { SettingsScreen(model, ::open, back) }
            composable("account") { AccountScreen(back) }
            composable("plus") { PlusScreen(::open, back) }
            composable("plus/pay/{plan}") { entry -> PayScreen(com.example.data.Plan.entries.find { it.name == entry.arguments?.getString("plan") } ?: com.example.data.Plan.PLUS, back) }
        }

        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Notice(model)
            if (Tab.entries.any { it.route == route }) TabBar(route, ::open)
        }
    }
}

// Which way it is from one tab to another: 1 to the right, -1 to the left, 0 when one of them
// is not a tab.
private fun side(from: String?, to: String?): Int {
    val a = Tab.entries.indexOfFirst { it.route == from }
    val b = Tab.entries.indexOfFirst { it.route == to }
    return if (a < 0 || b < 0) 0 else (b - a).coerceIn(-1, 1)
}

@Composable
private fun TabBar(route: String?, open: (String) -> Unit) {
    val card = CardTone
    val place by animateFloatAsState(Tab.entries.indexOfFirst { it.route == route }.coerceAtLeast(0).toFloat(), if (isStill()) snap() else Motion.slide(), label = "tab")
    val under = if (LocalDark.current) LocalTheme.current.go else card.button
    Surface(card) {
        Row(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().height(72.dp).shadow(18.dp, RoundedCornerShape(30.dp), ambientColor = LocalTheme.current.shadow.copy(alpha = .3f), spotColor = LocalTheme.current.shadow.copy(alpha = .3f))
                .clip(RoundedCornerShape(30.dp)).background(card.surface).border(1.dp, card.line, RoundedCornerShape(30.dp)).padding(6.dp).drawBehind {
                // One pill for all of them, which slides to the tab that was chosen.
                val gap = 4.dp.toPx()
                val wide = (size.width - gap * (Tab.entries.size - 1)) / Tab.entries.size
                drawRoundRect(under, Offset((wide + gap) * place, 0f), Size(wide, size.height), CornerRadius(24.dp.toPx()))
            },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Tab.entries.forEach { tab ->
                val chosen = tab.route == route
                val front by animateColorAsState(if (!chosen) card.quiet else if (LocalDark.current) LocalTheme.current.onGo else card.onButton, tween(Motion.QUICK), label = "tab")
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(24.dp)).selectable(chosen, role = Role.Tab) { open(tab.route) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                ) {
                    GlyphIcon(tab.glyph, 24.dp, front, Modifier.pop(if (chosen) 1 else 0))
                    // Five words side by side only have room to grow a little. The icon and the page behind them grow fully.
                    val grown = androidx.compose.ui.platform.LocalDensity.current.fontScale
                    Text(tab.label[LocalLang.current], style = Type.tab.let { if (grown > 1.15f) it.copy(fontSize = it.fontSize * (1.15f / grown), lineHeight = it.lineHeight * (1.15f / grown)) else it }, color = front, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

// A short message that goes away by itself.
@Composable
private fun Notice(model: KavachModel) {
    var last by remember { mutableStateOf(T("", "")) }
    var good by remember { mutableStateOf(false) }
    LaunchedEffect(model.notice) {
        model.notice?.let {
            last = it
            good = model.noticeIsGood
            delay(3800)
            model.notice = null
        }
    }
    AnimatedVisibility(model.notice != null, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
        Surface(Hero) {
            Row(
                Modifier.shadow(14.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(LocalTone.current.surface).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (good) DrawnSign(true, 22.dp, LocalTone.current.accent, last)
                Text(last[LocalLang.current], Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong)
            }
        }
    }
}

// Opens another app or a settings page. Returns false when this phone has nothing for it.
fun Context.launch(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

fun Context.dial(number: String) = launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.filter { it.isDigit() || it == '+' })))
fun Context.browse(url: String) = launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
fun Context.shareText(text: String) = launch(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

val NOT_ON_THIS_PHONE = T("Not on this phone.", "यो फोनमा छैन।")
