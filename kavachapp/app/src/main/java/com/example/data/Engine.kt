package com.example.data

import java.net.IDN
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The team's own Kavach engine (kavach-main/backend/src/engine.js), moved onto the phone. It gives a risk score from
 * 0 to 100: 35 and up is suspicious, 70 and up is a scam. EngineTest compares it with the original's answers.
 *
 * With `corrected` on, two things differ from the original. "Never share your OTP" no longer counts as asking for it,
 * and a name has to be much closer to a brand to count as a copy, because "mail" was taken for "nabil".
 */
object Engine {
    const val SCAM = 70
    const val SUSPICIOUS = 35

    class Sign(val code: String, val weight: Int, val detail: String = "")
    class Result(val score: Int, val signs: List<Sign>, val official: Boolean = false)

    private class Brand(val alias: String, val name: String, val domain: String)

    private val BRANDS = listOf(
        Brand("esewa", "eSewa", "esewa.com.np"), Brand("khalti", "Khalti", "khalti.com"),
        Brand("imepay", "IME Pay", "imepay.com.np"), Brand("ime-pay", "IME Pay", "imepay.com.np"),
        Brand("fonepay", "FonePay", "fonepay.com"), Brand("nepalpay", "NepalPay", "nepalpay.com.np"),
        Brand("connectips", "ConnectIPS", "connectips.com"), Brand("meroshare", "MeroShare (CDSC)", "meroshare.cdsc.com.np"),
        Brand("cdsc", "MeroShare (CDSC)", "meroshare.cdsc.com.np"), Brand("nepse", "NEPSE", "nepalstock.com.np"),
        Brand("nepalstock", "NEPSE", "nepalstock.com.np"), Brand("sebon", "SEBON", "sebon.gov.np"),
        Brand("nrb", "Nepal Rastra Bank", "nrb.org.np"), Brand("nabilbank", "Nabil Bank", "nabilbank.com"),
        Brand("nabil", "Nabil Bank", "nabilbank.com"), Brand("nicasia", "NIC Asia Bank", "nicasiabank.com"),
        Brand("nic-asia", "NIC Asia Bank", "nicasiabank.com"), Brand("globalime", "Global IME Bank", "globalimebank.com"),
        Brand("himalayanbank", "Himalayan Bank", "himalayanbank.com"), Brand("cyberbureau", "Nepal Police Cyber Bureau", "cyberbureau.nepalpolice.gov.np"),
    )
    private val SHORTENERS = "bit.ly tinyurl.com t.co goo.gl rb.gy cutt.ly is.gd s.id shorturl.at".split(' ').toSet()
    private val RISKY_ENDINGS = "xyz top click online site live buzz work loan win icu rest quest bond cfd sbs".split(' ').toSet()
    private val WORDS = "reward verify otp ipo-allotment allotment bonus free-money claim winner lottery kyc-update account-blocked login-secure gift cashback-offer".split(' ')

    /** JavaScript's \b only knows English letters. A phone's knows Nepali ones too, so it is spelled out here. */
    private fun js(pattern: String) = Regex(pattern.replace("<<", "(?<![A-Za-z0-9_])").replace(">>", "(?![A-Za-z0-9_])"), RegexOption.IGNORE_CASE)

    private val LINK = js("""<<(?:https?://)?(?:[a-z0-9\-]+\.){1,40}(?:com\.np|gov\.np|org\.np|com|net|org|xyz|top|click|online|site|live|info|io|me|co|np)>>(?:/[^\s]*)?""")

    private val PATTERNS = listOf(
        Triple("OTP_REQUEST", 35, js("""<<(otp|pin|password|passcode)>>[^.]{0,40}<<(share|send|give|tell|enter|pathau|deu|bhana)>>|<<(share|send|give|tell)>>[^.]{0,30}<<(otp|pin|password)>>""")),
        Triple("URGENCY", 15, js("""<<(urgent|immediately|right now|within [0-9]+ (minutes|hours)|last chance|expire[sd]? today|turuntai|ahile nai)>>""")),
        Triple("PRIZE_BAIT", 25, js("""<<(won|winner|lottery|prize|reward|bonus|cashback|free money|gift card|puraskar)>>""")),
        Triple("ACCOUNT_THREAT", 25, js("""<<(account|wallet|sim)>>[^.]{0,30}<<(blocked|suspended|closed|deactivated|freeze|banda)>>""")),
        Triple("JOB_SCAM", 20, js("""<<(work from home|part[- ]time job|earn (rs\.?|npr)? ?[0-9]|daily income|online job)>>""")),
        Triple("LOAN_SCAM", 20, js("""<<(instant loan|loan approved|no documents|rin)>>[^.]{0,40}<<(fee|deposit|advance|charge)>>""")),
        Triple("FEE_REQUEST", 25, js("""<<(pay|send|deposit|tirna|pathauna)>>[^.]{0,30}<<(fee|charge|processing|delivery fee|parcel fee)>>""")),
    )

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return row[b.length]
    }

    private fun plain(text: String) = text.filter { it in 'a'..'z' || it in '0'..'9' }

    /** Scores one link, or returns null when it is not a web address. */
    fun link(raw: String, corrected: Boolean = true): Result? {
        val scheme = Regex("^(https?)://", RegexOption.IGNORE_CASE).find(raw.trim())
        val rest = raw.trim().drop(scheme?.value?.length ?: 0).substringBefore('#')
        val end = rest.indexOfAny(charArrayOf('/', '?', '\\')).let { if (it < 0) rest.length else it }
        val authority = rest.take(end)
        val named = authority.substringAfterLast('@').substringBefore(':').lowercase()
        val host = runCatching { IDN.toASCII(named) }.getOrDefault(named).lowercase()
        if (host.isBlank() || host.any { it.isWhitespace() }) return null
        val parts = rest.drop(end).split('?', limit = 2)
        val query = parts.getOrElse(1) { "" }.split('&').filterNot { Regex("^(utm_|fbclid|gclid|ref$|source$)", RegexOption.IGNORE_CASE).containsMatchIn(it.substringBefore('=')) }.joinToString("&")

        if (BRANDS.any { host == it.domain || host.endsWith("." + it.domain) }) return Result(0, emptyList(), official = true)

        val signs = mutableListOf<Sign>()
        var score = 0
        fun add(code: String, weight: Int, detail: String = "") {
            score += weight
            signs += Sign(code, weight, detail)
        }
        val labels = host.split('.')
        if (labels.any { it.startsWith("xn--") }) add("LOOKALIKE_CHARS", 30, host)
        if (Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}").matches(host)) add("IP_URL", 35, host)
        if ('@' in authority && !authority.startsWith("@")) add("AT_TRICK", 30, host)
        if (labels.size >= 5) add("MANY_SUBDOMAINS", 12, host)
        if (labels.last() in RISKY_ENDINGS) add("RISKY_TLD", 15, labels.last())
        if (host in SHORTENERS) add("URL_SHORTENER", 18, host)

        val squashed = plain(host)
        val copied = BRANDS.find { brand ->
            val alias = plain(brand.alias)
            alias.length >= 4 && (alias in squashed || labels.any { label ->
                val clean = plain(label)
                if (corrected) alias.length >= 5 && clean.firstOrNull() == alias[0] && abs(clean.length - alias.length) <= 1 && distance(clean, alias) == 1
                else clean.length >= 4 && abs(clean.length - alias.length) <= 2 && clean != alias && distance(clean, alias) <= 2
            })
        }
        // The corrected engine leaves real addresses of the wider list alone, such as facebook.com.
        if (copied != null && !(corrected && Scanner.isOfficial(host))) add("BRAND_IMPERSONATION", 40, "${copied.name}|${copied.domain}")

        val address = (host + parts[0] + (if (query.isEmpty()) "" else "?$query")).lowercase()
        val hits = WORDS.count { it in address }
        if (hits > 0) add("SUSPICIOUS_KEYWORDS", min(30, 12 + hits * 8))
        if (scheme?.groupValues?.get(1).equals("http", ignoreCase = true)) score += 8
        return Result(score.coerceAtMost(100), signs)
    }

    /** Scores a whole message, links included. */
    fun message(text: String, corrected: Boolean = true): Result {
        val signs = mutableListOf<Sign>()
        var score = 0
        PATTERNS.forEach { (code, weight, pattern) ->
            if (pattern.findAll(text).any { match -> !corrected || sentence(text, match.range).let { !Scanner.isWarning(it) && !(code == "OTP_REQUEST" && Scanner.bringsCode(it)) } }) {
                score += weight
                signs += Sign(code, weight)
            }
        }
        val links = LINK.findAll(text).map { it.value.trimEnd(')', ',', '.', ';') }.distinct().mapNotNull { link(it, corrected) }.toList()
        links.filter { it.score >= SUSPICIOUS }.forEach {
            score += (it.score * 0.6).roundToInt()
            signs += it.signs
        }
        val lower = text.lowercase()
        if (links.isNotEmpty() && links.none { it.official }) {
            BRANDS.find { it.alias in lower }?.let {
                score += 15
                signs += Sign("SENDER_MISMATCH", 15, it.name)
            }
        }
        return Result(score.coerceAtMost(100), signs.sortedByDescending { it.weight }.distinctBy { it.code })
    }

    private fun sentence(text: String, range: IntRange): String {
        val ends = charArrayOf('.', '!', '?', '।', '\n')
        val start = text.lastIndexOfAny(ends, range.first) + 1
        val end = text.indexOfAny(ends, range.last).let { if (it < 0) text.length else it }
        return text.substring(start, maxOf(end, start))
    }

    /* Payment QR codes. Shops in Nepal use the EMVCo format: two digits of tag, two of length, then the value. */

    class Payment(val name: String?, val network: String?, val city: String?, val account: String?, val personal: Boolean, val amount: Double?, val intact: Boolean?)

    private fun fields(payload: String): Map<String, String>? {
        val found = LinkedHashMap<String, String>()
        var i = 0
        while (i + 4 <= payload.length) {
            val tag = payload.substring(i, i + 2)
            val length = payload.substring(i + 2, i + 4)
            if (!(tag + length).all { it in '0'..'9' } || i + 4 + length.toInt() > payload.length) return null
            found[tag] = payload.substring(i + 4, i + 4 + length.toInt())
            i += 4 + length.toInt()
        }
        return found.takeIf { i == payload.length }
    }

    /** The check digits at the end of a payment QR: CRC-16/CCITT. */
    fun crc(text: String): String {
        var crc = 0xFFFF
        text.forEach { c ->
            crc = crc xor (c.code shl 8)
            repeat(8) { crc = (if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1) and 0xFFFF }
        }
        return "%04X".format(java.util.Locale.ROOT, crc)
    }

    fun payment(payload: String): Payment? {
        val raw = payload.trim()
        if (!raw.startsWith("000201")) return null
        val all = fields(raw) ?: return null
        var network: String? = null
        var account: String? = null
        (26..51).mapNotNull { all["$it"] }.forEach { value ->
            val inner = fields(value)
            if (inner == null) account = account ?: value
            else {
                network = inner["00"] ?: network
                account = inner["01"] ?: inner["02"] ?: account
            }
        }
        return Payment(
            name = all["59"]?.trim(), network = network, city = all["60"]?.trim(), account = account,
            personal = all["52"].isNullOrEmpty() || all["52"] == "0000",
            amount = all["54"]?.toDoubleOrNull(),
            intact = all["63"]?.let { crc(raw.dropLast(4)) == it.uppercase() },
        )
    }

    fun rate(payment: Payment): Result {
        val signs = buildList {
            if (payment.intact == false) add(Sign("BAD_CHECKSUM", 45))
            if (payment.personal) add(Sign("PERSONAL_ACCOUNT", 25))
            if ((payment.amount ?: 0.0) > 0) add(Sign("PREFILLED_AMOUNT", 10))
        }
        return Result(signs.sumOf { it.weight }.coerceAtMost(100), signs)
    }

    /**
     * What a sign says to the person, and the start of the title in [Scanner] that already says the same.
     * Signs missing here are always covered by the scanner's own wording.
     */
    fun explain(sign: Sign): Pair<Reason, String?>? {
        fun say(covered: String?, title: T, detail: T) = Reason(sign.weight, title, detail) to covered
        return when (sign.code) {
            "BRAND_IMPERSONATION" -> sign.detail.split('|').let { (name, domain) ->
                say("Pretends to be", T("Pretends to be $name", "$name को नक्कल गरेको छ"), T("The real address is $domain.", "साँचो ठेगाना $domain हो।"))
            }
            "OTP_REQUEST" -> say("Asks for a secret code", T("Asks for a secret code", "गोप्य कोड मागेको छ"), T("No bank, wallet or police officer needs your OTP, PIN or password.", "कुनै पनि बैंक, वालेट वा प्रहरीलाई तपाईंको OTP, PIN वा पासवर्ड चाहिँदैन।"))
            "URGENCY" -> say("Rushes you", T("Rushes you", "हतार गराउँछ"), T("It pressures you to act immediately.", "यसले तुरुन्तै गर्न दबाब दिन्छ।"))
            "PRIZE_BAIT" -> say("Says you won", T("Promises a prize or reward", "पुरस्कार वा रिवार्डको लोभ देखाउँछ"), T("Free money is the oldest bait there is.", "सित्तैमा पैसा सबैभन्दा पुरानो पासो हो।"))
            "ACCOUNT_THREAT" -> say("Says your account", T("Says your account is in trouble", "तपाईंको खातामा समस्या छ भन्छ"), T("It threatens that your account will be blocked or closed.", "तपाईंको खाता बन्द हुन्छ भनेर डराउँछ।"))
            "JOB_SCAM" -> say("Promises money", T("Offers easy, well-paid work", "सजिलो, धेरै तलबको काम दिन्छ"), T("This is a common scam pattern.", "यो ठगीको चलन हो।"))
            "LOAN_SCAM" -> say(null, T("Offers a quick loan for a fee", "शुल्क लिएर तुरुन्तै ऋण दिन्छ"), T("A real lender does not ask for money before giving money.", "साँचो ऋणदाताले पैसा दिनुअघि पैसा माग्दैन।"))
            "FEE_REQUEST" -> say("Wants money first", T("Wants money first", "पहिले पैसा माग्छ"), T("It asks you to pay a fee to receive something.", "केही पाउन पहिला शुल्क तिर्न भन्छ।"))
            "SUSPICIOUS_KEYWORDS" -> say("Asks you to log in", T("The link uses bait words", "लिंकमा लोभ्याउने शब्द छन्"), T("Words like reward, verify, OTP or allotment.", "reward, verify, OTP, allotment जस्ता शब्द।"))
            "RISKY_TLD" -> say("Ends in", T("Ends in .${sign.detail}", "अन्त्यमा .${sign.detail} छ"), T("This ending is common on scam sites.", "यस्तो अन्त्य ठगी साइटमा धेरै भेटिन्छ।"))
            "SENDER_MISMATCH" -> say("Pretends to be", T("Names ${sign.detail}, but links elsewhere", "${sign.detail} भन्छ, तर लिंक अन्तैको छ"), T("None of the links go to its real address.", "कुनै पनि लिंक त्यसको साँचो ठेगानामा जाँदैन।"))
            "BAD_CHECKSUM" -> say(null, T("The QR code may have been changed", "QR कोड बिगारिएको हुन सक्छ"), T("Its check digits do not match the rest of the code.", "यसका जाँच अङ्क बाँकी कोडसँग मिल्दैनन्।"))
            "PERSONAL_ACCOUNT" -> say(null, T("Looks like a personal account", "व्यक्तिगत खाता जस्तो देखिन्छ"), T("The code has no shop type. If you are paying a shop, ask before you send.", "यसमा पसलको प्रकार छैन। पसललाई तिर्दै हुनुहुन्छ भने पठाउनुअघि सोध्नुहोस्।"))
            "PREFILLED_AMOUNT" -> say(null, T("The amount is already filled in", "रकम पहिल्यै भरिएको छ"), T("Check it before you pay.", "तिर्नुअघि हेर्नुहोस्।"))
            else -> null
        }
    }
}
