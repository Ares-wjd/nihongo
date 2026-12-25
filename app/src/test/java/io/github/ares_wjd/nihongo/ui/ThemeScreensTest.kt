package io.github.ares_wjd.nihongo.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.ink.InkData
import io.github.ares_wjd.nihongo.study.BuildQuiz
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.DayRecord
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.TypingQuiz
import io.github.ares_wjd.nihongo.study.WriteQuiz
import io.github.ares_wjd.nihongo.ui.app.Tab
import io.github.ares_wjd.nihongo.ui.study.Header
import io.github.ares_wjd.nihongo.ui.study.StudyState
import io.github.ares_wjd.nihongo.words.TOPICS
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 네 테마의 주요 화면을 밝음과 어두움으로 찍는다(build/screens/themes). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class ThemeScreensTest : AppScreens() {
    private val shots = mutableListOf<Pair<String, List<Bitmap>>>()

    /** [title]이 있으면 모음 사진(docs/themes.png)에도 넣는다. */
    private fun shoot(name: String, title: String? = null) {
        for (t in AppTheme.entries) {
            val pair = listOf(false, true).map { d ->
                theme = t
                dark = d
                rule.waitForIdle()
                rule.onAllNodes(isRoot())[0].picture().also { it.save(File("build/screens/themes/$name-${t.name.lowercase()}-${if (d) "dark" else "light"}.png")) }
            }
            if (title != null) shots += "${t.title}: $title" to pair
        }
    }

    /** 360x740dp에서 상태 표시줄(24dp)과 버튼 세 개짜리 내비게이션 바(48dp)를 뺀 높이. 가나 쓰기는 WriteScreenTest에서 본다. */
    @Test
    @Config(qualifiers = "w360dp-h668dp-xhdpi")
    fun `그림이 있는 단어의 문제가 스크롤 없이 모두 보인다`() {
        val book = app.graph.book
        val pictured = book.words.filter { it.image != null }
        open()
        val hidden = mutableListOf<String>()
        for (t in AppTheme.entries) for (word in pictured) {
            theme = t
            val options = (listOf(word) + pictured.filter { it != word }.take(3))
            for ((n, quiz) in listOf(ChoiceQuiz(word, QuestionType.WORD_CHOICE, options), ChoiceQuiz(word, QuestionType.MEANING_CHOICE, options), ChoiceQuiz(word, QuestionType.LISTENING_CHOICE, options), BuildQuiz(word, word.kana.toList() + listOf('ぬ', 'へ'))).withIndex()) {
                preview = StudyState.QuizStep(t.ordinal * 10_000 + word.id * 10 + n, Header(0.3f, 9), quiz)
                rule.waitForIdle()
                val bottom = rule.onNodeWithText("모르겠어요").getUnclippedBoundsInRoot().bottom.value
                if (bottom > 668f) hidden += "${t.title} ${word.word} $n $bottom"
            }
        }
        assertEquals(emptyList<String>(), hidden)
    }

    /** 여백은 이전 디자인 그대로: 폭 전체의 막대 4 아래에 닫기 줄 48. */
    @Test
    fun `여백의 머리줄은 진행 막대 아래에 있다`() {
        theme = AppTheme.PLAIN
        preview = StudyState.CardStep(1, Header(0.3f, 9), app.graph.book[9]!!, "새 단어")
        open()
        assertEquals(4f, rule.onNodeWithContentDescription("닫기").getUnclippedBoundsInRoot().top.value, 0.6f)
        assertEquals(92f, rule.onNodeWithTag("picture").getUnclippedBoundsInRoot().top.value, 1f)
    }

    @Test
    fun `네 테마의 주요 화면`() {
        app.recognizer.data.value = InkData.Ready
        app.now += java.time.Duration.ofDays(4) // 금요일
        (31..75).forEach { save(it, today + 2 + it % 6, if (it % 2 == 0) Stage.REVIEW_2 else Stage.REVIEW_3) }
        repeat(29) { save(101 + it, today) }
        for ((ago, finished) in listOf(1L to true, 2L to false, 4L to true) + (5L..13L).map { it to true }) app.graph.store.saveDay(DayRecord(today - ago, 10, 60, finished))
        open()
        shoot("01-today", "오늘")
        val book = app.graph.book
        val header = Header(0.35f, 12)
        fun step(id: Int, name: String, title: String? = null, state: (Int) -> StudyState) { preview = state(id); shoot(name, title) }
        step(900, "02-card", "카드") { StudyState.CardStep(it, header, book[9]!!, "새 단어") }
        step(901, "03-choice", "뜻 고르기") { StudyState.QuizStep(it, header, ChoiceQuiz(book[10]!!, QuestionType.MEANING_CHOICE, listOf(10, 92, 24, 17).map { id -> book[id]!! })) }
        step(902, "04-word-choice") { StudyState.QuizStep(it, header, ChoiceQuiz(book[9]!!, QuestionType.WORD_CHOICE, listOf(13, 9, 22, 46).map { id -> book[id]!! })) }
        step(903, "05-wrong", "틀린 답") { StudyState.AnswerStep(it, header, book[9]!!, false, "마시다", true, "마시다는 飲む의 뜻이에요.", "조금 뒤에 다시 나와요.") }
        step(904, "06-right") { StudyState.AnswerStep(it, header, book[143]!!, true, null, false, null, null) }
        step(905, "07-typing") { StudyState.QuizStep(it, header, TypingQuiz(book[46]!!)) }
        step(906, "08-build") { StudyState.QuizStep(it, header, BuildQuiz(book[103]!!, "ハパンバ".toList())) }
        step(907, "09-write", "가나 쓰기") { StudyState.QuizStep(it, header, WriteQuiz(book[73]!!)) }
        step(908, "10-listening") { StudyState.QuizStep(it, header, ChoiceQuiz(book[10]!!, QuestionType.LISTENING_CHOICE, listOf(10, 92, 24, 17).map { id -> book[id]!! })) }
        preview = null
        model!!.select(Tab.WORDS); shoot("11-words", "단어장")
        model!!.openWord(82); shoot("12-word")
        model!!.select(Tab.SETTINGS); shoot("13-settings", "설정")
        model!!.home(); model!!.openRecords(); shoot("14-records", "기록")
        model!!.home(); model!!.openPractice(); shoot("15-practice")
        model!!.startMatch(TOPICS.toSet()); shoot("16-match")
        model!!.home(); model!!.openRules(); shoot("17-rules")
        assertEquals(8 * AppTheme.entries.size, shots.size)
        sheet(shots, columns = 4).save(File("build/screens/themes.png"))
    }
}
