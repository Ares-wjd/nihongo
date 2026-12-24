package io.github.ares_wjd.nihongo.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeaningJudgeTest {
    private fun entry(id: Int, word: String, kana: String, pos: PartOfSpeech, vararg meanings: String) = Word(
        id, id, word, kana, meanings.toList(), pos = pos, topic = "생활", importance = 3, example = Example(word, "뜻", 0, word.length, ExampleSource.Own),
    )

    private val words = listOf(
        entry(1, "食べる", "たべる", PartOfSpeech.VERB_ICHIDAN, "먹다"),
        entry(2, "水", "みず", PartOfSpeech.NOUN, "물"),
        entry(3, "本", "ほん", PartOfSpeech.NOUN, "책"),
        entry(4, "大きい", "おおきい", PartOfSpeech.ADJECTIVE_I, "크다").copy(synonyms = listOf("커다랗다")),
        entry(5, "買う", "かう", PartOfSpeech.VERB_GODAN, "사다"),
        entry(6, "寝る", "ねる", PartOfSpeech.VERB_ICHIDAN, "자다"),
        entry(7, "母", "はは", PartOfSpeech.NOUN, "어머니(내 어머니를 남에게 말할 때)", "어머니"),
        entry(8, "お母さん", "おかあさん", PartOfSpeech.NOUN, "어머니(부를 때, 남의 어머니)", "어머니"),
        entry(9, "ありがとう", "ありがとう", PartOfSpeech.EXPRESSION, "고마워")
            .copy(polite = WordForm("ありがとうございます", "ありがとうございます", listOf("고마워요", "고맙습니다"))),
        entry(10, "パン", "パン", PartOfSpeech.NOUN, "빵"),
        entry(11, "一", "いち", PartOfSpeech.NUMERAL, "일(숫자 1)", "하나", "일", "1"),
        entry(12, "二", "に", PartOfSpeech.NUMERAL, "이", "둘", "2"),
        entry(13, "お茶", "おちゃ", PartOfSpeech.NOUN, "차(마시는 차)", "차"),
    )
    private val judge = MeaningJudge(words, FormBuilder.build(words))
    private val all: (Int) -> Boolean = { true }
    private val none: (Int) -> Boolean = { false }

    @Test
    fun `인정 뜻과 기본형이 되는 말은 정답`() {
        for (text in listOf("먹다", "먹는다", "먹어", "먹는", "먹을", " 먹 다. ", "먹다!")) assertEquals(text, Verdict.Correct, judge.judge(1, text))
        for (text in listOf("크다", "커", "큰", "커다란")) assertEquals(text, Verdict.Correct, judge.judge(4, text))
        assertEquals(Verdict.Correct, judge.judge(7, "어머니"))
        assertEquals(Verdict.Correct, judge.judge(11, "1"))
    }

    @Test
    fun `빈칸은 제출되지 않는다`() {
        for (text in listOf("", "  ", "...", "!?")) assertNull(judge.judge(1, text))
    }

    @Test
    fun `말투, 다른 형태, 다른 단어, 오타, 목록에 없는 말을 나눈다`() {
        assertTrue(judge.judge(1, "먹어요") is Verdict.Tone)
        assertTrue(judge.judge(1, "먹습니다") is Verdict.Tone)
        assertTrue(judge.judge(9, "고맙습니다") is Verdict.Tone)
        assertTrue(judge.judge(1, "먹었다") is Verdict.OtherForm)
        assertTrue(judge.judge(1, "안 먹어") is Verdict.OtherForm)
        assertEquals(Verdict.OtherWord(listOf(2)), judge.judge(1, "물"))
        assertEquals(Verdict.OtherWord(listOf(7, 8)), judge.judge(1, "어머니"))
        assertEquals(Verdict.Typo, judge.judge(1, "막다"))
        assertEquals(Verdict.Typo, judge.judge(1, "머다"))   // 받침이 빠짐
        assertEquals(Verdict.Typo, judge.judge(3, "첵"))
        assertEquals(Verdict.Unlisted, judge.judge(1, "식사하다"))
        // 한 글자만 달라도 다른 단어의 뜻이면 오타가 아니다.
        assertEquals(Verdict.OtherWord(listOf(6)), judge.judge(5, "자다"))
        assertEquals(Verdict.OtherWord(listOf(12)), judge.judge(11, "2"))
        assertEquals(Verdict.Unlisted, judge.judge(11, "5")) // 숫자는 오타로 보지 않는다.
    }

    @Test
    fun `오답 설명`() {
        assertEquals("먹었다는 食べた(たべた)예요.", judge.explain(1, "먹었다", all))
        assertEquals("안 먹어는 食べない(たべない)예요.", judge.explain(1, "안 먹어", all))
        assertEquals("먹습니다는 食べます(たべます)예요.", judge.explain(1, "먹습니다.", all))
        assertEquals("고마워요는 ありがとうございます예요.", judge.explain(9, "고마워요", all))
        assertEquals("물은 水(みず)예요.", judge.explain(1, "물", all))
        assertEquals("책은 本(ほん)이에요.", judge.explain(1, "책", all))
        assertEquals("빵은 パン이에요.", judge.explain(1, "빵", all))
        assertEquals("1은 一(いち)예요.", judge.explain(2, "1", all))
        assertEquals("2는 二(に)예요.", judge.explain(2, "2", all))
        // 배운 단어 중 순서 번호가 가장 작은 것, 안 배웠으면 어떤 단어인지 말하지 않는다.
        assertEquals("어머니는 母(はは)예요.", judge.explain(1, "어머니", all))
        assertEquals("어머니는 お母さん(おかあさん)이에요.", judge.explain(1, "어머니") { it == 8 })
        assertEquals("물은 다른 단어의 뜻이에요.", judge.explain(1, "물", none))
        assertNull(judge.explain(1, "식사하다", all))
        assertNull(judge.explain(1, "막다", all))
    }

    @Test
    fun `고르기에서 잘못 고른 보기 설명`() {
        assertEquals("水(みず)는 '물'이라는 뜻이에요.", judge.explainJapaneseChoice(2))
        assertEquals("お茶(おちゃ)는 '차'라는 뜻이에요.", judge.explainJapaneseChoice(13))
        assertEquals("本(ほん)은 '책'이라는 뜻이에요.", judge.explainJapaneseChoice(3))
        assertEquals("차는 お茶(おちゃ)예요.", judge.explainMeaningChoice(13, all))
        assertEquals("차는 다른 단어의 뜻이에요.", judge.explainMeaningChoice(13, none))
    }

    @Test
    fun `자음이나 모음 하나 차이`() {
        assertTrue(Hangul.differsByOneLetter("물", "불"))
        assertTrue(Hangul.differsByOneLetter("먹다", "먹더"))
        assertTrue(Hangul.differsByOneLetter("가다", "간다"))
        assertFalse(Hangul.differsByOneLetter("먹다", "먹다"))
        assertFalse(Hangul.differsByOneLetter("먹다", "막더"))
        assertFalse(Hangul.differsByOneLetter("책", "책상"))
    }
}
