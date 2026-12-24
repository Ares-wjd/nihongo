package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** "지금은 못 들어요"의 규칙. */
class ListeningTest {
    private val store = MemoryStore()
    private val catalog = FakeCatalog(300)
    private val engine = StudyEngine(store, catalog, goalMinutes = 10)
    private var seed = 7

    private val listening = QuestionType.LISTENING_CHOICE

    private fun addReviews(count: Int, stage: Stage = Stage.REVIEW_3) =
        repeat(count) { store.saveState(wordState(101 + it, DAY0, stage)) }

    private fun open(day: Long = DAY0) = engine.startSession(day, Random(seed++))

    private fun StudySession.pass(correct: Boolean = true): StudyItem? {
        val item = next()
        when (item) {
            null -> Unit
            is Card -> cardSeen(1_000)
            is Question -> answer(correct, 1_000, noonOf(day))
        }
        return item
    }

    /** 듣기가 나올 때까지 맞히며 넘긴다. */
    private fun StudySession.untilListening(): Question {
        while (true) {
            val item = next() ?: error("듣기가 나오지 않음")
            if (item is Question && item.type == listening) return item
            pass()
        }
    }

    private fun wrongAnswers() = store.log.count { !it.correct }

    private fun held() = store.postponed().map { it.wordId }

    @Test
    fun `나중에 하면 듣기만 남기고 나머지를 이어서 낸다`() {
        addReviews(40)
        val session = open()
        val first = session.untilListening()
        val answered = store.log.size
        session.listenLater()
        assertEquals(answered, store.log.size) // 오답으로 세지 않는다.
        assertNotEquals(first.wordId, session.next()!!.wordId)
        while (true) { val item = session.pass() ?: break; assertFalse(item is Question && item.type == listening) }

        val left = engine.today(DAY0).listeningLeft
        assertTrue("$left", left > 5)
        assertTrue(first.wordId in held())
        assertEquals(0, wrongAnswers())
        // 듣기가 남아 있어도 오늘 완료이고 더 하기를 할 수 있다.
        assertTrue(engine.isTodayDone(DAY0))
        assertTrue(engine.extra(DAY0) is Extra.Available)
        assertTrue(engine.today(DAY0).done)
        // 첫날 단어는 듣기를 기다리지 않고 끝까지 갔다.
        for (id in store.states.values.filter { it.startedDay == DAY0 }.map { it.wordId }) {
            assertEquals(3, store.log.count { it.wordId == id && it.correct } + store.postponed().count { it.wordId == id })
        }
    }

    @Test
    fun `남은 듣기를 누르면 그것만 나오고 채점은 보통과 같다`() {
        addReviews(30)
        val session = open()
        session.untilListening()
        session.listenLater()
        session.finish()
        val rows = store.postponed()
        val review = rows.first { it.stage != Stage.FIRST_DAY }.wordId
        val before = store.states.toMap()

        val later = engine.startListening(DAY0, Random(1))!!
        assertEquals(rows.size, later.remaining)
        val asked = mutableListOf<Question>()
        while (true) {
            val item = later.next() as Question? ?: break
            asked += item
            // 한 복습 단어는 틀리고 나머지는 맞힌다.
            later.answer(!(item.wordId == review && item.type == listening), 1_000, noonOf(DAY0))
        }
        assertEquals(rows.map { it.wordId }.sorted(), asked.filter { it.type == listening }.map { it.wordId }.sorted())
        assertEquals(QuestionType.WORD_CHOICE, asked.last { it.wordId == review }.type) // 틀리면 쉬운 유형으로 다시
        assertEquals(DAY0 + 1, store.state(review)!!.dueDay)
        assertEquals(1, store.state(review)!!.lapses)
        val other = rows.first { it.stage != Stage.FIRST_DAY && it.wordId != review }.wordId
        assertEquals(Stage.REVIEW_4, store.state(other)!!.stage)
        // 첫날 단어는 첫 답이 이미 있으므로 간격이 바뀌지 않는다.
        rows.filter { it.stage == Stage.FIRST_DAY }.forEach { assertEquals(before[it.wordId], store.state(it.wordId)) }
        assertEquals(0, engine.today(DAY0).listeningLeft)
        assertTrue(engine.isTodayDone(DAY0))
        assertNull(engine.startListening(DAY0, Random(1)))
        assertTrue(store.dueUntil(DAY0).isEmpty())
    }

    @Test
    fun `건너뛰면 그날 남은 듣기가 모두 뜻 문제로 바뀐다`() {
        addReviews(30)
        val session = open()
        val now = session.untilListening()
        session.skipListening()
        val instead = session.next() as Question
        assertEquals(now.wordId, instead.wordId)
        assertEquals(if (now.stage == Stage.FIRST_DAY) QuestionType.MEANING_CHOICE else QuestionType.MEANING_TYPING, instead.type)
        repeat(8) { session.pass() }
        // 껐다 켜도 그날은 계속 듣기가 없다.
        val again = open()
        while (true) { val item = again.pass(Random(seed++).nextDouble() < 0.7) ?: break; assertFalse(item is Question && item.type == listening) }
        assertTrue(store.postponed().isEmpty())
        assertTrue(engine.isTodayDone(DAY0))
        // 다음 날에는 처음으로 돌아간다.
        repeat(40) { store.saveState(wordState(201 + it, DAY0 + 1)) }
        open(DAY0 + 1).untilListening()
    }

    @Test
    fun `남겨 둔 듣기를 하다가 건너뛰면 남은 것까지 모두 바뀐다`() {
        addReviews(30)
        val session = open()
        session.untilListening()
        session.listenLater()
        session.finish()
        val total = store.postponed().size
        val later = engine.startListening(DAY0, Random(1))!!
        later.pass()
        val now = later.next()!!
        later.skipListening()
        assertEquals(now.wordId, later.next()!!.wordId)
        later.pass()
        // 여기서 닫으면 남은 것은 오늘 할 문제로 돌아온다.
        assertEquals(0, engine.today(DAY0).listeningLeft)
        assertFalse(engine.isTodayDone(DAY0))
        val rest = open()
        assertEquals(total - 2, rest.remaining)
        rest.finish().forEach { assertFalse((it as Question).type == listening) }
        assertTrue(store.postponed().isEmpty())
        assertTrue(engine.isTodayDone(DAY0))
    }

    @Test
    fun `남겨 둔 듣기를 하다가 다시 나중에를 누르면 그대로 남는다`() {
        addReviews(30)
        val session = open()
        session.untilListening()
        session.listenLater()
        session.finish()
        val total = store.postponed().size
        val later = engine.startListening(DAY0, Random(1))!!
        later.pass()
        later.next()
        later.listenLater()
        assertNull(later.next())
        assertEquals(total - 1, engine.today(DAY0).listeningLeft)
        assertEquals(0, wrongAnswers())
    }

    @Test
    fun `앱을 껐다 켜도 남겨 둔 듣기와 하던 자리가 이어진다`() {
        addReviews(25)
        open().run { untilListening(); listenLater() }
        val random = Random(3)
        var guard = 0
        while (true) { // 열두 장마다 닫았다가 다시 연다.
            val session = open()
            if (session.next() == null) break
            repeat(12) {
                val item = session.pass(random.nextDouble() < 0.8)
                assertFalse(item is Question && item.type == listening)
            }
            check(guard++ < 500)
        }
        assertTrue(engine.isTodayDone(DAY0))
        assertEquals(store.postponed().size, store.postponed().map { it.wordId to it.step }.toSet().size)
        // 끝낸 첫날 단어는 맞힌 문제와 남겨 둔 듣기를 합쳐 세 문제다(세 번 틀린 단어는 제외).
        for (id in store.states.values.filter { it.startedDay == DAY0 }.map { it.wordId }) {
            val logs = store.log.filter { it.wordId == id }
            if (logs.count { !it.correct } < 3) assertEquals(3, logs.count { it.correct } + store.postponed().count { it.wordId == id })
        }
    }

    @Test
    fun `4시가 지나면 오답 없이 지우고 답이 없던 복습은 다음 날 먼저, 듣기가 아닌 문제로 낸다`() {
        addReviews(40)
        open().run { untilListening(); listenLater(); finish() }
        val rows = store.postponed()
        val unanswered = rows.filter { it.stage != Stage.FIRST_DAY }.map { it.wordId }
        val firstDay = rows.filter { it.stage == Stage.FIRST_DAY }.map { it.wordId }
        assertTrue(unanswered.isNotEmpty() && firstDay.isNotEmpty())
        val before = store.states.toMap()

        // 사흘 뒤에 다시 공부한다. 그 사이 다른 복습도 밀렸다.
        val day = DAY0 + 3
        repeat(80) { store.saveState(wordState(201 + it, DAY0 - 5)) }
        assertEquals(0, engine.today(day).listeningLeft)
        val plan = engine.plan(day)
        val priority = plan.reviews.takeWhile { it.wordId in unanswered || it.stage == Stage.REVIEW_1 }.map { it.wordId }
        assertTrue(priority.containsAll(unanswered))
        unanswered.forEach { assertEquals(before[it], store.state(it)) } // 시기와 FSRS 값, 틀린 횟수가 그대로
        firstDay.forEach { assertEquals(DAY0 + 1, store.state(it)!!.dueDay) }

        for (trial in 0 until 30) { // 어떤 난수로도 듣기로 나오지 않는다.
            val probe = engine.startSession(day, Random(trial))
            val seen = generateSequence { probe.next().also { if (it is Question && it.wordId in unanswered) assertNotEquals(listening, it.type) } }.take(1).toList()
            assertEquals(1, seen.size)
        }
        val asked = engine.startSession(day, Random(5)).finish().filterIsInstance<Question>()
        unanswered.forEach { id -> assertNotEquals(listening, asked.first { it.wordId == id }.type) }
        assertTrue(asked.any { it.type == listening }) // 다른 단어의 듣기는 다시 나온다.
        assertTrue(store.postponed().none { it.day == DAY0 })
        assertEquals(0, wrongAnswers())
    }

    @Test
    fun `틀려서 다시 나온 듣기도 남겨 둘 수 있고 다음 날에는 그대로 둔다`() {
        addReviews(1)
        // 뜻 쓰기를 틀리면 듣고 고르기로 다시 나온다.
        val id = 101
        var session = open()
        while (true) {
            val item = session.next()!!
            if (item is Question && item.wordId == id) { if (item.type == QuestionType.MEANING_TYPING) break; store.log.clear(); return retryWithNewStore() }
            session.pass()
        }
        session.answer(false, 1_000, noonOf(DAY0))
        while (true) { val item = session.next()!!; if (item is Question && item.type == listening) { session.listenLater(); break }; session.pass() }
        session.finish()
        val row = store.postponed().single { it.wordId == id }
        assertTrue(row.retry)
        assertTrue(engine.isTodayDone(DAY0)) // 다시 열어도 이 단어는 남은 듣기로만 있다.
        session = open()
        assertNull(session.next())
        val state = store.state(id)
        assertEquals(DAY0 + 1, state!!.dueDay)

        engine.startSession(DAY0 + 1, Random(1)).pass()
        assertTrue(store.postponed().none { it.day == DAY0 })
        assertEquals(1, store.state(id)!!.lapses)
    }

    /** 원하는 유형이 나올 때까지 난수를 바꿔 다시 한다. */
    private fun retryWithNewStore() {
        for (s in 1..60) {
            val test = ListeningTest().also { it.seed = s * 100 }
            test.addReviews(1)
            val probe = StudyEngine(MemoryStore().also { it.saveState(wordState(101, DAY0)) }, catalog, 10).startSession(DAY0, Random(s * 100))
            val first = generateSequence { probe.pass() }.filterIsInstance<Question>().firstOrNull { it.wordId == 101 }
            if (first?.type == QuestionType.MEANING_TYPING) return ListeningTest().also { it.seed = s * 100 }.`틀려서 다시 나온 듣기도 남겨 둘 수 있고 다음 날에는 그대로 둔다`()
        }
        error("뜻 쓰기가 나오지 않음")
    }

    @Test
    fun `듣기만 남아도 공부한 날로 센다`() {
        // 새 단어가 없고 복습 하나가 듣기로 나온 날
        val only = FakeCatalog(1)
        for (s in 0 until 60) {
            val store = MemoryStore().also { it.saveState(wordState(1, DAY0)) }
            val engine = StudyEngine(store, only, 10)
            val session = engine.startSession(DAY0, Random(s))
            if ((session.next() as Question).type != listening) continue
            session.listenLater()
            assertNull(session.next())
            assertTrue(engine.isTodayDone(DAY0))
            assertEquals(1, engine.today(DAY0).listeningLeft)
            assertTrue(store.day(DAY0) != null)
            return
        }
        error("듣기가 나오지 않음")
    }

    @Test
    fun `남겨 둔 듣기가 있어도 하루 몫과 새 단어 수가 바뀌지 않는다`() {
        repeat(90) { store.saveState(wordState(101 + it, DAY0)) }
        val quota = engine.plan(DAY0).newWordQuota
        val session = open()
        session.untilListening()
        session.listenLater()
        session.finish()
        val plan = engine.plan(DAY0)
        assertEquals(quota, plan.newWordQuota)
        assertTrue(plan.reviews.isEmpty())
        val reviews = store.postponed().count { it.stage != Stage.FIRST_DAY } + plan.reviewsDone
        assertEquals(60, reviews)
        assertEquals(30, plan.reviewsLeftOver.size)
        assertTrue(plan.reviewsLeftOver.none { it.wordId in held() })
    }

    @Test
    fun `음성이 없는 기기에서는 남겨 둔 듣기를 다른 문제로 낸다`() {
        addReviews(20)
        open().run { untilListening(); listenLater(); finish() }
        val later = engine.startListening(DAY0, Random(1), Capabilities(listening = false))!!
        later.finish().forEach { assertFalse((it as Question).type == listening) }
        assertTrue(store.postponed().isEmpty())
    }

    @Test
    fun `오늘 화면의 수와 예상 시간`() {
        addReviews(12)
        val start = engine.today(DAY0)
        assertEquals(12, start.reviews)
        assertEquals(10, start.newWords)
        assertEquals(10, start.minutes) // 12 × 10초 + 10 × 45초 = 9.5분
        assertFalse(start.inProgress || start.done)
        val session = open()
        repeat(6) { session.pass() }
        val middle = engine.today(DAY0)
        assertTrue(middle.inProgress)
        assertTrue(middle.minutes <= start.minutes)
        session.finish()
        val end = engine.today(DAY0)
        assertTrue(end.done && !end.inProgress)
        assertEquals(0, end.reviews + end.newWords + end.minutes)
    }

    @Test
    fun `오늘 완료의 요약`() {
        addReviews(10)
        val wrong = setOf(103, 105)
        val missed = mutableSetOf<Int>()
        val session = open()
        while (true) {
            when (val item = session.next() ?: break) {
                is Card -> session.cardSeen(15_000)
                is Question -> session.answer(!(item.wordId in wrong && missed.add(item.wordId)), 10_000, noonOf(DAY0))
            }
        }
        val summary = engine.summary(DAY0)
        assertEquals(20, summary.words)
        assertEquals(18, summary.firstTryCorrect)
        assertEquals(listOf(103, 105), summary.wrongWords.sorted())
        assertEquals((10 * 45 + 10 * 10 + 2 * 10) * 1_000L, summary.millis)
    }
}
