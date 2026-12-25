package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.TypingQuiz
import io.github.ares_wjd.nihongo.ui.study.Header
import io.github.ares_wjd.nihongo.ui.study.StudyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 긴 단어의 표기와 가나가 한 줄에 다 들어가는지. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LongWordTest : AppScreens() {
    private fun check(fontScale: Float) {
        val real = app.graph.book.words
        // 앞의 것은 지금 가장 긴 단어(10글자)에 그림을 붙인 것, 뒤의 것은 단어 파일에 없는 것으로 한자뿐이고 가나가 더 길다.
        val long = listOf(
            real[0].copy(word = "よろしくお願いします", kana = "よろしくおねがいします"),
            real[0].copy(word = "日本語能力試験勉強会", kana = "にほんごのうりょくしけんべんきょうかい", image = null),
        )
        assertTrue(long.all { it.word.length == 10 })
        val header = Header(0.4f, 12)
        open(fontScale = fontScale)
        // 원고지 칸은 여섯 글자까지. 칸이 폭을 넘으면 줄어든다.
        theme = AppTheme.PAPER
        for (text in listOf("サンドイッチ", "日本", "インド料理")) {
            preview = StudyState.QuizStep(text.hashCode(), header, ChoiceQuiz(real[0].copy(word = text), QuestionType.MEANING_CHOICE, real.take(4)))
            rule.waitForIdle()
            val box = rule.onNodeWithText(text).fetchSemanticsNode().size
            val room = rule.activityWidth() - 48 * rule.density.density
            assertTrue("$text $box", box.width <= room + 1 && box.width > box.height * (text.length - 0.5f))
            rule.saveScreen("boxes_${text.length}_${fontScale.toInt()}")
        }
        for (t in AppTheme.entries) for ((i, word) in long.withIndex()) {
            theme = t
            val states = listOf(
                StudyState.CardStep(100 + i, header, word, "새 단어"),
                StudyState.QuizStep(200 + i, header, ChoiceQuiz(word, QuestionType.MEANING_CHOICE, real.take(4))),
                StudyState.QuizStep(300 + i, header, TypingQuiz(word)),
                StudyState.AnswerStep(400 + i, header, word, correct = false, mine = "모르는 말", picked = false, explanation = null, note = "조금 뒤에 다시 나와요."),
            )
            for (state in states) {
                rule.runOnUiThread { preview = state }
                rule.waitForIdle()
                for (text in setOf(word.word, word.kana)) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    rule.onAllNodesWithText(text)[0].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                    val layout = layouts.single()
                    assertEquals("$text 줄 수", 1, layout.lineCount)
                    assertTrue("$text 넘침 ${layout.getLineRight(0)} ${layout.size}", layout.getLineRight(0) <= layout.size.width + 1)
                    val room = rule.activityWidth() - 48 * layout.layoutInput.density.density
                    assertTrue("$text ${layout.size.width} > $room", layout.size.width <= room + 1)
                }
                if (fontScale == 1f) rule.saveScreen("long_${t.name.lowercase()}_${i}_${state.javaClass.simpleName}")
            }
        }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.activityWidth() =
        onAllNodes(androidx.compose.ui.test.isRoot())[0].fetchSemanticsNode().size.width

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun `보통 화면`() = check(1f)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `작은 화면에 가장 큰 글자`() = check(2f)
}
