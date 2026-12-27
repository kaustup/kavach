package com.example.data

// What a file really is, decided by its first bytes and never by its name. [runs] files can
// start something.
enum class FileKind(val label: T, val runs: Boolean, vararg val endings: String) {
    APK(T("App file", "एप फाइल"), true, "apk"),
    BUNDLE(T("App bundle", "एप बन्डल"), true, "apks", "xapk", "apkm", "aab"),
    PROGRAM(T("Computer program", "कम्प्युटर प्रोग्राम"), true, "exe", "msi", "scr", "bat", "cmd", "com", "vbs", "ps1", "jar", "dex", "so", "sh", "js"),
    WEB(T("Web page", "वेब पेज"), true, "html", "htm", "svg", "xhtml", "mht"),
    PDF(T("PDF", "PDF"), false, "pdf"),
    PICTURE(T("Picture", "तस्बिर"), false, "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp"),
    MEDIA(T("Sound or video", "आवाज वा भिडियो"), false, "mp4", "mp3", "m4a", "ogg", "opus", "wav", "3gp", "mkv", "webm", "mov", "aac", "flac"),
    OFFICE(T("Document", "कागजात"), false, "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "rtf"),
    ARCHIVE(T("Packed folder", "प्याक गरिएको फोल्डर"), false, "zip", "rar", "7z", "gz", "tar"),
    TEXT(T("Text", "अक्षर"), false, "txt", "csv", "json", "xml", "md", "log", "vcf", "ics"),
    UNKNOWN(T("Unknown type", "थाहा नभएको प्रकार"), false),
    ;

    companion object {
        fun ofEnding(ending: String) = entries.find { ending in it.endings }

        private fun ByteArray.starts(vararg bytes: Int, at: Int = 0) = size >= at + bytes.size && bytes.indices.all { this[at + it] == bytes[it].toByte() }

        // Looks at the first bytes. [names] are the files inside, when it is a ZIP.
        fun ofBytes(head: ByteArray, names: Collection<String>?): FileKind {
            if (head.starts(0x50, 0x4B)) return when {
                names == null -> ARCHIVE
                "AndroidManifest.xml" in names -> APK
                names.any { it.endsWith(".apk", true) && '/' !in it } -> BUNDLE
                "[Content_Types].xml" in names || "mimetype" in names && names.any { it == "content.xml" } -> OFFICE
                names.any { it == "META-INF/MANIFEST.MF" } && names.any { it.endsWith(".class") } -> PROGRAM
                else -> ARCHIVE
            }
            val text = String(head, 0, minOf(head.size, 1024), Charsets.ISO_8859_1)
            val start = text.trimStart('\u00ef', '\u00bb', '\u00bf', ' ', '\n', '\r', '\t').lowercase()
            return when {
                "%PDF-" in text -> PDF
                head.starts(0xFF, 0xD8, 0xFF) || head.starts(0x89, 0x50, 0x4E, 0x47) || text.startsWith("GIF8") || head.starts(0x42, 0x4D) && head.size > 6 && head[6].toInt() == 0 -> PICTURE
                text.startsWith("RIFF") && text.drop(8).startsWith("WEBP") -> PICTURE
                text.drop(4).startsWith("ftyp") -> if (Regex("^(hei|hev|mif|msf|avif)").containsMatchIn(text.drop(8))) PICTURE else MEDIA
                text.startsWith("ID3") || text.startsWith("OggS") || text.startsWith("fLaC") || text.startsWith("RIFF") || head.starts(0x1A, 0x45, 0xDF, 0xA3) || head.size > 1 && head[0] == 0xFF.toByte() && (head[1].toInt() and 0xE0) == 0xE0 -> MEDIA
                text.startsWith("MZ") || head.starts(0x7F, 0x45, 0x4C, 0x46) || text.startsWith("dex\n") || text.startsWith("#!") -> PROGRAM
                text.startsWith("Rar!") || head.starts(0x37, 0x7A, 0xBC, 0xAF) || head.starts(0x1F, 0x8B) -> ARCHIVE
                head.starts(0xD0, 0xCF, 0x11, 0xE0) || text.startsWith("{\\rtf") -> OFFICE
                start.startsWith("<!doctype html") || start.startsWith("<html") || start.startsWith("<script") || "<svg" in start -> WEB
                head.isNotEmpty() && head.take(1024).none { it.toInt() in 0..8 || it.toInt() in 14..31 } -> TEXT
                else -> UNKNOWN
            }
        }
    }
}

// What Android reads out of an app file without installing it. Asking for a permission is not
// the same as having it.
class AppFacts(
    val name: String,
    val label: String,
    val version: String = "",
    val permissions: Set<String> = emptySet(),
    // SHA-256 of the certificate it is signed with, and the name written in that certificate.
    // Anybody can write any name there.
    val signer: String? = null,
    val signedAs: String? = null,
    val controlsScreen: Boolean = false,
    val admin: Boolean = false,
    val readsNotifications: Boolean = false,
    // The same app is on this phone already. True when it is signed by the same maker, false by
    // another one.
    val sameMaker: Boolean? = null,
    // An app on this phone with nearly the same icon, although it is a different app.
    val copiesIconOf: String? = null,
    // The demo files of the team say so in their manifest.
    val demo: Boolean = false,
)

class FileFacts(
    val name: String,
    val size: Long,
    val kind: FileKind,
    val sha256: String = "",
    val app: AppFacts? = null,
    // An app file that Android itself cannot read.
    val broken: Boolean = false,
    // Web addresses found inside. Packed or encrypted parts are not seen.
    val links: List<String> = emptyList(),
    // Files inside a ZIP that can start something.
    val inside: List<String> = emptyList(),
    val locked: Boolean = false,
    // PDF and web pages can start things or ask for a password.
    val active: Boolean = false,
    val asksPassword: Boolean = false,
    // The folder or app it came through, and the website it came from, when the phone says so.
    val source: String = "",
    val site: String? = null,
    // What the words in a picture led to.
    val words: Outcome? = null,
    // Not everything was looked at, because the file is very big.
    val partly: Boolean = false,
)

class FileReport(val facts: FileFacts, val score: Int, val reasons: List<Reason>) {
    val verdict = if (score >= Engine.SCAM) Verdict.DANGER else if (score >= Engine.SUSPICIOUS) Verdict.CAREFUL else Verdict.CLEAR
    val isApp get() = facts.kind == FileKind.APK || facts.kind == FileKind.BUNDLE

    val headline get() = when (verdict) {
        Verdict.DANGER -> T("SCAM FILE", "ठगी फाइल")
        Verdict.CAREFUL -> T("SAVDHAN", "सावधान")
        Verdict.CLEAR -> T("Thik chha", "ठीक छ")
    }

    val advice get() = when (verdict) {
        Verdict.DANGER -> T(if (isApp) "Do not install. Delete it." else "Do not open. Delete it.", if (isApp) "इन्स्टल नगर्नुहोस्। मेट्नुहोस्।" else "नखोल्नुहोस्। मेट्नुहोस्।")
        Verdict.CAREFUL -> if (isApp) T("Use the Play Store.", "Play Store बाट लिनुहोस्।") else T("Expecting it? Then open.", "आफैंले मागेको भए मात्र खोल्नुहोस्।")
        Verdict.CLEAR -> T("No red flags. Not a guarantee.", "खतरा भेटिएन। ग्यारेन्टी होइन।")
    }

    // The same answer in the form the panel of the side tab shows.
    val outcome get() = Outcome(
        kind = Kind.MESSAGE, verdict = verdict, headline = headline, reasons = reasons, score = score,
        advice = listOf(advice), subjects = listOfNotNull(subject),
    )
    val subject get() = facts.sha256.takeIf { it.length == 64 }?.let { Subject("file", it) }
}

// The Kavach file check. It compares a file with written rules on the phone itself and never
// sends it anywhere. This is not an antivirus: it has no list of viruses and does not watch
// what an app does once it runs.
object FileCheck {
    private const val P = "android.permission."
    const val ACCESSIBILITY = "BIND_ACCESSIBILITY_SERVICE"

    // The real app ids, each read from its own Play Store page on 2026-12-26. For organisations
    // that are not listed Kavach can say that an app uses their name, but not that it is false.
    val OFFICIAL_APPS: Map<String, Set<String>> = mapOf(
        "eSewa" to setOf("com.f1soft.esewa"),
        "Khalti" to setOf("com.khalti"),
        "connectIPS" to setOf("com.infodev.nchl_android"),
        "Nabil Bank" to setOf("com.f1soft.nabilmbank"),
        "NIC Asia Bank" to setOf("com.f1soft.nicasiamobilebanking", "nicasia.saathi.app"),
        "Global IME Bank" to setOf("com.swifttechnology.globalsmart"),
        "Kumari Bank" to setOf("com.f1soft.kumarimobilebanking"),
        "Himalayan Bank" to setOf("com.himalayanbank.himbplus"),
        "MeroShare" to setOf("com.meroshare.app"),
        "Nepal Telecom" to setOf("shirantech.android.nepaltelecom"),
        "Ncell" to setOf("com.mventus.ncell.activity"),
        "Nagarik App" to setOf("com.yajtech.nagarikapp"),
        "Daraz" to setOf("com.daraz.android"),
        "WhatsApp" to setOf("com.whatsapp", "com.whatsapp.w4b"),
        "Facebook" to setOf("com.facebook.katana", "com.facebook.lite", "com.facebook.orca"),
        "Instagram" to setOf("com.instagram.android"),
    )
    // These names stand in the program code of very many honest apps.
    private val EVERYWHERE = setOf("Google", "Facebook", "Instagram", "WhatsApp")
    private val MONEY = setOf("eSewa", "Khalti", "connectIPS", "Fonepay", "NepalPay", "MeroShare")

    private fun plain(text: String) = text.lowercase().replace('0', 'o').replace('1', 'l').replace('3', 'e').replace('5', 's').replace('4', 'a').filter { it.isLetterOrDigit() }

    // The organisation whose name an app carries, in its label or its id.
    fun brand(label: String, name: String = ""): Organisation? {
        val said = plain(label)
        val id = plain(name)
        return ORGANISATIONS.find { org -> plain(org.name) in said && org.name.length > 4 || org.words.any { word -> word.length >= 5 && (word in said || word in id && org.name !in EVERYWHERE) } }
    }

    fun ending(name: String) = name.trim().substringAfterLast('.', "").lowercase()

    fun check(facts: FileFacts, reported: Map<String, Int> = emptyMap(), mine: Set<String> = emptySet()): FileReport {
        val found = mutableListOf<Reason>()
        fun add(points: Int, title: T, detail: T) { if (found.none { it.title == title }) found += Reason(points, title, detail) }

        name(facts, ::add)
        val app = facts.app
        // An update signed by the maker of the app that is already here is as trustworthy as that app.
        if (app != null && app.sameMaker != true) app(facts, app, ::add)
        if (facts.broken) add(40, T("Cannot be read", "पढ्न मिलेन"), T("Android cannot read this app file. It is damaged, or it hides what it is.", "Android ले यो एप फाइल पढ्न सकेन। बिग्रेको छ वा आफूलाई लुकाएको छ।"))
        if (facts.kind == FileKind.BUNDLE) add(Engine.SUSPICIOUS, T("Unknown source", "स्रोत थाहा छैन"), T("An app bundle from outside a store. Kavach cannot look inside it fully.", "स्टोरबाहिरको एप बन्डल। कवचले भित्र पूरै हेर्न सक्दैन।"))
        inside(facts, ::add)
        links(facts, reported, ::add)
        facts.words?.takeIf { it.verdict != Verdict.CLEAR }?.let { outcome ->
            add(outcome.score, T("Scam words in it", "भित्र ठगीका शब्द"), outcome.reasons.firstOrNull()?.title ?: outcome.headline)
        }

        val subject = facts.sha256.takeIf { it.length == 64 }?.let { Subject("file", it) }
        val people = subject?.let { reported[it.code] } ?: 0
        if (people > 0) add(Engine.SCAM, if (people == 1) T("1 person reported it", "१ जनाले रिपोर्ट गरे") else T("$people people reported it", "${people.ne} जनाले रिपोर्ट गरे"), T("Other people using Kavach say this exact file is a scam. Nobody has checked their reports.", "कवच चलाउने अरूले ठ्याक्कै यही फाइल ठगी हो भनेका छन्। उनीहरूको रिपोर्ट कसैले जाँचेको छैन।"))
        if (subject != null && subject.code in mine) add(Engine.SCAM, T("You reported it", "तपाईंले रिपोर्ट गर्नुभयो"), T("You marked this exact file as a scam on this phone.", "तपाईंले यही फोनमा ठ्याक्कै यो फाइललाई ठगी भन्नुभएको थियो।"))

        val reasons = found.sortedByDescending { it.points }
        return FileReport(facts, minOf(100, reasons.sumOf { it.points }), reasons)
    }

    private fun name(facts: FileFacts, add: (Int, T, T) -> Unit) {
        val name = facts.name
        if (name.any { it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }) add(60, T("Name is reversed", "नाम उल्टाइएको"), T("The name holds a hidden sign that turns letters around, so its real ending cannot be seen.", "नाममा अक्षर उल्टाउने लुकेको चिन्ह छ, त्यसैले साँचो अन्त्य देखिँदैन।"))
        val parts = name.trim().lowercase().split('.').map { it.trim() }
        val last = FileKind.ofEnding(parts.last())
        val before = parts.dropLast(1).drop(1).lastOrNull()?.let(FileKind::ofEnding)
        if (parts.size > 2 && last?.runs == true && before != null && !before.runs) {
            add(60, T("Two endings", "दुईवटा अन्त्य"), T("It is dressed up as .${parts[parts.size - 2]}, but it is really a .${parts.last()} file.", "यो .${parts[parts.size - 2]} जस्तो देखाइएको छ, तर साँच्चै .${parts.last()} फाइल हो।"))
        }
        val kind = facts.kind
        if (last != null && last != kind && kind != FileKind.UNKNOWN) when {
            kind.runs && !last.runs && !(kind == FileKind.WEB && last == FileKind.TEXT) -> add(60, T("Hides what it is", "आफूलाई लुकाएको"), T("The name says ${last.label.en}, but inside it is: ${kind.label.en}.", "नामले ${last.label.ne} भन्छ, तर भित्र ${kind.label.ne} हो।"))
            last == FileKind.APK && !kind.runs -> add(20, T("Not a real app file", "साँचो एप फाइल होइन"), T("It is called .apk, but inside it is: ${kind.label.en}.", "नाम .apk छ, तर भित्र ${kind.label.ne} हो।"))
            // A PNG that is called JPG, or a text file that is called CSV, happens every day.
            last == FileKind.PDF || last == FileKind.PICTURE -> add(20, T("Name does not match", "नाम मिल्दैन"), T("The name says ${last.label.en}, but inside it is: ${kind.label.en}.", "नामले ${last.label.ne} भन्छ, तर भित्र ${kind.label.ne} हो।"))
        }
        if (kind == FileKind.PROGRAM && last == FileKind.PROGRAM) add(Engine.SUSPICIOUS, T("A program", "प्रोग्राम"), T("It can start something on a computer. Do not open it if a stranger sent it.", "यसले कम्प्युटरमा केही चलाउन सक्छ। अपरिचितले पठाएको भए नखोल्नुहोस्।"))
    }

    private fun app(facts: FileFacts, app: AppFacts, add: (Int, T, T) -> Unit) {
        fun asks(vararg names: String) = names.any { P + it in app.permissions }
        val sms = asks("READ_SMS", "RECEIVE_SMS")
        val calls = asks("READ_CALL_LOG", "PROCESS_OUTGOING_CALLS")
        val over = asks("SYSTEM_ALERT_WINDOW")
        // No app file is green by itself: every one of them comes from outside a store.
        add(Engine.SUSPICIOUS, T("Unknown source", "स्रोत थाहा छैन"), T("An app from outside the Play Store. Nobody has checked it for you.", "Play Store बाहिरको एप। यसलाई कसैले जाँचिदिएको छैन।"))
        if (app.sameMaker == false) add(60, T("Another maker", "बनाउने अर्कै"), T("You already have this app, but this file is signed by somebody else.", "यो एप तपाईंसँग छ, तर यो फाइल अर्कैले बनाएको हो।"))
        val brand = brand(app.label, app.name)
        if (brand != null) {
            val real = OFFICIAL_APPS[brand.name]
            when {
                real != null && app.name !in real -> add(60, T("Fake ${brand.name}", "नक्कली ${brand.name}"), T("It uses the name ${brand.name}, but the real app has a different id: ${real.first()}.", "यसले ${brand.name} को नाम लिएको छ, तर साँचो एपको आईडी अर्कै छ: ${real.first()}।"))
                real != null && app.sameMaker == null -> add(20, T("${brand.name}? Not proven", "${brand.name}? पक्का छैन"), T("It has the id of the real ${brand.name}, but a file can copy that. Only the Play Store can prove it.", "आईडी साँचो ${brand.name} को जस्तै छ, तर फाइलले त्यो नक्कल गर्न सक्छ। Play Store बाट मात्र पक्का हुन्छ।"))
                real == null -> add(30, T("Uses the name ${brand.name}", "${brand.name} को नाम"), T("A real app of ${brand.name} is in the Play Store, not in a file somebody sends.", "${brand.name} को साँचो एप Play Store मा हुन्छ, कसैले पठाएको फाइलमा होइन।"))
            }
        }
        app.copiesIconOf?.let { add(35, T("Copied icon", "नक्कल गरेको आइकन"), T("Its icon looks like the one of $it on your phone, but it is a different app.", "यसको आइकन तपाईंको फोनको $it जस्तै छ, तर एप अर्कै हो।")) }
        if (sms) add(25, T("OTP permission", "OTP को अनुमति"), T("It asks to read your SMS, where bank codes arrive.", "यसले तपाईंको SMS पढ्न खोज्छ, जहाँ बैंकका कोड आउँछन्।"))
        if (app.controlsScreen) add(25, T("Controls the screen", "स्क्रिन चलाउँछ"), T("It wants accessibility access, which can see and press everything. Banking malware uses this.", "यसले Accessibility पहुँच खोज्छ, जसले सबै देख्न र थिच्न सक्छ। बैंकिङ मालवेयरले यही चलाउँछ।"))
        if (app.readsNotifications) add(15, T("Reads notifications", "सूचना पढ्छ"), T("It wants to read every notification, codes included.", "यसले कोडसहित सबै सूचना पढ्न खोज्छ।"))
        if (app.admin) add(20, T("Hard to remove", "हटाउन गाह्रो"), T("It wants to be a device admin. Such apps can lock the phone and refuse to be removed.", "यसले डिभाइस एड्मिन बन्न खोज्छ। यस्ता एपले फोन लक गर्न र हट्न नमान्न सक्छन्।"))
        if (over) add(8, T("Draws over other apps", "अरू एपमाथि देखिन्छ"), T("It can put a false login page over your bank app.", "यसले बैंक एपमाथि नक्कली लगइन पेज राख्न सक्छ।"))
        if (asks("REQUEST_INSTALL_PACKAGES")) add(10, T("Installs more apps", "थप एप राख्छ"), T("It can ask to install further apps.", "यसले अरू एप राख्न खोज्न सक्छ।"))
        if (calls) add(8, T("Reads your calls", "कल सूची पढ्छ"), T("It asks to see who you call.", "तपाईंले कसलाई फोन गर्नुहुन्छ हेर्न खोज्छ।"))
        if (app.controlsScreen && (sms || over)) add(20, T("Dangerous mix", "खतरनाक मेल"), T("Seeing the screen and reading codes together is all it takes to empty a wallet.", "स्क्रिन देख्ने र कोड पढ्ने दुवै भए वालेट खाली गर्न पुग्छ।"))
        else if (sms && brand != null && brand.name in MONEY) add(20, T("Dangerous mix", "खतरनाक मेल"), T("A wallet name together with your SMS is how codes get stolen.", "वालेटको नाम र तपाईंको SMS सँगै हुनु भनेको कोड चोर्ने तरिका हो।"))
    }

    private fun inside(facts: FileFacts, add: (Int, T, T) -> Unit) {
        if (facts.kind != FileKind.APK && facts.inside.isNotEmpty()) {
            val hidden = facts.inside.firstOrNull { inner -> FileKind.ofEnding(inner.substringBeforeLast('.').substringAfterLast('.').lowercase())?.runs == false && inner.count { it == '.' } > 1 }
            if (hidden != null) add(60, T("Two endings inside", "भित्र दुईवटा अन्त्य"), T("Inside is ${hidden.substringAfterLast('/').take(60)}, dressed up as something else.", "भित्र ${hidden.substringAfterLast('/').take(60)} छ, अर्कै जस्तो देखाइएको।"))
            else add(Engine.SUSPICIOUS, T("App or program inside", "भित्र एप वा प्रोग्राम"), T("It holds ${facts.inside.first().substringAfterLast('/').take(60)}. Do not start it unless you know who made it.", "भित्र ${facts.inside.first().substringAfterLast('/').take(60)} छ। कसले बनाएको थाहा नभए नचलाउनुहोस्।"))
        }
        if (facts.locked) add(Engine.SUSPICIOUS, T("Locked with a password", "पासवर्डले बन्द"), T("Kavach cannot look inside. Scammers lock files so that nobody can check them.", "कवचले भित्र हेर्न सक्दैन। कसैले जाँच्न नपाओस् भनेर ठगले फाइल बन्द गर्छन्।"))
        if (facts.asksPassword) add(Engine.SUSPICIOUS, T("Asks for a password", "पासवर्ड माग्छ"), T("A web page inside a file is a common way to steal a login.", "फाइलभित्रको वेब पेज लगइन चोर्ने चलनचल्तीको तरिका हो।"))
        if (facts.active) add(20, T("Can start by itself", "आफैं चल्न सक्छ"), T("The document holds commands, not only words and pictures.", "कागजातमा शब्द र तस्बिर मात्र होइन, आदेश पनि छन्।"))
    }

    private val BOT = Regex("""api\.telegram\.org/bot""", RegexOption.IGNORE_CASE)
    private val PRIVATE = Regex("""(?:10|127|192\.168|172\.(?:1[6-9]|2\d|3[01])|0|169\.254|224|239|255)\..*""")

    private fun links(facts: FileFacts, reported: Map<String, Int>, add: (Int, T, T) -> Unit) {
        val code = facts.kind == FileKind.APK || facts.kind == FileKind.BUNDLE
        if (facts.links.any { BOT.containsMatchIn(it) }) add(25, T("Sends to a chat bot", "च्याट बटमा पठाउँछ"), T("It holds the address of a Telegram bot. Code thieves often collect what they steal there.", "भित्र Telegram बटको ठेगाना छ। कोड चोर्नेहरू प्रायः त्यहीँ जम्मा गर्छन्।"))
        val bad = facts.links.mapNotNull { Scanner.link(it) }.distinctBy { it.host }.mapNotNull { link ->
            val people = link.subject?.let { reported[it.code] } ?: 0
            val fake = link.signs.find { it.title.en.startsWith("Pretends to be") }?.takeIf { sign -> !code || EVERYWHERE.none { sign.title.en.endsWith(it) } }
            val number = Regex("""\d{1,3}(\.\d{1,3}){3}""").matches(link.host) && !PRIVATE.matches(link.host)
            val points = when {
                people > 0 || fake != null -> 60
                link.signs.any { it.title.en == "Downloads an app" } && link.official == null -> 25
                number -> 15
                // Program code is full of plain addresses. In a document a person is meant to tap them.
                !code && link.signs.sumOf { it.points } >= 30 -> 40
                !code && link.signs.sumOf { it.points } >= 20 -> 20
                else -> 0
            }
            if (points == 0) null else Triple(points, link, fake)
        }.maxByOrNull { it.first } ?: return
        val host = bad.second.host.take(60)
        add(bad.first, T("Link inside", "लिंक भित्र छ"), bad.third?.let { T("It leads to $host. ${it.title.en}.", "यसले $host मा पुर्‍याउँछ। ${it.title.ne}।") } ?: T("It leads to $host, which looks doubtful.", "यसले $host मा पुर्‍याउँछ, जुन शंकास्पद देखिन्छ।"))
    }

    // What an app asks for, in words anybody understands, the worrying ones first.
    fun permissions(app: AppFacts): List<Ask> = buildList {
        if (app.controlsScreen) add(Ask(T("See and press everything on the screen", "स्क्रिनमा सबै देख्ने र थिच्ने"), 2))
        if (app.admin) add(Ask(T("Lock the phone, and refuse to be removed", "फोन लक गर्ने, हट्न नमान्ने"), 2))
        if (app.readsNotifications) add(Ask(T("Read all notifications", "सबै सूचना पढ्ने"), 2))
        KNOWN.forEach { (names, words, risk) -> if (names.split(' ').any { P + it in app.permissions }) add(Ask(words, risk)) }
    }.sortedByDescending { it.risk }

    // [risk] is 2 for what steals codes or takes over the phone, 1 for private things, 0 for
    // the rest.
    class Ask(val words: T, val risk: Int)

    private val KNOWN = listOf(
        Triple("READ_SMS RECEIVE_SMS RECEIVE_MMS", T("Read your SMS and bank codes", "SMS र बैंकका कोड पढ्ने"), 2),
        Triple("SEND_SMS", T("Send SMS, which costs money", "SMS पठाउने, जसको पैसा लाग्छ"), 2),
        Triple("SYSTEM_ALERT_WINDOW", T("Draw over other apps", "अरू एपमाथि देखिने"), 2),
        Triple("REQUEST_INSTALL_PACKAGES", T("Install other apps", "अरू एप राख्ने"), 2),
        Triple("READ_CALL_LOG PROCESS_OUTGOING_CALLS", T("See your call list", "कल सूची हेर्ने"), 1),
        Triple("CALL_PHONE ANSWER_PHONE_CALLS", T("Make and take calls", "फोन गर्ने र उठाउने"), 1),
        Triple("READ_CONTACTS WRITE_CONTACTS", T("Read your contacts", "सम्पर्क हेर्ने"), 1),
        Triple("RECORD_AUDIO", T("Use the microphone", "माइक चलाउने"), 1),
        Triple("CAMERA", T("Use the camera", "क्यामेरा चलाउने"), 1),
        Triple("ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION ACCESS_BACKGROUND_LOCATION", T("Know where you are", "तपाईं कहाँ हुनुहुन्छ थाहा पाउने"), 1),
        Triple("MANAGE_EXTERNAL_STORAGE READ_EXTERNAL_STORAGE READ_MEDIA_IMAGES", T("See your files and photos", "फाइल र तस्बिर हेर्ने"), 1),
        Triple("RECEIVE_BOOT_COMPLETED", T("Start together with the phone", "फोनसँगै सुरु हुने"), 0),
        Triple("INTERNET", T("Use the internet", "इन्टरनेट चलाउने"), 0),
    )
}
