package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class StudySessionTest {
    private val store = MemoryStore()
    private val catalog = FakeCatalog(200)
    private val engine = StudyEngine(store, catalog, goalMinutes = 10)

    /** 새 단어로 나오지 않게 뒤쪽 단어를 복습으로 넣는다. */
    private fun addReviews(count: Int) = repeat(count) { store.saveState(wordState(catalog.orderedIds[100 + it], DAY0)) }

    private fun start(day: Long = DAY0) = engine.startSession(day, Random(7))

    private fun StudySession.answerNow(correct: Boolean) = answer(correct, 10_000, noonOf(day))

    @Test
    fun `새 단어는 카드 뒤 3 8 15개 이상 벌려 세 번 나온다`() {
        addReviews(40)
        val items = start().finish()
        val newWords = items.filterIsInstance<Card>().map { it.wordId }
        assertEquals(engine.plan(DAY0).newWordQuota, newWords.size)
        for (word in newWords) {
            val at = items.indices.filter { items[it].wordId == word }
            assertEquals(4, at.size)
            val gaps = at.zipWithNext { a, b -> b - a - 1 }
            assertTrue("$gaps", gaps[0] >= 3 && gaps[1] >= 8 && gaps[2] >= 15)
            assertEquals(QuestionType.MEANING_CHOICE, (items[at[1]] as Question).type)
        }
        assertEquals(40, items.count { it is Question && it.stage != Stage.FIRST_DAY })
    }

    @Test
    fun `문제가 모자라면 가능한 만큼만 벌리고 끝난다`() {
        val items = start().finish()
        assertEquals(10, items.count { it is Card })
        assertEquals(40, items.size)
        assertTrue(items.zipWithNext().none { (a, b) -> a.wordId == b.wordId })

        val one = StudyEngine(MemoryStore(), FakeCatalog(1), 10).startSession(DAY0, Random(1)).finish()
        assertEquals(4, one.size)
    }

    @Test
    fun `틀리면 5개 이상 뒤에 한 단계 쉬운 유형으로 나온다`() {
        addReviews(30)
        val wrongOnce = mutableSetOf<String>()
        val items = start().finish { it.stage == Stage.FIRST_DAY || !wrongOnce.add(it.wordId) }
        val picker = QuestionPicker(StudyConfig(), Capabilities(), Random(0))
        var spaced = 0
        for (word in wrongOnce) {
            val at = items.indices.filter { items[it].wordId == word }
            assertEquals(2, at.size)
            assertEquals(picker.easierThan((items[at[0]] as Question).type), (items[at[1]] as Question).type)
            if (at[1] - at[0] - 1 >= 5) spaced++
        }
        assertTrue("$spaced", spaced >= 28) // 끝에서는 문제가 모자랄 수 있다.
    }

    @Test
    fun `첫 답만 간격에 쓰고 모든 답을 기록한다`() {
        addReviews(1)
        val word = catalog.orderedIds[100]
        var tries = 0
        start().finish { it.wordId != word || ++tries == 2 }
        val state = store.state(word)!!
        assertEquals(DAY0 + 1, state.dueDay)
        assertEquals(Stage.REVIEW_1, state.stage)
        assertEquals(1, state.lapses)
        assertEquals(listOf(true, false), store.log.filter { it.wordId == word }.map { it.firstOfDay })
        assertEquals(listOf(false, true), store.log.filter { it.wordId == word }.map { it.correct })
    }

    @Test
    fun `같은 날 세 번 틀리면 끝내고 틀린 횟수는 한 번만 센다`() {
        addReviews(1)
        val word = catalog.orderedIds[100]
        val session = start()
        val results = mutableListOf<AnswerResult>()
        while (true) {
            val item = session.next() ?: break
            if (item is Card) session.cardSeen(1000) else session.answerNow(item.wordId != word).let { if (item.wordId == word) results += it }
        }
        assertEquals(listOf(AnswerResult.WRONG_RETRY, AnswerResult.WRONG_RETRY, AnswerResult.WRONG_FINISHED), results)
        assertEquals(1, store.state(word)!!.lapses)
        assertNull(start().next()) // 다시 열어도 오늘은 나오지 않는다.
    }

    @Test
    fun `새 단어 첫 답을 맞고 뒤 문제를 틀리면 FSRS는 Good, 복습은 다음 날`() {
        val seen = mutableMapOf<String, Int>()
        start().finish { val n = seen.merge(it.wordId, 1, Int::plus)!!; n != 2 }
        val state = store.state(catalog.orderedIds[0])!!
        assertEquals(2.3065, state.stability, 0.0005)
        assertEquals(DAY0 + 1, state.dueDay)
        assertEquals(Stage.REVIEW_1, state.stage)
    }

    @Test
    fun `중간에 앱을 꺼도 하던 단어가 이어진다`() {
        addReviews(12)
        val whole = mutableMapOf<String, Int>()
        var session = start()
        var steps = 0
        while (true) {
            if (steps++ % 5 == 4) session = start() // 다섯 문제마다 새로 연다.
            val item = session.next() ?: break
            if (item is Card) session.cardSeen(1000) else {
                val first = item.wordId !in whole
                val correct = !(first && item.wordId.last() in "02468")
                whole.merge(item.wordId, if (correct) 1 else 0, Int::plus)
                session.answerNow(correct)
            }
            check(steps < 2000)
        }
        val plan = engine.plan(DAY0)
        assertEquals(plan.newWordQuota, plan.newWordsStarted)
        val newWords = catalog.orderedIds.take(plan.newWordQuota)
        assertEquals(newWords.associateWith { 3 }, whole.filterKeys { it in newWords })
        assertTrue(whole.filterKeys { it !in newWords }.let { r -> r.size == 12 && r.values.all { it == 1 } })
        assertTrue(engine.extra(DAY0) is Extra.Available)
    }

    @Test
    fun `이미 알아요를 둘 다 맞히면 8일 뒤`() {
        val session = start()
        val word = session.next()!!.wordId
        session.alreadyKnown()
        assertEquals(QuestionType.MEANING_TYPING, (session.next() as Question).type)
        session.answerNow(true)
        assertEquals(Question(word, QuestionType.KANA_BUILD, Stage.FIRST_DAY, AnswerSource.KNOWN_CHECK), session.next())
        session.answerNow(true)
        assertEquals(DAY0 + 8, store.state(word)!!.dueDay)
        assertTrue(session.finish().none { it.wordId == word })
    }

    @Test
    fun `이미 알아요를 하나라도 틀리면 보통 새 단어`() {
        val session = start()
        val word = session.next()!!.wordId
        session.alreadyKnown()
        session.next()
        session.answerNow(true)
        session.next()
        session.answerNow(false)
        assertNull(store.state(word))
        assertEquals(3, session.finish().count { it.wordId == word })
        assertEquals(DAY0 + 1, store.state(word)!!.dueDay)
        assertEquals(2.3065, store.state(word)!!.stability, 0.0005)
    }

    @Test
    fun `복습은 오래 밀린 것부터`() {
        listOf(3L, 14L, 0L, 7L).forEachIndexed { i, late -> store.saveState(wordState(catalog.orderedIds[100 + i], DAY0 - late)) }
        val order = start().finish().filterIsInstance<Question>().filter { it.stage != Stage.FIRST_DAY }.map { it.wordId.takeLast(1) }
        assertEquals(listOf("1", "3", "0", "2"), order)
    }

    @Test
    fun `자유 연습에는 오늘 복습이 남은 단어와 안 배운 단어가 없다`() {
        store.saveState(wordState("w0100", DAY0))
        store.saveState(wordState("w0101", DAY0 + 1))
        store.saveState(wordState("w0102", DAY0 + 9))
        assertEquals(setOf("w0101", "w0102"), engine.practiceWords(DAY0, Random(1)).map { it.wordId }.toSet())
        assertEquals(listOf("w0102"), engine.practiceWords(DAY0, Random(1)) { it == "w0102" }.map { it.wordId })
    }

    @Test
    fun `오늘 몫을 끝내기 전에는 더 하기가 없다`() {
        assertEquals(Extra.TodayNotFinished, engine.extra(DAY0))
        val session = start()
        while (engine.plan(DAY0).newWords.isNotEmpty()) {
            if (session.next() is Card) session.cardSeen(1000) else session.answerNow(true)
        }
        assertEquals(Extra.TodayNotFinished, engine.extra(DAY0)) // 남은 첫날 문제가 있다.
        session.finish()
        assertFalse(engine.extra(DAY0) is Extra.TodayNotFinished)
    }
}
