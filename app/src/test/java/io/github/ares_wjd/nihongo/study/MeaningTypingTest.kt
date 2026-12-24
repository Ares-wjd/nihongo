package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.Example
import io.github.ares_wjd.nihongo.words.FormBuilder
import io.github.ares_wjd.nihongo.words.MeaningJudge
import io.github.ares_wjd.nihongo.words.PartOfSpeech
import io.github.ares_wjd.nihongo.words.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MeaningTypingTest {
    private fun word(id: Int, word: String, kana: String, pos: PartOfSpeech, meaning: String) =
        Word(id, id, word, kana, listOf(meaning), pos = pos, topic = "생활", importance = 3, example = Example(word, meaning, 0, word.length))

    private val words = listOf(
        word(1, "食べる", "たべる", PartOfSpeech.VERB_ICHIDAN, "먹다"),
        word(2, "水", "みず", PartOfSpeech.NOUN, "물"),
    )
    private val unlisted = mutableListOf<String>()

    private fun typing(learned: Boolean = true) =
        MeaningTyping(MeaningJudge(words, FormBuilder.build(words)), wordId = 1, learned = { learned }, onUnlisted = { unlisted += it })

    /** 차례로 입력한 결과. */
    private fun run(vararg texts: String): List<TypingStep> = typing().let { t -> texts.map(t::submit) }

    private val again = TypingStep.TryAgain(TypingHint.AGAIN)

    @Test
    fun `첫 번째에 맞히면 보통`() {
        assertEquals(listOf(TypingStep.Correct(Rating.GOOD)), run("먹는다"))
    }

    @Test
    fun `말투나 오타를 고쳐 맞히면 보통`() {
        assertEquals(listOf(TypingStep.TryAgain(TypingHint.TONE), TypingStep.Correct(Rating.GOOD)), run("먹어요", "먹어"))
        assertEquals(listOf(TypingStep.TryAgain(TypingHint.TYPO), TypingStep.Correct(Rating.GOOD)), run("막다", "먹다"))
        assertEquals("말투를 다시 봐 주세요", TypingHint.TONE.message)
        assertEquals("오타가 있는지 봐 주세요", TypingHint.TYPO.message)
        assertEquals("한 번 더 써 보세요", TypingHint.AGAIN.message)
    }

    @Test
    fun `그 밖의 이유로 두 번째에 맞히면 어려움`() {
        for (first in listOf("먹었다", "안 먹다", "물", "식사하다")) {
            assertEquals(first, listOf(again, TypingStep.Correct(Rating.HARD)), run(first, "먹다"))
        }
    }

    @Test
    fun `두 번째도 정답이 아니면 오답이고 한 줄 설명이 붙는다`() {
        assertEquals(TypingStep.Wrong("먹었다는 食べた(たべた)예요."), run("먹었다", "먹었다").last())
        assertEquals(TypingStep.Wrong("먹어요는 食べます(たべます)예요."), run("막다", "먹어요").last())
        assertEquals(TypingStep.Wrong("물은 水(みず)예요."), run("먹어요", "물").last())
        assertEquals(TypingStep.Wrong(null), run("먹어요", "막다").last())
        assertEquals(TypingStep.Wrong(null), run("물", "식사하다").last())
        val notLearned = typing(learned = false)
        notLearned.submit("물")
        assertEquals(TypingStep.Wrong("물은 다른 단어의 뜻이에요."), notLearned.submit("물"))
    }

    @Test
    fun `빈칸은 기회를 쓰지 않고 모르겠어요는 바로 오답`() {
        assertEquals(listOf(TypingStep.Blank, TypingStep.Blank, TypingStep.Correct(Rating.GOOD)), run("", " . ", "먹다"))
        assertEquals(TypingStep.Wrong(null), typing().dontKnow())
        val second = typing()
        second.submit("물")
        assertEquals(TypingStep.Wrong(null), second.dontKnow())
    }

    @Test
    fun `끝난 뒤에는 더 받지 않는다`() {
        val t = typing()
        t.submit("먹다")
        assertThrows(IllegalStateException::class.java) { t.submit("먹다") }
        assertThrows(IllegalStateException::class.java) { t.dontKnow() }
    }

    @Test
    fun `목록에 없던 말만 저장한다`() {
        run("식사하다", "먹다")
        run("물", "밥 먹기")
        run("먹었다", "막다")
        run("먹어요", "먹다")
        assertEquals(listOf("식사하다", "밥 먹기"), unlisted)
    }
}
