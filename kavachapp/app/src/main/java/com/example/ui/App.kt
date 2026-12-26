package com.example.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
import com.example.KavachModel
import com.example.guard.ScamTriangle
import com.example.guard.showCall
import com.example.data.T
import kotlinx.coroutines.delay

private enum class Tab(val route: String, val glyph: Glyph, val label: T) {
    HOME("home", Glyph.HOME, T("Home", "होम")),
    CHECK("check", Glyph.CHECK, T("Check", "जाँच")),
    PROTECT("protect", Glyph.SHIELD, T("Protect", "सुरक्षा")),
    HELP("help", Glyph.HELP, T("Help", "मद्दत")),
}

@Composable
fun KavachApp(model: KavachModel) {
    val settings by model.settings.flow.collectAsStateWithLifecycle()
    KavachTheme(settings.lang) {
        // Someone who shares a message to Kavach gets the answer first and the introduction later.
        if (!settings.onboarded && model.target == null && model.checked == null && !model.reading) {
            Welcome(model)
        } else {
            Screens(model)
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

    Box(Modifier.fillMaxSize().background(LocalTone.current.surface)) {
        NavHost(
            nav, "home",
            enterTransition = { fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 24 } },
            exitTransition = { fadeOut(tween(140)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(160)) + slideOutVertically(tween(220)) { it / 24 } },
        ) {
            composable("home") { Home(model, ::open) }
            composable("check") { CheckScreen(model, ::open) }
            composable("protect") { Protect(model, ::open) }
            composable("help") { Help(model, ::open) }
            composable("result") { Result(model, ::open, back) }
            composable("messages") { MessagesSetup(model, back) }
            composable("phone") { PhoneScreen(model, back) }
            composable("password") { PasswordScreen(back) }
            composable("blocked") { BlockedScreen(model, back) }
            composable("report") { ReportForm(model, back) { id -> nav.popBackStack(); open("report/$id") } }
            composable("report/{id}") { entry -> ReportScreen(model, entry.arguments?.getString("id")?.toLongOrNull() ?: 0, back) }
            composable("quiz") { Quiz(model, back) }
            composable("pause") {
                val context = LocalContext.current
                val moment = remember { ScamTriangle.moment }
                PauseScreen(moment, { back(); showCall(context) }, model.settings.now.family.takeIf { it.isNotBlank() }?.let { number -> { context.dial(number) } }, { nav.popBackStack(); open("help") }, { back() })
            }
            composable("settings") { SettingsScreen(model, back) }
        }

        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Notice(model)
            if (Tab.entries.any { it.route == route }) TabBar(route, ::open)
        }
    }
}

@Composable
private fun TabBar(route: String?, open: (String) -> Unit) {
    val card = CardTone
    Surface(card) {
        Row(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().shadow(18.dp, RoundedCornerShape(30.dp), ambientColor = Ink.copy(alpha = .25f), spotColor = Ink.copy(alpha = .25f))
                .clip(RoundedCornerShape(30.dp)).background(card.surface).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Tab.entries.forEach { tab ->
                val chosen = tab.route == route
                val back by animateColorAsState(if (chosen) (if (LocalDark.current) SkyBlue else Ink) else Color.Transparent, label = "tab")
                val front = if (!chosen) card.quiet else if (LocalDark.current) Ink else Paper
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(back).selectable(chosen, role = Role.Tab) { open(tab.route) }.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    GlyphIcon(tab.glyph, 23.dp, if (chosen && !LocalDark.current) SkyBlue else front)
                    Text(tab.label[LocalLang.current], style = Type.tab, color = front, maxLines = 1)
                }
            }
        }
    }
}

/** A short message that goes away by itself. */
@Composable
private fun Notice(model: KavachModel) {
    var last by remember { mutableStateOf(T("", "")) }
    LaunchedEffect(model.notice) {
        model.notice?.let {
            last = it
            delay(3800)
            model.notice = null
        }
    }
    AnimatedVisibility(model.notice != null, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
        Surface(Night) {
            Text(
                last[LocalLang.current],
                Modifier.shadow(14.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(Color(0xFF2B333F)).padding(horizontal = 20.dp, vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = Type.strong,
            )
        }
    }
}

/** Opens another app or a settings page. Returns false when this phone has nothing for it. */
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

val NOT_ON_THIS_PHONE = T("This phone does not have that page.", "यो फोनमा त्यो पृष्ठ छैन।")
