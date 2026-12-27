package com.example.learn

// One piece of a demo message. Risky and harmless pieces can be tapped in "spot the red flags".
class Bit(val text: String, val kind: Kind) {
    enum class Kind { PLAIN, FLAG, DECOY }
}

// A made-up message. Write [risky words] and {harmless words} into the text.
class Note(val from: String, marked: String) {
    val bits: List<Bit> = Regex("\\[([^]]+)]|\\{([^}]+)\\}|[^\\[{]+").findAll(marked).map {
        when {
            it.groupValues[1].isNotEmpty() -> Bit(it.groupValues[1], Bit.Kind.FLAG)
            it.groupValues[2].isNotEmpty() -> Bit(it.groupValues[2], Bit.Kind.DECOY)
            else -> Bit(it.value, Bit.Kind.PLAIN)
        }
    }.toList()
    val text = bits.joinToString("") { it.text }
    val flags = bits.indices.filter { bits[it].kind == Bit.Kind.FLAG }.toSet()
}

// One screen of a lesson.
sealed interface Step

// Everything except a teach card asks for something, and explains itself in a line or two
// afterwards.
sealed interface Asked : Step {
    val ask: String
    val why: String
}

class Teach(val title: String, val lines: List<String>, val demo: Note) : Step

class Spot(override val ask: String, val note: Note, override val why: String) : Asked {
    fun right(chosen: Set<Int>) = chosen == note.flags
}

// Unless they are [fixed], the options are shown in a new order each round.
class Choose(override val ask: String, val look: Look, val options: List<String>, val right: Int, override val why: String, val note: Note? = null, val fixed: Boolean = false) : Asked {
    enum class Look { VERDICT, ACTION, LINK, PAY, TRUTH }
}

class Turn(val them: String, val good: String, val bad: String, val ifBad: String)
class Talk(override val ask: String, val who: String, val turns: List<Turn>, override val why: String) : Asked

class Pairs(override val ask: String, val pairs: List<Pair<String, String>>, override val why: String) : Asked
class Order(override val ask: String, val steps: List<String>, override val why: String) : Asked

class Lesson(val title: String, val steps: List<Step>, val boss: Boolean = false) {
    lateinit var id: String internal set
    var unit = 0; internal set
    // 1 to 5, or 6 for the boss.
    var number = 0; internal set
    val asked get() = steps.count { it is Asked }
}

class Stage(val number: Int, val title: String, val line: String, val lessons: List<Lesson>) {
    init {
        lessons.forEachIndexed { i, lesson -> lesson.unit = number; lesson.number = i + 1; lesson.id = if (lesson.boss) "u${number}boss" else "u${number}l${i + 1}" }
    }
}

// The three ways to read Learn.
enum class Tongue(val label: String) {
    EN("English"), RO("Roman Nepali"), NE("नेपाली");

    fun of(en: String, ro: String, ne: String) = when (this) { EN -> en; RO -> ro; NE -> ne }
}

// Everything there is to learn. It is part of the app, so it works without internet. It is
// written once, line by line, with the three languages next to each other: "English | Roman |
// नेपाली", or one text for all. So no language can have another question, another right answer
// or fewer levels. The first letter says what a line is: U unit # level * boss T teach card - a
// line, an option, a step or a partner V a scam R a real one S red flags @ from > the message,
// with [risky] and {harmless} words A action L address P payment Y true N false C chat M pairs
// O order = why The first option is the right one. A chat goes on in fours: they write, a good
// reply, a bad reply, what is wrong with it.
object Course {
    private val all = Tongue.entries.associateWith { tongue -> lazy { listOf(UNITS_1_2, UNITS_3_4, UNITS_5_6, UNITS_7_8).flatMap { read(it, tongue) }.mapIndexed { i, unit -> Stage(i + 1, unit.title, unit.line, unit.lessons) } } }
    private val byId = Tongue.entries.associateWith { tongue -> lazy { units(tongue).flatMap { it.lessons }.associateBy { it.id } } }

    fun units(tongue: Tongue): List<Stage> = all.getValue(tongue).value
    fun lesson(id: String?, tongue: Tongue = Tongue.EN) = byId.getValue(tongue).value[id]

    // What somebody has done is the same in every language, so it is counted on the English
    // one.
    val units get() = units(Tongue.EN)
    val lessons by lazy { units.flatMap { it.lessons } }
    fun before(lesson: Lesson) = lessons.getOrNull(lessons.indexOfFirst { it.id == lesson.id } - 1)
    fun after(lesson: Lesson) = lessons.getOrNull(lessons.indexOfFirst { it.id == lesson.id } + 1)

    private class Piece(val kind: Char, val text: String) {
        val more = ArrayList<String>()
        var from = ""
        var note = ""
        var why = ""
    }

    private fun read(source: String, tongue: Tongue): List<Stage> {
        fun pick(text: String) = text.split(" | ").let { if (it.size == 3) it[tongue.ordinal] else text }.trim()
        val units = ArrayList<Stage>()
        var unit: Piece? = null
        val lessons = ArrayList<Lesson>()
        var level: Piece? = null
        val steps = ArrayList<Step>()
        var now: Piece? = null
        fun step() { now?.let { steps += build(it, tongue) }; now = null }
        fun level() { step(); level?.let { lessons += Lesson(it.text, steps.toList(), it.kind == '*') }; steps.clear(); level = null }
        fun unit() { level(); unit?.let { units += Stage(units.size + 1, it.text, it.more.first(), lessons.toList()) }; lessons.clear(); unit = null }
        source.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val text = pick(line.drop(2))
            val here = now ?: unit
            when (val kind = line[0]) {
                'U' -> { unit(); unit = Piece(kind, text) }
                '#', '*' -> { level(); level = Piece(kind, text) }
                '-' -> here!!.more += text
                '@' -> here!!.from = text
                '>' -> here!!.note = text
                '=' -> here!!.why = text
                else -> { step(); now = Piece(kind, text) }
            }
        }
        unit()
        return units
    }

    private fun name(from: String, tongue: Tongue) = when (from) {
        "?" -> tongue.of("Unknown number", "Nachineko number", "नचिनेको नम्बर")
        "bank" -> tongue.of("Your bank", "Timro bank", "तपाईंको बैंक")
        "app" -> tongue.of("Your wallet app", "Timro wallet app", "तपाईंको वालेट एप")
        else -> from
    }

    private fun build(piece: Piece, tongue: Tongue): Step = piece.run {
        fun choose(look: Choose.Look, options: List<String> = more.toList()) = Choose(text, look, options, 0, why)
        val note = Note(name(from, tongue), note)
        when (kind) {
            'T' -> Teach(text, more.toList(), note)
            'S' -> Spot(if (note.flags.size == 1) tongue.of("Tap the red flag", "Khatara ko sabda thicha", "खतराको शब्द थिच्नुहोस्") else tongue.of("Tap ${note.flags.size} red flags", "${note.flags.size} khatara thicha", "${note.flags.size} खतरा थिच्नुहोस्"), note, why)
            'V', 'R' -> Choose(tongue.of("Scam or real?", "Scam ki asli?", "ठगी कि सक्कली?"), Choose.Look.VERDICT, listOf(tongue.of("Scam", "Scam", "ठगी"), tongue.of("Real", "Asli", "सक्कली")), if (kind == 'V') 0 else 1, why, note, true)
            'A' -> choose(Choose.Look.ACTION)
            'L' -> choose(Choose.Look.LINK)
            'P' -> choose(Choose.Look.PAY, more.map { it.replace('~', '|') })
            'Y', 'N' -> Choose(text, Choose.Look.TRUTH, listOf(tongue.of("True", "Sahi", "सही"), tongue.of("False", "Galat", "गलत")), if (kind == 'Y') 0 else 1, why, fixed = true)
            'C' -> Talk(tongue.of("What do you reply?", "Ke jawaf dine?", "के जवाफ दिने?"), name(text, tongue), more.chunked(4).map { (them, good, bad, wrong) -> Turn(them, good, bad, wrong) }, why)
            'M' -> Pairs(text, more.chunked(2).map { (a, b) -> a to b }, why)
            'O' -> Order(text, more.toList(), why)
            else -> error("$kind $text")
        }
    }
}
