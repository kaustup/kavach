package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Base64
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// A small text model that was trained for Kavach (tools/train_tinyscam.py,
// data/tinyscam/model_card.md): a linear model over pieces of words and a few signs of the
// links. It runs on the phone, needs no internet and no other library. The rules in [Scanner]
// decide. The model can only add one sign to them, and it never takes a warning away.
object TinyScam {
    class Guess(val safe: Float, val odd: Float, val scam: Float) { val worry get() = odd + scam }

    private class Model(json: JSONObject) {
        val buckets = json.getInt("buckets")
        val version: String = json.getString("version")
        val temperature = json.getDouble("temperature")
        val red = json.getDouble("red").toFloat()
        val amber = json.getDouble("amber").toFloat()
        val idf = Base64.getDecoder().decode(json.getString("idf"))!!
        val idfStep = json.getDouble("idf_step")
        val weights = Base64.getDecoder().decode(json.getString("weights"))!!
        val scale = json.getJSONArray("scale").doubles()
        val bias = json.getJSONArray("bias").doubles()
        val dense = json.getJSONArray("dense").strings()
        val denseWeights = json.getJSONArray("dense_weights").let { rows -> List(rows.length()) { rows.getJSONArray(it).doubles() } }
        val official = json.getJSONArray("official").strings()
        val names = json.getJSONArray("names").strings()
        val short = json.getJSONArray("short").strings().toSet()
        val risky = json.getJSONArray("risky").strings().toSet()
        val bait = json.getJSONArray("bait").strings()
        val groups = json.getJSONObject("groups").let { all -> all.keys().asSequence().associateWith { all.getJSONArray(it).strings() } }

        private fun JSONArray.doubles() = DoubleArray(length()) { getDouble(it) }
        private fun JSONArray.strings() = List(length()) { getString(it) }
    }

    // Null when the file is missing or broken. Then the rules work alone, as they did before.
    private val model by lazy { runCatching { TinyScam::class.java.getResourceAsStream("/tinyscam/tinyscam.json")!!.use { Model(JSONObject(it.readBytes().decodeToString())) } }.getOrNull() }
    val version get() = model?.version

    private val LINK = Regex("""(?:https?://|www\.)[^\s<>"']+|(?<![@a-z0-9_.\-])(?:[a-z0-9][a-z0-9\-]{0,62}\.){1,40}[a-z]{2,12}(?![a-z0-9_\-])(?:[/?#:][^\s<>"']*)?""", RegexOption.IGNORE_CASE)
    private val PHONE = Regex("""(?:\+?977[- ]?)?9[678][0-9x]{8}(?![0-9x])|\+[0-9][0-9x]{8,14}""")
    private val MONEY = Regex("(?:rs|npr|रु) ?0")

    // What the model thinks of [raw], or null when there is too little to read.
    fun guess(raw: String): Guess? {
        val m = model ?: return null
        val text = Normalizer.normalize(raw.take(Scanner.MAX_LENGTH), Normalizer.Form.NFKC).filterNot { it in '\u200b'..'\u200f' || it == '\u2060' || it == '\ufeff' }
        val links = LINK.findAll(text).map { it.value }.toList()
        val prose = LINK.replace(text, " ")
        val capitals = prose.count { it in 'A'..'Z' }
        val caps = capitals > 10 && capitals > prose.count { it in 'a'..'z' }
        val body = PHONE.replace(LINK.replace(text, " ~ ").lowercase(), " # ")
        val clean = buildString(body.length) {
            for (c in body) append(if (c in '0'..'9' || c in '०'..'९') '0' else if (c in 'a'..'z' || c == '*' || c == '~' || c == '#' || c in '\u0900'..'\u097f' && c != '।' && c != '॥') c else ' ')
        }.split(' ').filter { it.isNotEmpty() }
        if (clean.isEmpty()) return null
        val line = clean.joinToString(" ")
        val sum = m.bias.copyOf()

        val counts = HashMap<Int, Int>(line.length * 4)
        fun add(from: String, start: Int, end: Int, seed: Int) {
            var h = -2128831035 xor seed // FNV-1a
            for (i in start until end) h = (h xor from[i].code) * 16777619
            counts.merge((h.toLong() and 0xffffffffL).mod(m.buckets), 1, Int::plus)
        }
        clean.forEach { add(it, 0, it.length, 1) }
        for (i in 1 until clean.size) "${clean[i - 1]} ${clean[i]}".let { add(it, 0, it.length, 2) }
        val padded = " $line "
        for (n in 3..5) for (i in 0..padded.length - n) add(padded, i, i + n, n)
        var size = 0.0
        val parts = DoubleArray(3)
        counts.forEach { (at, times) ->
            val value = (1 + ln(times.toDouble())) * (m.idf[at].toInt() and 255) * m.idfStep
            size += value * value
            for (k in 0..2) parts[k] += value * m.weights[k * m.buckets + at]
        }
        size = sqrt(size).takeIf { it > 0 } ?: 1.0
        for (k in 0..2) sum[k] += parts[k] * m.scale[k] / size
        signs(m, links, line, body.count { it == '!' }, caps).forEach { (name, value) -> val at = m.dense.indexOf(name); if (at >= 0) for (k in 0..2) sum[k] += value * m.denseWeights[at][k] }

        val top = sum.max()
        val e = sum.map { exp((it - top) / m.temperature) }
        return Guess((e[0] / e.sum()).toFloat(), (e[1] / e.sum()).toFloat(), (e[2] / e.sum()).toFloat())
    }

    private fun signs(m: Model, links: List<String>, clean: String, marks: Int, caps: Boolean): Map<String, Double> {
        val f = HashMap<String, Double>()
        fun put(name: String, value: Double) { f[name] = max(f[name] ?: 0.0, value) }
        fun yes(name: String, value: Boolean) = put(name, if (value) 1.0 else 0.0)
        var strange = 0
        links.forEach { raw ->
            val low = raw.lowercase()
            val host = low.substringAfter("://").let { rest -> rest.take(rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }) }.substringAfterLast('@').substringBefore(':').removePrefix("www.").trimEnd('.', ',', '!', ')')
            put("link", 1.0)
            if (m.official.any { host == it || host.endsWith(".$it") }) return@forEach
            strange++
            val parts = host.split('.')
            val joined = host.replace(".", "").replace("-", "")
            val swapped = joined.replace('0', 'o').replace('1', 'l').replace('3', 'e').replace('5', 's').replace('4', 'a').replace("rn", "m").replace("vv", "w")
            put("strange", 1.0); yes("risky", parts.last() in m.risky); yes("short", host in m.short)
            yes("ip", parts.size == 4 && parts.all { part -> part.isNotEmpty() && part.all { it in '0'..'9' } })
            put("dashes", min(3, host.count { it == '-' }) / 3.0); put("digits", min(4, host.count { it in '0'..'9' }) / 4.0); put("length", min(40, host.length) / 40.0)
            yes("brand", m.names.any { it in joined || it in swapped }); yes("puny", "xn--" in host); yes("deep", parts.size > 3)
            yes("bait", m.bait.any { it in low }); yes("app", ".apk" in low); yes("http", low.startsWith("http://"))
        }
        yes("all_official", links.isNotEmpty() && strange == 0)
        yes("code", "****" in clean); yes("phone", '#' in clean); yes("money", MONEY.containsMatchIn(clean))
        put("letters", min(300, clean.length) / 300.0); put("marks", min(3, marks) / 3.0); yes("caps", caps)
        val padded = "$clean "
        m.groups.forEach { (name, words) -> put(name, min(3, words.count { it in padded }) / 3.0) }
        fun has(name: String) = (f[name] ?: 0.0) > 0
        yes("code_give", has("secret") && has("give") && !has("warn")); yes("pay_prize", has("pay") && has("prize"))
        yes("link_threat", strange > 0 && has("threat")); yes("link_prize", strange > 0 && has("prize"))
        return f
    }

    // The verdict of the model by itself. Only for measuring; the app asks [sign].
    fun alone(raw: String): Verdict = guess(raw)?.let { val m = model!!; if (it.scam >= m.red) Verdict.DANGER else if (it.worry >= m.amber) Verdict.CAREFUL else Verdict.CLEAR } ?: Verdict.CLEAR

    // How sure the model has to be before it says anything in the app, and before its word
    // counts as a strong sign.
    const val SPEAK = .60f
    const val SURE = .80f

    // One more sign for the rules, or null. The model stays silent about short texts, about
    // messages that warn of scams or bring a code, and when every link is official and the
    // rules see nothing: that is where a wrong alarm would hurt most.
    fun sign(text: String, rulesFound: Boolean, official: Boolean): Reason? {
        if (text.count { it.isLetter() } < 20 || official && !rulesFound) return null
        val guess = guess(text) ?: return null
        if (guess.scam < SPEAK) return null
        return Reason(if (guess.scam >= SURE) 35 else 25, TITLE, T("Its wording is like the scams Kavach learned from. This is a guess, not proof.", "यसका शब्द कवचले सिकेका ठगीजस्तै छन्। यो अनुमान हो, प्रमाण होइन।"))
    }

    val TITLE = T("Scam-like words", "ठगीजस्ता शब्द")

    internal fun close(a: Float, b: Double) = abs(a - b) < .002
}
