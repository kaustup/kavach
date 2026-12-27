package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class Relation(val label: T) {
    AAMA(T("Aama", "आमा")), BUWA(T("Buwa", "बुवा")), DAI(T("Dai", "दाइ")), DIDI(T("Didi", "दिदी")), SATHI(T("Sathi", "साथी")), OTHER(T("Other", "अरू"));

    // The word under a face in the family circle, which has to stay short.
    val short get() = if (this == OTHER) T("Family", "परिवार") else label
}

// Somebody to ask when a message feels wrong. [number] is complete, with its country code.
// [slot] is the place in the family circle.
data class Member(val id: Long, val name: String, val relation: Relation, val number: String, val slot: Int = 0) {
    val display get() = PhoneNumber.parse(number)?.display ?: number
    val mobile get() = !number.startsWith("+977") || number.length == 14
    val initial get() = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"
    // Numbers are never written out in a log.
    override fun toString() = "Member($slot, ${FamilyNumber.mask(number)})"
}

data class Family(val members: List<Member> = emptyList(), val primaryId: Long = 0) {
    val primary get() = members.find { it.id == primaryId } ?: members.firstOrNull()
    // The first to call comes first.
    val inOrder get() = members.sortedBy { it.id != primary?.id }
    val isFull get() = members.size >= MAX

    companion object { const val MAX = 5 }
}

enum class Saved { OK, NO_NAME, BAD_NUMBER, DUPLICATE, FULL, FAILED }

// A phone number while it is being typed.
data class Typed(val code: String, val digits: String)

// Understands numbers the way people write, copy and store them in Nepal.
object FamilyNumber {
    const val NEPAL = "977"
    private val MOBILE = Regex("9[678][0-9]{8}")
    private val LANDLINE = Regex("0[1-9][0-9]{7}")
    private val TWO = setOf("20", "27", "30", "31", "32", "33", "34", "36", "39", "40", "41", "43", "44", "45", "46", "47", "48", "49", "51", "52", "53", "54", "55", "56", "57", "58", "60", "61", "62", "63", "64", "65", "66", "81", "82", "84", "86", "90", "91", "92", "93", "94", "95", "98")

    // Digits of every script become 0 to 9. Spaces, dashes and letters are dropped.
    fun digits(input: String) = buildString { input.forEach { c -> Character.digit(c, 10).takeIf { it >= 0 }?.let { append(it) } } }

    // Takes in what was typed or pasted. [code] is the country chosen so far; a number that
    // names its own country changes it.
    fun read(input: String, code: String = NEPAL): Typed {
        val all = digits(input)
        val first = input.indexOfFirst { Character.digit(it, 10) >= 0 }
        val plus = first > 0 && '+' in input.substring(0, first)
        val zeros = all.startsWith("00") && all.length >= 8
        if (plus || zeros) {
            val number = if (zeros && !plus) all.drop(2) else all
            val country = when { number.startsWith("1") || number.startsWith("7") -> number.take(1); number.take(2) in TWO -> number.take(2); else -> number.take(3) }
            return Typed(country, if (country == NEPAL) home(number.drop(3)) else number.drop(country.length))
        }
        if (code != NEPAL) return Typed(code, all)
        return Typed(NEPAL, if (all.startsWith(NEPAL) && all.length >= 11) home(all.drop(3)) else if (all.length == 11 && MOBILE.matches(all.drop(1)) && all.startsWith("0")) all.drop(1) else all)
    }

    // A number after its +977: mobiles stay as they are, landlines get back the 0 they are
    // dialled with at home.
    private fun home(rest: String) = rest.removePrefix("0").let { if (it.length == 8 && !it.startsWith("9")) "0$it" else it }

    // The complete number, or null while it cannot be one.
    fun complete(typed: Typed): String? = when {
        typed.code == NEPAL && MOBILE.matches(typed.digits) -> "+977${typed.digits}"
        typed.code == NEPAL && LANDLINE.matches(typed.digits) -> "+977${typed.digits.drop(1)}"
        typed.code == NEPAL || typed.code.length !in 1..3 || typed.code.startsWith("0") -> null
        else -> (if (typed.code == "39") typed.digits else typed.digits.removePrefix("0")).takeIf { it.length >= 6 && it.length + typed.code.length in 8..15 }?.let { "+${typed.code}$it" }
    }

    fun mask(number: String) = digits(number).let { if (it.length < 6) "****" else "${it.take(3)}****${it.takeLast(2)}" }
}

// The family numbers. They are kept on this phone only and are left out of backups. Something
// only counts as saved after it was written to the phone's storage and read back from it.
class FamilyStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("family", Context.MODE_PRIVATE)
    private val old = context.getSharedPreferences("kavach", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val flow: StateFlow<Family> = state.asStateFlow()
    val now get() = state.value
    private var last = "nothing changed since the start"

    init {
        // Up to version 2.7 there was one text box, which kept whatever was typed. A complete number is taken over, the rest is not a number.
        val before = old.getString("family", null)
        if (now.members.isEmpty() && !before.isNullOrBlank()) {
            val number = FamilyNumber.complete(FamilyNumber.read(before))
            if (number == null || write(Family(listOf(Member(1, "Family", Relation.OTHER, number)), 1))) old.edit().remove("family").apply()
        }
    }

    // Adds somebody, or changes the member with [id].
    @Synchronized
    fun save(name: String, relation: Relation, typed: Typed, id: Long? = null): Saved {
        val number = FamilyNumber.complete(typed)
        val before = now.members.find { it.id == id }
        val clean = name.trim().replace(Regex("\\s+"), " ").take(40)
        val said = when {
            clean.isEmpty() -> Saved.NO_NAME
            number == null -> Saved.BAD_NUMBER
            now.members.any { it.number == number && it.id != id } -> Saved.DUPLICATE
            before == null && now.isFull -> Saved.FULL
            else -> {
                val member = Member(before?.id ?: ((now.members.maxOfOrNull { it.id } ?: 0) + 1).coerceAtLeast(prefs.getLong("next", 1)), clean, relation, number, before?.slot ?: (0 until Family.MAX).first { slot -> now.members.none { it.slot == slot } })
                val next = if (before == null) now.members + member else now.members.map { if (it.id == member.id) member else it }
                if (write(Family(next, now.primary?.id ?: member.id))) Saved.OK else Saved.FAILED
            }
        }
        last = "save $said, ${now.members.size} saved"
        return said
    }

    @Synchronized
    fun makePrimary(id: Long) = now.members.any { it.id == id } && write(now.copy(primaryId = id))

    @Synchronized
    fun remove(id: Long): Boolean {
        val left = now.members.filter { it.id != id }
        return write(Family(left, if (now.primary?.id == id) left.firstOrNull()?.id ?: 0 else now.primaryId)).also { last = "remove ${if (it) "OK" else "FAILED"}, ${now.members.size} saved" }
    }

    // Takes a removal back, with the old place in the circle.
    @Synchronized
    fun restore(member: Member, primary: Boolean): Boolean {
        if (now.isFull || now.members.any { it.number == member.number || it.id == member.id }) return false
        val slot = if (now.members.none { it.slot == member.slot }) member.slot else (0 until Family.MAX).first { slot -> now.members.none { it.slot == slot } }
        return write(Family((now.members + member.copy(slot = slot)).sortedBy { it.id }, if (primary) member.id else now.primary?.id ?: member.id))
    }

    private fun write(next: Family): Boolean {
        val text = JSONObject().put("primary", next.primaryId).put("members", JSONArray(next.members.map {
            JSONObject().put("id", it.id).put("name", it.name).put("relation", it.relation.name).put("number", it.number).put("slot", it.slot)
        })).toString()
        val after = (next.members.maxOfOrNull { it.id } ?: 0) + 1
        val done = runCatching { prefs.edit().putString("family", text).putLong("next", maxOf(after, prefs.getLong("next", 1))).commit() }.getOrDefault(false) && read() == next
        if (done) state.value = next
        return done
    }

    private fun read(): Family = runCatching {
        val all = JSONObject(prefs.getString("family", null) ?: return Family())
        val list = all.getJSONArray("members")
        Family((0 until list.length()).map(list::getJSONObject).map { Member(it.getLong("id"), it.getString("name"), Relation.entries.find { r -> r.name == it.getString("relation") } ?: Relation.OTHER, it.getString("number"), it.getInt("slot")) }, all.getLong("primary"))
    }.getOrDefault(Family())

    // For the test report. It holds no names and no numbers.
    fun report() = "Family: ${now.members.size} saved, first to call ${if (now.primary != null) "set" else "not set"}, last change: $last"

    companion object {
        @Volatile private var instance: FamilyStore? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: FamilyStore(context.applicationContext).also { instance = it } }
    }
}
