package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.ListeningMode
import io.github.ares_wjd.nihongo.study.MatchPick
import io.github.ares_wjd.nihongo.study.MatchSide
import io.github.ares_wjd.nihongo.ui.app.Screen
import io.github.ares_wjd.nihongo.words.MeaningText
import io.github.ares_wjd.nihongo.words.TOPICS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** 자유 연습의 짝 맞추기. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class MatchScreenTest : AppScreens() {
    private val all = TOPICS.toSet()
    private val board get() = model!!.match.value!!.board
    private fun word(id: Int) = app.graph.book[id]!!

    private fun start(topics: Int = 11, learned: IntRange = 1..60) {
        learned.forEach { save(it, today + 3 + it % 4) }
        open()
        tap("자유 연습")
        tap("짝 맞추기")
        model!!.topics.value!!.filter { it.words > 0 }.take(topics).forEach { tap("${it.topic} ${it.words}") }
        tap("연습 시작")
        assertEquals(Screen.Match, model!!.screens.value.last())
    }

    private fun tapWord(id: Int) { rule.onAllNodes(hasText(word(id).word) and hasClickAction())[0].performScrollTo().performClick(); rule.waitForIdle() }
    private fun tapMeaning(id: Int) { rule.onNode(hasText(word(id).meanings.first()) and hasClickAction()).performScrollTo().performClick(); rule.waitForIdle() }

    @Test
    fun `다섯 쌍을 이으면 소리가 나고 기록과 복습 날짜는 그대로다`() {
        start()
        val store = app.graph.store
        fun records() = Triple(store.allStates(), store.answers(today - 9..today + 9, AnswerSource.PRACTICE) + store.answers(today - 9..today + 9, AnswerSource.STUDY), store.day(today))
        val before = records()
        val first = board.words
        assertEquals(5, first.size)

        // 틀리면 잠깐 표시하고 저절로 지워진다.
        rule.mainClock.autoAdvance = false
        tapWord(first[0])
        rule.mainClock.advanceTimeByFrame()
        rule.onAllNodes(hasText(word(first[0]).word) and hasClickAction())[0].assertIsSelected()
        tapMeaning(first[1])
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("짝이 아니에요. 다시 골라 보세요").assertExists()
        assertEquals(emptyList<String>(), app.speaker.spoken)
        rule.saveScreen("match_wrong")
        rule.mainClock.advanceTimeBy(1_000)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("일본어와 뜻을 하나씩 눌러 이으세요").assertExists()
        assertEquals(null, board.wrong)

        for (id in first) { tapMeaning(id); tapWord(id) }
        assertEquals(first.map { word(it).kana }, app.speaker.spoken)
        rule.onAllNodes(hasText(word(first[0]).word) and hasClickAction())[0].assertIsNotEnabled()
        rule.onNodeWithText("다 이었어요").assertExists()
        rule.onNodeWithText("1번").assertExists()
        rule.saveScreen("match_done")

        tap("한 판 더")
        assertTrue(board.words.none { it in first })
        assertEquals(emptySet<Int>(), board.matched)
        for (id in board.words) { tapWord(id); tapMeaning(id) }
        tap("마치기")
        assertEquals(1, model!!.screens.value.size)
        assertEquals(before, records())
    }

    @Test
    fun `못 듣는 날에는 이어도 소리가 나지 않는다`() {
        for (mode in listOf(ListeningMode.LATER, ListeningMode.SKIP)) {
            app.graph.store.saveListeningMode(today, mode)
            if (model == null) start() else { model!!.startMatch(all); rule.waitForIdle() }
            for (id in board.words) { tapWord(id); tapMeaning(id) }
            assertTrue(board.done)
            assertEquals(emptyList<String>(), app.speaker.spoken)
        }
    }

    @Test
    fun `뜻이나 비슷한말이 겹치는 단어는 한 판에 없고 배운 단어만 나온다`() {
        val every = app.graph.book.orderedIds
        val learned = every.filter { it % 3 != 0 }
        learned.forEach { save(it, today + 5) }
        save(1, today) // 오늘 복습이 남은 단어
        open()
        model!!.startMatch(all)
        rule.waitForIdle()
        repeat(120) {
            assertEquals(5, board.words.size)
            assertTrue(board.words.all { it in learned && it != 1 })
            val meanings = board.words.map { id -> word(id).accepted.map(MeaningText::normalize).toSet() }
            for (i in meanings.indices) for (j in 0 until i) assertEquals(emptySet<String>(), meanings[i] intersect meanings[j])
            for (id in board.words) MatchSide.entries.forEach { model!!.pickMatch(MatchPick(it, id)) }
            model!!.nextMatch()
        }
        // 네(はい)와 넷(四)처럼 겹치는 짝이 자료에 정말 있다.
        assertTrue(every.any { a -> (1 until a).any { b -> app.graph.book.judge.sharesMeaning(a, b) } })
    }

    @Test
    fun `단어가 하나뿐이면 시작할 수 없고, 문제 풀기는 그대로다`() {
        save(1, today + 3)
        open()
        tap("자유 연습")
        rule.onNodeWithText("맞혀도 복습 날짜는 그대로, 틀린 단어만 내일 다시").assertExists()
        tap("동사 1")
        rule.onNodeWithText("연습 시작").assertIsEnabled()
        tap("짝 맞추기")
        rule.onNodeWithText("연습 시작").assertIsNotEnabled()
        rule.onNodeWithText("복습 날짜와 기록은 바뀌지 않아요").assertExists()
        rule.onAllNodesWithText("맞혀도 복습 날짜는 그대로, 틀린 단어만 내일 다시").assertCountEquals(0)
        tap("문제 풀기")
        tap("연습 시작")
        assertEquals(Screen.Study, model!!.screens.value.last())
    }

    @Test
    fun `하던 판에서 뒤로 가면 오늘 화면이고 소리를 멈춘다`() {
        start()
        for (leave in listOf({ model!!.back() }, { model!!.home() }, { model!!.onBackground() })) {
            if (model!!.screens.value.last() != Screen.Match) model!!.startMatch(all)
            rule.waitForIdle()
            val before = app.speaker.stops
            leave()
            assertEquals(before + 1, app.speaker.stops)
        }
        model!!.home()
        rule.waitForIdle()
        rule.onNodeWithText("자유 연습").assertExists()
    }

    /** 틀린 표시는 곧 지워지므로 시계를 멈추고 찍는다. */
    private fun shootWrong(name: String, dark: Boolean, scale: Float) {
        (1..60).forEach { save(it, today + 3) }
        open(dark, scale)
        model!!.startMatch(all)
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        model!!.pickMatch(MatchPick(MatchSide.WORD, board.words[0]))
        model!!.pickMatch(MatchPick(MatchSide.MEANING, board.meanings.first { it != board.words[0] }))
        rule.mainClock.advanceTimeBy(100)
        rule.saveScreen(name)
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun `틀린 모습, 어두움`() = shootWrong("match_wrong_dark", dark = true, scale = 1f)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `틀린 모습, 작은 화면에 가장 큰 글자`() = shootWrong("match_wrong_largest", dark = false, scale = 2f)

    @Test
    fun `고른 주제의 단어만 나온다`() {
        start(topics = 1, learned = 1..150) // 첫 주제의 단어가 다섯 개를 넘게
        val topic = model!!.topics.value!!.first { it.words > 0 }.topic
        repeat(10) {
            assertTrue(board.words.all { app.graph.book.pack.topic(it) == topic })
            for (id in board.words) MatchSide.entries.forEach { model!!.pickMatch(MatchPick(it, id)) }
            model!!.nextMatch()
        }
    }

    @Test
    fun `틀린 표시 중에 고른 것은 표시가 지워져도 남고, 상태를 글로도 알린다`() {
        start()
        val (a, b) = board.words
        tapWord(a); tapMeaning(a)
        fun state(pick: MatchPick) = rule.onAllNodes(hasText(if (pick.side == MatchSide.WORD) word(pick.wordId).word else word(pick.wordId).meanings.first()) and hasClickAction())[0].fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        assertEquals("이음", state(MatchPick(MatchSide.WORD, a)))
        rule.mainClock.autoAdvance = false
        val c = board.words[2]
        model!!.pickMatch(MatchPick(MatchSide.WORD, b)); model!!.pickMatch(MatchPick(MatchSide.MEANING, c))
        rule.mainClock.advanceTimeBy(200)
        assertEquals("짝이 아님", state(MatchPick(MatchSide.WORD, b)))
        model!!.pickMatch(MatchPick(MatchSide.WORD, c))
        rule.mainClock.advanceTimeBy(2_000)
        assertEquals(MatchPick(MatchSide.WORD, c), board.picked)
    }

    @Test
    fun `한 판 더를 두 번 눌러도 한 판만 넘어간다`() {
        start()
        model!!.nextMatch() // 아직 다 잇지 않았다.
        val first = board.words.toSet()
        for (id in board.words) MatchSide.entries.forEach { model!!.pickMatch(MatchPick(it, id)) }
        model!!.nextMatch()
        val second = board.words.toSet()
        model!!.nextMatch()
        assertEquals(second, board.words.toSet())
        assertEquals(emptySet<Int>(), first intersect second)
    }

    @Test
    fun `하루가 지나 돌아오면 오늘 화면부터 보여 준다`() {
        start()
        model!!.onBackground()
        model!!.onForeground()
        assertEquals(Screen.Match, model!!.screens.value.last())
        app.now += Duration.ofDays(1)
        model!!.onForeground()
        rule.waitForIdle()
        assertEquals(1, model!!.screens.value.size)
    }
}
