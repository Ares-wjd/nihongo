package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import io.github.ares_wjd.nihongo.data.AppTheme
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
        val pad = rule.onNodeWithTag("ink").getUnclippedBoundsInRoot()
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
            assertEquals(pad, rule.onNodeWithTag("ink").getUnclippedBoundsInRoot()) // 후보가 나와도 쓰는 칸은 움직이지 않는다.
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

    /** 이 단어로 가나 쓰기가 나올 때까지 연습한다. */
    private fun practiceWriting(id: Int, type: QuestionType = QuestionType.KANA_WRITE) {
        app.recognizer.data.value = InkData.Ready
        save(id, today + 5)
        open()
        repeat(80) {
            tap("자유 연습")
            val topic = model!!.topics.value!!.single { it.words == 1 }
            tap("${topic.topic} 1")
            tap("연습 시작")
            val quiz = (state as StudyState.QuizStep).quiz
            if ((type == QuestionType.KANA_WRITE && quiz is WriteQuiz) || (type == QuestionType.KANA_BUILD && quiz is BuildQuiz)) return
            model!!.back()
            rule.waitForIdle()
        }
        error("나오지 않음")
    }

    private fun write(kana: String) = kana.forEach { candidates("$it"); draw(); pause(); pick(it) }

    @Test
    fun `자유 연습에서도 쓰고, 다른 읽기를 쓰면 벌점 없이 다시 쓴다`() {
        practiceWriting(100) // 家(いえ)
        write("うち")
        tap("확인")
        rule.onNodeWithText("うち도 맞아요. 이번에는 다른 읽기로 써 보세요").assertExists()
        rule.saveScreen("write_other_reading")
        rule.onNodeWithText("확인").assertIsNotEnabled() // 칸이 비워졌다.
        assertTrue(app.graph.store.answers(today..today, AnswerSource.PRACTICE).isEmpty())
        write("いえ")
        tap("확인")
        assertTrue((state as StudyState.AnswerStep).correct)
        assertEquals(1, app.graph.store.answers(today..today, AnswerSource.PRACTICE).size)
        assertEquals(today + 5, app.graph.store.state(100)!!.dueDay)
    }

    @Test
    fun `짧은 다른 읽기는 칸이 남아도 바로 알린다`() {
        practiceWriting(134) // 九(きゅう)
        write("く")
        rule.onNodeWithText("く도 맞아요. 이번에는 다른 읽기로 써 보세요").assertExists()
        write("ぬぬぬ")
        tap("확인")
        assertFalse((state as StudyState.AnswerStep).correct)
    }

    @Test
    fun `가나 조립도 다른 읽기를 받아 준다`() {
        practiceWriting(100, QuestionType.KANA_BUILD)
        model!!.study!!.build(state, "うち")
        rule.waitForIdle()
        rule.onNodeWithText("うち도 맞아요. 이번에는 다른 읽기로 써 보세요").assertExists()
        model!!.study!!.build(state, "いえ")
        rule.waitForIdle()
        assertTrue((state as StudyState.AnswerStep).correct)
    }

    @Test
    fun `자유 연습에서도 두 번 다시 써도 안 되면 가나 조립으로 푼다`() {
        practiceWriting(100)
        candidates("ぬ")
        repeat(2) { draw(); pause(); tap("다시 쓸게요") }
        draw(); pause()
        tap("가나 조립으로 풀게요")
        assertTrue((state as StudyState.QuizStep).quiz is BuildQuiz)
        assertEquals(100, word.id)
    }

    /** 360x740dp에서 상태 표시줄(24dp)과 버튼 세 개짜리 내비게이션 바(48dp)를 뺀 높이. */
    @Test
    @Config(qualifiers = "w360dp-h668dp-xhdpi")
    fun `그림이 있는 단어도 스크롤 없이 모두 보인다`() {
        app.recognizer.data.value = InkData.Ready
        val pictured = app.graph.book.words.filter { it.image != null && it.kana.length <= 5 }
        assertTrue(pictured.size > 20)
        open()
        // 색 면이 자리를 가장 많이 차지하는 하늘은 모든 단어로, 다른 테마는 다섯 단어로 본다.
        for ((word, t) in pictured.map { it to AppTheme.SKY } + (AppTheme.entries - AppTheme.SKY).flatMap { t -> pictured.take(5).map { it to t } }) {
            theme = t
            rule.runOnUiThread { preview = StudyState.QuizStep(word.id, io.github.ares_wjd.nihongo.ui.study.Header(0.3f, 20), WriteQuiz(word)) }
            rule.waitForIdle()
            candidates("か", "は", "さ")
            rule.onNodeWithTag("ink").performTouchInput { swipe(Offset(width * 0.3f, height * 0.2f), Offset(width * 0.6f, height * 0.8f), 120) }
            rule.waitForIdle()
            pause()
            rule.onNodeWithTag("picture").assertWholeOnScreen(word.word)
            rule.onNodeWithText(word.meanings.first()).assertWholeOnScreen(word.word)
            rule.onNodeWithTag("ink").assertWholeOnScreen(word.word)
            for (text in listOf("확인", "모르겠어요", "다시 쓸게요", "지우기", "한 글자 되돌리기")) rule.onNodeWithText(text).assertWholeOnScreen("${word.word} $text")
            rule.onAllNodes(hasText("か") and hasClickAction())[0].assertWholeOnScreen(word.word)
            if (word.word == "家") rule.saveScreen("write_picture")

            // 긴 안내가 나왔을 때
            rule.runOnUiThread { preview = (preview as StudyState.QuizStep).copy(id = 1_000 + word.id, notice = "お母さん(おかあさん)도 같은 뜻이에요. 이번에는 다른 단어로 써 보세요") }
            rule.waitForIdle()
            for (text in listOf("확인", "모르겠어요")) rule.onNodeWithText(text).assertWholeOnScreen("${word.word} 안내 $text")
        }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertWholeOnScreen(name: String) {
        val visible = getBoundsInRoot()
        val whole = getUnclippedBoundsInRoot()
        assertTrue("$name $visible $whole", (whole.bottom - visible.bottom).value in -1f..1f && (whole.top - visible.top).value in -1f..1f && whole.bottom.value <= 668f)
    }
}
