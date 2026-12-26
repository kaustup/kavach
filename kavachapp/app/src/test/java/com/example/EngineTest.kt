package com.example

import com.example.data.Engine
import com.example.data.Kind
import com.example.data.Mode
import com.example.data.Scanner
import com.example.data.Settings
import com.example.data.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Holds the engine on the phone against the answers of the team's original, recorded by engine-answers.cjs. */
class EngineTest {
    private val answers = javaClass.getResource("/engine-answers.tsv")!!.readText().lines().filter { it.isNotEmpty() }.map { it.split('\t') }

    @Test fun `it gives the original's score and reasons for every recorded case`() {
        assertEquals(50, answers.size)
        val wrong = answers.mapNotNull { (kind, input, score, _, codes) ->
            val result = when (kind) {
                "message" -> Engine.message(input, corrected = false)
                "link" -> Engine.link(input, corrected = false)!!
                else -> Engine.rate(Engine.payment(input)!!)
            }
            val said = result.signs.filter { it.weight > 0 }.map { "${it.code}:${it.weight}" }.sorted().joinToString(",")
            if (result.score.toString() == score && said == codes) null else "$input\n  original $score $codes\n  phone    ${result.score} $said"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun `the two corrections hold`() {
        listOf("https://mail.yahoo.com", "https://news.google.com", "https://ku.edu.np").forEach { assertEquals(it, Verdict.CLEAR, Scanner.scan(it).verdict) }
        assertEquals(0, Engine.message("Your statement is ready. Never share your OTP with anyone. - Nabil Bank").score)
        assertTrue(Engine.message("Never mind. Share your OTP now").score >= Engine.SUSPICIOUS)
        listOf("https://esevva.com", "https://khaltii.com", "https://esewa-reward.xyz/claim").forEach { assertEquals(it, Verdict.DANGER, Scanner.scan(it).verdict) }
    }

    @Test fun `the score and the verdict always agree`() = answers.filter { it[0] != "qr" }.forEach { (_, input) ->
        val outcome = Scanner.scan(input)
        val expected = if (outcome.score >= 70) Verdict.DANGER else if (outcome.score >= 35) Verdict.CAREFUL else Verdict.CLEAR
        assertEquals(input, expected, outcome.verdict)
        assertTrue(input, outcome.score in 0..100)
        assertEquals(input, outcome.reasons.size, outcome.reasons.distinctBy { it.title }.size)
        if (outcome.verdict != Verdict.CLEAR) assertTrue(input, outcome.reasons.isNotEmpty())
    }

    @Test fun `payment codes show who gets the money`() {
        val codes = answers.filter { it[0] == "qr" }.map { it[1] }
        val shop = Scanner.scan(codes[0])
        assertEquals(Kind.PAYMENT, shop.kind)
        assertEquals("HIMALAYAN JAVA", shop.payment?.name)
        assertEquals(Verdict.CLEAR, shop.verdict)
        // A screenshot adds the printed words below the code.
        val person = Scanner.scan(codes[1] + "\nScan to pay\nR SHRESTHA")
        assertEquals(Verdict.CAREFUL, person.verdict)
        assertEquals(5000.0, person.payment?.amount)
        assertEquals(false, Scanner.scan(codes[2]).payment?.intact)
        assertNull(Engine.payment("000201 hello"))
        assertNull(Engine.payment("0002"))
    }

    @Test fun `a mode is recognised from its switches`() {
        assertEquals(Mode.CALM, Mode.of(Settings()))
        Mode.entries.forEach { assertEquals(it, Mode.of(it.put(Settings(bubble = true)))) }
        assertNull(Mode.of(Settings(silenceForeign = true)))
    }
}
