package com.example.guard

import android.content.Context
import android.provider.Telephony
import androidx.core.content.edit
import com.example.data.Directory
import com.example.data.ORGANISATIONS
import com.example.data.PhoneNumber
import com.example.data.Reason
import com.example.data.Subject
import com.example.data.T
import com.example.data.Verdict

// How well this phone knows the one who wrote.
enum class Known(val label: T) {
    SAVED(T("In your contacts", "तपाईंको सम्पर्कमा छ")),
    USUAL(T("Wrote to you before", "पहिले पनि लेखेको")),
    SERVICE(T("A service name. It can be faked.", "सेवाको नाम। नक्कली हुन सक्छ।")),
    UNKNOWN(T("Unknown sender", "अपरिचित पठाउने")),
}

// The one who wrote, and what is worrying about that. Being unknown is no scam by itself, see
// [com.example.data.Scanner.weigh].
class Sender(val name: String, val known: Known, val signs: List<Reason> = emptyList(), private val brand: String? = null, private val official: T? = null) {
    // What to say about them in a few words. A brand name in a chat proves nothing, an exact
    // number in the directory a little.
    val label get() = when {
        official != null -> T("Official number of ${official.en}", "${official.ne} को आधिकारिक नम्बर")
        known == Known.UNKNOWN && brand != null -> T("Lookalike of $brand", "$brand को नक्कल")
        else -> known.label
    }
}

// Tells strangers from people you know, without asking for the contacts. Messaging apps that
// work with phone numbers have looked the number up already: they show a name when it is saved,
// and the bare number when it is not. In apps where everybody picks a name, only somebody who
// wrote on an earlier day without a warning counts as known.
object Senders {
    private val BY_NUMBER = setOf("com.whatsapp", "com.whatsapp.w4b", "com.viber.voip", "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms", "com.android.messaging")
    private val CHAT_ONLY = setOf("com.whatsapp", "com.whatsapp.w4b", "com.viber.voip")
    // SMS senders such as NIC_ASIA or NTC: no spaces, at most eleven signs, mostly capitals.
    private val SERVICE_ID = Regex("(?=.{2,11}$)(?:[A-Z0-9]+[_-][A-Za-z0-9_-]+|[A-Z0-9]{2,})")
    private const val DAY = 24 * 60 * 60_000L

    private fun prefs(context: Context) = context.getSharedPreferences("senders", Context.MODE_PRIVATE)
    // Scrambled, so the file does not say who writes to this phone.
    private fun key(app: String, name: String) = Subject("sender", "$app:$name").code

    private fun brand(name: String) = name.lowercase().filter { it.isLetterOrDigit() }.let { plain -> ORGANISATIONS.find { org -> org.words.any { it.length >= 4 && it in plain } } }

    fun of(context: Context, app: String, raw: String): Sender {
        val name = raw.trim()
        val number = PhoneNumber.parse(name)
        val sms = app !in CHAT_ONLY && (app in BY_NUMBER || app == Telephony.Sms.getDefaultSmsPackage(context))
        val first = prefs(context).getLong(key(app, name), 0)
        val usual = first > 0 && System.currentTimeMillis() - first > DAY
        val brand = brand(name)
        val known = when {
            name.isEmpty() -> Known.UNKNOWN
            number?.type == PhoneNumber.Type.SHORT || sms && number == null && (SERVICE_ID.matches(name) || brand != null) -> Known.SERVICE
            number == null && !name.startsWith("~") && (sms || app in BY_NUMBER) -> Known.SAVED
            usual -> Known.USUAL
            else -> Known.UNKNOWN
        }
        val signs = if (known != Known.UNKNOWN) emptyList() else buildList {
            add(Reason(20, T(com.example.data.Scanner.UNKNOWN_SENDER, "यो पठाउने अपरिचित हो"), T("Not a saved contact, and nobody who wrote to you before today.", "सम्पर्कमा छैन, र आजभन्दा पहिले लेखेको पनि होइन।")))
            if (number?.type == PhoneNumber.Type.FOREIGN) add(Reason(10, T("The number is from abroad", "नम्बर विदेशको हो"), T("${number.display} is not a Nepali number.", "${number.display} नेपाली नम्बर होइन।")))
            if (number != null && com.example.data.Records.get(context).mark(Subject.number(number)) == com.example.data.Mark.SCAM) add(Reason(40, T("You reported this number", "तपाईंले यो नम्बर रिपोर्ट गर्नुभएको छ"), T("You marked it as a scam earlier.", "तपाईंले पहिले यसलाई ठगी भन्नुभएको थियो।")))
            if (brand != null) add(Reason(25, T("Calls itself ${brand.name}", "आफूलाई ${brand.name} भन्छ"), T("Anybody can pick this name in a chat app.", "च्याट एपमा जसले पनि यो नाम राख्न सक्छ।")))
        }
        return Sender(name, known, signs, brand?.name, Directory.find(number)?.name)
    }

    // Remembers when somebody first wrote. Whoever sent a scam starts again as a stranger.
    fun remember(context: Context, app: String, name: String, verdict: Verdict) {
        val key = key(app, name.trim())
        val prefs = prefs(context)
        if (verdict == Verdict.DANGER) return prefs.edit { remove(key) }
        if (prefs.contains(key)) return
        prefs.edit {
            if (prefs.all.size > 500) prefs.all.entries.sortedBy { it.value as? Long ?: 0 }.take(100).forEach { remove(it.key) }
            putLong(key, System.currentTimeMillis())
        }
    }
}
