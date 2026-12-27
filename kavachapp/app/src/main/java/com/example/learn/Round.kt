package com.example.learn

import kotlin.random.Random

// One try at a list of steps. It never changes: every answer gives a new round, so it can be
// saved and picked up at the same place. The order comes from [seed]. A question that was
// missed comes back once, at the very end, after a card in between, so the same question is
// never asked twice in a row.
data class Round(val lesson: String, val seed: Long, val turn: Int = 0, val missed: List<Int> = emptyList(), val said: Boolean? = null) {
    // Every step once. Questions are mixed, but only between two teach cards, so nothing is
    // asked before it was taught.
    fun order(steps: List<Step>): List<Int> {
        val mix = Random(seed)
        val out = ArrayList<Int>()
        val run = ArrayList<Int>()
        fun flush() { out += run.shuffled(mix); run.clear() }
        steps.forEachIndexed { i, step -> if (step is Asked) run += i else { flush(); out += i } }
        flush()
        return out
    }

    private fun end(size: Int) = if (missed.isEmpty()) size else size + 1 + missed.size
    fun isDone(size: Int) = turn >= end(size)
    // The card that says which questions come back.
    fun isBreak(size: Int) = missed.isNotEmpty() && turn == size
    fun isAgain(size: Int) = missed.isNotEmpty() && turn > size
    fun at(steps: List<Step>): Int? = when {
        isDone(steps.size) || isBreak(steps.size) -> null
        turn < steps.size -> order(steps)[turn]
        else -> missed[turn - steps.size - 1]
    }

    // Only the first answer to the question on screen counts. [on] is the turn it was given in,
    // so a second tap does nothing.
    fun answer(on: Int, right: Boolean, steps: List<Step>): Round {
        val at = at(steps)
        if (on != turn || said != null || at == null || steps[at] !is Asked) return this
        return copy(said = right, missed = if (right || turn >= steps.size) missed else missed + at)
    }

    fun next(on: Int, steps: List<Step>): Round {
        if (on != turn || isDone(steps.size) || (said == null && at(steps)?.let { steps[it] is Asked } == true)) return this
        return copy(turn = turn + 1, said = null)
    }

    // From 0 to 1. It moves forward once for each step and never back.
    fun progress(size: Int): Float {
        if (isDone(size)) return 1f
        val passed = turn + if (said != null) 1 else 0
        return if (turn < size) .9f * passed / size else if (turn == size) .9f else .9f + .1f * (passed - size - 1) / missed.size
    }

    // The options of a choice in this round's order.
    fun options(step: Choose, at: Int): List<Int> = step.options.indices.toList().let { if (step.fixed) it else it.shuffled(Random(seed * 31 + at)) }
    fun <V> mixed(list: List<V>, at: Int): List<V> {
        val mix = Random(seed * 37 + at)
        repeat(8) { list.shuffled(mix).let { if (it != list) return it } }
        return list.reversed()
    }

    fun write() = listOf(lesson, seed, turn, missed.joinToString("."), said ?: "").joinToString("|")

    companion object {
        // Tests make this predictable.
        internal var luck: Random = Random.Default

        // A new order, different from [last] where that is possible.
        fun start(lesson: String, steps: List<Step>, last: Round? = null, random: Random = luck): Round {
            var round = Round(lesson, random.nextLong())
            val before = last?.order(steps)
            repeat(20) { if (round.order(steps) == before) round = Round(lesson, random.nextLong()) }
            return round
        }

        fun parse(text: String): Round? = runCatching {
            val part = text.split('|')
            Round(part[0], part[1].toLong(), part[2].toInt(), part[3].split('.').filter(String::isNotEmpty).map(String::toInt), part[4].toBooleanStrictOrNull())
        }.getOrNull()

        // A saved round of a lesson, or null when it no longer fits.
        fun read(text: String): Round? = parse(text)?.takeIf { round ->
            val size = Course.lesson(round.lesson)?.steps?.size ?: return null
            round.turn in 0..round.end(size) && round.missed.all { it in 0 until size }
        }

        fun stars(missed: Int) = when (missed) { 0 -> 3; 1, 2 -> 2; else -> 1 }
    }
}
