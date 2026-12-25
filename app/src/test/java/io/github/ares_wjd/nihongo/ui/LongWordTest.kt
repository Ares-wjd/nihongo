package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.KanaQuiz
import io.github.ares_wjd.nihongo.study.Question
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Stage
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
import kotlin.random.Random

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

    /** 단어 파일에서 보여 주는 뜻이 가장 긴 단어 셋(그림이 없는 것과 있는 것). 뜻과 보기는 바로 보이고, 가나 타일이 많아 밀려난 버튼은 스크롤하면 닿아야 한다. */
    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun `뜻이 가장 긴 단어도 다 보이고 답할 수 있다`() {
        open()
        val long = app.graph.book.words.groupBy { it.image != null }.values.flatMap { words -> words.sortedByDescending { it.meanings.first().length }.take(3) }
        assertEquals(6, long.size)
        for (t in AppTheme.entries) for (word in long) for (type in listOf(QuestionType.KANA_BUILD, QuestionType.WORD_CHOICE)) {
            theme = t
            val quiz = app.graph.quizMaker.make(Question(word.id, type, Stage.REVIEW_4), { true }, Random(1))
            rule.runOnUiThread { preview = StudyState.QuizStep(word.id * 10 + type.ordinal, Header(0.4f, 12), quiz) }
            rule.waitForIdle()
            val options = (quiz as? ChoiceQuiz)?.options.orEmpty().map { it.kana }
            if (word == long[0] || word == long[3]) rule.saveScreen("meaning_${t.name.lowercase()}_${word.id}_$type")
            for (text in listOf(word.meanings.first()) + options + (if (quiz is KanaQuiz) listOf("지우기", "확인") else emptyList()) + "모르겠어요") {
                val node = rule.onAllNodesWithText(text)[0]
                if (quiz is KanaQuiz && text != word.meanings.first()) node.performScrollTo()
                val (whole, visible) = node.getUnclippedBoundsInRoot() to node.getBoundsInRoot()
                assertTrue("$t ${word.word} $type '$text' $whole $visible", (whole.bottom - visible.bottom).value in -1f..1f && (whole.top - visible.top).value in -1f..1f && whole.bottom.value <= 740f)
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
