package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 앞으로 7일 복습의 예상. 카드 15초, 문제 하나 10초로 푼다. */
class ForecastTest {
    private fun user(goal: Int = 10, words: Int = 2_000) = MemoryStore().let { it to StudyEngine(it, FakeCatalog(words), goal) }

    private fun MemoryStore.everything() = listOf(states.toMap(), log.toList(), daysBefore(Long.MAX_VALUE, 1_000), postponed(), relearnWords())

    @Test
    fun `10분씩 7일 모두 맞힌 뒤의 예상`() {
        val (store, engine) = user()
        for (d in 0L..6) engine.startSession(DAY0 + d, Random(d)).finish()
        val evening = engine.records(DAY0 + 6).upcoming
        assertEquals((DAY0 + 7..DAY0 + 13).toList(), evening.map { it.day })
        assertEquals(store.dueCounts(DAY0 + 7..DAY0 + 13).values.sum(), evening.sumOf { it.scheduled })
        // 잡힌 것만 보면 모레부터 반도 안 된다. 다음 날 아침에 보면 하루 15~18개.
        assertEquals(listOf(13, 5, 6, 7, 7, 8, 8), evening.map { it.scheduled })
        assertEquals(listOf(13, 15, 16, 16, 16, 17, 17), evening.map { it.expected })
        assertEquals(listOf(15, 16, 16, 16, 17, 17, 18), engine.records(DAY0 + 7).upcoming.map { it.expected })
    }

    @Test
    fun `예상대로 실제로 다 맞히면 그만큼 나온다`() {
        for (goal in listOf(10, 20)) {
            val (store, engine) = user(goal)
            val random = Random(goal)
            for (d in 0L..20) engine.startSession(DAY0 + d, random).finish { random.nextDouble() < 0.9 }
            val today = DAY0 + 21
            // 오늘은 하다 멈춘 상태에서 본다.
            engine.startSession(today, random).run { repeat(9) { when (next()!!) { is Card -> cardSeen(15_000); is Question -> answer(true, 10_000, noonOf(today)) } } }
            val before = store.everything()
            val upcoming = engine.records(today).upcoming
            assertEquals(before, store.everything()) // 저장된 기록은 그대로다.

            val real = (today..today + 7).map { d -> store.dueUntil(d).size.also { if (d < today + 7) engine.startSession(d, random).finish() } }.drop(1)
            println("목표 ${goal}분 예상 ${upcoming.map { it.expected }}, 실제 $real")
            upcoming.zip(real).forEach { (day, count) -> assertTrue("$upcoming $real", count - day.expected in -3..3) }
            assertTrue(upcoming.all { it.expected >= it.scheduled })
        }
    }

    @Test
    fun `밀린 복습은 하루 몫씩 넘어가고, 목표를 바꾸면 내일부터 다르며, 새 단어가 없으면 잡힌 것에서 시작한다`() {
        val (store, engine) = user()
        (1..200).forEach { store.saveState(wordState(it, DAY0 - 1, Stage.REVIEW_5_PLUS, stability = 60.0)) }
        val late = engine.records(DAY0).upcoming
        assertEquals(0, late[0].scheduled)
        assertEquals(140 + engine.plan(DAY0).newWords.size, late[0].expected) // 오늘 60개를 하고 남은 것과 오늘 시작한 새 단어

        val (_, fresh) = user()
        val same = fresh.records(DAY0).upcoming.map { it.expected }
        val more = fresh.records(DAY0, laterGoalMinutes = 20).upcoming.map { it.expected }
        assertEquals(same[0], more[0]) // 오늘 시작한 단어는 같다.
        assertTrue("$same $more", more[1] > same[1])

        val (few, last) = user(words = 10)
        last.startSession(DAY0, Random(1)).finish()
        assertEquals(few.dueCounts(DAY0 + 1..DAY0 + 1)[DAY0 + 1], last.records(DAY0).upcoming[0].expected)
        assertTrue(user(words = 0).second.records(DAY0).upcoming.all { it.expected == 0 })
    }

    @Test
    fun `남겨 둔 듣기와 정정된 단어가 있어도 끝까지 계산한다`() {
        val (store, engine) = user()
        (1..30).forEach { store.saveState(wordState(it, DAY0)) }
        store.saveRelearn(RelearnWord(40, 1, meaning = true, reading = false, fromDay = DAY0 + 1))
        store.saveListeningMode(DAY0, ListeningMode.LATER)
        engine.startSession(DAY0, Random(1)).finish()
        assertTrue(store.postponed().isNotEmpty())
        val before = store.everything()
        val upcoming = engine.records(DAY0).upcoming
        assertEquals(before, store.everything())
        assertTrue("$upcoming", upcoming.all { it.expected >= it.scheduled && it.expected in 1..60 })
    }
}
