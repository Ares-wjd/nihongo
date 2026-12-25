package io.github.ares_wjd.nihongo.study

import java.time.Instant
import kotlin.random.Random

/** 앞으로의 하루. [scheduled]는 이미 날짜가 잡힌 복습, [expected]는 매일 하루 몫을 끝낼 때 그날 나올 복습(잡힌 것 포함). */
data class Upcoming(val day: Long, val scheduled: Int, val expected: Int)

/**
 * 앞으로의 복습 수를 미리 해 본다. 기록을 메모리에 옮겨 놓고, 오늘 남은 공부부터 하루씩 [StudyEngine]으로 모두 맞혀 나간다.
 * 하루 몫, 새 단어 수, 간격은 실제 공부와 같은 코드가 정하므로 규칙이 바뀌면 함께 바뀐다. 저장된 기록은 읽기만 한다.
 */
class Forecast(private val store: StudyStore, private val catalog: WordCatalog, private val config: StudyConfig) {
    /** [day] 다음 날부터 [ahead]일의 복습 수. 그날 시작할 때를 기준으로 밀린 것도 센다. 고른 목표 시간은 내일부터 바뀔 수 있어 따로 받는다. */
    fun reviews(day: Long, goalMinutes: Int, laterGoalMinutes: Int, ahead: Int): List<Int> {
        val copy = MemoryStore.copyOf(store, day - config.timingWindowDays..day, dayRecords = config.busyDays)
        return (day..day + ahead).map { d ->
            val reviews = copy.dueUntil(d).count { it.wordId in catalog }
            if (d < day + ahead) finishDay(StudyEngine(copy, catalog, if (d == day) goalMinutes else laterGoalMinutes, config), d)
            reviews
        }.drop(1)
    }

    /** 그날 몫을 한 번에 다 맞힌다. 문제 유형은 날짜를 바꾸지 않으므로 남겨 두게 되는 듣기는 내지 않는다. */
    private fun finishDay(engine: StudyEngine, day: Long) {
        val quiet = Capabilities(listening = false)
        // 걸린 시간은 지금 평균 그대로 두어 새 단어 수가 달라지지 않게 한다.
        val timing = engine.plan(day).timing
        for (start in listOf(engine::startSession, engine::startListening)) {
            val session = start(day, Random(day), quiet) ?: continue
            while (true) when (val item = session.next() ?: break) {
                is Card -> session.cardSeen(0)
                is Question -> session.answer(
                    correct = true, at = Instant.EPOCH,
                    durationMillis = ((if (item.stage == Stage.FIRST_DAY) timing.newWordSeconds / config.firstDayGaps.size else timing.reviewSeconds) * 1_000).toLong(),
                )
            }
        }
    }
}
