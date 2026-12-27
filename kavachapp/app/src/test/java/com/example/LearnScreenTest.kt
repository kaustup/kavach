package com.example

import android.provider.Settings.Global
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.Settings
import com.example.learn.Asked
import com.example.learn.Bit
import com.example.learn.Choose
import com.example.learn.Course
import com.example.learn.LearnStore
import com.example.learn.Learned
import com.example.learn.Lesson
import com.example.learn.Order
import com.example.learn.Pairs
import com.example.learn.Round
import com.example.learn.Spot
import com.example.learn.Talk
import com.example.learn.Teach
import com.example.learn.Tongue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Learn as a person uses it: tapping through whole levels in the real app.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class LearnScreenTest : AppBase() {
    private val store get() = LearnStore.get(context)
    private fun press(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).onLast().let { node -> runCatching { node.performScrollTo() }; node.performClick() }.let {}
    // Taps an answer, never a button that happens to have the same word on it.
    private fun pick(text: String) = compose.onNode(hasText(text) and androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton)).let { node -> runCatching { node.performScrollTo() }; node.performClick() }.let {}
    private fun foot(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).onLast().performClick().let {}

    // Taps the answer of the step that is on screen.
    private fun solve(lesson: Lesson, right: Boolean) {
        val round = store.now.rounds.getValue(lesson.id)
        val at = round.at(lesson.steps)!!
        when (val step = lesson.steps[at]) {
            is Teach -> return foot("Got it")
            is Choose -> {
                compose.onAllNodes(hasText("Check") and hasClickAction()).onLast().assertIsNotEnabled()
                val option = step.options[if (right) step.right else step.options.indices.first { it != step.right }]
                // Payment cards show a name and an amount. One of the two is different.
                pick(option.split('|').first { part -> step.options.count { part in it.split('|') } == 1 })
            }
            is Spot -> step.note.bits.filter { if (right) it.kind == Bit.Kind.FLAG else it.kind == Bit.Kind.DECOY }.forEach { press(it.text) }
            is Order -> (if (right) step.steps else step.steps.reversed()).forEach(::pick)
            is Pairs -> {
                if (!right) { press(step.pairs[0].first); press(step.pairs[1].second) }
                step.pairs.forEach { compose.onAllNodes(hasText(it.first) and hasClickAction()).onFirst().also { node -> runCatching { node.performScrollTo() } }.performClick(); press(it.second) }
            }
            is Talk -> { step.turns.forEach { pick(if (right) it.good else it.bad); compose.waitForIdle() }; return foot("Check") }
        }
        runCatching { compose.onAllNodes(hasText("Check") and hasClickAction()).onLast().assertIsEnabled() }.onFailure { throw AssertionError("${lesson.id} step $at right=$right: ${lesson.steps[at]}", it) }
        foot("Check")
    }

    // Plays a level to its end. The steps in [wrong] are missed the first time.
    private fun play(lesson: Lesson, wrong: Set<Int> = emptySet()) {
        while (store.now.rounds[lesson.id] != null) {
            val round = store.now.rounds.getValue(lesson.id)
            val at = round.at(lesson.steps)
            if (at == null) { waitFor("Try again"); foot("Try again") } else {
                val right = round.isAgain(lesson.steps.size) || at !in wrong
                solve(lesson, right)
                if (lesson.steps[at] is Asked) {
                    compose.waitForIdle()
                    assertEquals("${lesson.id} step $at", right, store.now.rounds.getValue(lesson.id).said)
                    compose.onNodeWithText(if (right) "Correct!" else "Not quite", substring = true).assertExists()
                    foot("Continue")
                }
            }
            compose.waitForIdle()
        }
    }

    private fun learn(me: Learned = Learned()) {
        LearnStore.today = { 20_000 }
        store.update { me }
        start(Settings(onboarded = true))
        tap("Learn")
        compose.waitForIdle()
    }

    // As if everything before this level was finished.
    private fun upTo(id: String, stars: (Int) -> Int = { 3 - it % 3 }) = Course.lessons.takeWhile { it.id != id }.let { done ->
        Learned(stars = done.mapIndexed { i, l -> l.id to stars(i) }.toMap(), xp = done.size * 21, streak = 4, best = 4, lastDay = 20_000, dayXp = 14)
    }

    private fun show(name: String) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(2500); picture(name); found += cut(name) }
    private val found = mutableListOf<String>()
    @org.junit.After fun nothingIsCut() = assertEquals("", found.joinToString("\n"))

    @Test fun theFirstLevelFromTheTabToTheStars() {
        learn()
        show("learn-path-start")
        val first = Course.lessons[0]
        compose.onAllNodes(hasText("Start") and hasClickAction()).onFirst().performClick()
        waitFor("Got it")
        show("learn-teach")
        play(first, setOf(3))
        waitFor("Level complete!")
        show("learn-finish")
        compose.onNodeWithText("+18 XP").assertExists()
        assertEquals(mapOf("u1l1" to 2), store.now.stars)
        assertEquals(18, store.now.xp)
        assertEquals(1, store.now.streak)
        assertEquals("The next level is open", listOf("u1l1", "u1l2"), Course.lessons.filter(store.now::isOpen).map { it.id })
        foot("Next level")
        waitFor(( Course.lessons[1].steps[0] as Teach).title)
        // Closing keeps the place.
        foot("Got it"); compose.waitForIdle()
        val at = store.now.rounds.getValue("u1l2")
        compose.onNodeWithContentDescription("Close. Your place is saved.").performClick()
        waitFor(Course.lessons[1].title)
        // Android stops the app and it starts again: everything is read from the phone.
        scenario.close()
        LearnStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        start(Settings(onboarded = true))
        assertEquals(18, store.now.xp)
        assertEquals(at, store.now.rounds.getValue("u1l2"))
        tap("Learn")
        compose.onAllNodesWithText("Continue").onFirst().assertExists()
        compose.onAllNodesWithText("Continue").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText((Course.lessons[1].steps[at.at(Course.lessons[1].steps)!!] as Asked).ask).assertExists()
    }

    @Test fun missedQuestionsComeBackAndPlayingAgainGivesLess() {
        val lesson = Course.lessons[1]
        learn(upTo("u1l2") .copy(xp = 0, dayXp = 0))
        model { it.target = "lesson/u1l2" }
        waitFor("Got it")
        play(lesson, setOf(1, 2, 5))
        waitFor("Level complete!")
        assertEquals(1, store.now.stars["u1l2"])
        assertEquals(14, store.now.xp)
        press("Again")
        waitFor("Got it")
        play(lesson)
        waitFor("Well practised!")
        assertEquals(3, store.now.stars["u1l2"])
        assertEquals("5 for playing again", 19, store.now.xp)
    }

    @Test fun theBossOpensTheNextUnit() {
        learn(upTo("u1boss"))
        assertTrue(!store.now.isOpen(Course.units[1].lessons[0]))
        val boss = Course.lesson("u1boss")!!
        store.update { it.copy(timer = true) }
        model { it.target = "lesson/u1boss" }
        compose.waitUntil(8000) { listOf("Stay calm.", "Take your time.").any { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() } }
        show("learn-boss")
        play(boss)
        waitFor("Unit 1 complete!")
        compose.onNodeWithText("Next: ${Course.units[1].lessons[0].title}").assertExists()
        show("learn-boss-finish")
        assertTrue(store.now.isOpen(Course.units[1].lessons[0]))
        compose.onNodeWithText("Calm Mind").assertExists()
    }

    private fun playUnit(number: Int) {
        val unit = Course.units[number - 1]
        learn(upTo(unit.lessons[0].id))
        Global.putFloat(context.contentResolver, Global.ANIMATOR_DURATION_SCALE, 0f)
        unit.lessons.forEachIndexed { i, lesson ->
            model { it.target = "lesson/${lesson.id}" }
            compose.waitUntil(8000) { compose.waitForIdle(); lesson.id in store.now.rounds }
            compose.waitForIdle()
            // Every question of every level is answered through the screen, some of them wrongly first.
            play(lesson, lesson.steps.indices.filter { lesson.steps[it] is Asked && (it + i) % 3 == 0 }.toSet())
            assertTrue(lesson.id, store.now.isDone(lesson))
            press("Back")
            compose.waitForIdle()
        }
        Global.putFloat(context.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f)
    }
    @Test fun unit1() = playUnit(1)
    @Test fun unit2() = playUnit(2)
    @Test fun unit3() = playUnit(3)
    @Test fun unit4() = playUnit(4)
    @Test fun unit5() = playUnit(5)
    @Test fun unit6() = playUnit(6)
    @Test fun unit7() = playUnit(7)
    @Test fun unit8() = playUnit(8)

    @Test fun lockedLevelsSayWhatToDoFirst() {
        learn(upTo("u1l3"))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Unit 1, level 5", substring = true))
        compose.onNodeWithContentDescription("Unit 1, level 5", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitFor("Go there")
        show("learn-locked")
        foot("Go there")
        waitFor("Start")
        show("learn-level-card")
        foot("Close"); compose.waitForIdle()
        model { it.target = "lesson/u5l1" }
        compose.waitForIdle()
        assertNull("A locked level does not start", store.now.rounds["u5l1"])
    }

    @Test fun resetInTheOptions() {
        learn(upTo("u2l3"))
        compose.onNodeWithContentDescription("Learn options").performClick()
        waitFor("Daily goal")
        show("learn-options")
        press("40"); press("Reset progress"); press("Delete all progress?")
        compose.waitForIdle()
        assertEquals(Learned(goal = 40), store.now)
    }

    @Test @Config(sdk = [36], qualifiers = "w411dp-h2600dp-hdpi") fun pathPictures() {
        learn(upTo("u2l4"))
        show("learn-path-long")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Unit 8, boss", substring = true))
        show("learn-path-bottom")
    }

    @Test fun pathOnAPhone() {
        learn(upTo("u2l3"))
        show("learn-path")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Unit 1, boss", substring = true))
        show("learn-path-boss")
    }

    // One picture of each kind of step, before and after the answer.
    private fun steps(tag: String, ids: List<Pair<String, (Any) -> Boolean>>, right: Boolean = true) {
        ids.forEach { (id, wanted) ->
            val lesson = Course.lesson(id)!!
            val at = lesson.steps.indexOfFirst { wanted(it) }
            val round = Round(id, 5).let { it.copy(turn = it.order(lesson.steps).indexOf(at)) }
            store.update { it.copy(rounds = mapOf(id to round), stars = it.stars + upTo(id).stars) }
            model { it.target = "lesson/$id" }
            compose.waitForIdle()
            val name = "learn-$tag-${lesson.steps[at].let { if (it is Choose) it.look.name.lowercase() else it.javaClass.simpleName.lowercase() }}"
            show(name)
            solve(lesson, right)
            show("$name-told")
            compose.onNodeWithContentDescription("Close. Your place is saved.").performClick()
            compose.waitForIdle()
        }
    }
    private val kinds: List<Pair<String, (Any) -> Boolean>> = listOf(
        "u2l2" to { it is Spot }, "u1l1" to { it is Choose && it.look == Choose.Look.VERDICT }, "u2l1" to { it is Choose && it.look == Choose.Look.ACTION },
        "u3l1" to { it is Choose && it.look == Choose.Look.LINK }, "u3l4" to { it is Choose && it.look == Choose.Look.PAY }, "u6l1" to { it is Choose && it.look == Choose.Look.TRUTH },
        "u2l3" to { it is Talk }, "u2l5" to { it is Pairs }, "u8l2" to { it is Order },
    )
    @Test fun stepPictures() { learn(); steps("ok", kinds) }
    @Test fun wrongPictures() { learn(); steps("no", kinds, false) }
    @Test @Config(sdk = [36], qualifiers = "w320dp-h568dp-xhdpi") fun largeTextOnASmallPhone() {
        RuntimeEnvironment.setFontScale(1.6f)
        learn(upTo("u1l4").copy(large = false))
        show("learn-big-path")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Unit 1, level 4", substring = true))
        show("learn-big-trail")
        steps("big", kinds, false)
        play(Course.lessons[3].also { l -> model { it.target = "lesson/${l.id}" }; compose.waitUntil(8000) { compose.waitForIdle(); l.id in store.now.rounds }; compose.waitForIdle(); show("learn-big-teach") })
        waitFor("Well practised!")
        show("learn-big-finish")
        RuntimeEnvironment.setFontScale(1f)
    }

    // The same level in each language and both themes: the path, a card, a question and what is
    // said about the answer.
    private fun inEach(skin: com.example.data.Skin, tag: String) {
        LearnStore.today = { 20_000 }
        store.update { upTo("u1l3") }
        start(Settings(onboarded = true, skin = skin)); tap("Learn"); compose.waitForIdle()
        val said = mapOf(Tongue.EN to "Continue", Tongue.RO to "Agadi badha", Tongue.NE to "अगाडि बढ्नुहोस्")
        Tongue.entries.forEach { tongue ->
            compose.onNodeWithText(tongue.label).performClick()
            compose.waitForIdle()
            assertEquals(tongue, store.now.tongue)
            show("say-$tag-${tongue.name}-path")
            val lesson = Course.lesson("u1l3", tongue)!!
            val at = lesson.steps.indexOfFirst { it is Choose && it.look == Choose.Look.ACTION }
            for (turn in listOf(0, at)) {
                store.update { it.copy(rounds = mapOf("u1l3" to Round("u1l3", 5).let { r -> r.copy(turn = r.order(lesson.steps).indexOf(turn)) })) }
                model { it.target = "lesson/u1l3" }
                compose.waitForIdle()
                val step = lesson.steps[turn]
                compose.onNodeWithText(if (step is Teach) step.title else (step as Asked).ask).assertExists()
                show("say-$tag-${tongue.name}-$turn")
                if (step is Choose) {
                    pick(step.options[0])
                    foot(tongue.of("Check", "Check gara", "जाँच्नुहोस्"))
                    compose.onNodeWithText(step.why).assertExists()
                    compose.onNodeWithText(said.getValue(tongue)).assertExists()
                    show("say-$tag-${tongue.name}-told")
                }
                compose.onNodeWithContentDescription(tongue.of("Close. Your place is saved.", "Banda. Thau save hunchha.", "बन्द। ठाउँ सेभ हुन्छ।")).performClick()
                compose.waitForIdle()
            }
        }
        store.reset()
        assertEquals("The language stays", Tongue.NE, store.now.tongue)
    }
    @Test @Config(sdk = [36], qualifiers = "w360dp-h740dp-xhdpi") fun threeLanguagesLight() = inEach(com.example.data.Skin.LIGHT, "light")
    @Test @Config(sdk = [36], qualifiers = "w360dp-h740dp-xhdpi") fun threeLanguagesDark() = inEach(com.example.data.Skin.DARK, "dark")
    @Test @Config(sdk = [36], qualifiers = "w360dp-h740dp-xhdpi") fun threeLanguagesWithLargeText() { RuntimeEnvironment.setFontScale(1.3f); inEach(com.example.data.Skin.LIGHT, "large"); RuntimeEnvironment.setFontScale(1f) }

    @Test fun learnFollowsTheAppUntilSomebodyChooses() {
        LearnStore.today = { 20_000 }
        start(Settings(onboarded = true, lang = com.example.data.Lang.NE)); tap("सिक्ने"); compose.waitForIdle()
        compose.onNodeWithText(Course.units(Tongue.NE)[0].title).assertExists()
        assertNull(store.now.tongue)
        compose.onNodeWithText("Roman Nepali").performClick(); compose.waitForIdle()
        compose.onNodeWithText(Course.units(Tongue.RO)[0].title).assertExists()
        assertEquals(Tongue.RO, store.now.tongue)
    }

    @Test fun theBreakCard() {
        learn()
        val lesson = Course.lessons[0]
        store.update { it.copy(rounds = mapOf("u1l1" to Round("u1l1", 5, lesson.steps.size, listOf(2, 3)))) }
        model { it.target = "lesson/u1l1" }
        waitFor("Try again")
        show("learn-break")
    }

    // Right, wrong, the end of a level and the way on to the next one, as they move.
    private fun answerFilm(skin: com.example.data.Skin, tag: String) {
        LearnStore.today = { 20_000 }
        store.update { upTo("u1l2").copy(dayXp = 4) }
        start(Settings(onboarded = true, skin = skin)); tap("Learn"); compose.waitForIdle()
        val lesson = Course.lesson("u1l2")!!
        model { it.target = "lesson/u1l2" }; compose.waitUntil(8000) { compose.waitForIdle(); "u1l2" in store.now.rounds }
        val asked = lesson.steps.indices.filter { lesson.steps[it] is Asked }
        val shown = mutableSetOf<Boolean>()
        while (store.now.rounds["u1l2"] != null) {
            val round = store.now.rounds.getValue("u1l2")
            val at = round.at(lesson.steps)
            if (at == null) { foot("Try again"); compose.waitForIdle(); continue }
            val right = round.isAgain(lesson.steps.size) || at != asked[1]
            solve(lesson, right)
            if (lesson.steps[at] !is Asked) { compose.waitForIdle(); continue }
            if (shown.add(right)) film("$tag-learn-${if (right) "right" else "wrong"}", 36)
            compose.waitForIdle()
            foot("Continue")
            if (store.now.rounds["u1l2"] == null) film("$tag-learn-end", 62)
            compose.waitForIdle()
        }
        foot("Back")
        film("$tag-learn-path", 48)
    }
    @Test fun filmLight() = answerFilm(com.example.data.Skin.LIGHT, "light")
    @Test fun filmDark() = answerFilm(com.example.data.Skin.DARK, "dark")
}
