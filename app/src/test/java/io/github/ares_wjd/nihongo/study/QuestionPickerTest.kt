package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.study.QuestionType.KANA_BUILD
import io.github.ares_wjd.nihongo.study.QuestionType.KANA_WRITE
import io.github.ares_wjd.nihongo.study.QuestionType.LISTENING_CHOICE
import io.github.ares_wjd.nihongo.study.QuestionType.MEANING_CHOICE
import io.github.ares_wjd.nihongo.study.QuestionType.MEANING_TYPING
import io.github.ares_wjd.nihongo.study.QuestionType.WORD_CHOICE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QuestionPickerTest {
    private val config = StudyConfig()
    private fun picker(listening: Boolean = true, writing: Boolean = true) =
        QuestionPicker(config, Capabilities(listening, writing), Random(1))

    private fun shares(count: Int = 40_000, pick: () -> QuestionType): Map<QuestionType, Double> =
        List(count) { pick() }.groupingBy { it }.eachCount().mapValues { it.value * 100.0 / count }

    private fun assertShares(expected: Map<QuestionType, Int>, actual: Map<QuestionType, Double>) {
        assertEquals(expected.keys, actual.keys)
        expected.forEach { (type, share) -> assertEquals("$type", share.toDouble(), actual.getValue(type), 1.0) }
    }

    @Test
    fun `복습 비율은 합이 100이고 그대로 나온다`() {
        assertEquals(Stage.entries.drop(1).toSet(), config.reviewRatios.keys)
        config.reviewRatios.forEach { (stage, ratios) ->
            assertEquals("$stage", 100, ratios.values.sum())
            val p = picker()
            assertShares(ratios, shares { p.forReview(stage, 3) })
        }
    }

    @Test
    fun `첫날 비율은 33 17 30 20`() {
        val p = picker()
        var step = 0
        val actual = shares(60_000) { p.forFirstDay(step++ % 3) }
        assertShares(mapOf(MEANING_CHOICE to 33, WORD_CHOICE to 17, LISTENING_CHOICE to 30, KANA_BUILD to 20), actual)
    }

    @Test
    fun `가나 쓰기를 못 내면 가나 조립으로`() {
        val noWriting = picker(writing = false)
        val expected = mapOf(LISTENING_CHOICE to 20, MEANING_TYPING to 25, KANA_BUILD to 55)
        assertShares(expected, shares { noWriting.forReview(Stage.REVIEW_5_PLUS, 3) })
        val longWord = picker()
        assertShares(expected, shares { longWord.forReview(Stage.REVIEW_5_PLUS, 6) })
        assertTrue(List(1000) { longWord.forReview(Stage.REVIEW_5_PLUS, 5) }.contains(KANA_WRITE))
    }

    @Test
    fun `소리가 없으면 첫날은 뜻 고르기, 복습은 뜻 쓰기`() {
        val p = picker(listening = false)
        assertEquals(setOf(MEANING_CHOICE, WORD_CHOICE), shares { p.forFirstDay(1) }.keys)
        assertShares(mapOf(MEANING_CHOICE to 10, MEANING_TYPING to 80, KANA_BUILD to 10), shares { p.forReview(Stage.REVIEW_1, 3) })
    }

    @Test
    fun `한 단계 쉬운 유형`() {
        assertEquals(
            listOf(MEANING_CHOICE, MEANING_CHOICE, WORD_CHOICE, LISTENING_CHOICE, MEANING_TYPING, KANA_BUILD),
            QuestionType.entries.map(picker()::easierThan),
        )
        assertEquals(WORD_CHOICE, picker(listening = false).easierThan(MEANING_TYPING))
    }
}
