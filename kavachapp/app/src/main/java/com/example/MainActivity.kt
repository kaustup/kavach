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
import com.example.data.T
import com.example.guard.BubbleService
import com.example.ui.KavachApp

class MainActivity : ComponentActivity() {
    private val model: KavachModel by viewModels()
    private var wantsCopied = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) handle(intent)
        setContent { KavachApp(model) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
        if (hasWindowFocus()) checkCopied()
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
        BubbleService.sync(this)
    }

    /** Android only shows the clipboard to an app that has the focus. */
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
            CHECK -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { model.check(it, save = false) }
            COPIED -> wantsCopied = true
            OPEN -> when (val page = intent.getStringExtra(PAGE)) {
                "qr", "picture" -> {
                    model.begin = page
                    model.target = "check"
                }
                else -> model.target = page
            }
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.let { model.check(it.toString()) }
            Intent.ACTION_SEND -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                if (!text.isNullOrBlank()) model.check(text.toString()) else picture(intent)?.let(model::checkPicture)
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

        /** Opens one page of the app, or starts the QR scanner ("qr") or the picture picker ("picture"). */
        fun open(context: Context, page: String): Intent = Intent(context, MainActivity::class.java).setAction(OPEN).putExtra(PAGE, page)

        /** Opens the result for [text], which is in the history already. */
        fun check(context: Context, text: String): Intent = Intent(context, MainActivity::class.java).setAction(CHECK).putExtra(Intent.EXTRA_TEXT, text)

        /** Opens Kavach and checks whatever was copied last. */
        fun checkCopied(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(COPIED)
    }
}

val NOTHING_COPIED = T("Copy a message or link first, then try again.", "पहिले सन्देश वा लिंक कपी गर्नुहोस्, अनि फेरि प्रयास गर्नुहोस्।")

fun copiedText(context: Context): String =
    context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
