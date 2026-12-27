package com.example.data

import android.content.Context
import androidx.core.content.edit
import java.security.MessageDigest

// Remembers which account a shop's payment QR led to, so that a changed one stands out. It
// keeps scrambled codes only, on this phone, never the account number itself.
object Shops {
    private const val MOST = 300
    private fun code(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(10).joinToString("") { "%02x".format(it) }
    private fun plain(text: String?) = text.orEmpty().lowercase().filter(Char::isLetterOrDigit)

    // Adds a red reason when a shop with the same name, town and network was paid to another
    // account before.
    fun check(context: Context, outcome: Outcome): Outcome {
        val payment = outcome.payment ?: return outcome
        val account = payment.account?.takeIf { it.length >= 4 } ?: return outcome
        val name = plain(payment.name).takeIf { it.length >= 3 } ?: return outcome
        val prefs = context.getSharedPreferences("shops", Context.MODE_PRIVATE)
        val shop = code("shop|$name|${plain(payment.city)}|${plain(payment.network)}")
        val now = code("account|$account")
        val before = prefs.getString(shop, null)
        if (before == now) return outcome
        if (before == null) {
            // A code that is red already is no shop to remember.
            if (outcome.verdict != Verdict.DANGER && prefs.all.size < MOST) prefs.edit { putString(shop, now) }
            return outcome
        }
        return bad(outcome, CHANGED)
    }

    // The name on the QR is not the name of the shop the person stands in.
    fun mismatch(outcome: Outcome) = bad(outcome, OTHER)

    private fun bad(outcome: Outcome, reason: Reason) = outcome.copy(
        verdict = Verdict.DANGER, score = maxOf(outcome.score, 85), headline = reason.title,
        advice = listOf(T("Do not pay.", "नतिर्नुहोस्।"), T("Show the shopkeeper this name.", "पसललाई यो नाम देखाउनुहोस्।"), T("Pay only when names match.", "नाम मिले मात्र तिर्नुहोस्।")),
        reasons = listOf(reason) + outcome.reasons.filter { it.title.en != reason.title.en },
    )

    private val CHANGED = Reason(70, T("Receiver changed", "पाउने फेरियो"), T("The same shop name led to a different account last time. Somebody may have put another QR over it.", "अघिल्लो पटक यही पसलको नाममा अर्कै खाता थियो। कसैले माथिबाट अर्को QR टाँसेको हुन सक्छ।"))
    private val OTHER = Reason(70, T("Wrong receiver", "गलत पाउने"), T("The QR pays somebody else than the shop you are in.", "यो QR ले तपाईं भएको पसललाई होइन, अरूलाई तिर्छ।"))
}
