package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import io.github.ares_wjd.nihongo.ink.InkData
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.BuildQuiz
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.WriteQuiz
import io.github.ares_wjd.nihongo.ui.app.Screen
import io.github.ares_wjd.nihongo.ui.app.Tab
import io.github.ares_wjd.nihongo.ui.study.StudyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 가나 쓰기 화면. 인식은 가짜로 한다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class WriteScreenTest : AppScreens() {
    private val state get() = model!!.study!!.state.value
    private val word get() = (state as StudyState.Step).word
    private val isWriting = { s: StudyState -> (s as? StudyState.QuizStep)?.quiz is WriteQuiz }

    private fun openWriting() {
        app.recognizer.data.value = InkData.Ready
        repeat(50) { save(101 + it, today, Stage.REVIEW_5_PLUS) }
        open()
        tap("시작")
        studyAll(until = isWriting)
        assertTrue(isWriting(state))
    }

    private fun draw(x: Float = 0.3f) {
        rule.onNodeWithTag("ink").performScrollTo().performTouchInput { swipe(Offset(width * x, height * 0.2f), Offset(width * (x + 0.3f), height * 0.8f), 120) }
        rule.waitForIdle()
    }

    private fun pause(millis: Long = 1_000) {
        rule.mainClock.advanceTimeBy(millis)
        rule.waitForIdle()
    }

    /** 후보를 누른다. 답 칸에 같은 글자가 있을 수 있어 누를 수 있는 것만 고른다. */
    private fun pick(kana: Char) {
        rule.onNode(hasText(kana.toString()) and hasClickAction()).performScrollTo().performClick()
        rule.waitForIdle()
    }

    private fun candidates(vararg results: String) { app.recognizer.results = results.toList() }

    @Test
    fun `한 글자씩 쓰고 후보에서 골라 답한다`() {
        openWriting()
        val target = word
        val spoken = app.speaker.spoken.size
        rule.onNodeWithText(target.meanings.first()).assertExists()
        rule.onNodeWithText(target.word).assertDoesNotExist()
        rule.onNodeWithText("확인").assertIsNotEnabled()
        target.kana.forEachIndexed { i, kana ->
            candidates("水", kana.toString())
            draw()
            draw(0.5f) // 0.7초가 지나기 전에 이어 쓰면 한 글자로 본다.
            pause(500)
            assertEquals(i, app.recognizer.seen.size)
            pause(400)
            val (ink, before) = app.recognizer.seen.last()
            assertEquals(2, ink.strokes.size)
            assertTrue(ink.width > 0 && ink.strokes.all { it.size > 3 })
            assertEquals(target.kana.take(i), before)
            rule.onNodeWithText("水").assertDoesNotExist()
            pick(kana)
            rule.onNodeWithText("다시 쓸게요").assertDoesNotExist() // 고르면 칸이 비워진다.
        }
        assertEquals(spoken, app.speaker.spoken.size) // 소리는 답한 뒤에만
        tap("확인")
        assertTrue((state as StudyState.AnswerStep).correct)
        assertEquals(target.kana, app.speaker.spoken.last())
        assertEquals(QuestionType.KANA_WRITE, app.graph.store.answers(today..today, AnswerSource.STUDY).last().type)
    }

    @Test
    fun `지우기와 한 글자 되돌리기, 틀린 답`() {
        openWriting()
        val length = word.kana.length
        candidates("ぬ")
        draw()
        tap("지우기")
        pause()
        assertEquals(0, app.recognizer.seen.size) // 지웠으면 찾지 않는다.
        repeat(length) { draw(); pause(); pick('ぬ') }
        rule.onNodeWithText("확인").assertIsEnabled()
        // 다 쓴 뒤에는 더 써지지 않는다.
        val seen = app.recognizer.seen.size
        draw(); pause()
        assertEquals(seen, app.recognizer.seen.size)
        tap("한 글자 되돌리기")
        rule.onNodeWithText("확인").assertIsNotEnabled()
        draw(); pause(); pick('ぬ')
        tap("확인")
        val answer = state as StudyState.AnswerStep
        assertFalse(answer.correct)
        assertEquals("ぬ".repeat(length), answer.mine)
    }

    @Test
    fun `두 번 다시 써도 안 되면 그 문제만 가나 조립으로 바뀌고 벌점이 없다`() {
        openWriting()
        val target = word
        val before = app.graph.store.answers(today..today, AnswerSource.STUDY)
        candidates("水") // 가나 후보가 없다.
        draw(); pause()
        rule.onNodeWithText("알아보지 못했어요").assertExists()
        repeat(2) { tap("다시 쓸게요"); draw(); pause() }
        rule.onNodeWithText("다시 쓸게요").assertDoesNotExist()
        tap("가나 조립으로 풀게요")
        assertEquals(target, word)
        assertTrue((state as StudyState.QuizStep).quiz is BuildQuiz)
        assertEquals(before, app.graph.store.answers(today..today, AnswerSource.STUDY))
        studyAll { isWriting(it) } // 다음 쓰기 문제는 그대로 나온다.
        assertTrue(isWriting(state))
    }

    @Test
    fun `글자를 고르면 다시 쓴 횟수도 처음부터 센다`() {
        openWriting()
        candidates("ぬ")
        repeat(2) { draw(); pause(); tap("다시 쓸게요") }
        draw(); pause()
        rule.onNodeWithText("가나 조립으로 풀게요").assertExists()
        pick('ぬ')
        if (word.kana.length > 1) { draw(); pause(); rule.onNodeWithText("다시 쓸게요").assertExists() }
    }

    @Test
    fun `쓰는 중에 껐다 켜도 이어지고 쓴 것은 남지 않는다`() {
        openWriting()
        val target = word
        val before = app.graph.store.answers(today..today, AnswerSource.STUDY)
        candidates("ぬ")
        draw(); pause(); pick('ぬ')
        restart()
        assertEquals(before, app.graph.store.answers(today..today, AnswerSource.STUDY))
        tap("이어서 하기")
        studyAll()
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        assertEquals(1, app.graph.store.answers(today..today, AnswerSource.STUDY).count { it.wordId == target.id && it.firstOfDay })
    }

    @Test
    fun `자료가 없거나 받지 못했으면 쓰기 없이 끝까지 한다`() {
        repeat(50) { save(101 + it, today, Stage.REVIEW_5_PLUS) }
        open()
        for (data in listOf(InkData.Missing, InkData.Failed(offline = true), InkData.Downloading)) {
            app.recognizer.data.value = data
            tap(if (data == InkData.Missing) "시작" else "이어서 하기")
            val start = app.graph.store.answers(today..today, AnswerSource.STUDY).size
            studyAll { data != InkData.Downloading && app.graph.store.answers(today..today, AnswerSource.STUDY).size > start + 15 }
            if (data != InkData.Downloading) { model!!.back(); rule.waitForIdle() }
        }
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        assertTrue(app.graph.store.answers(today..today, AnswerSource.STUDY).none { it.type == QuestionType.KANA_WRITE })
    }

    @Test
    fun `설정에서 받고 지운다`() {
        open()
        model!!.select(Tab.SETTINGS)
        rule.waitForIdle()
        fun shows(text: String) = rule.onNodeWithText(text).performScrollTo().assertExists()
        shows("쓴 글씨는 저장하거나 보내지 않아요. 인식에 쓰는 구글 ML Kit는 기기 정보와 사용 통계를 구글에 보내요.")
        tap("손글씨 인식 자료 받기 (약 15MB)")
        shows("받는 중이에요. 다른 화면으로 가도 계속 받아요.")
        app.recognizer.data.value = InkData.Failed(offline = true)
        rule.waitForIdle()
        shows("인터넷에 연결되어 있지 않아요.")
        tap("다시 받기 (약 15MB)")
        app.recognizer.data.value = InkData.Failed(offline = false)
        rule.waitForIdle()
        shows("받지 못했어요.")
        app.recognizer.data.value = InkData.Ready
        rule.waitForIdle()
        shows("받았어요.")
        tap("인식 자료 지우기")
        shows("손글씨 인식 자료 받기 (약 15MB)")
    }
}
