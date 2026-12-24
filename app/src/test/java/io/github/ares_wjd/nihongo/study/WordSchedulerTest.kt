package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordSchedulerTest {
    private val scheduler = WordScheduler()
    private val empty: (Long) -> Int = { 0 }

    @Test
    fun `확인용 숫자대로 날짜가 정해진다`() {
        // 복습이 하나도 없으면 원래 간격 그대로 들어간다.
        var day = DAY0
        var s = scheduler.start(1, Rating.GOOD, day)
        assertEquals(1, s.dueDay - day)
        for ((correct, interval) in listOf(true to 7, true to 32, true to 118, false to 1, true to 6, true to 15)) {
            day = s.dueDay
            s = scheduler.review(s, Rating.of(correct), day, empty)
            assertEquals(interval.toLong(), s.dueDay - day)
        }
        assertEquals(14.9151, s.stability, 0.0005)
        assertEquals(1, s.lapses)
        assertEquals(Stage.REVIEW_3, s.stage)
    }

    @Test
    fun `첫날 틀려도 첫 복습은 다음 날`() {
        val s = scheduler.start(1, Rating.AGAIN, DAY0)
        assertEquals(DAY0 + 1, s.dueDay)
        assertEquals(Stage.REVIEW_1, s.stage)
        assertEquals(0, s.lapses)
    }

    @Test
    fun `이미 알아요는 5~15일 중 복습이 가장 적은 날`() {
        val s = scheduler.startKnown(1, DAY0, empty)
        assertEquals(DAY0 + 10, s.dueDay) // 모두 같으면 10일
        assertEquals(Stage.REVIEW_2, s.stage)
        assertEquals(8.2956, s.stability, 0.0005)

        fun daysWith(counts: Map<Int, Int>) =
            scheduler.startKnown(1, DAY0) { counts[(it - DAY0).toInt()] ?: 9 }.dueDay - DAY0
        assertEquals(15, daysWith(mapOf(4 to 0, 6 to 3, 15 to 2, 16 to 0)))
        assertEquals(12, daysWith(mapOf(5 to 1, 12 to 1, 15 to 1)))
    }

    @Test
    fun `맞히면 다음 시기로 가고 다섯 번째부터는 그대로`() {
        var s = scheduler.start(1, Rating.GOOD, DAY0)
        val seen = List(6) { s = scheduler.review(s, Rating.GOOD, s.dueDay, empty); s.stage }
        assertEquals(listOf(Stage.REVIEW_2, Stage.REVIEW_3, Stage.REVIEW_4, Stage.REVIEW_5_PLUS, Stage.REVIEW_5_PLUS, Stage.REVIEW_5_PLUS), seen)
    }

    @Test
    fun `어려움도 맞힌 것으로 세고 다음 시기로 간다`() {
        val first = scheduler.start(1, Rating.GOOD, DAY0)
        val hard = scheduler.review(first, Rating.HARD, DAY0 + 1, empty)
        assertEquals(Stage.REVIEW_2, hard.stage)
        assertEquals(0, hard.lapses)
        assertEquals(5, hard.dueDay - hard.lastReviewDay) // Good이면 7일
    }

    @Test
    fun `간격 범위`() {
        val expected = mapOf(1 to 1..1, 2 to 2..2, 3 to 2..4, 7 to 5..9, 14 to 12..16, 32 to 28..36, 118 to 110..126)
        expected.forEach { (interval, range) -> assertEquals("$interval", range, scheduler.spreadRange(interval)) }
        assertEquals(365, scheduler.spreadRange(365).last)
    }

    @Test
    fun `범위 안에서 복습이 가장 적은 날을 고른다`() {
        val s = scheduler.start(1, Rating.GOOD, DAY0)
        val today = DAY0 + 1
        val counts = mapOf(5 to 3, 6 to 2, 7 to 9, 8 to 4, 9 to 1, 10 to 0)
        val next = scheduler.review(s, Rating.GOOD, today) { counts[(it - today).toInt()] ?: 0 }
        assertEquals(9, next.dueDay - today)
    }

    @Test
    fun `간격은 365일을 넘지 않는다`() {
        var s = scheduler.start(1, Rating.GOOD, DAY0)
        repeat(12) {
            val today = s.dueDay
            s = scheduler.review(s, Rating.GOOD, today, empty)
            assertTrue(s.dueDay - today <= 365)
        }
        assertEquals(365, s.dueDay - s.lastReviewDay)
        // 앞쪽 날이 붐벼도 상한 밖으로 밀리지 않는다.
        val crowded = scheduler.review(s, Rating.GOOD, s.dueDay) { if (it - s.dueDay <= 365) 5 else 0 }
        assertTrue(crowded.dueDay - s.dueDay <= 365)
    }
}
