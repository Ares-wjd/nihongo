package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Test

/** 기대값은 py-fsrs 6.3.4 기본값의 결과. */
class FsrsTest {
    private val fsrs = Fsrs()

    private fun check(m: Memory, stability: Double, difficulty: Double) {
        assertEquals(stability, m.stability, 0.0005)
        assertEquals(difficulty, m.difficulty, 0.0005)
    }

    @Test
    fun `py-fsrs와 안정도 난이도 간격이 같다`() {
        var m = fsrs.first(Rating.GOOD)
        check(m, 2.3065, 2.1181)
        val steps = listOf(
            Step(1, Rating.GOOD, 7.3153, 2.1112, 7),
            Step(7, Rating.GOOD, 31.6792, 2.1043, 32),
            Step(32, Rating.GOOD, 117.6689, 2.0975, 118),
            Step(118, Rating.AGAIN, 4.1974, 7.3877, 4), // 앱에서는 틀린 뒤라 다음 날로 고정된다.
            Step(1, Rating.GOOD, 6.1908, 7.3756, 6),
            Step(6, Rating.GOOD, 14.9151, 7.3634, 15),
        )
        for (s in steps) {
            m = fsrs.next(m, s.elapsed, s.rating)
            check(m, s.stability, s.difficulty)
            assertEquals(s.interval, fsrs.intervalDays(m.stability))
        }
    }

    @Test
    fun `어려움도 py-fsrs와 같다`() {
        var m = fsrs.first(Rating.GOOD)
        val steps = listOf(
            Step(1, Rating.HARD, 5.3188, 4.7529, 5),
            Step(4, Rating.HARD, 11.9232, 6.5019, 12),
            Step(8, Rating.GOOD, 26.1166, 6.4907, 26),
            Step(26, Rating.HARD, 48.2039, 7.6556, 48),
            Step(40, Rating.AGAIN, 2.7004, 9.2146, 3),
            Step(1, Rating.HARD, 3.3047, 9.4639, 3),
            Step(2, Rating.GOOD, 4.8390, 9.4496, 5),
        )
        for (s in steps) {
            m = fsrs.next(m, s.elapsed, s.rating)
            check(m, s.stability, s.difficulty)
            assertEquals(s.interval, fsrs.intervalDays(m.stability))
        }
        check(fsrs.first(Rating.HARD), 1.2931, 5.1122)
    }

    @Test
    fun `이미 알아요는 Easy 값`() {
        val m = fsrs.first(Rating.EASY)
        check(m, 8.2956, 1.0)
        assertEquals(8, fsrs.intervalDays(m.stability))
    }

    private data class Step(val elapsed: Long, val rating: Rating, val stability: Double, val difficulty: Double, val interval: Int)
}
