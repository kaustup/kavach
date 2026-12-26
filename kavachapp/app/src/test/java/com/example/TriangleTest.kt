package com.example

import com.example.data.Lang
import com.example.data.Scanner
import com.example.data.familyQuestion
import com.example.guard.Moment
import com.example.guard.WalletWatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TriangleTest {
    @Test fun `it takes a stranger on the phone and one more sign`() {
        assertEquals(0, Moment(null, code = true, wallet = true).score)
        assertTrue(Moment("x").score < Moment.WARN)
        assertTrue(Moment("x", wallet = true).score.let { it >= Moment.WARN && it < Moment.PAUSE })
        assertTrue(Moment("x", code = true).score >= Moment.PAUSE)
        assertEquals(90, Moment("x", code = true, wallet = true).score)
    }

    @Test fun `codes are recognised`() {
        listOf("Your OTP is 482913. Do not share it.", "482913 is your eSewa code", "तपाईंको ओटीपी ४८२९१३ हो").forEach { assertTrue(it, Scanner.isCode(it)) }
        listOf("See you at 5", "Call me on 9841234567 about the code", "Send me the OTP", "Rs 5000 received").forEach { assertFalse(it, Scanner.isCode(it)) }
    }

    @Test fun `wallets and banks are recognised by name`() {
        listOf("com.f1soft.esewa" to "eSewa", "com.khalti" to "Khalti", "com.x" to "Nabil Bank", "com.y" to "IME Pay").forEach { (name, label) -> assertTrue(label, WalletWatch.isWallet(name, label)) }
        assertFalse(WalletWatch.isWallet("com.whatsapp", "WhatsApp"))
    }

    @Test fun `the question to family has no live link and no code`() {
        val text = "Your eSewa OTP is 482913. Verify http://esewa-kyc.top/login"
        val question = familyQuestion(text, Scanner.scan(text), Lang.EN)
        assertFalse(question, "482913" in question || "http://" in question || "esewa-kyc.top" in question)
        assertTrue(question, "Reply STOP or GO" in question && "Pretends to be eSewa" in question)
        val qr = "00020101021226250007fonepay01109841000000520400005303524540450005802NP5910R SHRESTHA6009KATHMANDU6304DEC5"
        assertTrue("R SHRESTHA" in familyQuestion(qr, Scanner.scan(qr), Lang.EN))
    }
}
