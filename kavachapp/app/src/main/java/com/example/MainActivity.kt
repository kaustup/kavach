package com.example

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.Skin
import com.example.data.T
import com.example.guard.BubbleService
import com.example.ui.KavachApp
import com.example.ui.KavachTheme
import com.example.ui.Opening
import com.example.ui.isDark

class MainActivity : ComponentActivity() {
    private val model: KavachModel by viewModels()
    private var wantsCopied = false
    private var opening by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) handle(intent)
        lifecycleScope.launch { model.settings.flow.map { it.skin }.distinctUntilChanged().collect(::tellPhone) }
        // Only when it is opened from its icon. Somebody who sends a message to Kavach gets the answer at once.
        opening = savedInstanceState == null && intent.action == Intent.ACTION_MAIN
        setContent {
            KavachApp(model)
            if (opening) KavachTheme(model.settings.now.lang, isDark(model.settings.now.skin), model.settings.now.calm) {
                Opening(first = !model.settings.now.onboarded, guards = model.guards, ready = model.ready) {
                    opening = false
                    showTab()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        opening = false
        handle(intent)
        if (hasWindowFocus()) checkCopied()
    }

    override fun onResume() {
        super.onResume()
        com.example.guard.Quiet.home = true
        model.refresh()
        if (opening) BubbleService.aside(true) else showTab()
    }

    override fun onPause() {
        super.onPause()
        com.example.guard.Quiet.home = false
    }

    override fun onStop() {
        super.onStop()
        BubbleService.aside(false)
    }

    // From Android 12 on the phone itself keeps the choice, so that its start screen has the
    // right colour as well.
    private fun tellPhone(skin: Skin) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        runCatching { getSystemService(android.app.UiModeManager::class.java).setApplicationNightMode(when (skin) { Skin.LIGHT -> android.app.UiModeManager.MODE_NIGHT_NO; Skin.DARK -> android.app.UiModeManager.MODE_NIGHT_YES; Skin.SYSTEM -> android.app.UiModeManager.MODE_NIGHT_AUTO }) }
    }

    private fun showTab() {
        BubbleService.aside(false)
        BubbleService.sync(this)
    }

    // Android only shows the clipboard to an app that has the focus.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) checkCopied()
    }

    private fun checkCopied() {
        if (!wantsCopied) return
        wantsCopied = false
        val copied = copiedText(this)
        if (copied.isBlank()) {
            model.target = "check"
            model.notice = NOTHING_COPIED
        } else {
            model.check(copied)
        }
    }

    private fun handle(intent: Intent) {
        when (intent.action) {
            // The link in a sign-in email. Anything else that opens this address is ignored.
            Intent.ACTION_VIEW -> intent.data?.takeIf { it.scheme == "kavach" && it.host == "auth-callback" }?.let(model::signIn)
            CHECK -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { model.check(it, save = false) }
            COPIED -> wantsCopied = true
            OPEN -> when (val page = intent.getStringExtra(PAGE)) {
                "qr", "picture" -> {
                    model.begin = page
                    model.target = "check"
                }
                "coach/listen" -> {
                    model.begin = "listen"
                    model.target = "coach"
                }
                "family/add" -> {
                    model.begin = page
                    model.target = "family"
                }
                else -> model.target = page
            }
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.let { model.check(it.toString()) }
            Intent.ACTION_SEND -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                if (!text.isNullOrBlank()) model.check(text.toString()) else picture(intent)?.let { file ->
                    if (intent.type?.startsWith("image/") == true) model.checkPicture(file) else { com.example.guard.FileGuard.open(this, file); model.target = "files" }
                }
            }
        }
    }

    private fun picture(intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)

    companion object {
        private const val CHECK = "com.example.CHECK"
        private const val COPIED = "com.example.CHECK_COPIED"
        private const val OPEN = "com.example.OPEN"
        private const val PAGE = "page"

        // Opens one page of the app, or starts the QR scanner ("qr") or the picture picker
        // ("picture").
        fun open(context: Context, page: String): Intent = Intent(context, MainActivity::class.java).setAction(OPEN).putExtra(PAGE, page)

        // Opens the result for [text], which is in the history already.
        fun check(context: Context, text: String): Intent = Intent(context, MainActivity::class.java).setAction(CHECK).putExtra(Intent.EXTRA_TEXT, text)

        // Opens Kavach and checks whatever was copied last.
        fun checkCopied(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(COPIED)
    }
}

val NOTHING_COPIED = T("Copy a message first.", "पहिले सन्देश कपी गर्नुहोस्।")

fun copiedText(context: Context): String =
    context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
