package io.github.ares_wjd.nihongo.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.sound.VoiceStatus
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.BuildQuiz
import io.github.ares_wjd.nihongo.study.Capabilities
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.TypingHint
import io.github.ares_wjd.nihongo.study.TypingQuiz
import io.github.ares_wjd.nihongo.study.WordState
import io.github.ares_wjd.nihongo.study.WriteQuiz
import io.github.ares_wjd.nihongo.ui.study.Header
import io.github.ares_wjd.nihongo.ui.study.StudyModel
import io.github.ares_wjd.nihongo.ui.study.StudyScreen
import io.github.ares_wjd.nihongo.ui.study.StudyState
import io.github.ares_wjd.nihongo.ui.theme.NihongoTheme
import io.github.ares_wjd.nihongo.words.Word
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class StudyScreenTest {
    @get:Rule
    val rule = createComposeRule()
    private var app = TestApp()
    private lateinit var vm: StudyModel
    private var closed = false

    @After
    fun close() = app.close()

    private fun open(app: TestApp = this.app, dark: Boolean = false, fontScale: Float = 1f): StudyModel {
        this.app = app
        vm = StudyModel(app.graph, app.scope) { day, capabilities: Capabilities -> engine().startSession(day, random, capabilities) }
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                NihongoTheme(AppTheme.SKY, dark) {
                    val state by vm.state.collectAsState()
                    StudyScreen(state, vm) { closed = true }
                }
            }
        }
        rule.waitForIdle()
        return vm
    }

    /** 뒤쪽 단어를 오늘 복습으로 넣는다. */
    private fun addReviews(ids: List<Int>, stage: Stage) {
        val day = app.graph.today()
        ids.forEach { app.graph.store.saveState(WordState(it, 5.0, 5.0, day, stage, 0, day - 5, day - 20)) }
    }

    private val state get() = vm.state.value

    /** 지금 장을 [correct]대로 답한다. */
    private fun pass(correct: Boolean = true) {
        val now = state
        app.elapsed += 5_000
        when (now) {
            is StudyState.CardStep -> vm.cardSeen(now)
            is StudyState.AnswerStep -> vm.next(now)
            is StudyState.QuizStep -> if (!correct) vm.dontKnow(now) else when (val quiz = now.quiz) {
                is ChoiceQuiz -> vm.choose(now, quiz.word)
                is TypingQuiz -> vm.type(now, quiz.word.meanings.first())
                is BuildQuiz, is WriteQuiz -> vm.build(now, quiz.word.kana)
            }
            else -> error("$now")
        }
        rule.waitForIdle()
    }

    /** 원하는 문제가 나올 때까지 맞히며 넘긴다. */
    private fun until(limit: Int = 500, wanted: (StudyState) -> Boolean) {
        repeat(limit) { if (wanted(state)) return; pass() }
        error("나오지 않음: $state")
    }

    private fun quiz(type: QuestionType): (StudyState) -> Boolean = { s ->
        s is StudyState.QuizStep && when (val q = s.quiz) {
            is ChoiceQuiz -> q.type == type
            is TypingQuiz -> type == QuestionType.MEANING_TYPING
            is BuildQuiz -> type == QuestionType.KANA_BUILD
            is WriteQuiz -> type == QuestionType.KANA_WRITE
        }
    }

    private val word: Word get() = (state as StudyState.Step).word

    @Test
    fun `카드에서 문제로 넘어가고 닫으면 이어진다`() {
        open()
        rule.onNodeWithText("する").assertIsDisplayed() // 가나뿐인 단어는 가나를 한 번만 보인다.
        rule.onNodeWithText("하다").assertIsDisplayed()
        rule.onNodeWithText("今から何をしたいですか。").assertExists()
        assertEquals(listOf("する"), app.speaker.spoken)
        rule.onNodeWithContentDescription("남은 문제 30개").assertIsDisplayed()
        rule.onNodeWithText("이미 알아요").assertHeightIsAtLeast(54.dp)
        rule.onNodeWithText("다음").assertHeightIsAtLeast(54.dp).performClick()
        until { it is StudyState.AnswerStep }
        val header = (state as StudyState.AnswerStep).header
        assertEquals(29, header.remaining)
        rule.onNodeWithContentDescription("닫기").performClick()
        assertTrue(closed)

        val again = StudyModel(app.graph, app.scope) { day, c -> engine().startSession(day, random, c) }
        rule.waitForIdle()
        val next = again.state.value as StudyState.Step
        assertEquals(29, next.header.remaining)
        assertEquals(header.progress, next.header.progress, 0.001f)
    }

    @Test
    fun `한자가 있는 단어의 카드에는 가나도 나온다`() {
        open()
        until { it is StudyState.CardStep && it.word.word == "食べる" }
        rule.onNodeWithText("食べる").assertIsDisplayed()
        rule.onNodeWithText("たべる").assertIsDisplayed()
        rule.onNodeWithText("먹다").assertIsDisplayed()
        rule.onNodeWithText("何が食べたいですか。").assertExists()
        assertEquals("たべる", app.speaker.spoken.last())
    }

    @Test
    fun `뜻 고르기를 틀리면 고른 답과 설명이 나온다`() {
        open()
        until(wanted = quiz(QuestionType.MEANING_CHOICE))
        val step = state as StudyState.QuizStep
        val target = word
        rule.onNodeWithText(target.word).assertIsDisplayed()
        app.speaker.spoken.clear()
        val wrong = (step.quiz as ChoiceQuiz).options.first { it.id != target.id }
        rule.onNode(hasText(wrong.meanings.first()) and hasClickAction()).performScrollTo().performClick()
        val answer = state as StudyState.AnswerStep
        assertFalse(answer.correct)
        rule.onNodeWithText("틀렸어요").assertExists()
        rule.onNodeWithText("내가 고른 답: ${wrong.meanings.first()}").assertExists()
        rule.onNodeWithText("조금 뒤에 다시 나와요.").assertExists()
        assertTrue(answer.explanation!!.let { "예요." in it || "이에요." in it })
        assertEquals(listOf(target.kana), app.speaker.spoken) // 답한 뒤 소리 한 번
    }

    @Test
    fun `한국어를 보는 문제는 답한 뒤에만 소리가 난다`() {
        open()
        for (type in listOf(QuestionType.WORD_CHOICE, QuestionType.KANA_BUILD)) {
            until { s -> app.speaker.spoken.clear(); quiz(type)(s) }
            // 바로 앞 장의 소리를 지운 뒤이므로 문제를 다시 그려도 소리가 없어야 한다.
            rule.waitForIdle()
            assertTrue(app.speaker.spoken.isEmpty())
            rule.onNodeWithText(word.meanings.first()).assertExists()
            assertTrue(rule.onAllNodesWithText(word.word).fetchSemanticsNodes().size <= 1)
            pass()
            assertEquals(listOf(word.kana), app.speaker.spoken)
        }
    }

    @Test
    fun `가나 조립은 다 채워야 확인할 수 있고 지울 수 있다`() {
        open()
        until { quiz(QuestionType.KANA_BUILD)(it) && word.kana.toSet().size == word.kana.length && word.kana.length >= 2 }
        val target = word
        rule.onNodeWithText("확인").assertIsNotEnabled()
        rule.onNodeWithText("지우기").assertIsNotEnabled()
        fun tap(c: Char) = rule.onNode(hasText(c.toString()) and hasClickAction()).performScrollTo().performClick()
        target.kana.forEach(::tap)
        rule.onNodeWithText("확인").assertIsEnabled()
        rule.onNodeWithText("지우기").performScrollTo().performClick()
        rule.onNodeWithText("확인").assertIsNotEnabled()
        tap(target.kana.last())
        rule.onNodeWithText("확인").performScrollTo().performClick()
        assertTrue((state as StudyState.AnswerStep).correct)
        rule.onNodeWithText("맞았어요").assertExists()
    }

    @Test
    fun `뜻 쓰기는 완료 키로 내고 안내에 따라 답이 남거나 비워진다`() {
        addReviews(listOf(3), Stage.REVIEW_1) // 行く
        // 첫 복습에서 뜻 쓰기가 나오는 난수를 찾는다.
        val seed = (1..50).first { s -> app.close(); app = TestApp(seed = s); addReviews(listOf(3), Stage.REVIEW_1)
            val probe = StudyModel(app.graph, app.scope) { day, c -> engine().startSession(day, random, c) }
            var found = false
            repeat(3) { val v = probe.state.value; if (v is StudyState.CardStep) probe.cardSeen(v) else if (v is StudyState.QuizStep && v.word.id == 3) found = v.quiz is TypingQuiz }
            found
        }
        app.close()
        open(TestApp(seed = seed).also { app = it; addReviews(listOf(3), Stage.REVIEW_1) })
        until { quiz(QuestionType.MEANING_TYPING)(it) }
        val field = rule.onNodeWithTag("meaning")
        rule.onNodeWithText("확인").assertIsNotEnabled()
        field.performTextInput("가요")
        field.performImeAction()
        assertEquals(TypingHint.TONE, (state as StudyState.QuizStep).hint)
        rule.onNodeWithText("말투를 다시 봐 주세요").assertExists()
        field.assertTextContains("가요") // 고칠 수 있게 남는다.
        field.performImeAction()
        val answer = state as StudyState.AnswerStep
        assertEquals("가요는 行きます(いきます)예요.", answer.explanation)
        rule.onNodeWithText("내가 쓴 답: 가요").assertExists()
    }

    @Test
    fun `지금은 못 들어요는 두 가지 중에 고르고 틀린 것으로 세지 않는다`() {
        open()
        until(wanted = quiz(QuestionType.LISTENING_CHOICE))
        val target = word
        assertEquals(target.kana, app.speaker.spoken.last())
        rule.onNodeWithText(target.word).assertDoesNotExist() // 일본어는 보이지 않는다.
        val before = app.speaker.spoken.size
        rule.onNodeWithContentDescription("다시 듣기").performClick().performClick()
        assertEquals(before + 2, app.speaker.spoken.size)

        rule.onNodeWithText("지금은 못 들어요").assertHeightIsAtLeast(48.dp).performScrollTo().performClick()
        rule.onNodeWithText("어느 쪽이든 틀린 것으로 세지 않아요").assertExists()
        rule.onNodeWithText("오늘 화면에 남겨 둘게요.", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("오늘은 듣기 대신 다른 문제가 나와요.", useUnmergedTree = true).assertExists()
        rule.onNode(hasText("나중에 할게요") and hasClickAction()).performClick()
        rule.waitForIdle()
        assertTrue(target.id in app.graph.store.postponed().map { it.wordId })
        while (state != StudyState.Finished) { assertFalse(quiz(QuestionType.LISTENING_CHOICE)(state)); pass() }
        assertTrue(app.graph.store.answers(app.graph.today()..app.graph.today(), AnswerSource.STUDY).all { it.correct })
    }

    @Test
    fun `오늘은 건너뛸게요를 고르면 같은 단어가 다른 문제로 나온다`() {
        open()
        until(wanted = quiz(QuestionType.LISTENING_CHOICE))
        val target = word
        rule.onNodeWithText("지금은 못 들어요").performScrollTo().performClick()
        rule.onNode(hasText("오늘은 건너뛸게요") and hasClickAction()).performClick()
        rule.waitForIdle()
        assertEquals(target, word)
        assertEquals(QuestionType.MEANING_CHOICE, ((state as StudyState.QuizStep).quiz as ChoiceQuiz).type)
        while (state != StudyState.Finished) { assertFalse(quiz(QuestionType.LISTENING_CHOICE)(state)); pass() }
        assertTrue(app.graph.store.postponed().isEmpty())
    }

    @Test
    fun `음성이 없으면 안내를 한 번만 보여 주고 듣기 없이 공부한다`() {
        val quiet = TestApp(VoiceStatus.MISSING)
        app.close()
        open(quiet)
        assertTrue(vm.voiceNotice.value)
        while (state != StudyState.Finished) { assertFalse(quiz(QuestionType.LISTENING_CHOICE)(state)); pass() }
        assertFalse(StudyModel(quiet.graph, quiet.scope) { day, c -> engine().startSession(day, random, c) }.also { rule.waitForIdle() }.voiceNotice.value)
    }

    @Test
    fun `이미 알아요는 뜻 쓰기의 답을 보여 주지 않고 바로 가나 조립을 낸다`() {
        open()
        val target = word
        rule.onNodeWithText("이미 알아요").performClick()
        assertTrue(quiz(QuestionType.MEANING_TYPING)(state))
        pass()
        assertTrue(quiz(QuestionType.KANA_BUILD)(state) && word == target)
        pass()
        assertTrue((state as StudyState.AnswerStep).correct)
        assertNull((state as StudyState.AnswerStep).note)
        assertEquals(Stage.REVIEW_2, app.graph.store.state(target.id)!!.stage)
    }

    @Test
    fun `두 번 눌러도 한 번만 처리하고 다른 앱에 있던 시간은 뺀다`() {
        open()
        val card = state
        vm.cardSeen(card); vm.cardSeen(card)
        rule.waitForIdle()
        until { it is StudyState.QuizStep }
        app.elapsed += 3_000
        vm.onBackground(); app.elapsed += 600_000; vm.onForeground()
        app.elapsed += 1_000
        val step = state as StudyState.QuizStep
        vm.dontKnow(step); vm.dontKnow(step)
        rule.waitForIdle()
        val log = app.graph.store.answers(app.graph.today()..app.graph.today(), AnswerSource.STUDY)
        assertEquals(1, log.size)
        assertEquals(4_000L, log.single().durationMillis)
    }

    @Test
    fun `큰 글자에서도 버튼까지 스크롤할 수 있다`() {
        open(fontScale = 2f)
        rule.onNodeWithText("다음").performScrollTo().assertIsDisplayed()
        until(wanted = quiz(QuestionType.WORD_CHOICE))
        rule.onNodeWithText("모르겠어요").performScrollTo().assertIsDisplayed()
        until(wanted = quiz(QuestionType.KANA_BUILD))
        rule.onNodeWithText("모르겠어요").performScrollTo().assertIsDisplayed()
    }

    private fun shoot(prefix: String, dark: Boolean, fontScale: Float) {
        addReviews((101..130).toList(), Stage.REVIEW_1)
        open(dark = dark, fontScale = fontScale)
        rule.saveScreen("${prefix}_card")
        val left = QuestionType.entries.filter { it != QuestionType.KANA_WRITE }.toMutableList()
        var wrongShown = false
        repeat(400) {
            if (left.isEmpty() && wrongShown) return
            left.firstOrNull { quiz(it)(state) }?.let { type ->
                left -= type
                rule.saveScreen("${prefix}_$type")
                if (type == QuestionType.MEANING_CHOICE && !wrongShown) {
                    val step = state as StudyState.QuizStep
                    vm.choose(step, (step.quiz as ChoiceQuiz).options.first { it.id != step.word.id })
                    rule.waitForIdle()
                    rule.saveScreen("${prefix}_wrong")
                    wrongShown = true
                }
            }
            if (state is StudyState.Finished) return
            pass()
        }
        error("다 나오지 않음: $left")
    }

    @Test fun `밝은 화면을 그림으로 남긴다`() = shoot("light", dark = false, fontScale = 1f)
    @Test fun `어두운 화면을 그림으로 남긴다`() = shoot("dark", dark = true, fontScale = 1f)
    @Test fun `큰 글자 화면을 그림으로 남긴다`() = shoot("large", dark = false, fontScale = 1.6f)

    @Test
    fun `막대에 쓸 값은 0에서 1`() {
        open()
        var last = Header(0f, 99)
        while (state is StudyState.Step) {
            val header = (state as StudyState.Step).header
            assertTrue(header.progress in 0f..1f && header.progress >= last.progress)
            last = header
            pass()
        }
        assertEquals(0, last.remaining)
    }
}
