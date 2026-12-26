package com.example.data

/** Makes links in a warning unusable, so nobody taps them by accident. */
fun defused(text: String) = text.replace("http", "hxxp").replace(Regex("(?<=[A-Za-z0-9])\\.(?=[A-Za-z0-9])"), "[.]")

private val CODES = Regex("(?<![0-9०-९])(?:[0-9०-९]{4,8}|[0-9०-९]{3}[- ][0-9०-९]{3})(?![0-9०-९])")

/** What may be written to the history: when a message brings a secret code, its digits are blanked out first. */
fun forHistory(text: String) = text.trim().take(Scanner.MAX_LENGTH).let { if (Scanner.isCode(it)) it.replace(CODES, "****") else it }

/** The message that asks family whether to go on. Secret codes are taken out before it is shared. */
fun familyQuestion(text: String, outcome: Outcome, lang: Lang): String {
    val payment = outcome.payment
    val what = if (payment == null) defused(text).replace(CODES, "****").take(500) else listOfNotNull(
        payment.name?.let { T("Pays: $it", "पाउने: $it")[lang] },
        payment.amount?.let { T("Amount: Rs $it", "रकम: रु. $it")[lang] },
    ).joinToString("\n")
    return listOf(
        T("Should I go ahead? Please look at this for me.", "के म अघि बढूँ? यो हेरिदिनुहोस् न।")[lang],
        what,
        T("Kavach says: ${outcome.headline.en} (risk ${outcome.score} of 100)", "कवच भन्छ: ${outcome.headline.ne} (जोखिम १०० मा ${outcome.score.ne})")[lang] +
            outcome.reasons.take(3).joinToString("") { "\n- " + it.title[lang] },
        T("Reply STOP or GO. I will wait for you.", "रोक वा हुन्छ लेखेर जवाफ दिनुहोस्। म पर्खन्छु।")[lang],
    ).filter { it.isNotBlank() }.joinToString("\n\n")
}
