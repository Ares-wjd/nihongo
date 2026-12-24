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
        val wrongOnce = mutableSetOf<Int>()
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
        val seen = mutableMapOf<Int, Int>()
        start().finish { val n = seen.merge(it.wordId, 1, Int::plus)!!; n != 2 }
        val state = store.state(catalog.orderedIds[0])!!
        assertEquals(2.3065, state.stability, 0.0005)
        assertEquals(DAY0 + 1, state.dueDay)
        assertEquals(Stage.REVIEW_1, state.stage)
    }

    @Test
    fun `중간에 앱을 꺼도 하던 단어가 이어진다`() {
        addReviews(12)
        val whole = mutableMapOf<Int, Int>()
        var session = start()
        var steps = 0
        while (true) {
            if (steps++ % 5 == 4) session = start() // 다섯 문제마다 새로 연다.
            val item = session.next() ?: break
            if (item is Card) session.cardSeen(1000) else {
                val first = item.wordId !in whole
                val correct = !(first && item.wordId % 2 == 1)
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
    fun `남은 문제 수는 새 단어의 뒤 문제까지 세고 막대는 뒤로 가지 않는다`() {
        addReviews(12)
        var session = start()
        val quota = engine.plan(DAY0).newWordQuota
        assertEquals(12 + quota * 3, session.remaining)
        assertEquals(0f, session.progress)
        val random = Random(9)
        var last = 0f
        var steps = 0
        while (true) {
            if (steps++ % 11 == 10) session = start() // 닫았다가 다시 연다.
            val item = session.next()
            assertTrue("${session.progress} $last", session.progress >= last - 1e-6)
            last = session.progress
            val left = session.remaining
            when (item) {
                null -> break
                is Card -> { session.cardSeen(1_000); assertEquals(left, session.remaining) }
                is Question -> {
                    val result = session.answer(random.nextDouble() < 0.7, 1_000, noonOf(DAY0))
                    when (result) {
                        AnswerResult.CORRECT -> assertEquals(left - 1, session.remaining)
                        AnswerResult.WRONG_RETRY -> assertEquals(left, session.remaining)
                        else -> assertTrue(session.remaining < left)
                    }
                }
            }
        }
        assertEquals(0, session.remaining)
        assertEquals(1f, session.progress)
    }

    @Test
    fun `이미 알아요를 둘 다 맞히면 바로 확인일이 정해진다`() {
        val session = start()
        val word = session.next()!!.wordId
        session.alreadyKnown(4_000)
        assertEquals(QuestionType.MEANING_TYPING, (session.next() as Question).type)
        session.answerNow(true)
        assertEquals(Question(word, QuestionType.KANA_BUILD, Stage.FIRST_DAY, AnswerSource.KNOWN_CHECK), session.next())
        session.answerNow(true)
        assertEquals(DAY0 + 10, store.state(word)!!.dueDay)
        assertEquals(listOf(4_000L, 0L), store.log.map { it.cardMillis })
        assertTrue(store.log.all { it.source == AnswerSource.KNOWN_CHECK })
        assertTrue(session.finish().none { it.wordId == word })
    }

    @Test
    fun `이미 알아요에서 어려움이 나오면 보통 새 단어`() {
        val session = start()
        val word = session.next()!!.wordId
        session.alreadyKnown(4_000)
        session.next()
        assertEquals(AnswerResult.LEARN_AS_NEW, session.answer(Rating.HARD, 10_000, noonOf(DAY0)))
        assertNull(store.state(word))
        assertEquals(3, session.finish().count { it.wordId == word })
        assertEquals(2.3065, store.state(word)!!.stability, 0.0005)
    }

    @Test
    fun `복습의 어려움은 기록되고 다시 나오지 않는다`() {
        addReviews(1)
        val word = catalog.orderedIds[100]
        val session = start()
        while (true) {
            when (val item = session.next() ?: break) {
                is Card -> session.cardSeen(1_000)
                is Question -> assertEquals(AnswerResult.CORRECT, session.answer(if (item.wordId == word) Rating.HARD else Rating.GOOD, 1_000, noonOf(DAY0)))
            }
        }
        val log = store.log.single { it.wordId == word }
        assertEquals(Rating.HARD, log.rating)
        assertTrue(log.correct)
        assertEquals(Stage.REVIEW_4, store.state(word)!!.stage)
        assertEquals(0, store.state(word)!!.lapses)
    }

    @Test
    fun `이미 알아요를 하나라도 틀리면 보통 새 단어`() {
        val session = start()
        val word = session.next()!!.wordId
        session.alreadyKnown(4_000)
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
        val order = start().finish().filterIsInstance<Question>().filter { it.stage != Stage.FIRST_DAY }.map { it.wordId - catalog.orderedIds[100] }
        assertEquals(listOf(1, 3, 0, 2), order)
    }

    @Test
    fun `첫 복습 시기의 단어가 먼저, 그 안에서는 오래 밀린 것부터`() {
        val ids = (101..180).toList()
        ids.forEach { store.saveState(wordState(it, due = DAY0 - it % 10, stage = if (it % 4 == 0) Stage.REVIEW_1 else Stage.REVIEW_4)) }
        val expected = ids.sortedWith(compareBy({ it % 4 != 0 }, { -(it % 10) }, { it }))
        val asked = start().finish().filterIsInstance<Question>().filter { it.stage != Stage.FIRST_DAY }.map { it.wordId }
        val more = engine.startMoreReviews(DAY0, Random(1))!!.finish().map { it.wordId }
        assertEquals(60, asked.size)
        assertEquals(expected, asked + more)
    }

    @Test
    fun `공부하지 않은 날은 바쁜 날로 세지 않고 하루 중에 새 단어 수가 바뀌지 않는다`() {
        val engine = StudyEngine(store, FakeCatalog(3000), goalMinutes = 10)
        (1001..3000).forEach { store.saveState(wordState(it, due = DAY0 - 1)) }
        val quotas = (0 until 9).map { n ->
            val day = DAY0 + n * 3 // 사흘에 한 번 공부
            val before = engine.plan(day).newWordQuota
            engine.startSession(day, Random(n)).finish()
            engine.startMoreReviews(day, Random(n))!!.finish()
            assertEquals(before, engine.plan(day).newWordQuota)
            before
        }
        assertEquals(listOf(3, 3, 3, 3, 3, 3, 1, 1, 1), quotas)
        (store.allStates()).forEach { if (it.dueDay <= DAY0 + 27) store.saveState(it.copy(dueDay = DAY0 + 400)) }
        assertTrue(engine.plan(DAY0 + 27).newWordQuota >= 3)
    }

    @Test
    fun `자유 연습에는 오늘 복습이 남은 단어와 안 배운 단어가 없다`() {
        store.saveState(wordState(101, DAY0))
        store.saveState(wordState(102, DAY0 + 1))
        store.saveState(wordState(103, DAY0 + 9))
        assertEquals(setOf(102, 103), engine.practiceWords(DAY0, Random(1)).map { it.wordId }.toSet())
        assertEquals(listOf(103), engine.practiceWords(DAY0, Random(1)) { it == 103 }.map { it.wordId })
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

    @Test
    fun `이미 알아요 50개를 통과해도 새 단어 수가 줄지 않고 확인일이 5~15일에 나뉜다`() {
        val quota = engine.plan(DAY0).newWordQuota
        val known = mutableListOf<Int>()
        val studied = mutableListOf<Int>()
        val session = start()
        while (true) {
            when (val item = session.next() ?: break) {
                is Card -> if (known.size < 50) {
                    session.alreadyKnown(4_000)
                    repeat(2) { session.next(); session.answerNow(true) }
                    known += item.wordId
                } else {
                    session.cardSeen(15_000)
                    studied += item.wordId
                }
                is Question -> session.answerNow(true)
            }
        }
        assertEquals(50, known.size)
        assertEquals(10, quota)
        assertEquals(quota, studied.size)
        assertEquals(catalog.orderedIds.take(60), (known + studied).sorted())
        val plan = engine.plan(DAY0)
        assertEquals(quota, plan.newWordsStarted)
        assertTrue(plan.newWords.isEmpty())

        val perDay = known.groupingBy { store.state(it)!!.dueDay - DAY0 }.eachCount().toSortedMap()
        println("이미 알아요 50개 확인일: $perDay")
        assertEquals((5L..15L).toList(), perDay.keys.toList())
        assertTrue(perDay.values.all { it in 4..5 })

        // 더 하기 합계에도 들어가지 않는다. 10개를 더 할 수 있다.
        repeat(2) { assertEquals(5, engine.startExtra(DAY0, Random(1))!!.finish().count { it is Card }) }
        assertEquals(Extra.DailyCapReached, engine.extra(DAY0))
    }

    @Test
    fun `밀린 복습 200개를 이어서 복습으로 끝까지 하면 빠짐과 중복이 없다`() {
        val words = (101..300).toList()
        val engine = StudyEngine(store, FakeCatalog(300), goalMinutes = 10)
        words.forEachIndexed { i, id -> store.saveState(wordState(id, DAY0 - i % 14)) }
        val expected = store.dueUntil(DAY0).map { it.wordId }
        assertEquals(200, expected.size)
        val quota = engine.plan(DAY0).newWordQuota

        assertNull(engine.startMoreReviews(DAY0, Random(1))) // 오늘 몫을 마치기 전
        val batches = mutableListOf<List<Int>>()
        val random = Random(5)
        var session: StudySession? = engine.startSession(DAY0, random)
        while (session != null) {
            val reviews = session.finish { random.nextDouble() < 0.9 }.filterIsInstance<Question>().filter { it.stage != Stage.FIRST_DAY }
            batches += reviews.map { it.wordId }.distinct()
            assertTrue(engine.isTodayDone(DAY0))
            assertEquals(quota, engine.plan(DAY0).newWordQuota)
            assertTrue(engine.plan(DAY0).newWords.isEmpty())
            val left = 200 - batches.sumOf { it.size }
            if (left > 0) assertEquals(Extra.ReviewsLeft(left), engine.extra(DAY0)) else assertFalse(engine.extra(DAY0) is Extra.ReviewsLeft)
            session = engine.startMoreReviews(DAY0, random)
        }
        assertEquals(listOf(60, 60, 60, 20), batches.map { it.size })
        assertEquals(expected, batches.flatten()) // 오래 밀린 순서 그대로, 빠짐과 중복 없음
        assertEquals(200, store.log.count { it.firstOfDay && it.stage != Stage.FIRST_DAY })
        assertTrue(store.dueUntil(DAY0).isEmpty())
    }
}
