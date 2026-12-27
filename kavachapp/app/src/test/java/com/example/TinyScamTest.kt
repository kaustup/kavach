package com.example

import com.example.data.Scanner
import com.example.data.TinyScam
import com.example.data.Verdict
import com.example.data.forHistory
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

// The model on the phone gives the same numbers as the one that was trained, and the measuring
// of rules, model and both.
@RunWith(RobolectricTestRunner::class)
class TinyScamTest {
    private val data = File("../data/tinyscam")

    @Test fun `the phone counts like the trainer`() {
        val check = JSONArray(javaClass.getResource("/tinyscam/check.json")!!.readText())
        val wrong = (0 until check.length()).map(check::getJSONObject).filter { row -> val p = row.getJSONArray("p"); val g = TinyScam.guess(row.getString("text"))!!; !(TinyScam.close(g.safe, p.getDouble(0)) && TinyScam.close(g.odd, p.getDouble(1)) && TinyScam.close(g.scam, p.getDouble(2))) }
        assertTrue(check.length() > 100); assertEquals("", wrong.joinToString("\n") { it.getString("text") + " " + it.getJSONArray("p") + TinyScam.guess(it.getString("text"))!!.let { g -> "${g.safe} ${g.odd} ${g.scam}" } })
    }

    private class Row(val text: String, val label: Int, val type: String)
    private fun rows(name: String) = File(data, "$name.jsonl").readLines().map { JSONObject(it).run { Row(getString("text_redacted"), getInt("label"), getString("scam_type")) } }

    @Test fun `rules, model and both are measured on the same files`() {
        val report = JSONObject()
        val missed = JSONArray()
        listOf("val", "test", "field", "final").forEach { name ->
            val rows = rows(name)
            val ways = linkedMapOf<String, (String) -> Verdict>("rules" to { Scanner.scan(it, model = false).verdict }, "model" to { TinyScam.alone(it) }, "both" to { Scanner.scan(it).verdict })
            val at = JSONObject()
            ways.forEach { (way, ask) ->
                val said = rows.map { it to ask(it.text) }
                fun share(label: (Int) -> Boolean, ok: (Verdict) -> Boolean) = said.filter { label(it.first.label) }.let { all -> if (all.isEmpty()) 0.0 else Math.round(all.count { ok(it.second) } * 1000.0 / all.size) / 1000.0 }
                at.put(way, JSONObject().put("scam_red", share({ it == 2 }) { it == Verdict.DANGER }).put("scam_red_or_amber", share({ it == 2 }) { it != Verdict.CLEAR }).put("suspicious_or_scam_warned", share({ it > 0 }) { it != Verdict.CLEAR })
                    .put("safe_false_alarm", share({ it == 0 }) { it != Verdict.CLEAR }).put("safe_false_red", share({ it == 0 }) { it == Verdict.DANGER })
                    .put("confusion", JSONArray((0..2).map { label -> JSONArray(Verdict.entries.sortedBy { v -> listOf(Verdict.CLEAR, Verdict.CAREFUL, Verdict.DANGER).indexOf(v) }.map { v -> said.count { it.first.label == label && it.second == v } }) })))
                if (way == "both") said.filter { (row, v) -> row.label == 0 && v != Verdict.CLEAR || row.label == 2 && v != Verdict.DANGER }.forEach { (row, v) -> missed.put(JSONObject().put("set", name).put("label", row.label).put("said", v.name).put("type", row.type).put("text", row.text).put("why", Scanner.scan(row.text).reasons.joinToString { it.title.en })) }
            }
            report.put(name, at)
        }
        // Only the training rows are used to improve the rules, so that the exams stay unseen.
        File("build/tinyscam-train.json").writeText(JSONArray(rows("train").map { row -> val o = Scanner.scan(row.text, model = false); JSONObject().put("label", row.label).put("type", row.type).put("said", o.verdict.name).put("score", o.score).put("why", o.reasons.joinToString { it.title.en }).put("text", row.text) }).toString())
        val texts = rows("test").map { it.text }
        texts.forEach { TinyScam.guess(it) }
        val from = System.nanoTime(); texts.forEach { TinyScam.guess(it) }
        report.put("computer_ms_per_message", (System.nanoTime() - from) / 1e6 / texts.size)
        File(data, "hybrid.json").writeText(report.toString(1)); File("build/tinyscam-wrong.json").writeText(missed.toString(1))
        println(report)
    }
}
