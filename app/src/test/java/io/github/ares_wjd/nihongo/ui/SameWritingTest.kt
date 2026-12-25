package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import io.github.ares_wjd.nihongo.study.Question
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.ui.study.Header
import io.github.ares_wjd.nihongo.ui.study.StudyState
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/** 分(ぶん)과 分(ふん)처럼 표기가 같고 읽기가 다른 단어를 문제에서 가릴 수 있는지. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class SameWritingTest : AppScreens() {
    @Test
    fun `뜻 문제에는 표기와 가나가 함께, 가나 문제에는 뜻만 보인다`() {
        val same = app.graph.book.words.groupBy { it.word }.values.filter { it.size > 1 }.flatten()
        assertTrue(same.isNotEmpty())
        open()
        for (word in same) for (type in QuestionType.entries - QuestionType.LISTENING_CHOICE) {
            val quiz = app.graph.quizMaker.make(Question(word.id, type, Stage.REVIEW_4), { true }, Random(word.id))
            preview = StudyState.QuizStep(word.id * 10 + type.ordinal, Header(0.4f, 12), quiz)
            rule.waitForIdle()
            when (type) {
                QuestionType.MEANING_CHOICE, QuestionType.MEANING_TYPING -> {
                    rule.onNodeWithText(word.word).assertIsDisplayed()
                    rule.onNodeWithText(word.kana).assertIsDisplayed()
                }
                else -> {
                    rule.onNodeWithText(word.meanings.first()).assertIsDisplayed()
                    // 보기에는 표기와 가나가 함께 나온다. 가나로 답하는 문제에는 표기가 없다.
                    if (type == QuestionType.WORD_CHOICE) rule.onNodeWithText(word.kana).assertIsDisplayed() else rule.onAllNodesWithText(word.word).assertCountEquals(0)
                }
            }
        }
    }
}
