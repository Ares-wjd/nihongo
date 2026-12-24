package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.ui.study.StudyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration

/** "지금은 못 들어요"를 고른 날에는 소리가 저절로 나오지 않는다. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class SoundTest : AppScreens() {
    private val spoken get() = app.speaker.spoken
    private val study get() = model!!.study!!
    private fun isListening(s: StudyState) = ((s as? StudyState.QuizStep)?.quiz as? ChoiceQuiz)?.type == QuestionType.LISTENING_CHOICE

    private fun cannotListen(later: Boolean) {
        repeat(30) { save(101 + it, today) }
        open()
        tap("시작")
        assertEquals(1, spoken.size) // 보통은 카드에서 저절로 나온다.
        studyAll(until = ::isListening)
        assertTrue(isListening(study.state.value))
        if (later) study.listenLater(study.state.value) else study.skipListening(study.state.value)
        rule.waitForIdle()
        spoken.clear()
    }

    private fun restIsQuiet() {
        studyAll(wrong = setOf(5, 110, 115)) { it is StudyState.AnswerStep && it.word.id > 110 }
        assertEquals(emptyList<String>(), spoken)
        // 버튼을 누르면 나온다.
        rule.onNodeWithContentDescription("소리 듣기").performScrollTo().performClick()
        assertEquals(listOf((study.state.value as StudyState.Step).word.kana), spoken)
        spoken.clear()
        studyAll(wrong = setOf(112, 120))
        assertEquals(emptyList<String>(), spoken)
    }

    private fun nextDaySounds() {
        app.now += Duration.ofDays(1)
        restart()
        tap("시작")
        assertTrue(spoken.isNotEmpty())
    }

    @Test
    fun `나중에 하면 그날은 조용하고 남은 듣기를 풀 때는 나온다`() {
        cannotListen(later = true)
        restIsQuiet()
        restart() // 껐다 켜도 그날은 조용하다.
        tap("새 단어 5개 더 하기")
        assertTrue(study.state.value is StudyState.CardStep)
        assertEquals(emptyList<String>(), spoken)
        model!!.back()
        rule.waitForIdle()

        val left = app.graph.store.postponed().size
        rule.onNodeWithText("남은 듣기 문제", substring = true).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, spoken.size) // 듣기 문제가 나올 때
        studyAll()
        assertEquals(left * 2, spoken.size) // 답 화면에서도
        nextDaySounds()
    }

    @Test
    fun `건너뛰어도 그날은 조용하고 다음 날에는 다시 나온다`() {
        cannotListen(later = false)
        restIsQuiet()
        tap("자유 연습")
        val topic = model!!.topics.value!!.maxBy { it.words }
        tap("${topic.topic} ${topic.words}")
        tap("연습 시작")
        studyAll()
        assertEquals(emptyList<String>(), spoken)
        nextDaySounds()
    }

    @Test
    fun `남은 듣기를 풀다가 건너뛰면 그 뒤로는 조용하다`() {
        cannotListen(later = true)
        studyAll()
        rule.onNodeWithText("남은 듣기 문제", substring = true).performScrollTo().performClick()
        rule.waitForIdle()
        study.skipListening(study.state.value)
        rule.waitForIdle()
        spoken.clear()
        studyAll()
        assertEquals(emptyList<String>(), spoken)
    }
}
