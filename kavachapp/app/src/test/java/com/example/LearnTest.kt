package com.example

import com.example.learn.Asked
import com.example.learn.Badge
import com.example.learn.Bit
import com.example.learn.Choose
import com.example.learn.Course
import com.example.learn.Learned
import com.example.learn.Order
import com.example.learn.Pairs
import com.example.learn.Round
import com.example.learn.Spot
import com.example.learn.Step
import com.example.learn.Talk
import com.example.learn.Teach
import com.example.learn.Tongue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

// The engine and the lessons, without a screen.
class LearnTest {
    // Plays a round. [wrong] says which steps are answered wrongly the first time. Returns
    // every question in the order it was asked.
    private fun play(steps: List<Step>, start: Round, wrong: Set<Int> = emptySet(), check: (Round) -> Unit = {}): Pair<Round, List<Int?>> {
        var round = start
        val asked = ArrayList<Int?>()
        var last = -1f
        while (!round.isDone(steps.size)) {
            assertTrue("Never backwards", round.progress(steps.size) >= last)
            last = round.progress(steps.size)
            val at = round.at(steps)
            asked += at
            if (at != null && steps[at] is Asked) {
                assertSame("No way on without an answer", round, round.next(round.turn, steps))
                val again = round.isAgain(steps.size)
                val told = round.answer(round.turn, again || at !in wrong, steps)
                assertNotEquals(round, told)
                assertSame("A second tap changes nothing", told, told.answer(told.turn, true, steps))
                assertSame(told, told.answer(told.turn, false, steps))
                round = told
            }
            check(round)
            val turn = round.turn
            round = round.next(turn, steps)
            assertEquals("One step at a time", turn + 1, round.turn)
            assertSame("A second tap on Continue does nothing", round, round.next(turn, steps))
        }
        assertEquals(1f, round.progress(steps.size))
        return round to asked
    }

    @Test fun nothingIsAskedTwiceInARoundAndMissedOnesComeBackOnce() {
        Course.lessons.forEach { lesson ->
            repeat(12) { n ->
                val questions = lesson.steps.indices.filter { lesson.steps[it] is Asked }
                val wrong = when (n % 4) { 0 -> emptySet(); 1 -> setOf(questions.random(Random(n))); 2 -> questions.shuffled(Random(n)).take(3).toSet(); else -> questions.toSet() }
                val (end, asked) = play(lesson.steps, Round.start(lesson.id, lesson.steps, random = Random(n)), wrong)
                assertEquals("Every step once first", lesson.steps.indices.toSet(), asked.take(lesson.steps.size).toSet())
                asked.zipWithNext().forEach { (a, b) -> assertNotEquals("${lesson.id}: the same question twice in a row", a, b) }
                assertEquals(wrong, end.missed.toSet())
                assertEquals("Each missed one comes back once", if (wrong.isEmpty()) lesson.steps.size else lesson.steps.size + 1 + wrong.size, asked.size)
                assertEquals(wrong, asked.drop(lesson.steps.size + 1).toSet())
            }
        }
    }

    @Test fun aNewRoundHasANewOrderAndNothingIsAskedBeforeItWasTaught() {
        Course.lessons.forEach { lesson ->
            var last = Round.start(lesson.id, lesson.steps, random = Random(1))
            repeat(20) {
                val next = Round.start(lesson.id, lesson.steps, last, Random(it))
                assertNotEquals(last.order(lesson.steps), next.order(lesson.steps))
                if (!lesson.boss) assertEquals("The card comes first", 0, next.order(lesson.steps).first())
                last = next
            }
        }
    }

    @Test fun aSavedRoundContinuesAtTheSamePlace() {
        val lesson = Course.lessons.first()
        play(lesson.steps, Round.start(lesson.id, lesson.steps), setOf(2, 4)) { assertEquals(it, Round.read(it.write())) }
        listOf("", "x|1|0||", "u1l1|1|99||", "u1l1|1|3|77|", "u1l1|a|3||").forEach { assertEquals(it, null, Round.read(it)) }
    }

    @Test fun levelsOpenOneAfterAnother() {
        var me = Learned()
        Course.lessons.forEachIndexed { i, lesson ->
            assertEquals(lesson, me.next)
            assertEquals("Only one more is open", i + 1, Course.lessons.count(me::isOpen))
            if (lesson.boss) assertFalse(Badge.entries.first { it.unit == lesson.unit }.isEarned(me))
            me = me.finish(lesson, 0, 20_000)
            if (lesson.boss) assertTrue(Badge.entries.first { it.unit == lesson.unit }.isEarned(me))
        }
        assertEquals(null, me.next)
        assertEquals(48, me.stars.size)
    }

    @Test fun whatIsOpenIsTheSameInEveryLanguage() {
        val me = Learned().finish(Course.lessons[0], 0, 100)
        Tongue.entries.forEach { tongue ->
            assertEquals(tongue.label, listOf("u1l1", "u1l2"), Course.units(tongue).flatMap { it.lessons }.filter(me::isOpen).map { it.id })
            assertEquals("u1l3", Course.after(Course.lesson("u1l2", tongue)!!)!!.id)
        }
    }

    @Test fun xpStarsAndStreak() {
        val (first, second) = Course.lessons
        var me = Learned().finish(first, 0, 100)
        assertEquals(20, me.xp); assertEquals(3, me.stars[first.id]); assertEquals(1, me.streakOn(100))
        me = me.finish(first, 4, 100)
        assertEquals("Less for playing again", 25, me.xp); assertEquals("The best stars stay", 3, me.stars[first.id]); assertEquals(25, me.xpOn(100))
        me = me.finish(second, 2, 101)
        assertEquals(2, me.stars[second.id]); assertEquals(2, me.streakOn(101)); assertEquals(16, me.xpOn(101))
        assertEquals("Still alive the day after", 2, me.streakOn(102)); assertEquals(0, me.xpOn(102))
        assertEquals("Gone after a missed day", 0, me.streakOn(103))
        assertFalse(Badge.THREE.isEarned(me))
        assertTrue(Badge.THREE.isEarned(me.finish(second, 0, 102)))
        me = me.finish(second, 5, 110)
        assertEquals(1, me.streakOn(110)); assertEquals(1, Round.stars(5))
    }

    @Test fun everyLevelHasRealContent() {
        assertEquals(8, Course.units.size)
        val kinds = HashSet<String>()
        Course.units.forEach { unit ->
            assertEquals(6, unit.lessons.size)
            assertEquals(1, unit.lessons.count { it.boss })
            assertTrue(unit.lessons.last().boss)
        }
        val prompts = HashMap<String, String>()
        Course.lessons.forEach { lesson ->
            val id = "${lesson.id} ${lesson.title}"
            if (lesson.boss) assertTrue(id, lesson.asked in 5..6) else { assertTrue("$id ${lesson.steps.size}", lesson.steps.size in 6..8); assertTrue(id, lesson.steps.first() is Teach) }
            assertTrue("$id is varied", lesson.steps.map { if (it is Choose) it.look.name else it.javaClass.simpleName }.toSet().size >= if (lesson.boss) 3 else 4)
            lesson.steps.forEach { step ->
                kinds += if (step is Choose) step.look.name else step.javaClass.simpleName
                when (step) {
                    is Teach -> {}
                    is Spot -> { assertTrue(id, step.note.flags.size in 1..3 && step.note.bits.any { it.kind == Bit.Kind.DECOY }); assertFalse(step.right(emptySet())); assertTrue(step.right(step.note.flags)) }
                    is Choose -> {
                        if (step.look == Choose.Look.VERDICT) assertEquals("$id: ${step.note!!.text}", step.right == 0, step.note!!.flags.isNotEmpty())
                        if (step.look == Choose.Look.PAY) step.options.forEach { assertEquals(2, it.split('|').size) }
                    }
                    is Talk -> assertTrue(id, step.turns.size in 2..4)
                    is Pairs -> assertEquals(id, 3, step.pairs.size)
                    is Order -> assertTrue(id, step.steps.size in 3..4)
                }
                if (step is Asked) { val key = when (step) { is Choose -> step.ask + step.note?.text + step.options.joinToString().takeIf { step.look.name in "LINK PAY" }; is Spot -> step.note.text; is Talk -> step.turns.first().them; else -> step.ask }; prompts.put(key, id)?.let { throw AssertionError("Asked twice: $key in $it and $id") } }
            }
        }
        assertEquals("Every kind of step is used", 10, kinds.size)
        val verdicts = Course.lessons.flatMap { it.steps }.filterIsInstance<Choose>().filter { it.look == Choose.Look.VERDICT }
        assertTrue("Enough honest examples: ${verdicts.count { it.right == 1 }} of ${verdicts.size}", verdicts.count { it.right == 1 } * 5 >= verdicts.size * 2)
        val truths = Course.lessons.flatMap { it.steps }.filterIsInstance<Choose>().filter { it.look == Choose.Look.TRUTH }
        println("TOOK steps ${Course.lessons.sumOf { it.steps.size }}, questions ${Course.lessons.sumOf { it.asked }}, honest ${verdicts.count { it.right == 1 }}/${verdicts.size}, true ${truths.count { it.right == 0 }}/${truths.size}")
        val acts = Course.lessons.flatMap { it.steps }.filterIsInstance<Choose>().filter { it.look == Choose.Look.ACTION }
        println("TOOK right answer is the longest in ${acts.count { a -> a.options[0].length > a.options.drop(1).maxOf { it.length } }} of ${acts.size}")
    }

    // Short enough to read at a glance, and the same level in every language.
    @Test fun allThreeLanguagesSayTheSameInFewWords() {
        fun count(text: String) = text.split(' ').count { it.any(Char::isLetterOrDigit) }
        val wrong = ArrayList<String>()
        Tongue.entries.forEach { tongue ->
            assertEquals(48, Course.units(tongue).sumOf { it.lessons.size })
            Course.units(tongue).forEachIndexed { u, unit ->
                fun check(id: String, what: String, text: String, most: Int) {
                    if (text.isBlank() || text.any { it in "[]{}|" }) wrong += "$id $tongue $what: '$text'"
                    if (count(text) > most) wrong += "$id $tongue $what has ${count(text)} words: $text"
                    val nepali = text.any { it in 'ऀ'..'ॿ' }
                    if (tongue != Tongue.NE && nepali) wrong += "$id $tongue $what is mixed: $text"
                    if (tongue == Tongue.NE && what in setOf("title", "line", "why", "ask") && !nepali) wrong += "$id $what is not Nepali: $text"
                }
                check("u${u + 1}", "title", unit.title, 4)
                unit.lessons.forEachIndexed { l, lesson ->
                    val english = Course.units[u].lessons[l]
                    val id = lesson.id
                    assertEquals(english.id, id); assertEquals(english.boss, lesson.boss); assertEquals(english.steps.size, lesson.steps.size)
                    check(id, "title", lesson.title, 4)
                    lesson.steps.zip(english.steps).forEach { (step, en) ->
                        assertEquals(id, en.javaClass, step.javaClass)
                        if (step is Asked) { check(id, "ask", step.ask, 12); check(id, "why", step.why, 12) }
                        when (step) {
                            is Teach -> { check(id, "title", step.title, 4); if (step.lines.size != 2) wrong += "$id ${step.title}: ${step.lines.size} lines"; step.lines.forEach { check(id, "line", it, 9) }; check(id, "note", step.demo.text, 15) }
                            is Spot -> { check(id, "note", step.note.text, 15); assertEquals("$id $tongue ${step.note.text}", (en as Spot).note.flags.size, step.note.flags.size) }
                            is Choose -> {
                                en as Choose
                                assertEquals(en.right, step.right); assertEquals(en.look, step.look); assertEquals(id, en.options.size, step.options.toSet().size)
                                if (step.look != Choose.Look.PAY) step.options.forEach { check(id, "option", it, 7) }
                                step.note?.let { check(id, "note", it.text, 16); assertEquals("$id $tongue ${it.text}", en.note!!.flags.size, it.flags.size) }
                            }
                            is Talk -> { assertEquals((en as Talk).turns.size, step.turns.size); step.turns.forEach { check(id, "them", it.them, 9); check(id, "good", it.good, 8); check(id, "bad", it.bad, 8); check(id, "ifBad", it.ifBad, 9); if (it.good == it.bad) wrong += "$id same reply ${it.good}" } }
                            is Pairs -> { step.pairs.forEach { check(id, "pair", it.first, 5); check(id, "pair", it.second, 5) }; if ((step.pairs.map { it.first } + step.pairs.map { it.second }).toSet().size != 6) wrong += "$id $tongue pairs repeat: ${step.pairs}" }
                            is Order -> { assertEquals((en as Order).steps.size, step.steps.toSet().size); step.steps.forEach { check(id, "step", it, 6) } }
                        }
                    }
                }
            }
        }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }

    @Test fun theRightOptionIsNotAlwaysInTheSamePlace() {
        val lesson = Course.lessons.first()
        val at = lesson.steps.indexOfFirst { it is Choose && !it.fixed }
        val step = lesson.steps[at] as Choose
        assertEquals(setOf(0, 1, 2), (1..40).map { Round(lesson.id, it.toLong()).options(step, at).indexOf(step.right) }.toSet())
        val list = listOf(0, 1, 2)
        repeat(50) { assertNotEquals("Never given in the right order", list, Round("x", it.toLong()).mixed(list, 3)) }
    }
}
