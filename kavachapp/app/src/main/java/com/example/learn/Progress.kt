package com.example.learn

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

// What somebody has done so far, on this phone only.
data class Learned(
    // The best stars of every finished lesson.
    val stars: Map<String, Int> = emptyMap(),
    val xp: Int = 0,
    val streak: Int = 0,
    val best: Int = 0,
    val lastDay: Long = 0,
    val dayXp: Int = 0,
    val goal: Int = 20,
    val sound: Boolean = true,
    val buzz: Boolean = true,
    val timer: Boolean = false,
    val large: Boolean = false,
    // The language somebody chose for Learn. Until then it is the one of the app.
    val tongue: Tongue? = null,
    // Lessons that were started and not finished.
    val rounds: Map<String, Round> = emptyMap(),
) {
    fun isDone(lesson: Lesson) = lesson.id in stars
    fun isOpen(lesson: Lesson) = isDone(lesson) || Course.before(lesson)?.let(::isDone) ?: true
    // The first lesson that is not finished, or null at the very end.
    val next get() = Course.lessons.firstOrNull { !isDone(it) }
    fun xpOn(day: Long) = if (lastDay == day) dayXp else 0
    // A streak ends when a whole day was missed.
    fun streakOn(day: Long) = if (lastDay >= day - 1) streak else 0

    fun finish(lesson: Lesson, missed: Int, day: Long): Learned {
        return earn(reward(lesson, missed), day).copy(stars = stars + (lesson.id to maxOf(stars[lesson.id] ?: 0, Round.stars(missed))), rounds = rounds - lesson.id)
    }

    fun earn(gain: Int, day: Long): Learned {
        val run = when { lastDay == day -> maxOf(streak, 1); lastDay == day - 1 -> streak + 1; else -> 1 }
        return copy(xp = xp + gain, dayXp = xpOn(day) + gain, streak = run, best = maxOf(best, run), lastDay = day)
    }

    fun reward(lesson: Lesson, missed: Int) = if (isDone(lesson)) AGAIN else if (lesson.boss) 20 + 3 * (lesson.asked - missed) else 10 + 2 * (lesson.asked - missed)

    companion object {
        // A lesson that was finished before still gives a little.
        const val AGAIN = 5
    }
}

// Earned by doing something real. [unit] is the unit whose boss gives it.
enum class Badge(private val en: String, private val ro: String, private val ne: String, val unit: Int = 0) {
    FIRST("First Step", "Pahilo Kadam", "पहिलो कदम"),
    PERFECT("Clear Eye", "Tikho Aankha", "तीखो आँखा"),
    THREE("Three Days", "Tin Din", "तीन दिन"),
    U1("Calm Mind", "Shanta Man", "शान्त मन", 1),
    U2("Code Keeper", "Code Rakshak", "कोड रक्षक", 2),
    U3("Link Reader", "Link Padhne", "लिंक पढ्ने", 3),
    U4("Wallet Guard", "Wallet Rakshak", "वालेट रक्षक", 4),
    U5("Offer Checker", "Offer Jaachne", "अफर जाँच्ने", 5),
    U6("Family Shield", "Family Kavach", "परिवारको कवच", 6),
    U7("Lock Master", "Lock Master", "लक मास्टर", 7),
    U8("Rescuer", "Uddharak", "उद्धारक", 8),
    ;

    fun title(tongue: Tongue) = tongue.of(en, ro, ne)
    fun how(tongue: Tongue) = when (this) {
        FIRST -> tongue.of("Finish your first level", "Pahilo level sakau", "पहिलो तह सक्नुहोस्")
        PERFECT -> tongue.of("Finish with 3 stars", "3 star le sakau", "३ तारामा सक्नुहोस्")
        THREE -> tongue.of("Learn 3 days in a row", "3 din lagatar sika", "३ दिन लगातार सिक्नुहोस्")
        else -> tongue.of("Finish Unit $unit", "Unit $unit sakau", "एकाइ $unit सक्नुहोस्")
    }

    fun isEarned(by: Learned) = when (this) {
        FIRST -> by.stars.isNotEmpty()
        PERFECT -> by.stars.values.any { it == 3 }
        THREE -> by.best >= 3
        else -> "u${unit}boss" in by.stars
    }
}

// What the last screen of a lesson shows.
class Finish(val lesson: Lesson, val stars: Int, val xp: Int, val again: Boolean, val right: Int, val dayXp: Int, val goal: Int, val streak: Int, val opened: Lesson?, val badges: List<Badge>)

class LearnStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("learn", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        Learned(
            stars = prefs.getStringSet("stars", emptySet()).orEmpty().mapNotNull { line -> line.split('=').let { p -> p.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 3)?.takeIf { Course.lesson(p[0]) != null }?.let { p[0] to it } } }.toMap(),
            xp = prefs.getInt("xp", 0), streak = prefs.getInt("streak", 0), best = prefs.getInt("best", 0), lastDay = prefs.getLong("lastDay", 0), dayXp = prefs.getInt("dayXp", 0),
            goal = prefs.getInt("goal", 20), sound = prefs.getBoolean("sound", true), buzz = prefs.getBoolean("buzz", true), timer = prefs.getBoolean("timer", false), large = prefs.getBoolean("large", false), tongue = Tongue.entries.find { it.name == prefs.getString("tongue", null) },
            rounds = prefs.getStringSet(ROUNDS, emptySet()).orEmpty().mapNotNull(Round::read).associateBy { it.lesson },
        ),
    )
    val flow: StateFlow<Learned> = state.asStateFlow()
    val now get() = state.value
    private val ending = MutableStateFlow<Finish?>(null)
    // The lesson that was just finished, until its last screen is closed.
    val finish: StateFlow<Finish?> = ending.asStateFlow()

    @Synchronized
    fun update(change: (Learned) -> Learned) {
        val next = change(state.value)
        state.value = next
        prefs.edit {
            putStringSet("stars", next.stars.map { "${it.key}=${it.value}" }.toSet())
            putInt("xp", next.xp); putInt("streak", next.streak); putInt("best", next.best); putLong("lastDay", next.lastDay); putInt("dayXp", next.dayXp)
            putInt("goal", next.goal); putBoolean("sound", next.sound); putBoolean("buzz", next.buzz); putBoolean("timer", next.timer); putBoolean("large", next.large); putString("tongue", next.tongue?.name)
            putStringSet(ROUNDS, next.rounds.values.map(Round::write).toSet())
        }
    }

    // Picks an unfinished lesson up where it was left, or starts it.
    fun open(lesson: Lesson) {
        ending.value = null
        if (now.isOpen(lesson) && lesson.id !in now.rounds) restart(lesson)
    }

    fun restart(lesson: Lesson, last: Round? = null) {
        ending.value = null
        update { it.copy(rounds = it.rounds + (lesson.id to Round.start(lesson.id, lesson.steps, last))) }
    }

    fun answer(lesson: Lesson, turn: Int, right: Boolean) = move(lesson) { it.answer(turn, right, lesson.steps) }
    fun next(lesson: Lesson, turn: Int) = move(lesson) { it.next(turn, lesson.steps) }

    @Synchronized
    private fun move(lesson: Lesson, change: (Round) -> Round) {
        val round = now.rounds[lesson.id] ?: return
        val next = change(round)
        if (next == round) return
        if (!next.isDone(lesson.steps.size)) return update { it.copy(rounds = it.rounds + (lesson.id to next)) }
        val before = now
        val day = today()
        val missed = next.missed.size
        update { it.finish(lesson, missed, day) }
        ending.value = Finish(
            lesson, Round.stars(missed), before.reward(lesson, missed), before.isDone(lesson), lesson.asked - missed, now.xpOn(day), now.goal, now.streakOn(day),
            Course.after(lesson).takeIf { !before.isDone(lesson) }, Badge.entries.filter { it.isEarned(now) && !it.isEarned(before) },
        )
    }

    // The short "Scam or real?" quiz gives as much as a lesson that is played again.
    fun practise() = update { it.earn(Learned.AGAIN, today()) }

    fun close() { ending.value = null }
    // Forgets what was learned. The switches stay as they are.
    fun reset() { ending.value = null; update { Learned(goal = it.goal, sound = it.sound, buzz = it.buzz, timer = it.timer, large = it.large, tongue = it.tongue) } }

    companion object {
        // Levels that were half done before 3.0 had other questions, so they start again.
        private const val ROUNDS = "rounds3"
        @Volatile private var instance: LearnStore? = null
        internal var today: () -> Long = { LocalDate.now().toEpochDay() }

        fun get(context: Context) = instance ?: synchronized(this) { instance ?: LearnStore(context.applicationContext).also { instance = it } }
    }
}
