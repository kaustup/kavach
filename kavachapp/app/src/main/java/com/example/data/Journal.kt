package com.example.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// One thing Kavach looked at by itself. There is no field for the words, so they cannot end up
// here.
data class Entry(val time: Long, val app: String, val route: String, val sender: String, val score: Int, val verdict: Verdict)

// The last forty things Kavach looked at by itself, for whoever wants to see that it is
// working. Stays on this phone.
class Journal private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("journal", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        prefs.getString("lines", "").orEmpty().lines().mapNotNull { line ->
            val part = line.split('\t')
            runCatching { Entry(part[0].toLong(), part[1], part[2], part[3], part[4].toInt(), Verdict.valueOf(part[5])) }.getOrNull()
        },
    )
    val flow: StateFlow<List<Entry>> = state.asStateFlow()

    @Synchronized
    private fun put(entries: List<Entry>) {
        state.value = entries
        prefs.edit { putString("lines", entries.joinToString("\n") { "${it.time}\t${it.app.replace(Regex("\\s"), " ")}\t${it.route}\t${it.sender}\t${it.score}\t${it.verdict}" }) }
    }

    @Synchronized
    fun add(app: String, route: String, sender: String, outcome: Outcome) =
        put((listOf(Entry(System.currentTimeMillis(), app, route, sender, outcome.score, outcome.verdict)) + state.value).take(40))

    fun clear() = put(emptyList())

    companion object {
        const val MESSAGE = "MESSAGE"
        const val SCREEN = "SCREEN"
        const val PICTURE = "PICTURE"
        const val TEST = "TEST"
        @Volatile private var instance: Journal? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: Journal(context.applicationContext).also { instance = it } }
    }
}
