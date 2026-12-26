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
    /** The organisation whose real address every link in the text goes to. */
    val official: String? = null,
    val number: PhoneNumber? = null,
    /** The risk from 0 to 100. */
    val score: Int = 0,
    val payment: Engine.Payment? = null,
    val blocked: Boolean = false,
    /** What a person could report from this text. */
    val subjects: List<Subject> = emptyList(),
)

/**
 * The scam checker. It asks two sets of plain rules, the ones below and the team's [Engine], and believes the more
 * worried one. No network and no AI, so it works offline and every verdict can be explained. What other people reported
 * comes in from the phone's own copy of the shared list.
 * It looks for warning signs. Finding none is not proof that something is safe, and the wording always says so.
 */
object Scanner {
    const val MAX_LENGTH = 4000
    private const val DANGER_AT = 50
    private const val CAREFUL_AT = 20

    /** Puts the points of the rules below on the engine's scale from 0 to 100. */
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

    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    /** The part of a hostname somebody had to register: login.esewa.com.np gives esewa.com.np. */
    fun registrable(host: String): String {
        val parts = host.split('.')
        val deep = parts.size > 2 && parts.last().length == 2 && parts[parts.size - 2] in SECOND_LEVEL
        return parts.takeLast(if (deep) 3 else 2).joinToString(".")
    }

    /** Undoes the usual letter swaps: 0 for o, 1 for l, rn for m. */
    private fun unmask(text: String) = text.replace('0', 'o').replace('1', 'l').replace('3', 'e').replace('5', 's')
        .replace('4', 'a').replace("rn", "m").replace("vv", "w")

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) {
                next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            row = next
        }
        return row[b.length]
    }

    private fun officialOwner(host: String) = ORGANISATIONS.find { org -> org.domains.any { host == it || host.endsWith(".$it") } }

    fun isOfficial(host: String) = officialOwner(host) != null

    /** Finds the organisation a hostname is dressed up as. */
    private fun impersonated(host: String): Organisation? {
        val words = host.split('.', '-').filter { it.isNotEmpty() }
        val joined = host.replace(".", "").replace("-", "")
        val unmasked = unmask(joined)
        return ORGANISATIONS.find { org ->
            org.words.any { word ->
                word in joined || word in unmasked ||
                    (word.length >= 5 && words.any { it[0] == word[0] && it.length - word.length in -1..1 && distance(it, word) == 1 })
            }
        }
    }

    class Link(val host: String, val official: Organisation?, val signs: List<Reason>, val subject: Subject?)

    /** Checks one link, or returns null when it is not a web address. */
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

        if (decoy) add(50, T("The address hides where it goes", "ठेगानाले साँचो गन्तव्य लुकाएको छ"), T("Everything before the @ is a decoy. This link really opens $host.", "@ अघिको भाग झुक्याउन राखिएको हो। यो लिंकले साँच्चै $host खोल्छ।"))
        if (Regex("""\.(apk|exe|scr|msi|bat|dmg|jar)(?:$|[?#])""").containsMatchIn(path)) {
            add(50, T("It downloads an app file", "यसले एप फाइल डाउनलोड गर्छ"), T("Apps sent as a link can read your SMS codes. Install only from the Play Store.", "लिंकबाट पठाइएका एपले तपाईंको SMS कोड पढ्न सक्छन्। Play Store बाट मात्र राख्नुहोस्।"))
        }
        if (official == null) {
            impersonated(host)?.let { org ->
                add(60, T("Pretends to be ${org.name}", "${org.name} को नक्कल गरेको छ"), T("The real address is ${org.domains[0]}. This link opens ${registrable(host)}.", "साँचो ठेगाना ${org.domains[0]} हो। यो लिंकले ${registrable(host)} खोल्छ।"))
            }
            if (Regex("""[0-9]{1,3}(\.[0-9]{1,3}){3}""").matches(host)) {
                add(40, T("Uses a number instead of a name", "नामको सट्टा नम्बर प्रयोग गरेको छ"), T("Real companies use a named address, not a bare server number.", "साँचो कम्पनीले नाम भएको ठेगाना प्रयोग गर्छ, नम्बर मात्र होइन।"))
            }
            if (host.split('.').any { part -> part.startsWith("xn--") || part.any { it.code > 127 } }) {
                add(40, T("Uses look-alike letters", "उस्तै देखिने अक्षर प्रयोग गरेको छ"), T("Some letters in this address come from another alphabet and only look familiar.", "यो ठेगानाका केही अक्षर अर्कै लिपिका हुन्, हेर्दा मात्र उस्तै देखिन्छन्।"))
            }
            if (host in SHORTENERS) add(20, T("Hides the real address", "साँचो ठेगाना लुकाएको छ"), T("A short link does not show where it goes until you open it.", "छोटो लिंकले नखोलेसम्म कहाँ पुर्‍याउँछ भनेर देखाउँदैन।"))
            val ending = host.substringAfterLast('.')
            if (ending in RISKY_ENDINGS) add(20, T("Ends in .$ending", "अन्त्यमा .$ending छ"), T("Cheap endings like this are common in throwaway scam sites.", "यस्ता सस्ता ठेगाना ठगी वेबसाइटमा धेरै भेटिन्छन्।"))
            if (FREE_HOSTS.any { host.endsWith(".$it") }) add(15, T("Sits on a free website builder", "सित्तैंको वेबसाइट सेवामा बनेको छ"), T("Banks, wallets and government offices run on their own address.", "बैंक, वालेट र सरकारी कार्यालयको आफ्नै ठेगाना हुन्छ।"))
            if (Regex("(log-?in|sign-?in|verif|kyc|update|secure|account|unlock|reward|gift|bonus|claim|prize|lucky)").containsMatchIn(host + path)) {
                add(15, T("Asks you to log in, verify or claim", "लगइन, प्रमाणित वा दाबी गर्न भन्छ"), T("Open the official app yourself instead of using this link.", "यो लिंक होइन, आधिकारिक एप आफैं खोल्नुहोस्।"))
            }
            if (host.split('.').size > 4) add(10, T("Has an unusually long address", "ठेगाना अस्वाभाविक रूपमा लामो छ"), T("Only the last part counts. Here that is ${registrable(host)}.", "अन्तिम भाग मात्र महत्त्वपूर्ण हुन्छ। यहाँ त्यो ${registrable(host)} हो।"))
        }
        if (scheme.equals("http://", ignoreCase = true)) add(10, T("Is not encrypted", "सुरक्षित जडान छैन"), T("Anyone on the same Wi-Fi could read what you type there.", "त्यही वाइफाइमा भएका अरूले तपाईंले टाइप गरेको पढ्न सक्छन्।"))
        return Link(host, official, signs, Subject.link(host, rest.drop(end)))
    }

    /* "Never share your OTP" must not count as asking for it. The negation has to sit right on the verb,
       so "do not ignore this, share your OTP" still counts. */
    private val WARNING_OFF = rx("""\b(?:never|do not|don'?t|not to|avoid)\s+(?:[a-z]+\s+)?(?:send|shar|giv|tell|provid|forward|reply|enter|submit|install|download)[a-z]*|\b(?:nadinu|nabhannu|napathau)[a-z]*|नदिनु|नभन्नु|नपठाउनु""")
    fun isWarning(sentence: String) = WARNING_OFF.containsMatchIn(sentence)

    private val CODE_WORD = rx("""(?<![A-Za-z])(?:otp|code|pin|password)(?![A-Za-z])|ओटीपी|कोड|पासवर्ड""")
    private val STRONG_WORD = rx("""(?<![A-Za-z])(?:otp|verification|security code|login code)(?![A-Za-z])|ओटीपी""")
    /** Codes that are not secret: shops, streets and countries. A postal code in Nepal has five digits. */
    private val OTHER_CODE = rx("""(?<![A-Za-z])(?:(?:promo|coupon|discount|voucher|offer|postal|post|zip|area|country|bar|qr|swift|product) ?code|pin ?code(?=[^0-9०-९]{0,20}[0-9०-९]{5}(?![0-9०-९])))(?![A-Za-z])""")
    private val CODE_DIGITS = Regex("(?<![0-9०-९A-Za-z])(?<![0-9०-९][- ])(?:[0-9०-९]{4,8}|[0-9०-९]{3}[- ][0-9०-९]{3})(?![0-9०-९A-Za-z]|[- ][0-9०-९])")
    private val MONEY_BEFORE = rx("""(?:rs|npr|रु)\.? ?$""")

    /** The message brings a secret code, such as "Your OTP is 482913" or "Your WhatsApp code: 123-456". */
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

    /** "Use OTP 482913 to confirm your payment" hands over a code. Only asking to pass one on is a scam. */
    fun bringsCode(sentence: String) = CODE_DIGITS.containsMatchIn(sentence) && !PASS_ON.containsMatchIn(sentence)

    private val SECRET = rx("""\b(?:otp|m-?pin|pin|cvv|passcode|password|verification code|security code|(?:6|six)[- ]?digit(?:s|ko)? code)\b|\bcode\b(?=[a-z ]{0,20}\b(?:pathau|pathai|dinu|bhannu))|ओटीपी|पासवर्ड|पिन नम्बर|कोड""")
    private val PASS_ON = rx("""\b(?:send|share|give|tell|provide|forward|reply|bhannu[a-z]*|dinu[a-z]*|pathau[a-z]*|pathaidinu[a-z]*|pathaideu[a-z]*)\b|पठाउ|पठाइदे|दिनुहोस|दिनुस|भन्नुहोस|भन्नुस""")
    private val TYPE_IN = rx("""\b(?:enter|confirm|submit)\b""")

    private class Rule(val points: Int, val title: T, val detail: T, val excusable: Boolean = false, vararg val patterns: Regex) {
        fun matches(sentence: String) = patterns.all { it.containsMatchIn(sentence) } && !(excusable && WARNING_OFF.containsMatchIn(sentence)) && (this !== ASKS_FOR_CODE || asksForCode(sentence))
    }

    private val ASKS_FOR_CODE = Rule(60, T("Asks for a secret code", "गोप्य कोड मागेको छ"), T("No bank, wallet or police officer needs your OTP, PIN or password. Whoever has it can empty your account.", "कुनै पनि बैंक, वालेट वा प्रहरीलाई तपाईंको OTP, PIN वा पासवर्ड चाहिँदैन। जसले पाउँछ, उसले खाता खाली गर्न सक्छ।"), true, SECRET)

    private val RULES = listOf(
        ASKS_FOR_CODE,
        Rule(50, T("Says you must scan or enter a PIN to get money", "पैसा पाउन स्क्यान गर्न वा PIN हाल्न भन्छ"), T("Receiving money never needs your PIN. Scanning and entering it sends money out.", "पैसा पाउन PIN कहिल्यै चाहिँदैन। स्क्यान गरेर PIN हाल्दा पैसा जान्छ।"), true, rx("""\b(?:scan|enter|type)\b|स्क्यान|हाल्नु"""), rx("""\b(?:m-?pin|pin)\b|पिन|\bqr\b"""), rx("""\b(?:receive|get|claim|refund|cashback)\b|पाउन|प्राप्त गर्न""")),
        Rule(50, T("Wants control of your device", "तपाईंको फोन नियन्त्रण गर्न खोज्छ"), T("Screen-sharing apps let a stranger use your phone and read your codes.", "स्क्रिन सेयर गर्ने एपले अपरिचितलाई तपाईंको फोन चलाउन र कोड पढ्न दिन्छ।"), true, rx("""\b(any ?desk|team ?viewer|quick ?support|rust ?desk|screen ?shar[a-z]*|remote (?:access|control))\b""")),
        Rule(50, T("Threatens you", "तपाईंलाई धम्की दिएको छ"), T("Police do not settle cases over the phone or for a transfer. Threats are there to stop you thinking.", "प्रहरीले फोनबाट वा पैसा लिएर मुद्दा मिलाउँदैन। सोच्न नदिन धम्की दिइन्छ।"), false, rx("""\b(arrest(?:ed)? (?:warrant|you)|digital arrest|warrant (?:against|in) you[a-z]*|leak (?:your|the) (?:photo|video|pic)[a-z]*|(?:your|ur) (?:private|nude) (?:photo|video|pic)[a-z]*|legal action against you)\b|पक्राउ पुर्जी|भाइरल (?:गरिदिन्छु|गर्दिन्छु|बनाइदिन्छु)""")),
        Rule(35, T("Says you won something", "तपाईंले जित्नुभयो भन्छ"), T("You cannot win a draw you never entered. The next step is always a fee.", "भागै नलिएको चिट्ठा जितिँदैन। त्यसपछि सधैं शुल्क मागिन्छ।"), false, rx("""\b(you(?:'ve| have)? won|you are (?:the |a |our )?(?:lucky )?winner|lucky (?:draw|winner)|lottery|jackpot|prize money|puraskar|chitthaa? paryo|jitnu ?bha[a-z]*)\b|उपहार जित्नु|जित्नुभ|पुरस्कार|चिट्ठा""")),
        Rule(35, T("Wants money first", "पहिले पैसा माग्छ"), T("Paying a fee to receive money, a parcel or a job is the oldest trick there is.", "पैसा, पार्सल वा जागिर पाउन शुल्क तिराउनु सबैभन्दा पुरानो चाल हो।"), false, rx("""\b((?:processing|registration|clearance|customs|delivery|release|activation|service|advance|security|visa|address update)[- ](?:fee|charge|deposit|payment)s?|pay (?:a |the )?(?:small )?(?:fee|tax|charge)|advance (?:pathau[a-z]*|tir[a-z]*))\b|दस्तुर|अग्रिम भुक्तानी""")),
        Rule(35, T("Promises money that is too good", "पत्याउनै नसकिने कमाइको वाचा गर्छ"), T("Guaranteed profit does not exist. Real employers do not hire strangers by text.", "ग्यारेन्टी नाफा भन्ने हुँदैन। साँचो रोजगारदाताले अपरिचितलाई सन्देशबाट काम दिँदैन।"), false, rx("""\b(guaranteed (?:profit|return|income|[a-z]+ visa|visa)s?|double your (?:money|investment)|(?:daily|weekly) (?:profit|income|earning)s?|earn (?:rs\.?|npr|\$|up ?to)? ?[0-9,]+|work from home|part[- ]?time job|like (?:and subscribe|youtube videos?)|no (?:experience|investment) (?:needed|required)|crypto (?:trading|investment)|ghar(?:mai|ma) basera)\b|घरमै बसेर|दैनिक कमाइ|भिसा ग्यारेन्टी|ग्यारेन्टी (?:भिसा|नाफा|कमाइ)|पैसा दोब्बर""")),
        Rule(30, T("Says your account is in trouble", "तपाईंको खातामा समस्या छ भन्छ"), T("Fake KYC and blocked-account messages are among the scams the Cyber Bureau keeps making arrests for.", "नक्कली KYC र खाता बन्दका सन्देश साइबर ब्युरोले पक्राउ गरिरहेका ठगीमध्ये पर्छन्।"), false, rx("""\b(kyc|(?:account|wallet|card|sim|number|khata)[a-z0-9_ ]{0,30}(?:block|suspend|expire|deactivat|limit|clos|lock|band)[a-z]*|(?:block|suspend|deactivat|lock)[a-z]*[a-z0-9_ ]{0,20}(?:account|wallet|card|sim))\b|खाता (?:बन्द|ब्लक|रोक्का)|केवाईसी""")),
        Rule(30, T("Claims a relative or friend needs money", "आफन्त वा साथीलाई पैसा चाहियो भन्छ"), T("Call them on the number you already have before you send anything.", "केही पठाउनुअघि आफूसँग भएको पुरानै नम्बरमा फोन गर्नुहोस्।"), false, rx("""\b((?:this is )?my new number|(?:i(?:'m| am)|he is|she is) (?:in|at) (?:the )?hospital|had an accident|send (?:me )?(?:some )?money|need money urgently|paisa (?:pathau[a-z]*|halidinu[a-z]*|chahiyo))\b|पैसा पठाउ|दुर्घटना""")),
        Rule(25, T("Mentions a parcel you must pay for", "तिर्नुपर्ने पार्सलको कुरा गर्छ"), T("Check with the courier using the number on its own website.", "कुरियरको आफ्नै वेबसाइटमा भएको नम्बरबाट बुझ्नुहोस्।"), false, rx("""\b((?:parcel|package|shipment|courier)[a-z0-9_ ,.']{0,40}(?:held|hold|stuck|pending|customs|undeliver[a-z]*|fail[a-z]*)|customs (?:office|department))\b|भन्सार""")),
        Rule(15, T("Rushes you", "हतार गराउँछ"), T("Hurry is a tool. A real organisation gives you time to check.", "हतार गराउनु एउटा चाल हो। साँचो संस्थाले जाँच्ने समय दिन्छ।"), false, rx("""\b(urgent(?:ly)?|immediately|right now|act now|within [0-9]+ ?(?:hour|hr|minute|min)s?|last chance|final (?:notice|warning)|today only|expires? (?:today|soon)|turunta?i?|ahile ?nai|chhito)\b|तुरुन्त|छिटो|आजै""")),
        Rule(10, T("Moves the chat somewhere else", "कुराकानी अन्तै सार्छ"), T("Scammers prefer WhatsApp and Telegram because they are harder to trace.", "पत्ता लगाउन गाह्रो हुने भएकाले ठगहरू WhatsApp र Telegram रुचाउँछन्।"), false, rx("""\b((?:contact|message|text|add|join|chat|reply)[a-z0-9_ ]{0,25}(?:whats ?app|telegram|viber)|t\.me/|wa\.me/)""")),
    )

    private val ADVICE = mapOf(
        Verdict.DANGER to listOf(
            T("Do not tap, reply or pay.", "नथिच्नुहोस्, जवाफ नदिनुहोस्, पैसा नतिर्नुहोस्।"),
            T("Block the sender and keep a screenshot.", "पठाउनेलाई ब्लक गर्नुहोस् र स्क्रिनसट राख्नुहोस्।"),
            T("Already shared a code or sent money? Call your bank or wallet now.", "कोड वा पैसा पठाइसक्नुभयो? अहिल्यै बैंक वा वालेटमा फोन गर्नुहोस्।"),
        ),
        Verdict.CAREFUL to listOf(
            T("Do not use the link or number in the message.", "सन्देशमा भएको लिंक वा नम्बर प्रयोग नगर्नुहोस्।"),
            T("Open the official app yourself, or call a number you already trust.", "आधिकारिक एप आफैं खोल्नुहोस् वा भरोसाको नम्बरमा फोन गर्नुहोस्।"),
            T("If it pushes you to hurry, that is your answer.", "हतार गराउँछ भने ठगी नै हो भन्ने बुझ्नुहोस्।"),
        ),
        Verdict.CLEAR to listOf(
            T("This is not a guarantee. A new trick can look clean.", "यो ग्यारेन्टी होइन। नयाँ चाल सफा देखिन सक्छ।"),
            T("Still keep every OTP, PIN and password to yourself.", "OTP, PIN र पासवर्ड कसैलाई नदिनुहोस्।"),
        ),
    )

    private val HEADLINES = mapOf(
        Verdict.DANGER to T("This looks like a scam", "यो ठगी जस्तो देखिन्छ"),
        Verdict.CAREFUL to T("Be careful with this one", "यसमा होसियार हुनुहोस्"),
        Verdict.CLEAR to T("No warning signs found", "कुनै खतराको संकेत भेटिएन"),
    )

    /** Checks a link, a phone number or a whole message. [reported] says how many people reported each [Subject.code]. */
    fun scan(input: String?, blocked: Set<String> = emptySet(), reported: Map<String, Int> = emptyMap()): Outcome {
        val outcome = rules(input, blocked)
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
            else if (outcome.verdict == Verdict.CLEAR) listOf(T("Do not call back unless you know who it is.", "नचिनेसम्म फर्काएर फोन नगर्नुहोस्।")) + outcome.advice.drop(1) else outcome.advice,
        )
    }

    private fun rules(input: String?, blocked: Set<String>): Outcome {
        val text = Normalizer.normalize(input.orEmpty().take(MAX_LENGTH), Normalizer.Form.NFKC)
            .filterNot { it in '\u200b'..'\u200f' || it == '\u2060' || it == '\ufeff' }.trim()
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
        RULES.forEach { rule -> if (sentences.any(rule::matches)) note(Reason(rule.points, rule.title, rule.detail)) }

        val kind = if (links.size == 1 && prose.isBlank()) Kind.LINK else Kind.MESSAGE
        val engine = (if (kind == Kind.LINK) Engine.link(text) else null) ?: Engine.message(text)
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

    private fun verdict(score: Int) = if (score >= Engine.SCAM) Verdict.DANGER else if (score >= Engine.SUSPICIOUS) Verdict.CAREFUL else Verdict.CLEAR

    private fun payment(payment: Engine.Payment): Outcome {
        val rated = Engine.rate(payment)
        val verdict = verdict(rated.score)
        return Outcome(
            kind = Kind.PAYMENT, verdict = verdict, score = rated.score, payment = payment,
            headline = if (verdict == Verdict.CLEAR) T("Check who gets the money", "पैसा कसले पाउँछ हेर्नुहोस्") else T("Stop before you pay", "तिर्नुअघि रोकिनुहोस्"),
            reasons = rated.signs.mapNotNull { Engine.explain(it)?.first },
            advice = listOf(
                T("Read the name out loud. Is it the shop you are standing in?", "नाम ठूलो स्वरमा पढ्नुहोस्। तपाईं उभिएको पसल यही हो?"),
                T("A sticker placed over the real QR sends your money to a stranger.", "साँचो QR माथि टाँसिएको स्टिकरले पैसा अपरिचितलाई पठाउँछ।"),
                T("You never scan or enter a PIN to receive money.", "पैसा पाउन स्क्यान गर्नु वा PIN हाल्नु पर्दैन।"),
            ),
        )
    }

    private fun number(number: PhoneNumber, blocked: Boolean): Outcome {
        val known = HELPLINES.find { it.number == number.key }?.name
            ?: T("Cyber Bureau", "साइबर ब्युरो").takeIf { CyberBureau.phones.any { phone -> PhoneNumber.parse(phone)?.key == number.key } }
        val subjects = listOfNotNull(Subject.number(number))
        val codes = T("Hang up if they ask for an OTP, PIN or password.", "OTP, PIN वा पासवर्ड मागे फोन काटिदिनुहोस्।")
        return when {
            known != null -> Outcome(Kind.NUMBER, Verdict.CLEAR, T("This is ${known.en}", "यो ${known.ne} को नम्बर हो"), emptyList(), listOf(T("A caller can fake the number you see. If they call you, hang up and dial it yourself.", "फोन गर्नेले देखिने नम्बर नक्कली बनाउन सक्छ। फोन आए काटेर आफैं डायल गर्नुहोस्।")), known.en, number)
            blocked -> Outcome(Kind.NUMBER, Verdict.DANGER, T("You blocked this number", "तपाईंले यो नम्बर ब्लक गर्नुभएको छ"), emptyList(), listOf(T("Do not call back.", "फर्काएर फोन नगर्नुहोस्।"), codes), number = number, score = 100, blocked = true, subjects = subjects)
            number.type == PhoneNumber.Type.FOREIGN -> Outcome(
                Kind.NUMBER, Verdict.CAREFUL, T("This is a foreign number", "यो विदेशी नम्बर हो"),
                listOf(Reason(20, T("It is from outside Nepal", "यो नेपालबाहिरको हो"), T("Some missed calls from abroad are bait: calling back costs a lot.", "विदेशबाट आउने केही मिस्ड कल पासो हुन्: फर्काएर गर्दा धेरै पैसा काटिन्छ।"))),
                listOf(T("Do not call back unless you know who it is.", "नचिनेसम्म फर्काएर फोन नगर्नुहोस्।"), codes), number = number, score = Engine.SUSPICIOUS, subjects = subjects,
            )
            else -> Outcome(
                Kind.NUMBER, Verdict.CLEAR, T("Nothing known about this number", "यो नम्बरबारे केही थाहा छैन"), emptyList(),
                listOf(T("A number alone cannot prove who is calling.", "नम्बर हेरेर मात्र को हो भन्ने थाहा हुँदैन।"), codes, T("If the call felt wrong, block it below.", "फोन शंकास्पद लागे तल ब्लक गर्नुहोस्।")), number = number, subjects = subjects,
            )
        }
    }
}
