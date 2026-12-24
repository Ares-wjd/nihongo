package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 가상 단어로 오래 써 보는 테스트. 카드 15초, 문제 하나 10초로 센다(새 단어 하나 = 45초). */
class SimulationTest {
    private class User(words: Int = 2000, val goal: Int = 10, seed: Int = 1, val accuracy: Double = 0.9) {
        val store = MemoryStore()
        val engine = StudyEngine(store, FakeCatalog(words), goal)
        val random = Random(seed)

        fun correct() = random.nextDouble() < accuracy
        fun minutes(items: List<StudyItem>) = items.sumOf { (if (it is Card) 15 else 10).toInt() } / 60.0
        fun study(day: Long) = engine.startSession(day, random).finish { correct() }
        fun use(days: LongRange) = days.map { minutes(study(it)) }
    }

    @Test
    fun `180일 매일 쓰면 하루 평균 10분 안팎`() {
        for (seed in 1..5) {
            val user = User(seed = seed)
            val minutes = user.use(DAY0 until DAY0 + 180)
            val byMonth = minutes.chunked(30).map { "%.1f".format(it.average()) }
            println("씨앗 $seed: 평균 %.2f분, 최대 %.1f분, 달별 $byMonth, 시작한 단어 ${user.store.states.size}, 오답 노트 ${user.store.states.values.count { it.lapses >= 4 }}"
                .format(minutes.average(), minutes.max()))
            assertTrue("${minutes.average()}", minutes.average() in 8.5..11.5)
        }
    }

    @Test
    fun `14일 쉬고 돌아오면 밀린 복습이 첫날 모두 나오고 새 단어는 최소 3개`() {
        val user = User()
        user.use(DAY0 until DAY0 + 60)
        val back = DAY0 + 74
        val overdue = user.store.dueUntil(back).map { it.wordId }
        val plan = user.engine.plan(back)
        println("밀린 복습 ${overdue.size}개, 새 단어 ${plan.newWordQuota}개")
        assertTrue(overdue.size > 60)
        assertEquals(overdue, plan.reviews.map { it.wordId })
        assertEquals(3, plan.newWordQuota)

        val items = user.study(back)
        val asked = items.filterIsInstance<Question>().filter { it.stage != Stage.FIRST_DAY }.map { it.wordId }.distinct()
        assertEquals(overdue, asked)
        assertEquals(3, items.count { it is Card })
        assertTrue(user.store.dueUntil(back).isEmpty())
        println("돌아온 날 %.1f분, 다음 7일 %s".format(user.minutes(items), user.use(back + 1..back + 7).map { "%.1f".format(it) }))
    }

    @Test
    fun `중간에 멈추면 남은 복습이 다음 날로`() {
        val user = User()
        user.use(DAY0 until DAY0 + 40)
        val day = DAY0 + 40
        val due = user.store.dueUntil(day).map { it.wordId }
        val session = user.engine.startSession(day, user.random)
        val done = mutableSetOf<String>()
        while (done.size < due.size / 2) {
            when (val item = session.next()!!) {
                is Card -> session.cardSeen(15_000)
                is Question -> { session.answer(true, 10_000, noonOf(day)); if (item.stage != Stage.FIRST_DAY) done += item.wordId }
            }
        }
        val left = due - done
        assertTrue(left.isNotEmpty())
        assertEquals(left, user.engine.plan(day).reviews.map { it.wordId })
        assertEquals(left, user.engine.plan(day + 1).reviews.map { it.wordId }.take(left.size)) // 밀린 것이 먼저
    }

    @Test
    fun `매일 더 하면 7일 예정이 목표의 6배를 넘을 때 잠긴다`() {
        for (goal in listOf(10, 20)) {
            val user = User(goal = goal)
            var firstLock: Long? = null
            var locks = 0
            for (day in DAY0 until DAY0 + 120) {
                user.study(day)
                while (true) {
                    val extra = user.engine.extra(day)
                    val ahead = user.store.dueCounts(day + 1..day + 7)
                    if (extra is Extra.Available) {
                        assertTrue((ahead[day + 1] ?: 0) + extra.words.size <= goal * 6 && ahead.values.all { it <= goal * 6 })
                        user.engine.startExtra(day, user.random)!!.finish { user.correct() }
                        continue
                    }
                    if (extra is Extra.TooManyReviewsAhead) {
                        assertTrue(extra.reviews > goal * 6 && extra.day in day + 1..day + 7)
                        locks++
                        firstLock = firstLock ?: (day - DAY0 + 1)
                    }
                    break
                }
                assertTrue(user.store.startedCount(day) <= goal * 2)
            }
            println("목표 ${goal}분: 처음 잠긴 날 ${firstLock}일째, 120일 중 ${locks}일 잠김, 시작한 단어 ${user.store.states.size}")
            assertTrue(locks > 0)
        }
    }

    @Test
    fun `자유 연습에서 맞힌 단어의 복습일은 그대로, 틀린 단어만 내일`() {
        val user = User()
        user.use(DAY0 until DAY0 + 40)
        val day = DAY0 + 39
        val before = user.store.states.toMap()
        val words = user.engine.practiceWords(day, user.random)
        assertTrue(words.size > 100)
        words.forEachIndexed { i, w -> user.engine.answerPractice(w.wordId, QuestionType.MEANING_CHOICE, i % 2 == 0, 5_000, day, noonOf(day)) }
        words.forEachIndexed { i, w ->
            val old = before.getValue(w.wordId)
            assertEquals(if (i % 2 == 0) old else old.copy(dueDay = day + 1), user.store.state(w.wordId))
        }
        assertEquals(words.size, user.store.log.count { it.source == AnswerSource.PRACTICE })
    }

    @Test
    fun `새 단어가 다 떨어져도 멈추지 않는다`() {
        val user = User(words = 60)
        val minutes = user.use(DAY0 until DAY0 + 365)
        assertEquals(60, user.store.states.size)
        assertTrue(user.engine.plan(DAY0 + 365).newWords.isEmpty())
        assertTrue(minutes.takeLast(180).sum() > 0) // 복습은 계속 나온다.
        assertEquals(Extra.NoNewWords, user.engine.extra(DAY0 + 364))
        assertTrue(User(words = 0).study(DAY0).isEmpty())
    }
}
