package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** 연속 학습과 유지권. */
class StreakTest {
    private val config = StudyConfig()
    private fun day(date: String) = LocalDate.parse(date).toEpochDay()

    /** 2027년 [month]월의 날짜들 */
    private fun days(month: Int, vararg dates: Int) = dates.map { LocalDate.of(2027, month, it).toEpochDay() }
    private fun streak(studied: List<Long>, today: String) = Streak.of(studied, day(today), config)
    private fun Streak.show() = Triple(days, restsLeft, best)

    @Test
    fun `유지권을 0, 1, 2개 쓴 달과 세 번째 쉬어 끊긴 달`() {
        val all = (1..12).toList()
        fun without(vararg off: Int) = streak(days(3, *(all - off.toSet()).toIntArray()), "2027-03-12")
        assertEquals(Triple(12, 2, 12), without().show())
        assertEquals(Triple(11, 1, 11), without(4).show()) // 쉰 날은 이어지기만 하고 세지 않는다.
        assertEquals(Triple(10, 0, 10), without(4, 8).show())
        assertEquals(days(3, 4, 8).toSet(), without(4, 8).restedDays)
        // 세 번째 쉰 10일에 끊기고 11일부터 다시 센다.
        assertEquals(Triple(2, 0, 7), without(4, 8, 10).show())
        assertEquals(days(3, 4, 8).toSet(), without(4, 8, 10).restedDays)
    }

    @Test
    fun `이틀 이어 쉬면 두 개를 쓰고, 사흘 이어 쉬면 끊긴다`() {
        assertEquals(Triple(4, 0, 4), streak(days(3, 1, 2, 5, 6), "2027-03-06").show())
        assertEquals(Triple(1, 0, 2), streak(days(3, 1, 2, 6), "2027-03-06").show())
    }

    @Test
    fun `매월 1일에 두 개로 채워지고 쌓이지 않는다`() {
        val march = days(3, *(1..31).filter { it != 10 && it != 20 }.toIntArray())
        assertEquals(0, streak(march, "2027-03-31").restsLeft)
        // 1일에 아직 공부하지 않았어도 새 달의 것이다.
        assertEquals(Triple(29, 2, 29), streak(march, "2027-04-01").show())
        // 3월 31일과 4월 1, 2일을 이어 쉬어도 달마다 따로 쓴다.
        val rest = streak(march - days(3, 31).toSet() - days(3, 20).toSet() + days(3, 20) + days(4, 3), "2027-04-03")
        assertEquals(Triple(30, 0, 30), rest.show()) // 3월 29일, 4월 하루
        assertEquals((days(3, 10, 31) + days(4, 1, 2)).toSet(), rest.restedDays)
        // 하나도 쓰지 않은 달이 지나도 두 개다.
        assertEquals(2, streak(days(3, *(1..31).toList().toIntArray()) + days(4, 1), "2027-04-01").restsLeft)
    }

    @Test
    fun `오늘 아직 안 했으면 어제까지를 보여 주고 유지권을 쓰지 않는다`() {
        assertEquals(Triple(3, 2, 3), streak(days(3, 1, 2, 3), "2027-03-04").show())
        assertEquals(Triple(4, 2, 4), streak(days(3, 1, 2, 3, 4), "2027-03-04").show())
        // 어제 쉬었으면 어제 것만 쓰였다.
        assertEquals(Triple(3, 1, 3), streak(days(3, 1, 2, 3), "2027-03-05").show())
        assertTrue(streak(days(3, 1, 2, 3), "2027-03-04").restedDays.isEmpty())
    }

    @Test
    fun `끊긴 뒤에는 0이고, 다시 공부한 날 1일부터 센다`() {
        val old = days(3, 1, 2, 3, 4, 5)
        assertEquals(Triple(5, 0, 5), streak(old, "2027-03-08").show()) // 6, 7일은 유지권
        assertEquals(0, streak(old, "2027-03-09").days) // 8일에 끊겼다.
        assertEquals(Triple(1, 0, 5), streak(old + days(3, 20), "2027-03-20").show())
        // 끊긴 뒤에 쉬는 날에는 유지권을 쓰지 않는다.
        val later = streak(old + days(4, 10), "2027-04-10")
        assertEquals(Triple(1, 2, 5), later.show())
        assertEquals(days(3, 6, 7).toSet(), later.restedDays)
    }

    @Test
    fun `처음 공부하기 전의 날에는 쓰지 않는다`() {
        assertEquals(Streak(0, 2, 0, emptySet()), streak(emptyList(), "2027-03-20"))
        assertEquals(Triple(1, 2, 1), streak(days(3, 20), "2027-03-20").show())
    }

    @Test
    fun `휴대폰 날짜가 뒤로 가면 그 뒤의 날은 세지 않고, 돌아오면 다시 센다`() {
        val studied = days(3, 1, 2, 3, 4, 5, 6)
        assertEquals(Triple(4, 2, 4), streak(studied, "2027-03-04").show())
        assertEquals(Triple(0, 2, 0), streak(studied, "2027-02-10").show())
        assertEquals(Triple(6, 2, 6), streak(studied, "2027-03-06").show())
    }

    @Test
    fun `하루는 04시에 바뀌고 달도 그때 바뀐다`() {
        val zone = ZoneId.of("Asia/Seoul")
        fun at(time: String) = studyDayOf(LocalDate.parse(time.take(10)).atTime(time.drop(11).take(2).toInt(), time.takeLast(2).toInt()).atZone(zone).toInstant(), zone, config)
        val store = MemoryStore()
        val engine = StudyEngine(store, FakeCatalog(400), 10)
        // 3월 30일 밤과 4월 1일 새벽 3시 59분(아직 3월 31일)에 공부했다.
        for (time in listOf("2027-03-30 23:00", "2027-04-01 03:59")) engine.startSession(at(time), Random(1)).finish()
        assertEquals(2, engine.streak(at("2027-04-01 03:59")).days)
        assertEquals(day("2027-03-31"), at("2027-04-01 03:59"))
        val morning = engine.streak(at("2027-04-01 04:00"))
        assertEquals(Triple(2, 2, 2), morning.show())
        engine.startSession(at("2027-04-01 04:00"), Random(1)).finish()
        assertEquals(3, engine.streak(at("2027-04-01 04:00")).days)
    }

    @Test
    fun `하다 멈춘 날만 있어도 세고, 자유 연습만 한 날은 세지 않으며, 이번 주에는 방패로 나온다`() {
        val monday = day("2027-03-01")
        val store = MemoryStore()
        val engine = StudyEngine(store, FakeCatalog(400), 10)
        for (d in listOf(0, 1, 3)) engine.startSession(monday + d, Random(1)).run {
            var answers = 0
            while (answers < 2) when (next()!!) { is Card -> cardSeen(1); is Question -> { answer(true, 1, Instant.EPOCH); answers++ } }
        }
        val resting = monday + 2
        val word = store.allStates().first { it.dueDay > resting }
        engine.answerPractice(word.wordId, QuestionType.MEANING_CHOICE, Rating.GOOD, 1, resting, Instant.EPOCH)
        assertEquals(Triple(3, 1, 3), engine.streak(monday + 4).show())
        val (started, rested, none) = Triple(DayMark.STARTED, DayMark.RESTED, DayMark.NONE)
        assertEquals(listOf(started, started, rested, started, none, none, none), engine.marks(monday..monday + 6, monday + 4))
        // 끝냈는지 적기 전(0.4.2까지)에 공부한 날도 똑같이 센다.
        store.saveDay(store.day(monday)!!.copy(finished = null))
        assertEquals(3, engine.streak(monday + 4).days)
    }
}
