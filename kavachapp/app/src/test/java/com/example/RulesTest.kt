package com.example

import com.example.data.Lang
import com.example.data.ORGANISATIONS
import com.example.data.PhoneNumber
import com.example.data.QUESTIONS
import com.example.data.Report
import com.example.data.Scanner
import com.example.data.Settings
import com.example.data.Verdict
import com.example.data.complaint
import com.example.guard.CallAction
import com.example.guard.LeakCheck
import com.example.guard.PhoneCheck
import com.example.guard.callAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RulesTest {
    private fun expect(verdict: Verdict, vararg texts: String) = texts.forEach { text ->
        val outcome = Scanner.scan(text)
        assertEquals("$text -> ${outcome.reasons.map { it.title.en }}", verdict, outcome.verdict)
    }

    // The side card finds its short words by the title of the reason, so a title that is
    // renamed must be renamed there too.
    @Test fun everyShortChipBelongsToAReasonThatExists() {
        val code = listOf("data", "guard").flatMap { java.io.File("src/main/java/com/example/$it").walk().filter { file -> file.extension == "kt" } }.joinToString("\n") { it.readText() }
        assertEquals(emptyList<String>(), com.example.ui.Warned.SHORT.map { it.first }.filter { "\"$it" !in code })
    }

    @Test fun `every official address passes as itself`() = ORGANISATIONS.forEach { org ->
        org.domains.forEach { domain ->
            val outcome = Scanner.scan("https://$domain/login")
            assertEquals(domain, Verdict.CLEAR, outcome.verdict)
            assertEquals(org.name, outcome.official)
            expect(Verdict.CLEAR, "https://app.$domain")
        }
    }

    @Test fun `fake twins are caught`() = expect(
        Verdict.DANGER,
        "https://esewa-kyc.top/verify", "http://esewa.com.np.verify-user.xyz", "https://esevva.com", "https://khaltii.com",
        "https://kha1ti.com/login", "esewa-reward.win", "https://esewa.com.np@203.0.113.9/login", "https://nabilbank-login.web.app",
        "https://nagarikapp-update.com/nagarik.apk", "https://esewa.co", "https://xn--esew-7na.com/login-verify", "ese\u200bwa-kyc.top",
    )

    @Test fun `ordinary links stay quiet`() = expect(
        Verdict.CLEAR,
        "https://www.wikipedia.org", "https://ku.edu.np/admissions", "https://ekantipur.com/news/2026", "github.com/nodejs/node", "https://kathmandupost.com/national",
    )

    @Test fun `common scams in English, romanised Nepali and Nepali`() = expect(
        Verdict.DANGER,
        "Dear customer your KYC has expired. Your account will be blocked today. Update now: esewa-kyc.top",
        "Congratulations! You have won Rs 25,00,000 in the lucky draw. Pay the processing fee to claim.",
        "I am calling from the bank. Please share the OTP you just received.",
        "Hajur ko khata band huncha, OTP pathaunu hos",
        "तपाईंको खाता बन्द हुँदैछ। ओटीपी पठाउनुहोस्।",
        "Install AnyDesk so our officer can fix your wallet",
        "I will leak your photos if you do not send money",
        "Part time job! Earn Rs 5000 daily, message us on Telegram. Registration fee Rs 500",
        "Do not tell anyone about this. Send me the OTP.",
        "Do not ignore this, share your OTP now",
    )

    @Test fun `real messages are not called scams`() = expect(
        Verdict.CLEAR,
        "", "Your OTP is 482913. Do not share it with anyone.",
        "Never share your PIN or password with anyone, including bank staff.",
        "Hey, are we still meeting at Thamel at 5?", "आज बेलुका घर आउँछौ?",
        "Your order from Daraz has been shipped. Track it in the app.",
        "Scan the QR at the counter to see the menu.", "Rs 500 received from Sita. Remaining balance Rs 1,200.",
    )

    @Test fun `the checker agrees with every quiz answer in both languages`() = QUESTIONS.forEach { question ->
        Lang.entries.forEach { lang ->
            val outcome = Scanner.scan(question.message[lang])
            assertEquals("${question.message[lang]} -> ${outcome.reasons.map { it.title.en }}", question.scam, outcome.verdict != Verdict.CLEAR)
        }
    }

    @Test fun `long input does not hang`() {
        val start = System.nanoTime()
        Scanner.scan("a.".repeat(5000))
        Scanner.scan("account ".repeat(2000))
        assertTrue(System.nanoTime() - start < 1_500_000_000)
        assertNull(Scanner.link("not a link"))
        assertEquals("esewa.com.np", Scanner.registrable("login.esewa.com.np"))
    }

    @Test fun `numbers in different forms become one`() {
        listOf("9841234567", "+977 984-1234567", "00977 9841234567", "977-9841234567", "९८४१२३४५६७").forEach {
            assertEquals(it, "+9779841234567", PhoneNumber.parse(it)?.key)
        }
        assertEquals(PhoneNumber.parse("+977 1 5319044")?.key, PhoneNumber.parse("01-5319044")?.key)
        assertEquals(PhoneNumber.Type.LANDLINE, PhoneNumber.parse("01-5319044")?.type)
        assertEquals(PhoneNumber.Type.FOREIGN, PhoneNumber.parse("+92 300 1234567")?.type)
        assertEquals(PhoneNumber.Type.SHORT, PhoneNumber.parse("100")?.type)
        listOf("", "hello", "12", "9841234567x", "+1", "98+41234567").forEach { assertNull(it, PhoneNumber.parse(it)) }
    }

    @Test fun `a blocked number is called blocked`() {
        assertEquals(Verdict.DANGER, Scanner.scan("9841234567", setOf("+9779841234567")).verdict)
        assertEquals(Verdict.CLEAR, Scanner.scan("9841234567").verdict)
        assertEquals(Verdict.CAREFUL, Scanner.scan("+92 300 1234567").verdict)
    }

    @Test fun `calls are only stopped when the person asked for it`() {
        val nepali = PhoneNumber.parse("9841234567")
        val foreign = PhoneNumber.parse("+92 300 1234567")
        val plain = Settings()
        val strict = Settings(blockHidden = true, silenceForeign = true)
        assertEquals(CallAction.ALLOW, callAction(nepali, false, false, strict))
        assertEquals(CallAction.BLOCK, callAction(nepali, false, true, plain))
        assertEquals(CallAction.ALLOW, callAction(null, true, false, plain))
        assertEquals(CallAction.BLOCK, callAction(null, true, false, strict))
        assertEquals(CallAction.ALLOW, callAction(foreign, false, false, plain))
        assertEquals(CallAction.SILENCE, callAction(foreign, false, false, strict))
    }

    @Test fun `password leak answers are read correctly`() {
        val hash = LeakCheck.hash("password")
        assertEquals("5BAA61E4C9B93F3F0682250B6CF8331B7EE68FD8", hash)
        val answer = "0018A45C4D1DEF81644B54AB7F969B88D65:1\r\n1E4C9B93F3F0682250B6CF8331B7EE68FD8:9545824\r\nFFFFF:0"
        assertEquals(9545824, LeakCheck.count(answer, hash))
        assertEquals(0, LeakCheck.count(answer, LeakCheck.hash("something else")))
    }

    @Test fun `patch age and complaint text`() {
        assertEquals(31L, PhoneCheck.patchAge("2026-01-01", LocalDate.of(2026, 2, 1)))
        assertNull(PhoneCheck.patchAge(""))
        val report = Report(type = "money", name = "Test", phone = "", what = "Line one\nLine two", date = "", amount = "500", contact = "", evidence = "")
        assertTrue("NPR 500" in report.complaint(Lang.EN) && "(fill in)" in report.complaint(Lang.EN) && "Line two" in report.complaint(Lang.EN))
        assertTrue("रु. 500" in report.complaint(Lang.NE))
    }
}
