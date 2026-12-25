package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 이번 주 표시: 끝낸 날, 하다 멈춘 날, 공부하지 않은 날. */
class DayMarkTest {
    private val store = MemoryStore()
    private val engine = StudyEngine(store, FakeCatalog(400), goalMinutes = 10)
    private fun mark(day: Long, today: Long = day) = engine.marks(day..day, today)[day] ?: DayMark.NONE

    /** [count]개만 풀고 멈춘다. */
    private fun StudySession.some(count: Int) = repeat(count) {
        when (next()!!) { is Card -> cardSeen(1_000); is Question -> answer(true, 1_000, noonOf(day)) }
    }

    @Test
    fun `하던 중이면 세모, 마지막 답을 하는 순간 체크`() {
        assertEquals(DayMark.NONE, mark(DAY0))
        val session = engine.startSession(DAY0, Random(1))
        while (session.next() is Card) {
            session.some(1)
            assertEquals(DayMark.NONE, mark(DAY0)) // 카드만 봤다.
        }
        session.some(1)
        while (session.remaining > 0) {
            assertEquals(DayMark.STARTED, mark(DAY0))
            session.some(1)
        }
        // 다음을 누르기 전, 오늘 화면을 다시 읽기 전
        assertEquals(DayMark.FINISHED, mark(DAY0))
        assertEquals(DayMark.NONE, mark(DAY0 + 1))
    }

    @Test
    fun `못 끝내고 지난 날은 세모로 남고, 다음 날 끝내도 그대로다`() {
        engine.startSession(DAY0, Random(1)).some(9)
        assertEquals(DayMark.STARTED, mark(DAY0, today = DAY0 + 1))
        engine.startSession(DAY0 + 1, Random(1)).finish()
        assertEquals(DayMark.STARTED, mark(DAY0, today = DAY0 + 1))
        assertEquals(DayMark.FINISHED, mark(DAY0 + 1))
    }

    @Test
    fun `끝낸 뒤 더 하기나 이어서 복습을 하다 멈춰도 체크 그대로다`() {
        engine.startSession(DAY0, Random(1)).finish()
        engine.startExtra(DAY0, Random(1))!!.some(8)
        assertFalse(engine.today(DAY0).done)
        assertEquals(DayMark.FINISHED, mark(DAY0))

        val day = DAY0 + 1
        (201..290).forEach { store.saveState(wordState(it, day)) }
        engine.startSession(day, Random(1)).finish()
        engine.startMoreReviews(day, Random(1))!!.run { next(); answer(false, 1_000, noonOf(day)) }
        assertFalse(engine.today(day).done)
        assertEquals(DayMark.FINISHED, mark(day))
    }

    @Test
    fun `틀린 문제를 다시 풀 때까지는 세모, 마지막이 듣기라 남겨 두면 체크`() {
        val session = engine.startSession(DAY0, Random(1))
        while (session.remaining > 1) session.some(1)
        session.next()
        session.answer(false, 1_000, noonOf(DAY0))
        assertEquals(DayMark.STARTED, mark(DAY0))
        session.finish()
        assertEquals(DayMark.FINISHED, mark(DAY0))

        // 듣기를 모두 남겨 두고 나머지를 끝낸 날
        for (seed in 1..20) {
            val other = MemoryStore()
            val e = StudyEngine(other, FakeCatalog(400), 10)
            other.saveListeningMode(DAY0, ListeningMode.LATER)
            e.startSession(DAY0, Random(seed)).finish()
            assertTrue(other.postponed().isNotEmpty())
            assertEquals(mapOf(DAY0 to DayMark.FINISHED), e.marks(DAY0..DAY0, DAY0))
        }
    }

    @Test
    fun `적기 전에 공부한 날은 체크, 업데이트한 날 하던 중이면 세모`() {
        // 0.4.2까지는 끝냈는지 적지 않았다.
        engine.startSession(DAY0, Random(1)).some(9)
        store.saveDay(store.day(DAY0)!!.copy(finished = null))
        store.saveDay(DayRecord(DAY0 - 1, 3, 60, finished = null))
        assertEquals(DayMark.FINISHED, mark(DAY0 - 1, today = DAY0))
        assertEquals(DayMark.STARTED, mark(DAY0))
        // 업데이트한 뒤 이어서 하면 그날부터 바르게 적힌다.
        val session = engine.startSession(DAY0, Random(1))
        session.some(1)
        assertEquals(DayMark.STARTED, mark(DAY0, today = DAY0 + 1))
        session.finish()
        assertEquals(DayMark.FINISHED, mark(DAY0, today = DAY0 + 1))
        // 업데이트 전에 이미 끝낸 날은 오늘 화면을 볼 때 적힌다.
        store.saveDay(store.day(DAY0)!!.copy(finished = null))
        assertTrue(engine.today(DAY0).done)
        assertEquals(true, store.day(DAY0)!!.finished)
    }
}
