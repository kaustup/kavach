package com.example.data

enum class Lang { EN, NE }

// The number in Nepali digits.
val Int.ne get() = toString().map { if (it.isDigit()) '०' + (it - '0') else it }.joinToString("")

// A piece of text in both languages.
data class T(val en: String, val ne: String) {
    operator fun get(lang: Lang) = if (lang == Lang.NE) ne else en
}

// [global] companies have a name that stands in many honest addresses too, so the name alone
// only counts half.
class Organisation(val name: String, val words: List<String>, val domains: List<String>, val global: Boolean = false)

private fun org(name: String, words: String, domains: String, global: Boolean = false) =
    Organisation(name, words.split(' '), domains.split(' '), global)

// Official web addresses. The Nepali ones were looked up on 2026-12-26: most answered under the
// right name, a few only showed a firewall page. The global ones are well known and were not
// looked up. Open a site yourself before adding it here, because Kavach treats everything on
// this list as real.
val ORGANISATIONS = listOf(
    org("eSewa", "esewa", "esewa.com.np"),
    org("Khalti", "khalti", "khalti.com"),
    org("connectIPS", "connectips", "connectips.com"),
    org("Fonepay", "fonepay", "fonepay.com"),
    org("NepalPay", "nepalpay", "nepalpay.com.np"),
    org("MeroShare", "meroshare cdsc", "meroshare.cdsc.com.np cdsc.com.np"),
    org("NEPSE", "nepalstock nepse", "nepalstock.com.np nepalstock.com"),
    org("SEBON", "sebon", "sebon.gov.np"),
    org("Nabil Bank", "nabilbank", "nabilbank.com"),
    org("NIC Asia Bank", "nicasia", "nicasiabank.com"),
    org("Global IME Bank", "globalime", "globalimebank.com"),
    org("Himalayan Bank", "himalayanbank", "himalayanbank.com"),
    org("Siddhartha Bank", "siddharthabank", "siddharthabank.com"),
    org("Everest Bank", "everestbank", "everestbankltd.com"),
    org("Sanima Bank", "sanimabank", "sanimabank.com"),
    org("Laxmi Sunrise Bank", "laxmisunrise", "laxmisunrise.com"),
    org("Prabhu Bank", "prabhubank", "prabhubank.com"),
    org("Kumari Bank", "kumaribank", "kumaribank.com"),
    org("Machhapuchchhre Bank", "machbank", "machbank.com"),
    org("Citizens Bank", "ctznbank", "ctznbank.com"),
    org("Rastriya Banijya Bank", "rbbnepal", "rbb.com.np"),
    org("Nepal Bank", "nepalbank", "nepalbank.com.np"),
    org("Ncell", "ncell", "ncell.com.np"),
    org("Nepal Telecom", "nepaltelecom", "ntc.net.np"),
    org("Daraz", "daraz", "daraz.com.np daraz.com daraz.pk daraz.lk daraz.com.bd"),
    org("Nagarik App", "nagarikapp nagarik", "nagarikapp.gov.np"),
    org("Nepal Police", "nepalpolice", "nepalpolice.gov.np"),
    org("Nepal Rastra Bank", "nepalrastra", "nrb.org.np"),
    org("WorldLink", "worldlink", "worldlink.com.np"),
    org("Facebook", "facebook", "facebook.com fb.com facebook.net fbcdn.net fbsbx.com fb.me messenger.com m.me", true),
    org("Instagram", "instagram", "instagram.com cdninstagram.com", true),
    org("WhatsApp", "whatsapp", "whatsapp.com wa.me whatsapp.net", true),
    org("Google", "google", "google.com google.com.np google.co.in google.co.uk google.com.au google.com.bd google.com.pk google.lk google.ae google.de google.fr google.ca google.co.jp googleblog.com goo.gl gstatic.com ytimg.com ggpht.com googlevideo.com google-analytics.com googletagmanager.com googleadservices.com googlesyndication.com", true),
)

// Belongs to one of the companies above, but strangers can put a page or a video there. Never a
// copy of the company, and never worth a warning for the address alone. Also never called
// official.
val SHARED_OFFICIAL = "googleapis.com googleusercontent.com youtube.com youtu.be".split(' ')

// From the Cyber Bureau's own website, read on 2026-12-26.
object CyberBureau {
    val phones = listOf("01-5319044", "9851286770")
    const val EMAIL = "cyberbureau@nepalpolice.gov.np"
    const val REPORT_URL = "https://cyberbureau.nepalpolice.gov.np/report-cyber-crime/"
}

class Helpline(val name: T, val note: T, val number: String)

val HELPLINES = listOf(
    Helpline(T("Nepal Police", "नेपाल प्रहरी"), T("Emergencies", "आपतकालीन"), "100"),
    Helpline(T("Child Helpline", "बाल हेल्पलाइन"), T("Anyone under 18", "१८ वर्षमुनिका लागि"), "1098"),
    Helpline(T("Women Helpline", "महिला हेल्पलाइन"), T("Violence and harassment", "हिंसा र दुर्व्यवहार"), "1145"),
)

// A number that an organisation publishes itself. [helpline] is for public helplines, which
// nobody rings to sell something.
class Official(val name: T, val number: String, val helpline: Boolean = false)

// The numbers Kavach knows, and no others: the helplines above, and those read on 2026-12-26 on
// the organisation's own contact page (khalti.com, ncell.com.np, ntc.net.np) or, for eSewa, in
// its own App Store listing.
object Directory {
    val all = HELPLINES.map { Official(it.name, it.number, true) } + CyberBureau.phones.map { Official(T("Cyber Bureau", "साइबर ब्युरो"), it, true) } + listOf(
        Official(T("eSewa", "eSewa"), "1660-01-02121"),
        Official(T("Khalti", "Khalti"), "01-5970017"), Official(T("Khalti", "Khalti"), "1660-01-5-8888"), Official(T("Khalti", "Khalti"), "9801165561"),
        Official(T("Ncell", "Ncell"), "9005"), Official(T("Ncell", "Ncell"), "9007"), Official(T("Ncell", "Ncell"), "9809005000"),
        Official(T("Nepal Telecom", "नेपाल टेलिकम"), "1498"),
    )
    private val byKey by lazy { all.mapNotNull { entry -> PhoneNumber.parse(entry.number)?.let { it.key to entry } }.toMap() }

    // Only an exact match counts.
    fun find(number: PhoneNumber?) = number?.let { byKey[it.key] }
}

// A phone number tidied into one form, so the same number always matches itself.
data class PhoneNumber(val key: String, val display: String, val type: Type) {
    enum class Type { MOBILE, LANDLINE, FOREIGN, SHORT }

    companion object {
        private const val DEVANAGARI = "०१२३४५६७८९"
        private val MOBILE = Regex("9[678][0-9]{8}")
        private val LANDLINE = Regex("0[0-9]{7,9}")
        // Service numbers, and toll-free ones such as 1660-01-02121. Nobody can block or report
        // them.
        private val SHORT = Regex("[0-9]{3,6}|1(?:660|810)[0-9]{7}")

        fun parse(input: String?): PhoneNumber? {
            val ascii = input.orEmpty().trim().map { c ->
                val digit = DEVANAGARI.indexOf(c)
                if (digit >= 0) '0' + digit else c
            }.joinToString("")
            if (ascii.isEmpty() || ascii.any { it !in "0123456789 ()+.-\u00a0" } || ascii.lastIndexOf('+') > 0) return null
            var digits = ascii.filter { it in '0'..'9' }
            var international = ascii.startsWith("+")
            if (!international && digits.startsWith("00")) {
                international = true
                digits = digits.drop(2)
            }
            if (digits.startsWith("977") && (international || digits.length >= 11)) {
                digits = digits.drop(3).removePrefix("0")
                international = false
                if (!Regex("9[0-9]{9}").matches(digits)) digits = "0$digits"
            }
            return when {
                international -> if (digits.length in 8..15) PhoneNumber("+$digits", "+$digits", Type.FOREIGN) else null
                MOBILE.matches(digits) -> PhoneNumber("+977$digits", "${digits.take(3)}-${digits.drop(3)}", Type.MOBILE)
                LANDLINE.matches(digits) -> {
                    val area = if (digits.startsWith("01")) 2 else 3
                    PhoneNumber("+977${digits.drop(1)}", "${digits.take(area)}-${digits.drop(area)}", Type.LANDLINE)
                }
                SHORT.matches(digits) -> PhoneNumber(digits, digits, Type.SHORT)
                else -> null
            }
        }
    }
}
