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

    private fun List<StudyItem>.reviewedWords() =
        filterIsInstance<Question>().filter { it.stage != Stage.FIRST_DAY }.map { it.wordId }.distinct()

    private fun report(name: String, user: User, minutes: List<Double>) = println(
        "$name: 하루 평균 %.1f분, 최대 %.1f분, 시작한 단어 %d개".format(minutes.average(), minutes.max(), user.store.states.size),
    )

    @Test
    fun `180일 매일 쓰면 하루 평균 10분 안팎`() {
        for (seed in 1..5) {
            val user = User(seed = seed)
            val minutes = user.use(DAY0 until DAY0 + 180)
            report("180일 씨앗 $seed", user, minutes)
            assertTrue("${minutes.average()}", minutes.average() in 8.5..11.5)
        }
    }

    /** 평균 시간과 밀린 복습 수는 기준을 두지 않고 출력만 한다. */
    @Test
    fun `10년 매일 써도 하루 몫과 간격 상한을 지킨다`() {
        for (words in listOf(2_000, 20_000)) {
            val user = User(words = words)
            var firstLeftOver: String? = null
            var mostLeftOver = 0
            var fewDays = 0
            val minutes = (DAY0 until DAY0 + 3650).map { day ->
                val items = user.study(day)
                if (firstLeftOver == null && user.store.dueUntil(day).isNotEmpty()) {
                    firstLeftOver = "${day - DAY0 + 1}일째(시작한 단어 ${user.store.states.size}개)"
                }
                assertTrue(items.reviewedWords().size <= 60)
                val newWords = items.count { it is Card }
                assertTrue(newWords >= 1 || user.store.states.size == words)
                if (newWords in 1..2) fewDays++
                mostLeftOver = maxOf(mostLeftOver, user.store.dueUntil(day).size)
                user.minutes(items)
            }
            report("10년 단어 ${words}개", user, minutes)
            println("  해마다 평균 ${minutes.chunked(365).map { "%.1f".format(it.average()) }}")
            println("  복습이 하루 몫을 처음 넘은 날 $firstLeftOver, 밀린 복습 최대 ${mostLeftOver}개, 마지막 ${user.store.dueUntil(DAY0 + 3649).size}개, 새 단어가 1~2개인 날 ${fewDays}일")
            assertTrue(user.store.states.values.all { it.dueDay - it.lastReviewDay <= 365 })
        }
    }

    @Test
    fun `14일 쉬고 돌아오면 하루 60개씩 나눠 밀린 복습이 없어진다`() {
        val user = User()
        user.use(DAY0 until DAY0 + 60)
        var day = DAY0 + 74
        val overdue = user.store.dueUntil(day).map { it.wordId }
        assertTrue(overdue.size > 60)
        val asked = mutableListOf<Int>()
        val minutes = mutableListOf<Double>()
        var lateNextDay = 0
        var maxLate = 0L
        while (user.store.dueUntil(day).isNotEmpty()) {
            val plan = user.engine.plan(day)
            assertTrue(plan.reviews.size <= 60)
            if (plan.reviewsLeftOver.isNotEmpty()) assertEquals(60, plan.reviews.size)
            assertTrue(plan.newWordQuota >= 3)
            val before = user.store.states.toMap()
            val items = user.study(day)
            for (id in items.reviewedWords()) {
                val old = before.getValue(id)
                if (old.stage == Stage.REVIEW_1 && old.lastReviewDay >= DAY0 + 74 && day > old.dueDay) {
                    lateNextDay++
                    maxLate = maxOf(maxLate, day - old.dueDay)
                }
            }
            asked += items.reviewedWords()
            minutes += user.minutes(items)
            assertTrue(user.engine.isTodayDone(day))
            if (user.store.dueUntil(day).isEmpty()) break
            day++
            check(minutes.size < 30) { "밀린 복습이 없어지지 않음" }
        }
        println("돌아온 날 밀린 복습 ${overdue.size}개, 다음 날로 넘긴 날 ${minutes.size - 1}일, ${minutes.size}일째에 모두 끝남, 하루 ${minutes.map { "%.1f".format(it) }}분")
        println("  그동안 '다음 날 복습'이 늦어진 단어 ${lateNextDay}개, 최대 ${maxLate}일 늦음")
        assertEquals(0, lateNextDay)
        assertTrue(asked.containsAll(overdue))
        assertTrue(minutes.size <= 7)
    }

    @Test
    fun `중간에 멈추면 남은 복습이 다음 날로`() {
        val user = User()
        user.use(DAY0 until DAY0 + 40)
        val day = DAY0 + 40
        val due = user.store.dueUntil(day).map { it.wordId }
        val session = user.engine.startSession(day, user.random)
        val done = mutableSetOf<Int>()
        while (done.size < due.size / 2) {
            when (val item = session.next()!!) {
                is Card -> session.cardSeen(15_000)
                is Question -> { session.answer(true, 10_000, noonOf(day)); if (item.stage != Stage.FIRST_DAY) done += item.wordId }
            }
        }
        val left = due - done
        assertTrue(left.isNotEmpty())
        assertEquals(left, user.engine.plan(day).reviews.map { it.wordId })
        // 다음 날에는 첫 복습 시기의 단어 다음에, 하루 전에 예정됐던 것부터 나온다.
        val tomorrow = user.engine.plan(day + 1).reviews
        val (first, rest) = tomorrow.partition { it.stage == Stage.REVIEW_1 }
        assertEquals(first + rest, tomorrow)
        assertTrue(tomorrow.map { it.wordId }.containsAll(left))
        val leftRest = left.filter { id -> rest.any { it.wordId == id } }
        assertEquals(leftRest, rest.take(leftRest.size).map { it.wordId })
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
                assertTrue(user.engine.plan(day).newWordsStarted <= goal * 2)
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
        words.forEachIndexed { i, w -> user.engine.answerPractice(w.wordId, QuestionType.MEANING_CHOICE, Rating.of(i % 2 == 0), 5_000, day, noonOf(day)) }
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
