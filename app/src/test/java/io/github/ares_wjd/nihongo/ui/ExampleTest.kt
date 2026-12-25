package io.github.ares_wjd.nihongo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.ui.study.ExampleActions
import io.github.ares_wjd.nihongo.ui.study.ExampleSection
import io.github.ares_wjd.nihongo.ui.study.StudyState
import io.github.ares_wjd.nihongo.ui.theme.NihongoTheme
import io.github.ares_wjd.nihongo.words.Example
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 예문의 소리, 가나, 누르면 나오는 뜻. 9번 단어(食べる)의 예문은 何が食べたいですか。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class ExampleTest : AppScreens() {
    private val hint = "문장에서 모르는 곳을 눌러 보세요"
    private val sentence = "何が食べたいですか。"

    private fun openWord(id: Int = 9) {
        model!!.openWord(id)
        rule.waitForIdle()
    }

    private fun chunk(text: String) = rule.onNode(hasTestTag("chunk") and hasText(text))
    private fun tapChunk(text: String) { chunk(text).performScrollTo().performClick(); rule.waitForIdle() }

    private fun meanings(): List<String> {
        val nodes = rule.onAllNodes(SemanticsMatcher("뜻 줄") { node -> node.config.getOrNull(SemanticsProperties.Text) != null && generateSequence(node.parent) { it.parent }.any { it.config.getOrNull(SemanticsProperties.TestTag) == "meanings" } })
        return nodes.fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].single().text }
    }

    /** 밑줄이 그어진 글자. */
    private fun underlined(text: String = sentence): String {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onAllNodes(hasText(text))[0].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val shown = layouts.single().layoutInput.text
        return shown.spanStyles.filter { it.item.textDecoration == TextDecoration.Underline }.joinToString("|") { shown.text.substring(it.start, it.end) }
    }

    @Test
    fun `누른 덩어리만 밑줄이 생기고 뜻이 나오며 다시 누르면 닫힌다`() {
        open()
        openWord()
        rule.onNodeWithText(sentence).assertExists()
        rule.onNodeWithText("なにが たべたいですか").assertExists()
        rule.onAllNodesWithTag("chunk").assertCountEquals(2)
        assertEquals("", underlined())
        assertEquals(emptyList<String>(), meanings())

        tapChunk("何が")
        assertEquals("何が", underlined())
        assertEquals(listOf("何 (なに) 무엇", "が ~이, ~가"), meanings())
        rule.saveScreen("example_open")

        tapChunk("食べたいですか")
        assertEquals("食べたいですか", underlined())
        assertEquals(listOf("食べたい (たべたい) 먹고 싶다", "食べる (たべる) 먹다", "ですか 정중하게 묻는 말"), meanings())

        tapChunk("食べたいですか")
        assertEquals("", underlined())
        assertEquals(emptyList<String>(), meanings())
    }

    @Test
    fun `화면 읽기 도구로도 덩어리를 고르고 누를 수 있다`() {
        open()
        openWord()
        fun state() = chunk("何が").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals("뜻이 접힘", state())
        chunk("何が").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals("뜻이 펼쳐짐", state())
        assertEquals(2, meanings().size)
        // 읽는 차례는 문장 전체, 첫 덩어리, 둘째 덩어리.
        fun order(node: androidx.compose.ui.test.SemanticsNodeInteraction) = node.fetchSemanticsNode().config[SemanticsProperties.TraversalIndex]
        assertEquals(listOf(-1f, 0f, 1f), listOf(rule.onNodeWithText(sentence), chunk("何が"), chunk("食べたいですか")).map(::order))
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `작은 화면에 가장 큰 글자여서 줄이 바뀌어도 누른 곳이 맞다`() {
        open(fontScale = 2f)
        for (id in listOf(9, 101, 146, 161, 164, 200, 234, 268, 283, 293)) {
            openWord(id)
            val example = app.graph.book[id]!!.example!!
            for (parts in example.chunks) {
                val text = example.ja.substring(parts.first().start, parts.last().run { start + length })
                val nodes = rule.onAllNodes(hasTestTag("chunk") and hasText(text))
                nodes[0].performScrollTo().performClick()
                rule.waitForIdle()
                assertEquals("$id", text, underlined(example.ja))
                assertEquals("$id $text", parts.sumOf { if (it.base == null) 1 else 2 as Int }, meanings().size)
            }
            rule.saveScreen("example_large_$id")
            model!!.back()
            rule.waitForIdle()
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `펼친 뜻이 화면 아래로 숨으면 보이는 데까지 올린다`() {
        open()
        openWord()
        tapChunk("食べたいですか")
        rule.onNodeWithText("ですか 정중하게 묻는 말").assertIsDisplayed()
    }

    @Test
    fun `예문 듣기는 문장 전체를 표기 그대로 읽고 저절로 나오지 않는다`() {
        open()
        tap("시작")
        val card = model!!.study!!.state.value as StudyState.CardStep
        assertEquals(listOf(card.word.kana), app.speaker.spoken) // 카드에서 저절로 나오는 것은 단어뿐
        rule.onNodeWithContentDescription("예문 듣기").performScrollTo().performClick()
        assertEquals(card.word.example!!.ja, app.speaker.spoken.last())
        assertEquals(2, app.speaker.spoken.size)
    }

    @Test
    fun `한자가 없는 예문에는 가나 줄이 없다`() {
        val book = app.graph.book
        assertNull(book[40]!!.example!!.reading) // もっとありますか？
        assertEquals("だいじょうぶ うん だいじょうぶ", book[56]!!.example!!.reading)
        assertEquals("もう にさんにち まって ください", book[64]!!.example!!.reading)
        for (word in book.words) word.example!!.run { assertEquals(word.word, ja.any { it in '一'..'鿿' }, reading != null) }
    }

    @Test
    fun `안내는 처음 다섯 번까지만, 한 번 눌러 보면 더 나오지 않는다`() {
        open()
        repeat(5) {
            openWord(it + 1)
            rule.onNodeWithText(hint).assertExists()
            model!!.back()
            rule.waitForIdle()
        }
        openWord(6)
        rule.onAllNodesWithText(hint).assertCountEquals(0)
    }

    @Test
    fun `한 번 눌러 보면 안내가 사라진다`() {
        open()
        openWord()
        rule.onNodeWithText(hint).assertExists()
        tapChunk("何が")
        rule.onAllNodesWithText(hint).assertCountEquals(0)
        model!!.back()
        rule.waitForIdle()
        openWord(2)
        rule.onAllNodesWithText(hint).assertCountEquals(0)
    }

    @Test
    fun `답하기 전에는 어느 문제에도 예문이 없고, 눌러도 기록과 복습 날짜가 그대로다`() {
        repeat(24) { save(101 + it, today) }
        app.recognizer.data.value = io.github.ares_wjd.nihongo.ink.InkData.Ready
        open()
        tap("시작")
        val seen = mutableSetOf<String>()
        var answers = 0
        studyAll(wrong = (101..124).toSet()) { state ->
            rule.waitForIdle()
            val shown = rule.onAllNodesWithTag("chunk").fetchSemanticsNodes().isNotEmpty() || rule.onAllNodes(hasContentDescription("예문 듣기")).fetchSemanticsNodes().isNotEmpty()
            if (state is StudyState.QuizStep) seen += (state.quiz as? ChoiceQuiz)?.type?.name ?: state.quiz.javaClass.simpleName
            if (state is StudyState.Step) assertEquals("$state", state !is StudyState.QuizStep, shown)
            if (state is StudyState.AnswerStep && answers++ < 3) {
                val store = app.graph.store
                val before = store.allStates() to store.answers(today..today, AnswerSource.STUDY)
                app.speaker.spoken.clear()
                rule.onAllNodesWithTag("chunk")[0].performScrollTo().performClick()
                rule.waitForIdle()
                rule.onNodeWithTag("meanings").assertExists()
                assertEquals(before, store.allStates() to store.answers(today..today, AnswerSource.STUDY))
                assertEquals(state, model!!.study!!.state.value)
                assertEquals(emptyList<String>(), app.speaker.spoken)
                rule.onNodeWithContentDescription("예문 듣기").performScrollTo().performClick()
                assertEquals(listOf(state.word.example!!.ja), app.speaker.spoken)
            }
            false
        }
        assertTrue("$seen", seen.size >= 5)
        assertTrue(answers >= 3)
    }

    @Test
    fun `단어장에서도 예문을 읽는다`() {
        open()
        openWord()
        assertEquals(emptyList<String>(), app.speaker.spoken)
        rule.onNodeWithContentDescription("예문 듣기").performScrollTo().performClick()
        assertEquals(listOf(sentence), app.speaker.spoken)
    }

    /** 문장에서 [index]번째 글자의 가운데를 누른다. */
    private fun touch(text: String, index: Int, after: androidx.compose.ui.unit.Dp = 0.dp) {
        val node = rule.onAllNodes(hasText(text) and !hasTestTag("chunk"))[0].performScrollTo()
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val at = layouts.single().getBoundingBox(index)
        node.performTouchInput { click(Offset(at.center.x + after.toPx(), at.center.y + (height - layouts.single().size.height) / 2f)) }
        rule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `덩어리의 둘째 줄, 문장 부호를 눌러도 맞고 먼 빈 곳은 아니다`() {
        open(fontScale = 2f)
        openWord()
        touch(sentence, 8) // 둘째 줄의 か
        assertEquals("食べたいですか", underlined())
        touch(sentence, 9) // 。은 바로 앞 덩어리
        assertEquals("", underlined())
        touch(sentence, 9, after = 60.dp)
        assertEquals("", underlined())
        for (i in 0..1) { touch(sentence, i); assertEquals(if (i == 0) "何が" else "", underlined()) }
    }

    @Test
    fun `화면을 돌려도 펼친 뜻이 남고 안내를 또 세지 않는다`() {
        val word = app.graph.book[9]!!
        var asked = 0
        val actions = object : ExampleActions {
            override fun speakExample(example: Example) = Unit
            override fun takeExampleHint(): Boolean { asked++; return true }
            override fun exampleOpened() = Unit
        }
        val tester = StateRestorationTester(rule)
        tester.setContent { NihongoTheme(AppTheme.SKY, false) { Column { ExampleSection(word, actions) } } }
        rule.onNodeWithText(hint).assertExists()
        chunk("何が").performClick()
        tester.emulateSavedInstanceStateRestore()
        assertEquals("何が", underlined())
        assertEquals(2, meanings().size)
        rule.onAllNodesWithText(hint).assertCountEquals(0)
        assertEquals(1, asked)
    }
}
