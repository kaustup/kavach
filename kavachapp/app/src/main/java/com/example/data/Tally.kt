package com.example.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// When something last happened, and in which app.
data class Stamp(val time: Long, val app: String)

// What Kavach really did on this phone. Tests and samples are never counted.
data class Counts(val checked: Int = 0, val caught: Int = 0, val text: Stamp? = null, val picture: Stamp? = null, val message: Stamp? = null, val verdict: Stamp? = null, val last: Verdict? = null)

// Keeps the counts on this phone until the person resets them. No words are kept here, only
// numbers, times and app names.
class Tally private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("tally", Context.MODE_PRIVATE)
    private fun stamp(name: String) = prefs.getLong("$name-at", 0).takeIf { it > 0 }?.let { Stamp(it, prefs.getString("$name-app", null).orEmpty()) }
    private val state = MutableStateFlow(
        Counts(prefs.getInt("checked", 0), prefs.getInt("caught", 0), stamp("text"), stamp("picture"), stamp("message"), stamp("verdict"), Verdict.entries.find { it.name == prefs.getString("last", null) }),
    )
    val flow: StateFlow<Counts> = state.asStateFlow()
    val now get() = state.value
    private val recent = HashMap<String, Long>()

    @Synchronized
    private fun put(next: Counts) {
        state.value = next
        prefs.edit {
            putInt("checked", next.checked)
            putInt("caught", next.caught)
            putString("last", next.last?.name)
            listOf("text" to next.text, "picture" to next.picture, "message" to next.message, "verdict" to next.verdict).forEach { (name, stamp) ->
                if (stamp == null) { remove("$name-at"); remove("$name-app") } else { putLong("$name-at", stamp.time); putString("$name-app", stamp.app) }
            }
        }
    }

    // One message, picture, link or QR code was checked. The same scam seen twice within ten
    // minutes was caught once.
    @Synchronized
    fun checked(text: String, verdict: Verdict, app: String = "") {
        val time = System.currentTimeMillis()
        recent.values.removeAll { time - it > 600_000 }
        val fresh = verdict == Verdict.DANGER && recent.put(key(text), time) == null
        put(now.copy(checked = now.checked + 1, caught = now.caught + if (fresh) 1 else 0, verdict = Stamp(time, app), last = verdict))
    }

    fun readText(app: String) = put(now.copy(text = Stamp(System.currentTimeMillis(), app)))
    fun readPicture(app: String) = put(now.copy(picture = Stamp(System.currentTimeMillis(), app)))
    fun readMessage(app: String) = put(now.copy(message = Stamp(System.currentTimeMillis(), app)))

    // The first start of a version that counts takes over what the history already holds.
    @Synchronized
    fun begin(history: List<Check>) {
        if (prefs.contains("checked")) return
        put(now.copy(checked = history.size, caught = history.count { it.verdict == Verdict.DANGER }))
    }

    fun reset() {
        recent.clear()
        put(Counts())
    }

    companion object {
        @Volatile private var instance: Tally? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: Tally(context.applicationContext).also { instance = it } }

        // Two readings of the same words, whatever the spaces and signs between them.
        fun key(text: String) = text.lowercase().filter { it.isLetter() }.take(60).ifEmpty { text.take(60) }
    }
}
