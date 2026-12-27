package com.example.data

import android.content.Context
import androidx.core.content.edit
import com.example.learn.LearnStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.text.DateFormat
import java.util.Date
import java.util.Locale

// What a plan would bring. [ready] things work in the demo, the others are only planned and say
// so.
class Gift(val label: T, val ready: Boolean)

// The prices are a plan, not an offer.
enum class Plan(val label: T, val price: Int, val gifts: List<Gift>) {
    PLUS(T("Plus", "प्लस"), 99, listOf(Gift(T("Safety report", "सुरक्षा रिपोर्ट"), true), Gift(T("More looks", "थप रूप"), false))),
    FAMILY(T("Family", "परिवार"), 199, listOf(Gift(T("All of Plus", "प्लसका सबै"), true), Gift(T("5 phones together", "५ फोन सँगै"), false), Gift(T("Weekly summary", "साप्ताहिक सार"), false))),
}

data class Receipt(val plan: Plan, val number: String, val time: Long)

// Kavach Plus, as a demo for the hackathon. No money moves, nothing is charged, nothing is sent
// anywhere, and no card number, PIN or code is asked for. Every warning stays free: nothing
// that protects somebody may ever look at this.
object Plus {
    // The page that is being paid on, and one that only looks like a payment page. Both are
    // judged by the scanner of the app.
    const val REAL = "https://kavach.zectra.app/plus"
    const val FAKE = "https://khalti-bonus.top/pay"

    private val state = MutableStateFlow<Receipt?>(null)
    val flow: StateFlow<Receipt?> = state.asStateFlow()
    private fun prefs(context: Context) = context.getSharedPreferences("plus", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val saved = prefs(context)
        state.value = Plan.entries.find { it.name == saved.getString("plan", null) }?.let { Receipt(it, saved.getString("number", "").orEmpty(), saved.getLong("time", 0)) }
    }

    fun pay(context: Context, plan: Plan): Receipt {
        val number = "DEMO-" + ByteArray(4).also(SecureRandom()::nextBytes).joinToString("") { "%02X".format(Locale.US, it) }
        return Receipt(plan, number, System.currentTimeMillis()).also {
            prefs(context).edit { putString("plan", plan.name); putString("number", number); putLong("time", it.time) }
            state.value = it
        }
    }

    fun end(context: Context) { prefs(context).edit { clear() }; state.value = null }

    fun judge(page: String) = Scanner.scan(page).verdict

    // What Kavach counted on this phone. No message, number or name is in it.
    fun report(context: Context): String {
        val lang = SettingsStore.get(context).now.lang
        val counts = Tally.get(context).now
        val learned = LearnStore.get(context).now
        val family = FamilyStore.get(context).now.members.size
        fun line(label: T, number: Int) = "${label[lang]}: ${if (lang == Lang.NE) number.ne else number}"
        return listOf(
            T("Kavach safety report", "कवच सुरक्षा रिपोर्ट")[lang], DateFormat.getDateInstance(DateFormat.LONG, Locale.US).format(Date()), "",
            line(T("Checked", "जाँच"), counts.checked), line(T("Scams caught", "भेटिएका ठगी"), counts.caught),
            line(T("Lessons done", "सकिएका पाठ"), learned.stars.size), line(T("Family numbers", "परिवारका नम्बर"), family), "",
            T("Counted on this phone. Not a guarantee. Made with the Kavach Plus demo.", "यही फोनमा गनिएको। ग्यारेन्टी होइन। कवच प्लस डेमोबाट।")[lang],
        ).joinToString("\n")
    }
}
