package com.example.data

import java.net.URLDecoder
import java.text.Normalizer

enum class Verdict { DANGER, CAREFUL, CLEAR }
enum class Kind { LINK, MESSAGE, NUMBER, PAYMENT }

class Reason(val points: Int, val title: T, val detail: T)

data class Outcome(
    val kind: Kind,
    val verdict: Verdict,
    val headline: T,
    val reasons: List<Reason>,
    val advice: List<T>,
    // The organisation whose real address every link in the text goes to.
    val official: String? = null,
    val number: PhoneNumber? = null,
    // The risk from 0 to 100.
    val score: Int = 0,
    val payment: Engine.Payment? = null,
    val blocked: Boolean = false,
    // What a person could report from this text.
    val subjects: List<Subject> = emptyList(),
)

// The scam checker. It asks two sets of plain rules, the ones below and the team's [Engine],
// and believes the more worried one. No network and no AI, so it works offline and every
// verdict can be explained. What other people reported comes in from the phone's own copy of
// the shared list. It looks for warning signs. Finding none is not proof that something is
// safe, and the wording always says so.
object Scanner {
    const val MAX_LENGTH = 4000
    private const val DANGER_AT = 50
    private const val CAREFUL_AT = 20

    // Puts the points of the rules below on the engine's scale from 0 to 100.
    private fun scaled(points: Int) = when {
        points >= DANGER_AT -> minOf(100, Engine.SCAM + (points - DANGER_AT) / 2)
        points >= CAREFUL_AT -> Engine.SUSPICIOUS + (points - CAREFUL_AT) * (Engine.SCAM - Engine.SUSPICIOUS) / (DANGER_AT - CAREFUL_AT)
        else -> points * Engine.SUSPICIOUS / CAREFUL_AT
    }

    private val SECOND_LEVEL = "com org net gov edu mil co ac info name coop".split(' ').toSet()
    private val SHORTENERS = "bit.ly tinyurl.com t.co goo.gl is.gd cutt.ly rb.gy ow.ly shorturl.at tiny.cc rebrand.ly t.ly s.id".split(' ').toSet()
    private val RISKY_ENDINGS = "top xyz win click icu buzz cyou sbs vip loan gq cf tk ml ga work live online site shop club rest monster zip mov cfd lol support".split(' ').toSet()
    private val FREE_HOSTS = "weebly.com wixsite.com blogspot.com web.app firebaseapp.com netlify.app vercel.app github.io pages.dev workers.dev glitch.me 000webhostapp.com ngrok-free.app trycloudflare.com".split(' ')
    private const val COMMON_ENDINGS = "com|net|org|np|in|info|biz|co|io|app|dev|me|ly|gl|gd|gy|at|cc|to|page|link|store|tech|pro|us|uk|cn|ru|ph|pk|bd|id"

    // The repeats are capped so that a crafted message cannot exhaust the matcher.
    // Character classes are spelled out because \w also covers Nepali letters on a phone, but not on a computer.
    private val LINK = Regex(
        """(?:https?://|www\.)[^\s<>"'“”]+|(?<![@A-Za-z0-9_.\-])(?:[a-z0-9](?:[a-z0-9\-]{0,61}[a-z0-9])?\.){1,40}(?:${RISKY_ENDINGS.joinToString("|")}|$COMMON_ENDINGS)(?![A-Za-z0-9_\-])(?:[/?#:][^\s<>"'“”]*)?""",
        RegexOption.IGNORE_CASE,
    )

    // Joining marks are taken out of every text before it is read, so they must not stand in a
    // pattern either.
    private fun rx(pattern: String) = Regex(pattern.replace("\u200d", ""), RegexOption.IGNORE_CASE)

    // The part of a hostname somebody had to register: login.esewa.com.np gives esewa.com.np.
    fun registrable(host: String): String {
        val parts = host.split('.')
        val deep = parts.size > 2 && parts.last().length == 2 && parts[parts.size - 2] in SECOND_LEVEL
        return parts.takeLast(if (deep) 3 else 2).joinToString(".")
    }

    // Letters of other alphabets that look like ours.
    private const val STRANGE = "\u0430\u0435\u043e\u0440\u0441\u0445\u0443\u0456\u0458\u0455\u04bb\u0501\u051b\u051d\u0432\u043a\u043c\u043d\u0442\u03b1\u03bf\u03c1\u03bd\u03b9\u03ba\u0261\u0131\u0142\u00f8"
    private const val FAMILIAR = "aeopcxyijshdqwbkmhtaopvikgilo"

    // Undoes the usual letter swaps: 0 for o, 1 for l, rn for m, and letters of other alphabets
    // or with accents.
    private fun unmask(text: String) = (if (text.all { it.code < 128 }) text else Normalizer.normalize(text, Normalizer.Form.NFD).filterNot { it in '\u0300'..'\u036f' }.map { c -> STRANGE.indexOf(c).let { if (it < 0) c else FAMILIAR[it] } }.joinToString(""))
        .replace('0', 'o').replace('1', 'l').replace('3', 'e').replace('5', 's').replace('4', 'a').replace("rn", "m").replace("vv", "w")

    // How the address reads to a person: xn-- names as the letters they stand for.
    private fun readable(host: String) = if ("xn--" in host) runCatching { java.net.IDN.toUnicode(host) }.getOrDefault(host).lowercase() else host

    // How many letters were added, dropped, changed or swapped with their neighbour.
    private fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i][j - 1] + 1, d[i - 1][j] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    private val KEYS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    // Next to each other on the keyboard.
    private fun near(a: Char, b: Char): Boolean {
        fun at(c: Char) = KEYS.indices.firstNotNullOfOrNull { row -> KEYS[row].indexOf(c).takeIf { it >= 0 }?.let { row to it + row * .5f } }
        val (x, y) = (at(a) ?: return false) to (at(b) ?: return false)
        return kotlin.math.abs(x.first - y.first) <= 1 && kotlin.math.abs(x.second - y.second) <= 1f
    }

    // The names copied most, which people type themselves. For these a second changed letter
    // still counts.
    private val COPIED = setOf("daraz", "khalti", "esewa", "fonepay", "connectips", "facebook", "instagram", "whatsapp")
    // Words and names of their own that only happen to be close to one of ours.
    private val OWN_WORDS = "faraz daria darwaz karaz google goggle goggles googly essay facebooks sebum sedan halts khalsa ncell cell".split(' ').toSet()

    // Whether [word] is [name] with a slip that is easy to overlook, such as khaltii, khatli,
    // fsraz or sdaraxz.
    private fun copies(word: String, name: String): Boolean {
        if (name.length < 5 || word == name || word in OWN_WORDS || word.length < 4) return false
        val longer = word.length - name.length
        if (longer !in -1..2) return false
        // Without one letter only when the ends still match, and with another first letter only when the finger slipped by one key.
        val steps = distance(word, name)
        if (steps == 1) return word[0] == name[0] || longer == 1 && word.endsWith(name) || longer == 0 && near(word[0], name[0]) && name in COPIED
        if (steps != 2 || name !in COPIED) return false
        // Two letters put in between: s-daraz-x. Or two keys next to the right ones: fsraz.
        if (longer == 2) { var i = 0; word.forEach { if (i < name.length && it == name[i]) i++ }; return i == name.length }
        return longer == 0 && word.indices.all { word[it] == name[it] || near(word[it], name[it]) }
    }

    private fun officialOwner(host: String) = ORGANISATIONS.find { org -> org.domains.any { host == it || host.endsWith(".$it") } }

    fun isOfficial(host: String) = officialOwner(host) != null

    // The company's own address, or one where it lets others put things. Neither pretends to be
    // anybody.
    fun isGenuine(host: String) = isOfficial(host) || SHARED_OFFICIAL.any { host == it || host.endsWith(".$it") }

    // The organisation whose name [host] carries although the site is not theirs.
    fun pretends(host: String) = if (isGenuine(host)) null else impersonated(host)

    // Finds the organisation a hostname is dressed up as.
    private fun impersonated(host: String): Organisation? {
        val plain = readable(host)
        // The ending itself, such as .com, is no part of the name.
        val words = plain.split('.', '-').filter { it.isNotEmpty() }.dropLast(1).flatMap { listOf(it, unmask(it)) }.distinct()
        val joined = plain.replace(".", "").replace("-", "")
        val unmasked = unmask(joined)
        return ORGANISATIONS.find { org ->
            org.words.any { word ->
                // "cancellation" is no copy of Ncell.
                (word in joined || word in unmasked) && !(word == "ncell" && "cancell" in joined) ||
                    words.any { copies(it, word) }
            }
        }
    }

    // Writes addresses that were broken up to get past a filter as they are meant:
    // "khalti-bonus[.]top", "khalti-bonus dot top", "hxxps://".
    private fun rejoin(text: String): String {
        var plain = HIDDEN_SCHEME.replace(text) { it.value.replace('x', 't').replace('X', 't') }
        plain = BRACKET_DOT.replace(plain, ".")
        return SPACED_DOT.replace(plain) { found ->
            val (name, ending) = found.destructured
            // "I like khalti . top service" is a sentence. A name with a dash, or one that copies somebody, is an address.
            if ('-' in name || impersonated("${name.lowercase()}.x") != null) "$name.$ending" else found.value
        }
    }
    private val HIDDEN_SCHEME = rx("""\bhxxps?(?=://)""")
    private val BRACKET_DOT = rx("""(?<=[a-z0-9]) ?(?:[\[({] ?(?:\.|dot) ?[\])}]) ?(?=[a-z0-9])""")
    private val SPACED_DOT = rx("""(?<![a-z0-9.\-])([a-z0-9][a-z0-9\-]{3,60})(?: dot | ?\. | \.)(${RISKY_ENDINGS.joinToString("|")}|com|net|org)(?![a-z0-9])""")

    class Link(val host: String, val official: Organisation?, val signs: List<Reason>, val subject: Subject?)

    // The names of all sites a text links to.
    fun hosts(text: String): List<String> = LINK.findAll(text).mapNotNull { link(it.value)?.host }.distinct().take(20).toList()

    // Checks one link, or returns null when it is not a web address.
    fun link(raw: String): Link? {
        val text = raw.trim().trimEnd(')', '.', ',', ';', '!', '?', '।', ']', '}')
        val scheme = rx("^https?://").find(text)?.value
        val rest = text.drop(scheme?.length ?: 0).replace('\\', '/')
        val end = rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }
        val authority = rest.take(end)
        val decoy = '@' in authority
        val host = authority.substringAfterLast('@').substringBefore(':').lowercase().removePrefix("www.").trimEnd('.')
        if ('.' !in host || host.any { it.isWhitespace() } || host.split('.').any { it.isEmpty() }) return null
        val path = rest.drop(end).let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }.lowercase()

        val signs = mutableListOf<Reason>()
        fun add(points: Int, title: T, detail: T) { signs += Reason(points, title, detail) }
        val official = officialOwner(host)

        if (decoy) add(50, T("Hidden address", "लुकेको ठेगाना"), T("Everything before the @ is a decoy. This link really opens $host.", "@ अघिको भाग झुक्याउन राखिएको हो। यो लिंकले साँच्चै $host खोल्छ।"))
        if (Regex("""\.(apk|exe|scr|msi|bat|dmg|jar)(?:$|[?#])""").containsMatchIn(path)) {
            add(50, T("Downloads an app", "एप डाउनलोड गर्छ"), T("Apps sent as a link can read your SMS codes. Install only from the Play Store.", "लिंकबाट पठाइएका एपले तपाईंको SMS कोड पढ्न सक्छन्। Play Store बाट मात्र राख्नुहोस्।"))
        }
        val bait = Regex("(log-?in|sign-?in|verif|kyc|update|secure|account|unlock|reward|gift|bonus|claim|prize|lucky)")
        if (official == null && isGenuine(host)) {
            // Only what somebody put there can be a reason, never the address of the company.
            if (bait.containsMatchIn(path)) add(15, T("Asks for login", "लगइन माग्छ"), T("Open the official app yourself instead of using this link.", "यो लिंक होइन, आधिकारिक एप आफैं खोल्नुहोस्।"))
        } else if (official == null) {
            impersonated(host)?.let { org ->
                // facebook.com.evil.net, or the name of a bank, is a copy. A site with "google" in its name may be honest, so it takes a second sign.
                add(if (org.global && org.domains.none { "$it." in host }) 40 else 60, T("Pretends to be ${org.name}", "${org.name} को नक्कल गरेको छ"), T("Yo ${org.domains[0]} hoina. Yo ${registrable(host)} ho.", "यो ${org.domains[0]} होइन। यो ${registrable(host)} हो।"))
            }
            if (Regex("""[0-9]{1,3}(\.[0-9]{1,3}){3}""").matches(host)) {
                add(40, T("Number, no name", "नाम होइन, नम्बर"), T("Real companies use a named address, not a bare server number.", "साँचो कम्पनीले नाम भएको ठेगाना प्रयोग गर्छ, नम्बर मात्र होइन।"))
            }
            if (host.split('.').any { part -> part.startsWith("xn--") || part.any { it.code > 127 } }) {
                add(40, T("Uses look-alike letters", "उस्तै देखिने अक्षर प्रयोग गरेको छ"), T("Some letters in this address come from another alphabet and only look familiar.", "यो ठेगानाका केही अक्षर अर्कै लिपिका हुन्, हेर्दा मात्र उस्तै देखिन्छन्।"))
            }
            if (host in SHORTENERS) add(20, T("Hides the real address", "साँचो ठेगाना लुकाएको छ"), T("A short link does not show where it goes until you open it.", "छोटो लिंकले नखोलेसम्म कहाँ पुर्‍याउँछ भनेर देखाउँदैन।"))
            val ending = host.substringAfterLast('.')
            if (ending in RISKY_ENDINGS) add(20, T("Ends in .$ending", "अन्त्यमा .$ending छ"), T("Cheap endings like this are common in throwaway scam sites.", "यस्ता सस्ता ठेगाना ठगी वेबसाइटमा धेरै भेटिन्छन्।"))
            if (FREE_HOSTS.any { host.endsWith(".$it") }) add(15, T("Free website", "निःशुल्क वेबसाइट"), T("Banks, wallets and government offices run on their own address.", "बैंक, वालेट र सरकारी कार्यालयको आफ्नै ठेगाना हुन्छ।"))
            if (bait.containsMatchIn(host + path)) {
                add(15, T("Asks for login", "लगइन माग्छ"), T("Open the official app yourself instead of using this link.", "यो लिंक होइन, आधिकारिक एप आफैं खोल्नुहोस्।"))
            }
            if (host.split('.').size > 4) add(10, T("Very long address", "लामो ठेगाना"), T("Only the last part counts. Here that is ${registrable(host)}.", "अन्तिम भाग मात्र महत्त्वपूर्ण हुन्छ। यहाँ त्यो ${registrable(host)} हो।"))
        }
        if (scheme.equals("http://", ignoreCase = true)) add(10, T("Is not encrypted", "सुरक्षित जडान छैन"), T("Anyone on the same Wi-Fi could read what you type there.", "त्यही वाइफाइमा भएका अरूले तपाईंले टाइप गरेको पढ्न सक्छन्।"))
        return Link(host, official, signs, Subject.link(host, rest.drop(end)))
    }

    // "Never share your OTP" must not count as asking for it. The negation has to sit right on
    // the verb, so "do not ignore this, share your OTP" still counts.
    private val WARNING_OFF = rx("""\b(?:never|do not|don'?t|not to|avoid)\s+(?:[a-z]+\s+)?(?:send|shar|giv|tell|provid|forward|reply|enter|submit|install|download)[a-z]*|\b(?:nadinu|nabhannu|napathau|nathich)[a-z]*|नदिनु|नभन्नु|नपठाउनु|नथिच्नु|(?<!not )(?<!don't )(?<!dont )\bhang up|\bphone katnus|फोन काट्नु|\bnever asks?\b|\bmagdaina|माग्दैन|\bdo not (?:pay|click)""")
    fun isWarning(sentence: String) = WARNING_OFF.containsMatchIn(sentence)

    private val CODE_WORD = rx("""(?<![A-Za-z])(?:otp|code|pin|password)(?![A-Za-z])|ओटीपी|कोड|पासवर्ड""")
    private val STRONG_WORD = rx("""(?<![A-Za-z])(?:otp|verification|security code|login code)(?![A-Za-z])|ओटीपी""")
    // Codes that are not secret: shops, streets and countries. A postal code in Nepal has five
    // digits.
    private val OTHER_CODE = rx("""(?<![A-Za-z])(?:(?:promo|coupon|discount|voucher|offer|postal|post|zip|area|country|bar|qr|swift|product) ?code|pin ?code(?=[^0-9०-९]{0,20}[0-9०-९]{5}(?![0-9०-९])))(?![A-Za-z])""")
    private val CODE_DIGITS = Regex("(?<![0-9०-९A-Za-z])(?<![0-9०-९][- ])(?:[0-9०-९]{4,8}|[0-9०-९]{3}[- ][0-9०-९]{3})(?![0-9०-९A-Za-z]|[- ][0-9०-९])")
    private val MONEY_BEFORE = rx("""(?:rs|npr|रु)\.? ?$""")

    // The message brings a secret code, such as "Your OTP is 482913" or "Your WhatsApp code:
    // 123-456".
    fun isCode(text: String): Boolean {
        val plain = OTHER_CODE.replace(text, " ")
        val words = CODE_WORD.findAll(plain).map { it.range }.toList()
        val strong = STRONG_WORD.containsMatchIn(plain)
        return words.isNotEmpty() && CODE_DIGITS.findAll(plain).any { digits ->
            val year = Regex("(?:19|20)[0-9]{2}").matches(digits.value) && !strong
            val money = MONEY_BEFORE.containsMatchIn(plain.take(digits.range.first).takeLast(6))
            !year && !money && words.any { digits.range.first - it.last <= 60 && it.first - digits.range.last <= 60 }
        }
    }

    private fun asksForCode(sentence: String) = PASS_ON.containsMatchIn(sentence) || (TYPE_IN.containsMatchIn(sentence) && !bringsCode(sentence))

    // "Use OTP 482913 to confirm your payment" hands over a code. Only asking to pass one on is
    // a scam.
    fun bringsCode(sentence: String) = CODE_DIGITS.containsMatchIn(sentence) && !PASS_ON.containsMatchIn(sentence)

    private val SECRET = rx("""\b(?:otp|m-?pin|pin|cvv|passcode|password|verification code|security code|(?:6|six)[- ]?digits?(?: ko)? (?:code|number))\b|\bthe code (?:that|which|you|on|from)\b|\b(?:aako|gako|gayeko) [a-z0-9 ]{0,20}(?:code|number)\b|(?:आएको|गएको)[^।]{0,25}नम्बर|\bcode\b(?=[a-z ]{0,20}\b(?:pathau|pathai|dinu|bhan|lekh))|ओटीपी|पासवर्ड|पिन नम्बर|कोड""")
    private val PASS_ON = rx("""\b(?:send|share|give|tell|provide|forward|reply|bhannu[a-z]*|bhan[ai]?din[a-z]*|read (?:out|me)|lekhnus|dinu[a-z]*|pathau[a-z]*|pathaidinu[a-z]*|pathaideu[a-z]*)\b|पठाउ|पठाइदे|दिनुहोस|दिनुस|भन्नुहोस|भन्नुस|भनिदिनु|लेख्नुहोस""")
    private val TYPE_IN = rx("""\b(?:enter|confirm|submit)\b""")

    private class Rule(val points: Int, val title: T, val detail: T, val excusable: Boolean = false, vararg val patterns: Regex) {
        fun matches(sentence: String) = patterns.all { it.containsMatchIn(sentence) } && !(excusable && WARNING_OFF.containsMatchIn(sentence)) && (this !== ASKS_FOR_CODE || asksForCode(sentence))
    }

    private val ASKS_FOR_CODE = Rule(60, T("Asks secret code", "गोप्य कोड माग्छ"), T("No bank, wallet or police officer needs your OTP, PIN or password. Whoever has it can empty your account.", "कुनै पनि बैंक, वालेट वा प्रहरीलाई तपाईंको OTP, PIN वा पासवर्ड चाहिँदैन। जसले पाउँछ, उसले खाता खाली गर्न सक्छ।"), true, SECRET)

    // A sentence that tells of a scam, such as news, does not make one.
    private const val NO_NEWS = """^(?!.*(?:\bthag|ठग|नक्कली|\bnakkali|\bbeware|\bfake\b|\bscam|\bfraud|\bpolice (?:arrested|said)|\bpretend)).*"""
    private val NEW = mapOf(
        "Easy loan" to (T("Easy loan", "सजिलो ऋण") to T("A real lender checks papers first and takes no money before giving any.", "साँचो ऋणदाताले पहिले कागज हेर्छ, र ऋण दिनुअघि पैसा माग्दैन।")),
        "Refund trick" to (T("Refund trick", "फिर्ताको चाल") to T("Money sent by mistake or a surprise refund is a way to make you pay or scan.", "गल्तीले पठाएको वा अचानक फिर्ता भन्ने पैसा तपाईंलाई तिराउने वा स्क्यान गराउने चाल हो।")),
        "Claims to be support" to (T("Claims to be support", "सपोर्ट हुँ भन्छ") to T("Hang up and dial the number on the official website yourself.", "फोन काटेर आधिकारिक वेबसाइटको नम्बरमा आफैं फोन गर्नुहोस्।")),
    )

    private val RULES = listOf(
        ASKS_FOR_CODE,
        Rule(50, T("PIN to receive", "पैसा पाउन PIN"), T("Receiving money never needs your PIN. Scanning and entering it sends money out.", "पैसा पाउन PIN कहिल्यै चाहिँदैन। स्क्यान गरेर PIN हाल्दा पैसा जान्छ।"), true, rx("""\b(?:scan|enter|type|halnus|thichnus)\b|स्क्यान|हाल्नु"""), rx("""\b(?:m-?pin|pin)\b|पिन|\bqr\b|(?:approve|स्वीकृत)"""), rx("""\b(?:receive|get|claim|refund|cashback|come to you|enters? your|credited|(?:khata|kai|halnus)[a-z0-9 ,]{0,20}aau[a-z]*|aaucha|aauncha|lina|firta)\b|पाउन|प्राप्त गर्न|आउँछ|फिर्ता""")),
        Rule(50, T("Wants phone control", "फोन नियन्त्रण माग्छ"), T("Screen-sharing apps let a stranger use your phone and read your codes.", "स्क्रिन सेयर गर्ने एपले अपरिचितलाई तपाईंको फोन चलाउन र कोड पढ्न दिन्छ।"), true, rx("""\b(any ?desk|team ?viewer|quick ?support|rust ?desk|screen ?shar[a-z]*|remote (?:access|control)|share your screen|screen dekhau[a-z]*)\b|स्क्रिन (?:सेयर|देखाए)|रिमोट एक्सेस""")),
        Rule(50, T("Threatens you", "तपाईंलाई धम्की दिएको छ"), T("Police do not settle cases over the phone or for a transfer. Threats are there to stop you thinking.", "प्रहरीले फोनबाट वा पैसा लिएर मुद्दा मिलाउँदैन। सोच्न नदिन धम्की दिइन्छ।"), false, rx("""\b(arrest(?:ed)? (?:warrant|you)|digital arrest|warrant (?:against|in) you[a-z]*|leak (?:your|the) (?:photo|video|pic)[a-z]*|(?:your|ur) (?:private|nude) (?:photo|video|pic)[a-z]*|legal action against you)\b|पक्राउ पुर्जी|भाइरल (?:गरिदिन्छु|गर्दिन्छु|बनाइदिन्छु)""")),
        Rule(35, T("Says you won something", "तपाईंले जित्नुभयो भन्छ"), T("You cannot win a draw you never entered. The next step is always a fee.", "भागै नलिएको चिट्ठा जितिँदैन। त्यसपछि सधैं शुल्क मागिन्छ।"), false, rx("""\b(you(?:'ve| have)? won|you are (?:the |a |our )?(?:lucky )?winner|lucky (?:draw|winner)|lottery|jackpot|prize money|chitthaa? paryo|jitnu ?bha[a-z]*)\b|उपहार जित्नु|जित्नुभ|चिट्ठा"""), rx(NO_NEWS)),
        Rule(35, T("Wants money first", "पहिले पैसा माग्छ"), T("Paying a fee to receive money, a parcel or a job is the oldest trick there is.", "पैसा, पार्सल वा जागिर पाउन शुल्क तिराउनु सबैभन्दा पुरानो चाल हो।"), false, rx("""\b((?:processing|registration|clearance|customs|delivery|release|activation|service|advance|security|visa|address update)[- ](?:fee|charge|deposit|payment)s?|pay (?:a |the )?(?:small )?(?:fee|tax|charge)|advance (?:pathau[a-z]*|tir[a-z]*))\b|दस्तुर|अग्रिम भुक्तानी""")),
        Rule(35, T("Too much money", "धेरै पैसाको लोभ"), T("Guaranteed profit does not exist. Real employers do not hire strangers by text.", "ग्यारेन्टी नाफा भन्ने हुँदैन। साँचो रोजगारदाताले अपरिचितलाई सन्देशबाट काम दिँदैन।"), false, rx("""\b(guaranteed (?:profit|return|income|[a-z]+ visa|visa)s?|double your (?:money|investment)|(?:daily|weekly) (?:profit|income|earning)s?|earn (?:rs\.?|npr|\$|up ?to)? ?[0-9,]+|work from home|part[- ]?time job|like (?:and subscribe|youtube videos?)|no (?:experience|investment) (?:needed|required)|crypto (?:trading|investment)|ghar(?:mai|ma) basera)\b|घरमै बसेर|दैनिक कमाइ|भिसा ग्यारेन्टी|ग्यारेन्टी (?:भिसा|नाफा|कमाइ)|पैसा दोब्बर""")),
        Rule(30, T("Account threat", "खाताको धम्की"), T("Fake KYC and blocked-account messages are among the scams the Cyber Bureau keeps making arrests for.", "नक्कली KYC र खाता बन्दका सन्देश साइबर ब्युरोले पक्राउ गरिरहेका ठगीमध्ये पर्छन्।"), false, rx("""\b(kyc|(?:account|wallet|card|sim|number|khata)[a-z0-9_ ]{0,30}(?:block|suspend|expire|deactivat|limit|clos|lock|band)[a-z]*|(?:block|suspend|deactivat|lock)[a-z]*[a-z0-9_ ]{0,20}(?:account|wallet|card|sim))\b|खाता (?:बन्द|ब्लक|रोक्का)|केवाईसी""")),
        Rule(30, T("Friend needs money", "साथीलाई पैसा चाहियो"), T("Call them on the number you already have before you send anything.", "केही पठाउनुअघि आफूसँग भएको पुरानै नम्बरमा फोन गर्नुहोस्।"), false, rx("""\b((?:this is )?my new number|(?:i(?:'m| am)|he is|she is) (?:in|at) (?:the )?hospital|had an accident|send (?:me )?(?:some )?money|need money urgently|paisa (?:pathau[a-z]*|halidinu[a-z]*|chahiyo))\b|पैसा पठाउ|दुर्घटना""")),
        Rule(25, T("Parcel fee", "पार्सलको शुल्क"), T("Check with the courier using the number on its own website.", "कुरियरको आफ्नै वेबसाइटमा भएको नम्बरबाट बुझ्नुहोस्।"), false, rx("""\b((?:parcel|package|shipment|courier)[a-z0-9_ ,.']{0,40}(?:held|hold|stuck|pending|customs|undeliver[a-z]*|fail[a-z]*)|customs (?:office|department))\b|भन्सार""")),
        Rule(15, T("Rushes you", "हतार गराउँछ"), T("Hurry is a tool. A real organisation gives you time to check.", "हतार गराउनु एउटा चाल हो। साँचो संस्थाले जाँच्ने समय दिन्छ।"), false, rx("""\b(urgent(?:ly)?|immediately|right now|act now|within [0-9]+ ?(?:hour|hr|minute|min)s?|last chance|final (?:notice|warning)|today only|expires? (?:today|soon)|turunta?i?|ahile ?nai|chhito)\b|तुरुन्त|छिटो|आजै""")),
        Rule(10, T("Moves the chat", "अन्यत्र कुरा सार्छ"), T("Scammers prefer WhatsApp and Telegram because they are harder to trace.", "पत्ता लगाउन गाह्रो हुने भएकाले ठगहरू WhatsApp र Telegram रुचाउँछन्।"), false, rx("""\b((?:contact|message|text|add|join|chat|reply)[a-z0-9_ ]{0,25}(?:whats ?app|telegram|viber)|t\.me/|wa\.me/)""")),
    )

    // The same signs in the words people here really use, found with the training half of
    // data/tinyscam.
    private val MORE = listOf(
        "Says you won something" to 30 to """\b(?:award|offer|free|draw|bonus|cashback|chittha|upahar|lottery|coupon|voucher|puraskar)\b[^.\n]{0,50}\b(?:paryo|parnu ?bhayo|paunu ?bhayo|jityo|aako cha|diyo|tayar cha|chhanin?[iu][a-z]*|samma matra|lina baki)\b|\b(?:tapai|hajur)[^.\n]{0,40}\b(?:award|upahar|puraskar|cashback)\b|\byou (?:were|are|have been) (?:picked|chosen|selected) (?:in|to|for)\b|\b(?:bonus|reward|cashback|voucher|coupon|prize)\b[^.\n]{0,45}\b(?:is waiting|is ready|was added|expires|customers only)|\b(?:anniversary|festival) (?:gift|draw)|\bfree for you\b|(?:बोनस|उपहार|क्यासब्याक|कुपन|भाउचर|अफर|अवार्ड|लटरी|ड्र|पुरस्कार)[^।\n]{0,50}(?:पर्‍यो|पर्नुभयो|पाउनुभयो|तयार छ|आएको छ|सम्म मात्र|लिन बाँकी|जितेको|जित्यो|जित्नु)|(?:सित्तैमा|फ्री)[^।\n]{0,30}(?:दियो|पर्‍यो|छानिनु)|सित्तैमा[^।\n]{0,30}तपाईं""",
        "Wants money first" to 35 to """\b(?:send|pay|transfer|deposit) (?:only )?(?:rs|npr)\.? ?[0-9,]+[^.\n]{0,40}\b(?:to release|first|to receive|to claim|as security|to stop|registration)|\b(?:small|delivery|registration|processing|darta) (?:charge|fee|shulka|sulka)\b|\b(?:send|pay) (?:the |an )?advance\b|\bsecurity deposit\b|\badvance (?:rs|npr)|\bwill be refunded\b|\bfor the paperwork|\bkagaj banauna\b[^.\n]{0,30}\b(?:lagcha|pathau)|\bclear the (?:tax|duty)|\bpay the (?:penalty|fine)|\bdeposit to begin|\bpaisa halera suru|कागजात बनाउन[^।\n]{0,30}(?:लाग्छ|पठाउनु)|कर रु[^।\n]{0,25}(?:मात्र|पछि)|पैसा हालेर सुरु|\b(?:charge|fee|shulka|sulka|tax|deposit)\b[^.\n]{0,30}\b(?:tirnu|halnu|pathau)|\b(?:yo|[0-9x]{10,13}) ?(?:esewa |khalti )?(?:number |khata )?ma (?:chito )?(?:halnus|pathaunus|pathaide)|\b(?:pathaunus|halnus|tirnus|tire ?pachi|tirepachi)\b[^.\n]{0,12}\b(?:ani|pachi|matra)\b[^.\n]{0,15}\b(?:paunu|firta|aaucha|huncha)|धरौटी|पेश्की|शुल्क[^।\n]{0,30}(?:तिर्नु|पठाउनु|जम्मा|हाल्नु)|(?:यो (?:नम्बर|खाता)|[0-9०-९x]{10})\s?मा[^।\n]{0,12}(?:हाल्नु|पठाउनु|जम्मा)|सुरुमा[^।\n]{0,30}(?:लगानी|बुझाउ|जम्मा)|दर्ता[^।\n]{0,25}(?:पठाउनु|इसेवा गर्नु)""",
        "Too much money" to 35 to """\bdobbar\b|\b(?:get|becomes?|paisa) double\b|\bdouble (?:garne|your|ho)\b|\b(?:dinko|din ko|daily|hapta ko|harek (?:din|beluka))\b[^.\n]{0,20}(?:\b(?:rs|npr)|[0-9,]{4})|(?:\b(?:rs|npr)\.? ?)[0-9,]{3,}[^.\n]{0,12}\b(?:a day|per day|each day|a week|daily|every (?:day|week|evening)|dinko|din ko)|\bpaid every (?:day|evening)[^.\n]{0,8}(?:rs|npr)|\b(?:nafa|profit|returns?)\b[^.\n]{0,20}\b(?:pakka|guarantee[a-z]*|certain)|\bguarantee[a-z]*\b[^.\n]{0,15}\b(?:nafa|visa|ipo|allotment)|\bvisa (?:pakka|guarantee)|\b(?:zero|no) risk\b|\brisk chaina|\bpassive income|\binside quota|\bbhitri (?:quota|share)|\bbhitra ko manche|\bipo pakk?a|\bbecomes? [0-9,]+[^.\n]{0,20}\b(?:week|days?)|\bhapta pichhe|\bwithout interview|\binterview bina|\bghar ?(?:mai )?(?:basera|baithi)|\b100 ?(?:%|percent) (?:sure|pakka)|\bhiring online workers|\bonline kaam|दोब्बर|(?:दिनको|हप्ताको|हप्तैपिच्छे|हरेक (?:दिन|बेलुका))[^।\n]{0,15}(?:रु|[0-9०-९,]{4}|हजार)|नाफा[^।\n]{0,15}(?:पक्का|ग्यारेन्टी)|भित्री (?:कोटा|सेयर)|जोखिम छैन|आईपीओ पक्का|भिसा पक्का|मासिक[^।\n]{0,20}कमाउ""",
        "Threatens you" to 50 to """\b(?:your name|against you|tapai|naam ma)\b[^.\n]{0,30}\bwarrant\b|\bwarrant\b[^.\n]{0,40}\b(?:your name|tapai)|\byou (?:will|can) be arrested|\b(?:son|daughter|chhora|chora|chhori)\b[^.\n]{0,25}\b(?:custody|thana)|\bpakrau parnu|\b(?:private|niji) (?:photo|video)[a-z]*\b[^.\n]{0,40}\b(?:viral|post them|hami sanga|contacts)|\bviral gar(?:chau|idinchu|chu)|\b(?:sim|number)\b[^.\n]{0,30}\b(?:crime|apradh)|\bor go to jail|\bnatire jail|वारेन्ट|पक्राउ पर्नु|(?:थाना|प्रहरी)[^।\n]{0,20}(?:चुपचाप|मुद्दा छ)|जरिवाना नतिरे|भाइरल गर्छ|डिजिटल अरेस्ट|सिम अपराध|लागुऔषध""",
        "Account threat" to 30 to """\b(?:line|sim|number|account|page|id|meter)\b[^.\n]{0,40}\b(?:katcha|katincha|banda (?:huncha|hudai)|rokiyo|delete huncha|lock huncha|(?:be|getting) (?:cut|deleted|blocked)|not registered|darta chaina|limited)\b|(?:सिम|लाइन|नम्बर|खाता|वालेट|पेज|कार्ड|बैंकिङ)[^।\n]{0,40}(?:ब्लक|बन्द हु|काटि|काट्छ|लक हु|मेटिन्छ|रोकियो|रोक्का|सीमित|जोखिम|म्याद सकि)""",
        "Friend needs money" to 30 to """\baccident bhayo|\baccident ma paryo|\bhospital ma (?:chu|admit)|\bid (?:was )?hack|\bnaya (?:esewa )?number (?:ho|bata)|\bpaisa chahiyo|\bbidesh ma phaseko|\bphone nagarnus khali|\bphone broke|\bstuck abroad|\btemporary number|अस्पतालमा छु|नयाँ नम्बर हो|आईडी ह्याक|विदेशमा फसेको|पैसा चाहियो""",
        "Parcel fee" to 25 to """\bparcel\b[^.\n]{0,40}\b(?:rokiy?[a-z]*|atkiy?[a-z]*|dina sakena|stuck)|\bdelivery (?:bhayena|failed)|\baddress (?:incomplete|milena|galat)|\bcustoms is waiting|\bunpaid duty|\bcould not deliver your|\bbhansar\b|पार्सल[^।\n]{0,40}(?:रोकि|अड्कि|दिन सकेन|भेटियो)|ठेगाना (?:मिलेन|गलत)|डेलिभरी भएन""",
        "Easy loan" to 30 to """\b(?:loan|rin)\b[^.\n]{0,40}\b(?:without documents|no (?:documents|paper|guarantee)|approved?|pass bhayo|chahidaina|with only|file)\b|\b(?:kagaj bina|instant|low interest|kam byaj|youth|yuwa|bad credit)\b[^.\n]{0,40}\b(?:loan|rin)\b|\b5 minute ma[^.\n]{0,15}\brin\b|\bjasto sukai[^.\n]{0,12}rin|(?:कागज बिना|कम ब्याज|युवा|जोसुकै)[^।\n]{0,30}ऋण|ऋण[^।\n]{0,40}(?:पास भयो|धितो चाहिँदैन|फाइल तयार)|मिनेटमा[^।\n]{0,15}ऋण""",
        "Refund trick" to 25 to """\b(?:sent|code|paid)\b[^.\n]{0,40}\bby mistake|\bmistakenly sent|\bgalti le\b[^.\n]{0,40}\b(?:pathay|code|gayo)|\brefund\b[^.\n]{0,25}\b(?:is ready|tayar cha)|\bharayeko paisa|\blost money|\bgalat payment|\bwrong (?:payment|transfer)|\barmy (?:officer|ma chu)|\bmerchant prize|\bqr (?:was changed|feriyo|has a new name)|QR फेरि|गल्तीले[^।\n]{0,40}(?:पठाए|कोड)|गलत भुक्तानी|हराएको पैसा|फिर्ता[^।\n]{0,15}तयार छ|सेनामा छु|मर्चेन्ट पुरस्कार""",
        "Claims to be support" to 15 to """\b(?:head office|support|technical team|bank officer|office)(?: here| bata\b)|\bcalling from\b|\bbata bol[a-z]*|\bbank ko officer|\bhas a virus|\bvirus cha\b|(?:कार्यालय|सपोर्ट|टोली|बैंक)बाट ?(?:बोल|,)|बाट बोल|भाइरस छ""",
        "Moves the chat" to 20 to """\b(?:telegram|whats ?app|viber)\b[^.\n]{0,30}\b(?:manager|agent|officer|channel|task|hr)\b|\b(?:manager|agent|officer|hr)\b[^.\n]{0,12}\b(?:on |ma )?(?:telegram|whats ?app|viber)\b|(?:टेलिग्राम|वाट्सएप|भाइबर)[^।\n]{0,30}(?:म्यानेजर|एजेन्ट|अफिसर|च्यानल|काम)""",
    ).map { (what, pattern) ->
        val (title, points) = what
        val known = RULES.find { it.title.en == title }
        Rule(points, known?.title ?: NEW.getValue(title).first, known?.detail ?: NEW.getValue(title).second, title != "Threatens you" && title != "Account threat", rx(pattern), rx(NO_NEWS))
    }

    private val ADVICE = mapOf(
        Verdict.DANGER to listOf(
            T("Do not tap, reply or pay.", "नथिच्नुहोस्, जवाफ नदिनुहोस्, पैसा नतिर्नुहोस्।"),
            T("Block. Keep a screenshot.", "ब्लक गर्नुहोस्। स्क्रिनसट राख्नुहोस्।"),
            T("Paid already? Call your bank.", "तिरिसक्नुभयो? बैंकलाई फोन गर्नुहोस्।"),
        ),
        Verdict.CAREFUL to listOf(
            T("Do not use this link.", "यो लिंक नखोल्नुहोस्।"),
            T("Open the official app yourself.", "आधिकारिक एप आफैं खोल्नुहोस्।"),
            T("Hurry means scam.", "हतार गराए ठगी हो।"),
        ),
        Verdict.CLEAR to listOf(
            T("Not a guarantee.", "ग्यारेन्टी होइन।"),
            T("Never share OTP or PIN.", "OTP वा PIN कसैलाई नदिनुहोस्।"),
        ),
    )

    private val HEADLINES = mapOf(
        Verdict.DANGER to T("Looks like scam", "ठगी जस्तो छ"),
        Verdict.CAREFUL to T("Be careful", "होसियार"),
        Verdict.CLEAR to T("No warning signs found", "कुनै खतराको संकेत भेटिएन"),
    )

    private val ALL by lazy { RULES + MORE }

    // Checks a link, a phone number or a whole message. [reported] says how many people
    // reported each [Subject.code]. Without [model] only the rules speak, to compare the two.
    fun scan(input: String?, blocked: Set<String> = emptySet(), reported: Map<String, Int> = emptyMap(), model: Boolean = true): Outcome {
        val outcome = rules(input, blocked, model)
        val people = outcome.subjects.maxOfOrNull { reported[it.code] ?: 0 } ?: 0
        if (people == 0) return outcome
        // Reports alone make something suspicious. It takes the rules as well to call it a scam, because reports can be false.
        val score = minOf(100, outcome.score + Engine.SUSPICIOUS)
        val verdict = verdict(score)
        val reason = Reason(
            Engine.SUSPICIOUS, if (people == 1) T("1 person reported this", "१ जनाले यो रिपोर्ट गरेका छन्") else T("$people people reported this", "${people.ne} जनाले यो रिपोर्ट गरेका छन्"),
            T("Other people using Kavach say it is a scam. Nobody has checked their reports.", "कवच चलाउने अरूले यो ठगी हो भनेका छन्। उनीहरूको रिपोर्ट कसैले जाँचेको छैन।"),
        )
        return outcome.copy(
            score = score, verdict = verdict, reasons = listOf(reason) + outcome.reasons, official = null,
            headline = if (outcome.blocked) outcome.headline else if (outcome.kind == Kind.NUMBER) T("People reported this number", "यो नम्बर रिपोर्ट गरिएको छ") else HEADLINES.getValue(verdict),
            advice = if (outcome.kind != Kind.NUMBER) ADVICE.getValue(verdict)
            else if (outcome.verdict == Verdict.CLEAR) listOf(T("Do not call back.", "फर्काएर फोन नगर्नुहोस्।")) + outcome.advice.drop(1) else outcome.advice,
        )
    }

    private fun rules(input: String?, blocked: Set<String>, model: Boolean): Outcome {
        val text = rejoin(Normalizer.normalize(input.orEmpty().take(MAX_LENGTH), Normalizer.Form.NFKC)
            .filterNot { it in '\u200b'..'\u200f' || it == '\u2060' || it == '\ufeff' }).trim()
        PhoneNumber.parse(text)?.let { return number(it, it.key in blocked) }
        // A picture of a payment QR gives the code on the first line and the printed words below it.
        Engine.payment(text.lineSequence().first())?.let { return payment(it) }

        val links = LINK.findAll(text).mapNotNull { link(it.value) }.distinctBy { "${it.host} ${it.signs.size} ${it.subject}" }.toList()
        val prose = LINK.replace(text, " ")

        val found = LinkedHashMap<String, Reason>()
        fun note(reason: Reason) {
            if ((found[reason.title.en]?.points ?: 0) < reason.points) found[reason.title.en] = reason
        }
        links.forEach { it.signs.forEach(::note) }
        // One sentence at a time, so a warning in one cannot excuse a request in the next.
        val sentences = prose.split('.', '!', '?', '।', '\n').filter { it.isNotBlank() }
        ALL.forEach { rule -> if (sentences.any(rule::matches)) note(Reason(rule.points, rule.title, rule.detail)) }

        val kind = if (links.size == 1 && prose.isBlank()) Kind.LINK else Kind.MESSAGE
        val engine = (if (kind == Kind.LINK) Engine.link(text) else null) ?: Engine.message(text)
        // The trained model adds at most one sign, and only to the words of a message. It can never take a warning away.
        if (model && kind == Kind.MESSAGE) TinyScam.sign(text, found.isNotEmpty() || engine.score > 0, links.isNotEmpty() && links.all { isGenuine(it.host) })?.let(::note)
        val score = maxOf(scaled(found.values.sumOf { it.points }), engine.score)
        engine.signs.mapNotNull(Engine::explain).forEach { (reason, covered) ->
            if (covered == null || found.keys.none { it.startsWith(covered) }) note(reason)
        }
        val reasons = found.values.sortedByDescending { it.points }
        val verdict = verdict(score)
        return Outcome(
            kind = kind,
            score = score,
            verdict = verdict,
            headline = HEADLINES.getValue(verdict),
            reasons = reasons,
            advice = ADVICE.getValue(verdict),
            official = links.firstOrNull()?.official?.name.takeIf { links.all { l -> l.official != null } },
            subjects = links.mapNotNull { it.subject }.distinct().take(5),
        )
    }

    /**
     * Adds what is worrying about the sender. A stranger alone is no scam, so this only counts when the words are already
     * suspicious or lead to a site Kavach does not know.
     */
    fun weigh(outcome: Outcome, text: String, signs: List<Reason>): Outcome {
        if (signs.isEmpty() || outcome.kind == Kind.PAYMENT || outcome.kind == Kind.NUMBER) return outcome
        val bait = outcome.score >= Engine.SUSPICIOUS || LINK.findAll(text).any { found -> link(found.value)?.let { it.official == null } == true }
        if (!bait) return outcome
        val score = minOf(100, outcome.score + signs.sumOf { it.points })
        val verdict = verdict(score)
        return outcome.copy(score = score, verdict = verdict, headline = HEADLINES.getValue(verdict), advice = ADVICE.getValue(verdict), reasons = (outcome.reasons + signs).sortedByDescending { it.points })
    }

    // How many different things are wrong. A stranger with a link to somewhere unknown is two.
    fun signals(outcome: Outcome, text: String): Int {
        val alone = outcome.reasons.size == 1 && outcome.reasons[0].title.en == UNKNOWN_SENDER
        return outcome.reasons.size + if (alone && hosts(text).any { !isGenuine(it) }) 1 else 0
    }

    // The site a warning is about: the worst one in the text that is not genuine.
    fun worstSite(text: String): String? = LINK.findAll(text).mapNotNull { link(it.value) }.filter { !isGenuine(it.host) && it.signs.isNotEmpty() }.maxByOrNull { link -> link.signs.sumOf { it.points } }?.host

    const val UNKNOWN_SENDER = "You do not know this sender"

    // The words that made the rules react, as they stand in the text, so they can be shown to
    // the person.
    fun marks(text: String): List<String> = buildList {
        LINK.findAll(text).forEach { if (link(it.value)?.signs?.isNotEmpty() == true) add(it.value) }
        val sentences = LINK.replace(text, " ").split('.', '!', '?', '।', '\n').filter { it.isNotBlank() }
        ALL.forEach { rule -> sentences.firstOrNull(rule::matches)?.let { sentence -> rule.patterns.first().find(sentence)?.let { add(it.value.trim()) } } }
    }.distinct().take(6)

    // What to say about a secret code. The digits were blanked out by [forHistory] before. Null
    // when [text] has none.
    fun codeCaution(text: String): Outcome? = if ("****" !in text || !CODE_WORD.containsMatchIn(text)) null else Outcome(
        kind = Kind.MESSAGE, verdict = Verdict.CAREFUL, score = Engine.SUSPICIOUS,
        headline = T("Secret code", "गोप्य कोड"),
        reasons = listOf(Reason(Engine.SUSPICIOUS, T("Never share it", "कसैलाई नदिनुहोस्"), T("The code opens your account. Kavach has blanked out its digits.", "यो कोडले तपाईंको खाता खोल्छ। कवचले यसका अङ्क लुकाएको छ।"))),
        advice = listOf(
            T("Tell nobody.", "कसैलाई नभन्नुहोस्।"),
            T("Not yours? Ignore it.", "तपाईंले मागेको होइन? बेवास्ता गर्नुहोस्।"),
        ),
    )

    private fun verdict(score: Int) = if (score >= Engine.SCAM) Verdict.DANGER else if (score >= Engine.SUSPICIOUS) Verdict.CAREFUL else Verdict.CLEAR

    private fun payment(payment: Engine.Payment): Outcome {
        val rated = Engine.rate(payment)
        val verdict = verdict(rated.score)
        return Outcome(
            kind = Kind.PAYMENT, verdict = verdict, score = rated.score, payment = payment,
            headline = if (verdict == Verdict.CLEAR) T("Check the name", "नाम हेर्नुहोस्") else T("Stop before you pay", "तिर्नुअघि रोकिनुहोस्"),
            reasons = rated.signs.mapNotNull { Engine.explain(it)?.first },
            advice = listOf(
                T("Is this the right shop?", "पसल यही हो?"),
                T("Look for a sticker on top.", "माथि स्टिकर छ कि हेर्नुहोस्।"),
                T("Receiving money needs no PIN.", "पैसा पाउन PIN चाहिँदैन।"),
            ),
        )
    }

    private fun number(number: PhoneNumber, blocked: Boolean): Outcome {
        val known = Directory.find(number)?.name
        val subjects = listOfNotNull(Subject.number(number))
        val codes = T("OTP asked? Hang up.", "OTP मागे फोन काट्नुहोस्।")
        return when {
            known != null -> Outcome(Kind.NUMBER, Verdict.CLEAR, T("This is ${known.en}", "यो ${known.ne} को नम्बर हो"), emptyList(), listOf(T("Numbers can be faked. Dial it yourself.", "नम्बर नक्कली हुन सक्छ। आफैं डायल गर्नुहोस्।")), known.en, number)
            blocked -> Outcome(Kind.NUMBER, Verdict.DANGER, T("You blocked this number", "तपाईंले यो नम्बर ब्लक गर्नुभएको छ"), emptyList(), listOf(T("Do not call back.", "फर्काएर फोन नगर्नुहोस्।"), codes), number = number, score = 100, blocked = true, subjects = subjects)
            number.type == PhoneNumber.Type.FOREIGN -> Outcome(
                Kind.NUMBER, Verdict.CAREFUL, T("Foreign number", "विदेशी नम्बर"),
                listOf(Reason(20, T("Outside Nepal", "नेपालबाहिर"), T("Some missed calls from abroad are bait: calling back costs a lot.", "विदेशबाट आउने केही मिस्ड कल पासो हुन्: फर्काएर गर्दा धेरै पैसा काटिन्छ।"))),
                listOf(T("Do not call back.", "फर्काएर फोन नगर्नुहोस्।"), codes), number = number, score = Engine.SUSPICIOUS, subjects = subjects,
            )
            else -> Outcome(
                Kind.NUMBER, Verdict.CLEAR, T("Unknown number", "अपरिचित नम्बर"), emptyList(),
                listOf(T("A number proves nothing.", "नम्बरले केही प्रमाणित गर्दैन।"), codes, T("Felt wrong? Block it.", "शंका लागे ब्लक गर्नुहोस्।")), number = number, subjects = subjects,
            )
        }
    }
}
