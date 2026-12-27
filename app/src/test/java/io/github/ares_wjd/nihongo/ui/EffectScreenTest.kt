package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.sound.Effect
import io.github.ares_wjd.nihongo.sound.VoiceStatus
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.ui.app.Screen
import io.github.ares_wjd.nihongo.ui.app.Tab
import io.github.ares_wjd.nihongo.ui.study.Header
import io.github.ares_wjd.nihongo.ui.study.StudyState
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 답 화면 맨 위의 맞음과 틀림, 효과음이 나는 때. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h668dp-xhdpi")
class EffectScreenTest : AppScreens() {
    private val study get() = model!!.study!!
    private val state get() = study.state.value
    private val effects get() = app.effects
    private val heard get() = app.heard
    private val dones get() = effects.played.count { it == Effect.DONE }

    private fun isQuiz(s: StudyState) = s is StudyState.QuizStep
    private fun next() { study.next(state); rule.waitForIdle() }

    @Test
    fun `답하면 효과음이 끝난 뒤에 단어를 읽는다`() {
        open()
        tap("시작")
        studyAll(until = ::isQuiz)
        effects.endsAtOnce = false
        val stops = app.speaker.stops
        heard.clear()
        val quiz = state as StudyState.QuizStep
        study.choose(quiz, quiz.word)
        rule.waitForIdle()
        assertTrue(app.speaker.stops > stops) // 읽던 소리는 멈춘다.
        assertEquals(listOf("RIGHT"), heard)
        effects.end()
        assertEquals(listOf("RIGHT", quiz.word.kana), heard)

        next()
        studyAll(until = ::isQuiz)
        heard.clear()
        val second = state as StudyState.QuizStep
        study.dontKnow(second)
        rule.waitForIdle()
        assertEquals(listOf("WRONG"), heard)
        // 효과음이 나는 동안 소리 버튼을 누르면 그 말만 한 번 읽는다.
        rule.onNodeWithContentDescription("소리 듣기").performScrollTo().performClick()
        assertFalse(effects.sounding)
        assertEquals(listOf("WRONG", second.word.kana), heard)
    }

    @Test
    fun `효과음이 끝나기 전에 넘기면 지난 단어를 읽지 않는다`() {
        repeat(20) { save(101 + it, today) }
        open()
        tap("시작")
        // 다음 문제가 저절로 읽지 않는 것(일본어 고르기, 가나 조립)일 때를 찾는다.
        repeat(200) {
            studyAll(until = ::isQuiz)
            effects.endsAtOnce = false
            study.dontKnow(state)
            rule.waitForIdle()
            heard.clear()
            next()
            if (heard.isEmpty() && effects.sounding) {
                effects.end()
                assertEquals(emptyList<String>(), heard)
                return
            }
            effects.stop()
            effects.endsAtOnce = true
        }
        error("나오지 않음")
    }

    @Test
    fun `끄면 효과음 없이 단어만 읽는다`() {
        open()
        model!!.select(Tab.SETTINGS)
        rule.waitForIdle()
        // 앞의 것은 매일 알림.
        rule.onAllNodesWithText("켜기")[1].performScrollTo().assertIsSelected()
        rule.onAllNodesWithText("끄기")[1].performScrollTo().performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("끄기")[1].assertIsSelected()
        assertFalse(app.graph.settings.effects)
        rule.saveScreen("app_effects")
        model!!.home()
        rule.waitForIdle()
        tap("시작")
        studyAll { it is StudyState.AnswerStep }
        assertEquals((state as StudyState.AnswerStep).word.kana, heard.last())
        studyAll(wrong = setOf(3))
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        assertEquals(emptyList<Effect>(), effects.played)
    }

    @Test
    fun `완료음은 오늘 몫을 마쳤을 때 한 번만 난다`() {
        repeat(5) { save(101 + it, today) }
        open()
        tap("시작")
        studyAll { it is StudyState.AnswerStep }
        rule.onNodeWithContentDescription("닫기").performClick()
        rule.waitForIdle()
        assertEquals(0, dones) // 하다 멈춤
        tap("이어서 하기")
        studyAll(wrong = setOf(103))
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        assertEquals(1, dones)
        assertEquals("DONE", heard.last())
        tap("마치기")
        tap("새 단어 5개 더 하기")
        studyAll()
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        assertEquals(1, dones)
        val wrong = effects.played.count { it == Effect.WRONG }

        tap("자유 연습")
        val topic = model!!.topics.value!!.maxBy { it.words }
        tap("${topic.topic} ${topic.words}")
        tap("연습 시작")
        study.dontKnow(state)
        studyAll()
        assertTrue(model!!.screens.value.last() is Screen.PracticeDone)
        assertEquals(1, dones)
        assertEquals(wrong + 1, effects.played.count { it == Effect.WRONG }) // 자유 연습의 답에도 난다.

        val before = heard.size
        restart() // 다시 열 때는 나지 않는다.
        rule.onNodeWithText("오늘 완료").assertIsDisplayed()
        assertEquals(emptyList<String>(), heard)
        assertTrue(before > 0)
        app.now += Duration.ofDays(1)
        restart()
        tap("시작")
        studyAll()
        assertEquals(1, dones) // 다음 날에는 다시 난다.
    }

    @Test
    fun `마지막 답 화면에서 닫아도 완료음은 한 번 난다`() {
        open()
        tap("시작")
        studyAll { it is StudyState.AnswerStep && it.header.remaining == 0 }
        assertEquals(0, dones)
        rule.onNodeWithContentDescription("닫기").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("오늘 완료").assertIsDisplayed()
        assertEquals(1, dones)
        model!!.refresh()
        rule.waitForIdle()
        assertEquals(1, dones)
    }

    @Test
    fun `완료음이 나는 동안 앱을 떠나면 멈춘다`() {
        open()
        tap("시작")
        studyAll { it is StudyState.AnswerStep && it.header.remaining == 0 }
        effects.endsAtOnce = false
        next()
        assertTrue(model!!.screens.value.last() is Screen.DayDone && effects.sounding)
        model!!.onBackground()
        assertFalse(effects.sounding)
    }

    private fun isListening(s: StudyState) = ((s as? StudyState.QuizStep)?.quiz as? ChoiceQuiz)?.type == QuestionType.LISTENING_CHOICE

    @Test
    fun `못 듣는 날에는 효과음도 완료음도 없고 맨 위 표시는 나온다`() {
        repeat(30) { save(101 + it, today) }
        open()
        tap("시작")
        studyAll(until = ::isListening)
        study.listenLater(state)
        rule.waitForIdle()
        effects.played.clear()
        studyAll { it is StudyState.AnswerStep }
        rule.onNodeWithTag("right").assertIsDisplayed()
        studyAll(wrong = (111..130).toSet()) { it is StudyState.AnswerStep && !it.correct }
        rule.onNodeWithTag("wrong").assertIsDisplayed()
        studyAll()
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        assertEquals(emptyList<Effect>(), effects.played)

        // 남은 듣기는 들을 수 있을 때 푸는 것이므로 답의 효과음은 나고, 완료음은 없다.
        rule.onNodeWithText("남은 듣기 문제", substring = true).performScrollTo().performClick()
        rule.waitForIdle()
        studyAll()
        assertTrue(effects.played.isNotEmpty() && effects.played.all { it == Effect.RIGHT })
    }

    @Test
    fun `자유 연습에서 못 듣는다고 하면 그 뒤로 효과음이 없다`() {
        (31..60).forEach { save(it, today + 3) }
        open()
        model!!.startPractice(io.github.ares_wjd.nihongo.words.TOPICS.toSet())
        rule.waitForIdle()
        studyAll(until = ::isListening)
        study.skipListening(state)
        rule.waitForIdle()
        heard.clear()
        studyAll()
        assertEquals(emptyList<String>(), heard)
    }

    @Test
    fun `일본어 음성이 없어도 효과음이 나고 끝까지 공부한다`() {
        app = TestApp(VoiceStatus.MISSING, before = app)
        app.graph.settings.voiceNoticeShown = true
        open()
        tap("시작")
        studyAll(wrong = setOf(2))
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        assertEquals(setOf("RIGHT", "WRONG", "DONE"), heard.toSet())
        assertEquals(1, dones)
    }

    /** 네 테마, 그림이 있는 단어와 없는 단어. 표시가 처음부터 다 보이고 화면 읽기에는 결과가 한 번만 있는지. */
    private fun checkMark(fontScale: Float) {
        open(fontScale = fontScale)
        val words = app.graph.book.words
        val picks = listOf(words.first { it.image != null }, words.first { it.image == null })
        val height = org.robolectric.RuntimeEnvironment.getApplication().resources.configuration.screenHeightDp
        for (t in AppTheme.entries) for ((i, word) in picks.withIndex()) for (correct in listOf(true, false)) {
            theme = t
            // 문제에서 아래로 내렸다가 답해도 답 화면은 맨 위에서 시작한다.
            preview = StudyState.QuizStep(1_000 + i, Header(0.3f, 9), ChoiceQuiz(word, QuestionType.WORD_CHOICE, words.take(4)))
            rule.waitForIdle()
            rule.onNodeWithText("모르겠어요").performScrollTo()
            preview = StudyState.AnswerStep(2_000 + i, Header(0.3f, 9), word, correct, if (correct) null else "모르는 말", false, null, if (correct) null else "조금 뒤에 다시 나와요.")
            rule.waitForIdle()
            val name = "$t ${word.word} $correct"
            val mark = rule.onNodeWithTag(if (correct) "right" else "wrong")
            val (whole, seen) = mark.getUnclippedBoundsInRoot() to mark.getBoundsInRoot()
            assertEquals(name, whole.toString(), seen.toString())
            assertTrue("$name $whole", whole.bottom.value < height / 2)
            rule.onAllNodesWithTag(if (correct) "wrong" else "right").assertCountEquals(0)
            rule.onAllNodesWithText(if (correct) "맞았어요" else "틀렸어요").assertCountEquals(1)
            // 표시 때문에 "다음"이 밀려나지 않는다.
            if (fontScale == 1f && correct) assertTrue(name, rule.onNodeWithText("다음").getUnclippedBoundsInRoot().bottom.value <= height)
            for (d in listOf(false, true)) {
                dark = d
                rule.waitForIdle()
                rule.onAllNodes(androidx.compose.ui.test.isRoot())[0].picture()
                    .save(File("build/screens/mark/${height}-${fontScale.toInt()}-${t.name.lowercase()}-${if (i == 0) "picture" else "plain"}-${if (correct) "right" else "wrong"}-${if (d) "dark" else "light"}.png"))
            }
            dark = false
        }
    }

    @Test
    fun `맨 위 표시가 스크롤 없이 보인다`() = checkMark(1f)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `작은 화면에 가장 큰 글자여도 맨 위 표시가 보인다`() = checkMark(2f)
}
