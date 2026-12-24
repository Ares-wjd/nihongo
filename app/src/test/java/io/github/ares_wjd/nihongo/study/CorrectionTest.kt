package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.CorrectionKind
import io.github.ares_wjd.nihongo.words.CorrectionKind.MEANING
import io.github.ares_wjd.nihongo.words.CorrectionKind.READING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 업데이트로 뜻이나 읽기가 정정된 단어. */
class CorrectionTest {
    private val store = MemoryStore()
    private val catalog = FakeCatalog(300)
    private val engine = StudyEngine(store, catalog, goalMinutes = 10)

    private fun study(day: Long, correct: (Question) -> Boolean = { true }) = engine.startSession(day, Random(day)).finish(correct)
    private fun correct(id: Int, vararg kinds: Set<CorrectionKind>) { catalog.corrections[id] = kinds.toList() }
    private fun update(day: Long) = applyCorrections(store, catalog, day)
    private fun cards(items: List<StudyItem>) = items.filterIsInstance<Card>().map { it.wordId }

    @Test
    fun `배운 단어는 미학습으로 돌아가 다음 새 단어로 나오고 기록은 남는다`() {
        for (day in DAY0..DAY0 + 4) study(day)
        val answers = store.log.toList()
        store.saveMemo(3, "메모")
        correct(3, setOf(MEANING))
        update(DAY0 + 5)

        assertNull(store.state(3))
        assertEquals(RelearnWord(3, 1, meaning = true, reading = false, fromDay = DAY0 + 5), store.relearn(3))
        assertEquals(answers, store.log)
        assertEquals("메모", store.memo(3))
        assertFalse(3 in engine.plan(DAY0 + 5).reviews.map { it.wordId })
        assertEquals(3, engine.plan(DAY0 + 5).newWords.first())

        assertEquals(3, cards(study(DAY0 + 5)).first())
        val again = store.state(3)!!
        val fresh = store.state(cards(study(DAY0 + 6)).first())!!
        assertEquals(1, again.correction)
        assertEquals(DAY0 + 5, again.startedDay)
        assertEquals(0, again.lapses)
        assertEquals(fresh.stability, again.stability, 0.0) // FSRS도 처음부터
        assertNull(store.relearn(3)) // 안내는 한 번만
    }

    @Test
    fun `앱을 여러 번 열어도 한 번만 처리한다`() {
        study(DAY0)
        correct(2, setOf(READING))
        repeat(2) { update(DAY0 + 1) }
        assertEquals(RelearnWord(2, 1, meaning = false, reading = true, fromDay = DAY0 + 1), store.relearn(2))
        study(DAY0 + 1)
        val state = store.state(2)
        repeat(2) { update(DAY0 + 1); update(DAY0 + 2) }
        assertEquals(state, store.state(2))
        assertNull(store.relearn(2))
    }

    @Test
    fun `정정이 두 번 있는 판으로 건너뛰면 바뀐 것을 함께 알리고 한 번만 되돌린다`() {
        study(DAY0)
        correct(1, setOf(MEANING), setOf(READING))
        update(DAY0 + 1)
        assertEquals(RelearnWord(1, 2, meaning = true, reading = true, fromDay = DAY0 + 1), store.relearn(1))
        study(DAY0 + 1)
        assertEquals(2, store.state(1)!!.correction)
        update(DAY0 + 2)
        assertEquals(DAY0 + 1, store.state(1)!!.startedDay)
    }

    @Test
    fun `첫 정정을 다시 배운 뒤의 둘째 정정은 그것만 알린다`() {
        study(DAY0)
        correct(1, setOf(MEANING))
        update(DAY0 + 1)
        study(DAY0 + 1)
        correct(1, setOf(MEANING), setOf(READING))
        update(DAY0 + 2)
        assertEquals(RelearnWord(1, 2, meaning = false, reading = true, fromDay = DAY0 + 2), store.relearn(1))
    }

    @Test
    fun `다시 배우기 전에 또 정정되면 두 가지를 함께 알린다`() {
        study(DAY0)
        correct(1, setOf(MEANING))
        update(DAY0 + 1)
        correct(1, setOf(MEANING), setOf(READING))
        update(DAY0 + 2)
        assertEquals(RelearnWord(1, 2, meaning = true, reading = true, fromDay = DAY0 + 1), store.relearn(1))
        assertEquals(1, cards(study(DAY0 + 2)).first())
    }

    @Test
    fun `안 배운 단어는 알리지 않고 바뀌고, 배우면 새 번호가 남는다`() {
        correct(4, setOf(MEANING))
        update(DAY0)
        assertTrue(store.relearnWords().isEmpty())
        study(DAY0)
        assertEquals(1, store.state(4)!!.correction)
        update(DAY0 + 1)
        assertEquals(DAY0, store.state(4)!!.startedDay)
    }

    @Test
    fun `되돌린 단어 30개는 하루 새 단어 수 안에서만 나온다`() {
        var day = DAY0
        while (store.states.size < 60) study(day++)
        val reset = (1..30).toList()
        reset.forEach { correct(it, setOf(MEANING)) }
        update(day)
        val relearned = mutableListOf<Int>()
        while (relearned.size < 30) {
            val plan = engine.plan(day)
            assertTrue("${plan.newWordQuota}", plan.newWordQuota in 3..10)
            val items = study(day)
            val shown = cards(items)
            assertEquals(plan.newWordQuota, shown.size)
            assertTrue(items.filterIsInstance<Question>().map { it.wordId }.distinct().count { it !in shown } <= 60)
            relearned += shown.filter { it in reset }
            day++
        }
        assertEquals(reset, relearned) // 순서 번호대로, 다른 새 단어보다 먼저
    }

    @Test
    fun `공부하던 날 업데이트하면 그날 답한 단어는 다음 학습일부터 나온다`() {
        repeat(20) { store.saveState(wordState(101 + it, DAY0)) }
        val session = engine.startSession(DAY0, Random(3))
        // 복습 하나를 틀린 채로 멈춘다.
        var count = 0
        while (true) {
            when (val item = session.next()!!) {
                is Card -> session.cardSeen(1_000)
                is Question -> {
                    val wrong = count > 15 && item.stage != Stage.FIRST_DAY
                    session.answer(!wrong, 1_000, noonOf(DAY0))
                    if (wrong) break
                }
            }
            count++
        }
        val answered = store.log.map { it.wordId }.toSet()
        val firstDay = store.log.first { it.stage == Stage.FIRST_DAY }.wordId
        val wrong = store.log.last { !it.correct && it.stage != Stage.FIRST_DAY }.wordId
        val notYet = (101..120).first { it !in answered }
        val started = engine.plan(DAY0).newWordsStarted
        listOf(firstDay, wrong, notYet).forEach { correct(it, setOf(MEANING)) }
        update(DAY0)

        assertEquals(started, engine.plan(DAY0).newWordsStarted) // 이미 시작한 새 단어 수에 그대로 들어간다.
        val rest = study(DAY0).map { it.wordId }
        assertFalse(firstDay in rest || wrong in rest)
        assertTrue(engine.isTodayDone(DAY0))
        assertEquals(DAY0 + 1, store.relearn(firstDay)!!.fromDay)
        assertEquals(DAY0 + 1, store.relearn(wrong)!!.fromDay)
        // 더 하기에도 그날은 나오지 않는다.
        assertFalse((engine.extra(DAY0) as Extra.Available).words.any { it == firstDay || it == wrong })
        assertEquals(firstDay, engine.plan(DAY0 + 1).newWords.first())
        // 아직 답하지 않은 복습 단어는 그날부터 새 단어 차례를 기다린다.
        assertEquals(DAY0, store.relearn(notYet)!!.fromDay)
    }

    @Test
    fun `남겨 둔 듣기가 있던 단어도 되돌리면 듣기가 사라진다`() {
        store.saveState(wordState(5, DAY0))
        store.addPostponed(PostponedListening(day = DAY0, wordId = 5, stage = Stage.REVIEW_3, step = 0, retry = false, answersBefore = 0))
        correct(5, setOf(READING))
        update(DAY0)
        assertEquals(0, engine.today(DAY0).listeningLeft)
        assertTrue(store.postponed().isEmpty())
    }

    @Test
    fun `이미 알아요로 통과해도 정정 번호가 남는다`() {
        study(DAY0)
        correct(1, setOf(MEANING))
        update(DAY0 + 1)
        val session = engine.startSession(DAY0 + 1, Random(1))
        while (session.next()!!.wordId != 1) session.answer(true, 1_000, noonOf(DAY0 + 1))
        session.alreadyKnown(1_000)
        repeat(2) { session.next(); session.answer(true, 1_000, noonOf(DAY0 + 1)) }
        assertEquals(1, store.state(1)!!.correction)
        assertNull(store.relearn(1))
    }
}
