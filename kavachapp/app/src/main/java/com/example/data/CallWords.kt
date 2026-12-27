package com.example.data

// What scam callers ask for. [stop] marks what nobody honest asks for on the phone, so hearing
// it once is enough. The same list is used for words the phone understood and for words the
// person tapped.
enum class CallSign(val label: T, val stop: Boolean, pattern: String) {
    OTP(T("OTP", "OTP"), true, """\bo[ .]?[td][ .]?p\b|one[- ]time (?:code|password)|ओ[ .]?ट[िी][ .]?प[िी]|ओटीप|\b(?:khalti|esewa|bank|verification|sms|6 digit|six digit)(?: ko)? code\b|\b(?:6|six|chha|cha|chhe|4|four|char)[ -](?:digits?|anka?|ankko)\b|\b(?:message|sms|phone) (?:ma|me|mein|mai)[a-z ]{0,12} (?:aako|aayeko|aaya|aya)[a-z ]{0,12}\b(?:number|code)\b|(?:मेसेज|म्यासेज|मैसेज|एसएमएस|सन्देश|फोन)[^।]{0,10}(?:मा|में|मे)[^।]{0,12}(?:आएको|आया|आयो)[^।]{0,12}(?:नम्बर|नंबर|कोड)|\bcode\b(?=[a-z0-9 ]{0,24}\b(?:bhan|pathau|din|deu|tell|read|send|give|bata|bhej|de do))|\b(?:tell|read|send|give)[a-z ]{0,20}\bcode\b|कोड"""),
    PIN(T("PIN", "PIN"), true, """\bm-?pin\b|\bpin\b(?! ?code)|\bpassword\b|\bc ?v ?v\b|पिन(?! ?कोड)|पासवर्ड|सीवीवी"""),
    MONEY(T("Paisa", "पैसा"), false, """\bpaisa\b|\bmoney\b|\btransfer\b|\bdeposit\b|\brupees\b|पैसा|रकम|जम्मा गर|पैसे"""),
    LINK(T("Link", "लिंक"), false, """\blink\b|\bwebsite\b|\bdownload\b|\binstall\b|लिंक|डाउनलोड"""),
    REMOTE(T("AnyDesk", "AnyDesk"), true, """\bany ?desk\b|\bteam ?viewer\b|\bquick ?support\b|\brust ?desk\b|\bscreen ?shar(?:e|ing)\b|\bshare (?:your |the )?screen\b|एनी ?डे[स्]*क|ऐनी ?डेस्क|टिम ?भ्युअर|टीम ?व्यूअर|स्क्रिन से[यए]र"""),
    BANK(T("Bank", "बैंक"), false, """\bbank\b|\be-?sewa\b|\bkhalti\b|\baccount\b|\bkhata\b|बैंक|बैङ्क|ई?इ?सेवा|खल्ती|खाता|खाते"""),
    PRIZE(T("Prize", "पुरस्कार"), false, """\blottery\b|\bprize\b|\blucky draw\b|\bupahar\b|\bchittha\b|चिट्ठा|लटरी|लॉटरी|पुरस्कार|उपहार|इनाम"""),
    FEE(T("Fee first", "पहिले शुल्क"), false, """\b(?:job|parcel|customs|registration|processing|delivery)[a-z ]{0,12}(?:fee|charge|tax)\b|\bparcel\b|\bbhansar\b|पार्सल|भन्सार|शुल्क"""),
    POLICE(T("Police threat", "प्रहरीको धम्की"), false, """\bpolice\b|\bcourt\b|\barrest\b|\bwarrant\b|\badalat\b|\bpakrau\b|प्रहरी|पुलिस|अदालत|पक्राउ|वारेन्ट|वारंट|गिरफ्तार"""),
    SIM(T("SIM block", "सिम बन्द"), false, """\bsim\b[a-z ]{0,25}\b(?:block|band|close|cut|kat)|सिम[^।]{0,20}(?:बन्द|ब्लक|काट)"""),
    LOAN(T("Loan or refund", "ऋण वा फिर्ता"), false, """\bloan\b|\brefund\b|\brin\b|ऋण|रिफन्ड|रिफंड|लोन"""),
    PROFIT(T("Easy profit", "सजिलो नाफा"), false, """\binvest(?:ment)?\b|\bdouble\b|\bdobbar\b|\bprofit\b|\blagani\b|लगानी|दोब्बर|नाफा"""),
    ;

    private val pattern = Regex(pattern.replace("\u200d", ""), RegexOption.IGNORE_CASE)

    companion object {
        // The words to tap when the phone cannot hear the call.
        val TAPS = listOf(OTP, PIN, MONEY, LINK, REMOTE, BANK)

        private const val SECRET = """(?:\bo[ .]?[td][ .]?p\b|\bpin\b|\bpassword\b|\bcode\b|ओटीपी|पिन|पासवर्ड|कोड)"""
        // "Never share your OTP" is a warning, unless the caller wants to be the exception.
        private val WARNS = Regex("""\b(?:never|do not|don't|dont)\b[a-z ]{0,30}$SECRET|$SECRET[^.।\n]{0,30}(?:\b(?:nadinu|nabhannu|napathau|mat (?:do|batan|dena|batana))|मत |नदिनु|नभन्नु|नपठाउनु)""", RegexOption.IGNORE_CASE)
        private val EXCEPT_ME = Regex("""\b(?:malai|hamilai|only me|to me|to us|except|mujhe|hame)\b|मलाई|हामीलाई|मुझे|हमें""", RegexOption.IGNORE_CASE)

        fun heard(words: String): Set<CallSign> {
            val text = words.replace("\u200d", "")
            val warns = WARNS.containsMatchIn(text) && !EXCEPT_ME.containsMatchIn(text)
            return entries.filterTo(linkedSetOf()) { it.pattern.containsMatchIn(text) && !(warns && (it == OTP || it == PIN)) }
        }

        // One thing nobody honest asks for is a scam, and so are two other signs together. The
        // word "bank" only counts beside money or a link.
        fun judge(signs: Set<CallSign>): Verdict {
            val others = signs.count { !it.stop && (it != BANK || MONEY in signs || LINK in signs) }
            return if (signs.any { it.stop } || others >= 2) Verdict.DANGER else if (signs.isNotEmpty()) Verdict.CAREFUL else Verdict.CLEAR
        }

        private const val DIGIT = """(?:zero|one|two|three|four|five|six|seven|eight|nine|ek|dui|tin|char|paanch|panch|chha|saat|sat|aath|aat|nau|sunya|शून्य|एक|दुई|तीन|चार|पाँच|पांच|छ|सात|आठ|नौ)"""
        private val NUMBERS = Regex("""[0-9०-९](?:[ -]?[0-9०-९]){2,}|(?<![\p{L}\p{M}])$DIGIT(?:[ ,-]+$DIGIT){2,}(?![\p{L}\p{M}])""", RegexOption.IGNORE_CASE)

        // Codes, amounts and phone numbers never stay in a transcript, whether they were
        // understood as digits or as words.
        fun redact(words: String) = words.replace(NUMBERS, "****")
    }
}
