package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.ConfusableGroup
import io.github.ares_wjd.nihongo.words.Example
import io.github.ares_wjd.nihongo.words.MeaningJudge
import io.github.ares_wjd.nihongo.words.MeaningText
import io.github.ares_wjd.nihongo.words.PartOfSpeech
import io.github.ares_wjd.nihongo.words.PartOfSpeech.NOUN
import io.github.ares_wjd.nihongo.words.PartOfSpeech.VERB_GODAN
import io.github.ares_wjd.nihongo.words.PartOfSpeech.VERB_ICHIDAN
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordJson
import io.github.ares_wjd.nihongo.words.WordPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class QuizMakerTest {
    private fun word(id: Int, word: String, kana: String, pos: PartOfSpeech, vararg meanings: String, topic: String = "생활") =
        Word(id, id, word, kana, meanings.toList(), pos = pos, topic = topic, importance = 3, example = Example(word, "뜻", 0, word.length))

    private val words = listOf(
        word(1, "箸", "はし", NOUN, "젓가락"),
        word(2, "橋", "はし", NOUN, "다리"),
        word(3, "水", "みず", NOUN, "물"),
        word(4, "犬", "いぬ", NOUN, "개"),
        word(5, "猫", "ねこ", NOUN, "고양이"),
        word(6, "母", "はは", NOUN, "어머니(내 어머니)", "어머니"),
        word(7, "お母さん", "おかあさん", NOUN, "어머니(부를 때)", "어머니"),
        word(8, "父", "ちち", NOUN, "아버지"),
        word(9, "食べる", "たべる", VERB_ICHIDAN, "먹다"),
        word(10, "飲む", "のむ", VERB_GODAN, "마시다"),
        word(11, "読む", "よむ", VERB_GODAN, "읽다"),
        word(12, "住む", "すむ", VERB_GODAN, "살다"),
        word(13, "休む", "やすむ", VERB_GODAN, "쉬다"),
        word(14, "シャツ", "シャツ", NOUN, "셔츠"),
        word(15, "右", "みぎ", NOUN, "오른쪽"),
        word(16, "左", "ひだり", NOUN, "왼쪽"),
        word(17, "手", "て", NOUN, "손"),
    )
    private val groups = listOf(ConfusableGroup(40, listOf(10, 11, 12, 13)), ConfusableGroup(40, listOf(6, 7, 8)))
    private val maker = WordPack.of(words, groups).let { QuizMaker(it, MeaningJudge(it)) }

    private fun choices(id: Int, type: QuestionType, stage: Stage, learned: Set<Int> = emptySet()): List<ChoiceQuiz> =
        (0 until 200).map { maker.make(Question(id, type, stage), learned::contains, Random(it)) as ChoiceQuiz }

    private fun ChoiceQuiz.wrong() = options.map { it.id } - word.id

    @Test
    fun `보기는 정답을 넣어 서로 다른 4개이고 자리는 섞인다`() {
        val quizzes = choices(3, QuestionType.MEANING_CHOICE, Stage.FIRST_DAY)
        quizzes.forEach { assertEquals(4, it.options.toSet().size); assertTrue(it.word in it.options) }
        assertEquals(setOf(0, 1, 2, 3), quizzes.map { it.options.indexOf(it.word) }.toSet())
    }

    @Test
    fun `뜻이 겹치는 단어는 보기에 없다`() {
        for (type in listOf(QuestionType.MEANING_CHOICE, QuestionType.WORD_CHOICE, QuestionType.LISTENING_CHOICE)) {
            for (stage in Stage.entries) choices(6, type, stage).forEach { assertFalse(7 in it.wrong()) }
        }
    }

    @Test
    fun `듣고 고르기에는 소리가 같은 다른 단어가 없다`() {
        for (stage in Stage.entries) choices(1, QuestionType.LISTENING_CHOICE, stage).forEach { assertFalse(2 in it.wrong()) }
        // 글자가 보이는 문제에는 나와도 된다.
        assertTrue(choices(1, QuestionType.MEANING_CHOICE, Stage.FIRST_DAY).any { 2 in it.wrong() })
    }

    @Test
    fun `첫날과 첫 복습은 품사가 같고 헷갈리는 묶음이 아닌 단어`() {
        for (stage in listOf(Stage.FIRST_DAY, Stage.REVIEW_1)) {
            choices(3, QuestionType.MEANING_CHOICE, stage).forEach { quiz -> assertTrue(quiz.options.all { it.pos == NOUN }) }
            choices(8, QuestionType.MEANING_CHOICE, stage).forEach { assertTrue(it.wrong().none { id -> id in listOf(6, 7) }) }
            // 묶음이 아닌 동사는 하나뿐이다. 그것을 먼저 쓰고, 모자라면 묶음 안의 동사를 쓴다.
            choices(10, QuestionType.MEANING_CHOICE, stage).forEach { quiz -> assertTrue(9 in quiz.wrong() && quiz.wrong().all { it in 9..13 }) }
        }
    }

    @Test
    fun `두 번째 복습부터 틀린 보기 셋 중 둘은 비슷한 단어`() {
        for (stage in Stage.entries.drop(2)) {
            choices(10, QuestionType.MEANING_CHOICE, stage).forEach { quiz -> assertTrue(quiz.wrong().count { it in 11..13 } >= 2) }
        }
    }

    @Test
    fun `틀린 보기는 배운 단어가 먼저`() {
        val learned = setOf(4, 5, 15)
        choices(3, QuestionType.WORD_CHOICE, Stage.FIRST_DAY, learned).forEach { assertEquals(learned, it.wrong().toSet()) }
        choices(10, QuestionType.WORD_CHOICE, Stage.REVIEW_3, setOf(12, 13)).forEach { assertTrue(it.wrong().containsAll(listOf(12, 13))) }
    }

    @Test
    fun `단어가 적어도 멈추지 않는다`() {
        val few = words.take(2)
        val quiz = WordPack.of(few).let { QuizMaker(it, MeaningJudge(it)) }.make(Question(1, QuestionType.WORD_CHOICE, Stage.REVIEW_3), { false }, Random(1))
        assertEquals(2, (quiz as ChoiceQuiz).options.size)
    }

    private fun tiles(id: Int, stage: Stage, seed: Int = 1) =
        (maker.make(Question(id, QuestionType.KANA_BUILD, stage), { false }, Random(seed)) as BuildQuiz).tiles

    @Test
    fun `타일은 글자 수의 1,5배, 세 번째 복습부터 2배`() {
        for (stage in Stage.entries) {
            val times = if (stage >= Stage.REVIEW_3) 2.0 else 1.5
            for (word in words) assertEquals(Math.ceil(word.kana.length * times).toInt(), tiles(word.id, stage).size)
        }
    }

    @Test
    fun `타일로 정답을 만들 수 있고 틀린 타일은 정답 글자가 아니다`() {
        for (word in words) for (seed in 0..20) {
            val left = tiles(word.id, Stage.REVIEW_4, seed).toMutableList()
            word.kana.forEach { assertTrue(left.remove(it)) }
            assertTrue(left.none { it in word.kana })
            assertEquals(left.size, left.toSet().size)
        }
    }

    @Test
    fun `틀린 타일은 헷갈리는 글자부터, 같은 종류의 글자로`() {
        for (seed in 0..20) {
            val extra = tiles(14, Stage.FIRST_DAY, seed) - "シャツ".toList()
            assertTrue("$extra", extra.all { it in "ヤジッヅ" || it in 'ァ'..'ヶ' })
            assertTrue("$extra", extra.any { it in "ヤジッヅシツャ" })
            assertTrue(tiles(4, Stage.REVIEW_4, seed).all { it in 'ぁ'..'ゖ' })
        }
        assertTrue((0..50).any { 'め' in tiles(4, Stage.REVIEW_4, it) }) // ぬ의 짝
    }

    @Test
    fun `뜻 쓰기는 단어만 준다`() {
        assertEquals(TypingQuiz(words[2]), maker.make(Question(3, QuestionType.MEANING_TYPING, Stage.REVIEW_1), { true }, Random(1)))
    }

    private val real = WordPack.of(WordJson.readWords(File("../words/data/words.json").readText()).words)
    private val realMaker = QuizMaker(real, MeaningJudge(real))
    private fun writing(word: String) = realMaker.make(Question(real.words.single { it.word == word }.id, QuestionType.KANA_WRITE, Stage.REVIEW_4), { true }, Random(1)) as KanaQuiz

    @Test
    fun `다른 읽기는 틀린 답이 아니다`() {
        for ((word, reading) in listOf("家" to "うち", "七" to "しち", "四" to "し", "九" to "く", "何" to "なん")) {
            assertEquals("${reading}도 맞아요. 이번에는 다른 읽기로 써 보세요", writing(word).alternativeOf(reading)!!.notice)
            assertEquals(null, writing(word).alternativeOf(real.words.single { it.word == word }.kana))
        }
        assertEquals(null, writing("家").alternativeOf("いす"))
        // 가나 조립도 같다.
        val build = realMaker.make(Question(100, QuestionType.KANA_BUILD, Stage.REVIEW_4), { true }, Random(1)) as KanaQuiz
        assertEquals(writing("家").alternatives, build.alternatives)
    }

    @Test
    fun `같은 뜻의 다른 단어도 틀린 답이 아니고 말만 같은 단어는 아니다`() {
        val mother = maker.make(Question(6, QuestionType.KANA_WRITE, Stage.REVIEW_4), { true }, Random(1)) as KanaQuiz
        assertEquals("お母さん(おかあさん)도 '어머니'예요. 이번에는 다른 단어로 써 보세요", mother.alternativeOf("おかあさん")!!.notice)
        // はい의 "네"와 四의 "네"는 다른 말이다.
        assertEquals(null, writing("はい").alternativeOf("よん"))
        assertEquals(null, writing("四").alternativeOf("はい"))
    }

    @Test
    fun `표기가 같고 읽기가 다른 단어는 보여 주는 뜻으로 가려진다`() {
        val same = real.words.groupBy { it.word }.values.filter { it.size > 1 }
        assertTrue(same.any { words -> words.map { it.kana }.toSet() == setOf("ぶん", "ふん") })
        for (words in same) {
            assertEquals(words.size, words.map { it.kana }.toSet().size)
            assertEquals(words.size, words.map { MeaningText.normalize(it.meanings.first()) }.toSet().size)
            for (word in words) for (type in listOf(QuestionType.KANA_BUILD, QuestionType.KANA_WRITE)) {
                val quiz = realMaker.make(Question(word.id, type, Stage.REVIEW_4), { true }, Random(1)) as KanaQuiz
                assertTrue(quiz.alternatives.none { other -> words.any { it.kana == other.kana } }) // 짝의 읽기는 그냥 틀린 답이다.
            }
        }
    }

    @Test
    fun `한국어 글자만 같은 단어를 같은 뜻이라고 하지 않는다`() {
        assertEquals("目(め)도 '눈'이에요. 이번에는 다른 단어로 써 보세요", writing("雪").alternativeOf("め")!!.notice)
        assertEquals("車(くるま)도 '차'예요. 이번에는 다른 단어로 써 보세요", writing("お茶").alternativeOf("くるま")!!.notice)
    }

    @Test
    fun `글자 수가 다른 답`() {
        val mother = maker.make(Question(6, QuestionType.KANA_WRITE, Stage.REVIEW_4), { true }, Random(1)) as KanaQuiz // はは
        val formal = maker.make(Question(7, QuestionType.KANA_WRITE, Stage.REVIEW_4), { true }, Random(1)) as KanaQuiz // おかあさん
        // 긴 답은 칸이 찰 때까지만 쓸 수 있다.
        assertEquals("おかあさん", mother.alternativeOf("おか")!!.kana)
        assertEquals(null, mother.alternativeOf("おと"))
        assertFalse(mother.endsEarly("お"))
        // 짧은 답은 칸이 남아도 끝난 것으로 본다.
        assertTrue(formal.endsEarly("はは"))
        assertFalse(formal.endsEarly("は"))
        assertTrue(writing("四").endsEarly("し"))
        assertTrue(writing("九").endsEarly("く"))
        // 정답의 앞부분이기도 하면 이어서 쓸 수 있다.
        val word = words[2].copy(kana = "ななつ")
        assertFalse(WriteQuiz(word, listOf(Alternative("なな", ""))).endsEarly("なな"))
    }
}
