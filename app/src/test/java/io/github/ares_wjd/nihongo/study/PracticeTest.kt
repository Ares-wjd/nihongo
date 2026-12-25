package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PracticeTest {
    private val store = MemoryStore()
    private val engine = StudyEngine(store, FakeCatalog(200), 10)

    private fun learn(count: Int) = repeat(count) { store.saveState(wordState(it + 1, DAY0 + 5, Stage.REVIEW_2, last = DAY0 - 1)) }

    @Test
    fun `고른 단어를 한 번씩 5종을 섞어 내고 틀린 단어만 내일로 당긴다`() {
        learn(60)
        store.saveState(wordState(61, DAY0)) // 오늘 복습이 남은 단어
        val practice = engine.startPractice(DAY0, Random(1)) { it % 2 == 1 }!!
        assertEquals(30, practice.remaining)
        val types = mutableSetOf<QuestionType>()
        val asked = mutableListOf<Int>()
        while (true) {
            val q = practice.next() ?: break
            assertEquals(q, practice.next())
            assertEquals(AnswerSource.PRACTICE, q.source)
            types += q.type
            asked += q.wordId
            val expected = if (q.wordId == 3) AnswerResult.PRACTICE_WRONG else AnswerResult.CORRECT
            assertEquals(expected, practice.answer(if (q.wordId == 3) Rating.AGAIN else Rating.HARD, 1_000, noonOf(DAY0)))
        }
        assertEquals((1..60).filter { it % 2 == 1 }, asked.sorted())
        assertEquals(QuestionType.entries.toSet() - QuestionType.KANA_WRITE, types)
        assertEquals(29 to listOf(3), practice.correct to practice.wrongWords)
        assertEquals(1f, practice.progress)
        assertEquals(DAY0 + 1, store.state(3)!!.dueDay)
        assertTrue(store.states.values.filter { it.wordId !in listOf(3, 61) }.all { it.dueDay == DAY0 + 5 })
        // 자유 연습은 공부한 날이나 오늘 결과에 들어가지 않는다.
        assertNull(store.day(DAY0))
        assertEquals(0, engine.summary(DAY0).words)
    }

    @Test
    fun `듣기를 못 하면 연습에도 내지 않는다`() {
        learn(60)
        fun types(practice: PracticeSession) = generateSequence { practice.next()?.also { practice.answer(Rating.GOOD, 1, noonOf(DAY0)) } }.map { it.type }.toSet()
        assertFalse(QuestionType.LISTENING_CHOICE in types(engine.startPractice(DAY0, Random(1), Capabilities(listening = false))!!))
        for (mode in listOf(ListeningMode.LATER, ListeningMode.SKIP)) {
            store.saveListeningMode(DAY0, mode)
            assertFalse(QuestionType.LISTENING_CHOICE in types(engine.startPractice(DAY0, Random(1))!!))
        }
        store.saveListeningMode(DAY0, ListeningMode.NORMAL)
        val practice = engine.startPractice(DAY0, Random(1))!!
        while (practice.next()!!.type != QuestionType.LISTENING_CHOICE) practice.answer(Rating.GOOD, 1, noonOf(DAY0))
        val word = practice.next()!!.wordId
        practice.skipListening()
        assertEquals(word to QuestionType.MEANING_CHOICE, practice.next()!!.let { it.wordId to it.type })
        assertFalse(QuestionType.LISTENING_CHOICE in types(practice))
        assertEquals(ListeningMode.NORMAL, store.listeningMode(DAY0)) // 오늘 공부에는 영향이 없다.
    }

    @Test
    fun `인식 자료가 있으면 5글자 이하인 단어에 가나 쓰기도 나오고, 가나 조립으로 바꿀 수 있다`() {
        learn(120)
        val practice = engine.startPractice(DAY0, Random(1), Capabilities(kanaWriting = true))!!
        val written = mutableListOf<Int>()
        while (true) {
            val q = practice.next() ?: break
            if (q.type == QuestionType.KANA_WRITE) {
                written += q.wordId
                if (written.size == 1) {
                    practice.buildInsteadOfWriting()
                    assertEquals(q.copy(type = QuestionType.KANA_BUILD), practice.next())
                }
            }
            practice.answer(Rating.GOOD, 1, noonOf(DAY0))
        }
        assertTrue("${written.size}", written.size > 8)
        assertTrue(written.all { FakeCatalog(200).kanaLength(it) <= 5 })
        assertEquals(120, practice.correct) // 바꿔도 벌점이 없다.
    }

    @Test
    fun `연습할 단어가 없으면 시작하지 않는다`() = assertNull(engine.startPractice(DAY0, Random(1)))

    @Test
    fun `기록과 공부한 날`() {
        engine.startSession(DAY0, Random(1)).finish { it.wordId != 2 }
        engine.startSession(DAY0 + 2, Random(1)).finish()
        val records = engine.records(DAY0 + 2)
        assertEquals(30, records.days.size)
        assertEquals(DAY0 + 2, records.days[0].day)
        assertEquals(DayResult(DAY0 + 1, 0, 0), records.days[1])
        assertEquals(DayResult(DAY0, 10, 9), records.days[2])
        assertEquals(200, records.notStarted + records.stages.values.sum())
        assertEquals((DAY0 + 3..DAY0 + 9).toList(), records.upcoming.map { it.day })
        assertEquals(store.dueCounts(DAY0 + 3..DAY0 + 9).values.sum(), records.upcoming.sumOf { it.scheduled })
        assertEquals(listOf(DayMark.NONE, DayMark.FINISHED, DayMark.RESTED, DayMark.FINISHED, DayMark.NONE), engine.marks(DAY0 - 1..DAY0 + 3, today = DAY0 + 2))
        assertEquals(2, records.bestStreak)
    }
}
