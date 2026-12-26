package com.example.data

class Habit(val id: String, val title: T, val help: T)

/** Things the phone cannot check by itself, so the person ticks them. */
val HABITS = listOf(
    Habit("wallet-lock", T("My wallet and bank apps have their own lock", "मेरो वालेट र बैंक एपमा छुट्टै लक छ"), T("Turn on fingerprint or PIN lock inside each app.", "हरेक एपभित्र फिंगरप्रिन्ट वा PIN लक राख्नुहोस्।")),
    Habit("two-step", T("Two-step login is on for my email and Facebook", "मेरो इमेल र फेसबुकमा दुई चरणको लगइन छ"), T("Your email can reset every other password.", "इमेलबाट अरू सबै पासवर्ड फेर्न सकिन्छ।")),
    Habit("unique", T("My email has its own password", "मेरो इमेलको पासवर्ड अरूभन्दा फरक छ"), T("If one site leaks, thieves try the same password everywhere.", "एउटा साइट चुहिए चोरले त्यही पासवर्ड सबैतिर प्रयास गर्छ।")),
    Habit("wifi", T("I do not open my bank on public Wi-Fi", "म सार्वजनिक वाइफाइमा बैंक खोल्दिनँ"), T("Use mobile data for anything with money.", "पैसाको कामका लागि मोबाइल डाटा प्रयोग गर्नुहोस्।")),
    Habit("family", T("My family knows never to share an OTP", "मेरो परिवारलाई OTP नदिने कुरा थाहा छ"), T("Parents and grandparents get these calls too.", "आमाबुबा र हजुरआमाबुबालाई पनि यस्ता फोन आउँछन्।")),
)

class IncidentType(val id: String, val label: T)

val INCIDENT_TYPES = listOf(
    IncidentType("money", T("Money taken by a scam", "ठगीमा पैसा गयो")),
    IncidentType("account", T("Account hacked or stolen", "खाता ह्याक वा चोरी भयो")),
    IncidentType("fake-profile", T("Fake profile of me", "मेरो नक्कली प्रोफाइल")),
    IncidentType("harassment", T("Harassment or blackmail", "दुर्व्यवहार वा ब्ल्याकमेल")),
    IncidentType("fake-site", T("Fake website or app", "नक्कली वेबसाइट वा एप")),
    IncidentType("other", T("Something else", "अन्य")),
)

/** The complaint as plain text, ready for an email or the Cyber Bureau's form. */
fun Report.complaint(lang: Lang): String {
    val kind = (INCIDENT_TYPES.find { it.id == type } ?: INCIDENT_TYPES.last()).label[lang]
    fun or(value: String, blank: T = T("(fill in)", "(भर्नुहोस्)")) = value.ifBlank { blank[lang] }
    return if (lang == Lang.NE) {
        """
        |श्री साइबर ब्युरो, नेपाल प्रहरी
        |विषय: उजुरी: $kind
        |
        |मेरो नाम: ${or(name)}
        |मेरो फोन: ${or(phone)}
        |
        |घटनाको प्रकार: $kind
        |घटना भएको मिति: ${or(date)}
        |गुमेको रकम: ${if (amount.isBlank()) "छैन" else "रु. $amount"}
        |मविरुद्ध प्रयोग भएको नम्बर, खाता वा लिंक: ${or(contact)}
        |
        |के भयो:
        |$what
        |
        |मसँग भएका प्रमाण:
        |${or(evidence)}
        |
        |माथिको विवरण मेरो जानकारीमा साँचो हो।
        """
    } else {
        """
        |To: Nepal Police Cyber Bureau
        |Subject: Complaint: $kind
        |
        |My name: ${or(name)}
        |My phone number: ${or(phone)}
        |
        |What kind of incident: $kind
        |Date it happened: ${or(date)}
        |Money lost: ${if (amount.isBlank()) "None" else "NPR $amount"}
        |Number, account or link used against me: ${or(contact)}
        |
        |What happened:
        |$what
        |
        |Proof I have kept:
        |${or(evidence)}
        |
        |I confirm that this is true to the best of my knowledge.
        """
    }.trimMargin().trim()
}

class Question(val sender: T, val message: T, val scam: Boolean, val why: T)

/** "Scam or real?" The messages are made up, in the style of ones people in Nepal receive. */
val QUESTIONS = listOf(
    Question(T("Unknown number", "अपरिचित नम्बर"), T("Your eSewa account will be suspended today. Complete KYC: esewa-verify.top", "तपाईंको eSewa खाता आज बन्द हुनेछ। KYC पूरा गर्नुहोस्: esewa-verify.top"), true, T("eSewa's address is esewa.com.np. Anything else with its name in it is a copy.", "eSewa को ठेगाना esewa.com.np हो। नाम मिसाइएका अरू सबै नक्कल हुन्।")),
    Question(T("Your bank", "तपाईंको बैंक"), T("482913 is your OTP. Do not share it with anyone, including bank staff.", "तपाईंको OTP 482913 हो। बैंक कर्मचारीसहित कसैलाई नदिनुहोस्।"), false, T("Normal, if you just asked for it. It tells you to keep the code, not to send it.", "आफैंले मागेको हो भने सामान्य हो। यसले कोड नदिन भन्छ, माग्दैन।")),
    Question(T("Old friend on Facebook", "फेसबुकको पुरानो साथी"), T("Galti le timro number ma 6 digit code gayo, pathaideu na!", "गल्तीले तिम्रो नम्बरमा ६ अङ्कको कोड गयो, पठाइदेऊ न!"), true, T("That code opens your account. Your friend's account is probably already stolen, so call them.", "त्यो कोडले तपाईंको खाता खुल्छ। साथीको खाता चोरी भइसकेको हुन सक्छ, फोन गरेर सोध्नुहोस्।")),
    Question(T("Buyer on Marketplace", "मार्केटप्लेसको ग्राहक"), T("I will pay now. Scan this QR and enter your MPIN to receive Rs 12,000.", "म अहिल्यै तिर्छु। रु. १२,००० पाउन यो QR स्क्यान गरेर MPIN हाल्नुहोस्।"), true, T("You never enter a PIN to receive money. Scan and PIN always means you are paying.", "पैसा पाउन PIN हाल्नु पर्दैन। स्क्यान र PIN भनेको तपाईंले तिर्दै हुनुहुन्छ।")),
    Question(T("Daraz app", "दराज एप"), T("Your order has shipped. Track it in the app.", "तपाईंको सामान पठाइयो। एपमा हेर्नुहोस्।"), false, T("It asks for nothing and has no link. Opening the app yourself is the right way to check.", "यसले केही मागेको छैन, लिंक पनि छैन। आफैं एप खोलेर हेर्नु सही तरिका हो।")),
    Question(T("Facebook ad", "फेसबुक विज्ञापन"), T("Guaranteed Australia visa! Send Rs 45,000 to this personal wallet today.", "अस्ट्रेलिया भिसा ग्यारेन्टी! आजै यो व्यक्तिगत वालेटमा रु. ४५,००० पठाउनुहोस्।"), true, T("Nobody can guarantee a visa, and a real agency does not collect fees in a personal wallet.", "भिसाको ग्यारेन्टी कसैले दिन सक्दैन। साँचो संस्थाले व्यक्तिगत वालेटमा शुल्क उठाउँदैन।")),
    Question(T("Caller in uniform on video", "भिडियोमा वर्दी लगाएको व्यक्ति"), T("There is an arrest warrant against you. Pay now to close the case.", "तपाईंविरुद्ध पक्राउ पुर्जी छ। मुद्दा बन्द गर्न अहिल्यै तिर्नुहोस्।"), true, T("Police do not close cases for a transfer. Hang up and call 100 yourself.", "प्रहरीले पैसा लिएर मुद्दा बन्द गर्दैन। फोन काटेर आफैं १०० मा सोध्नुहोस्।")),
    Question(T("Your sister", "तपाईंकी दिदी"), T("Are you coming home for dinner? Aama made momo.", "बेलुका खाना खान घर आउँछौ? आमाले मम बनाउनुभयो।"), false, T("Just family. Being careful does not mean fearing every message.", "परिवारको सामान्य सन्देश हो। होसियार हुनु भनेको सबैसँग डराउनु होइन।")),
)
