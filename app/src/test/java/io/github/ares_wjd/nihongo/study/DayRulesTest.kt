package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DayRulesTest {
    private val config = StudyConfig()
    private val start = Timing(10.0, 45.0)

    @Test
    fun `3시 59분과 4시는 다른 날`() {
        val zone = ZoneId.of("Asia/Seoul")
        fun day(text: String) = studyDayOf(LocalDateTime.parse(text).atZone(zone).toInstant(), zone)
        assertNotEquals(day("2026-12-25T03:59:59"), day("2026-12-25T04:00:00"))
        assertEquals(day("2026-12-24T23:00:00"), day("2026-12-25T03:59:59"))
        assertEquals(day("2026-12-25T04:00:00"), day("2026-12-26T03:59:59"))
    }

    @Test
    fun `새 단어 수는 남는 시간으로 정하고 최소와 최대를 지킨다`() {
        val rules = DayRules(config, 10)
        assertEquals(10, rules.newWordQuota(0, start))  // 13.3개분이지만 최대 10
        assertEquals(8, rules.newWordQuota(24, start))  // 360초 남음
        assertEquals(3, rules.newWordQuota(50, start))  // 100초 남음 → 최소
        assertEquals(3, rules.newWordQuota(500, start)) // 이미 넘침 → 최소
        assertEquals(20, DayRules(config, 20).newWordQuota(0, start))
    }

    @Test
    fun `복습이 하루 몫을 넘는 날이 7일 이어지면 그날부터 최소 1개`() {
        val rules = DayRules(config, 10)
        fun days(vararg scheduled: Int) = scheduled.mapIndexed { i, n -> DayRecord(DAY0 - i, n, 60) }
        assertEquals(1, rules.minNewWords(days(61).first(), days(61, 70, 80, 90, 61, 99)))
        assertEquals(3, rules.minNewWords(days(61).first(), days(61, 70, 80, 90, 61)))     // 아직 6일째
        assertEquals(3, rules.minNewWords(days(60).first(), days(61, 70, 80, 90, 61, 99))) // 오늘 넘지 않음
        assertEquals(3, rules.minNewWords(days(61).first(), days(61, 70, 60, 90, 61, 99))) // 사이에 넘지 않은 날
        assertEquals(1, rules.newWordQuota(60, start, 1))
    }

    @Test
    fun `평균 시간은 표본이 모이기 전에는 시작값, 이후 실제 평균`() {
        fun log(stage: Stage, first: Boolean, ms: Long, card: Long = 0) = AnswerLog(
            answeredAtMillis = 0, studyDay = DAY0, wordId = 1, type = QuestionType.MEANING_CHOICE, stage = stage,
            rating = Rating.GOOD, durationMillis = ms, cardMillis = card, source = AnswerSource.STUDY, firstOfDay = first,
        )
        val rules = DayRules(config, 10)
        assertEquals(start, rules.timing(List(29) { log(Stage.REVIEW_1, true, 5_000) }))

        val reviews = List(30) { log(Stage.REVIEW_1, true, 5_000) } + List(15) { log(Stage.REVIEW_1, false, 4_000) }
        val newWords = List(10) { log(Stage.FIRST_DAY, true, 10_000, card = 12_000) } + List(20) { log(Stage.FIRST_DAY, false, 4_000) }
        assertEquals(Timing(7.0, 30.0), rules.timing(reviews + newWords))

        // 한 시간 켜 둔 답은 60초로 센다.
        assertEquals(60.0, rules.timing(List(30) { log(Stage.REVIEW_1, true, 3_600_000) }).reviewSeconds, 0.0)
    }
}
