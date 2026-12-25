package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/** 화면에 보여 주는 숫자가 실제 규칙과 함께 바뀌는지. */
class ReviewRulesTest {
    private val config = StudyConfig()

    @Test
    fun `지금 규칙의 숫자`() {
        val rules = ReviewRules.of(config, 10)
        assertEquals(listOf(1, 7, 32, 118), rules.intervals)
        assertEquals(365, rules.maxIntervalDays)
        assertEquals(
            listOf(0 to QuestionType.MEANING_CHOICE, 1 to QuestionType.MEANING_TYPING, 7 to QuestionType.KANA_BUILD, 32 to QuestionType.KANA_WRITE),
            rules.steps.map { it.afterDays to it.type },
        )
        assertEquals(3..10, rules.newWords)
        assertEquals(60, rules.dailyReviews)
        assertEquals(1, rules.minNewWordsWhenBusy)
        assertEquals(5, rules.extraBatchSize)
        assertEquals(20, rules.maxNewWordsWithExtra)
        assertEquals(3, rules.maxWrongPerDay)
        assertEquals(MEANING, QuestionPicker(config, Capabilities(), Random(0)).forFirstDay(0))
    }

    @Test
    fun `목표 시간과 규칙을 바꾸면 따라 바뀐다`() {
        assertEquals(3..20, ReviewRules.of(config, 20).newWords)
        assertEquals(120, ReviewRules.of(config, 20).dailyReviews)

        // 더 자주 복습하면 간격이 줄고, 상한을 넘지 않는다.
        val often = ReviewRules.of(config.copy(desiredRetention = 0.95), 10).intervals
        assertEquals(1, often.first())
        assertEquals(true, often.last() < 118)
        assertEquals(100, ReviewRules.of(config.copy(maxIntervalDays = 100), 10).intervals.last())

        val ratios = config.reviewRatios + (Stage.REVIEW_1 to mapOf(QuestionType.MEANING_CHOICE to 90, QuestionType.MEANING_TYPING to 10))
        assertEquals(QuestionType.MEANING_CHOICE, ReviewRules.of(config.copy(reviewRatios = ratios), 10).steps[1].type)
    }

    private companion object { val MEANING = QuestionType.MEANING_CHOICE }
}
