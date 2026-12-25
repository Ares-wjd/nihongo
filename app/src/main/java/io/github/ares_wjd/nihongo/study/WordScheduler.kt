package io.github.ares_wjd.nihongo.study

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** 답 하나로 단어 상태를 어떻게 바꿀지 정한다. 저장은 하지 않는다. */
class WordScheduler(
    private val config: StudyConfig = StudyConfig(),
    private val fsrs: Fsrs = Fsrs(config.desiredRetention),
) {
    /** 새 단어의 첫 답. 첫 복습은 맞았든 틀렸든 다음 날. 그래서 같은 날 뒤 문제를 틀려도 날짜는 바뀌지 않는다. */
    fun start(wordId: Int, rating: Rating, today: Long): WordState {
        val memory = fsrs.first(rating)
        return newState(wordId, memory, today, dueDay = today + 1, stage = Stage.REVIEW_1)
    }

    /** "이미 알아요" 확인을 통과한 단어. */
    fun startKnown(wordId: Int, today: Long, reviewsOn: (Long) -> Int): WordState {
        val days = quietest(config.knownMinDays..config.knownMaxDays, config.knownPreferredDays, today, reviewsOn)
        return newState(wordId, fsrs.first(Rating.EASY), today, today + days, Stage.REVIEW_2)
    }

    /** 복습의 첫 답. [reviewsOn]은 그날 예정된 복습 수. */
    fun review(state: WordState, rating: Rating, today: Long, reviewsOn: (Long) -> Int): WordState {
        val memory = fsrs.next(Memory(state.stability, state.difficulty), today - state.lastReviewDay, rating)
        val updated = state.copy(
            stability = memory.stability,
            difficulty = memory.difficulty,
            lastReviewDay = today,
        )
        if (!rating.isCorrect) return updated.copy(dueDay = today + 1, stage = Stage.REVIEW_1, lapses = state.lapses + 1)

        val interval = min(fsrs.intervalDays(memory.stability), config.maxIntervalDays)
        return updated.copy(dueDay = today + quietest(spreadRange(interval), interval, today, reviewsOn), stage = state.stage.next())
    }

    /** 배운 날부터 계속 한 번에 맞혔을 때의 간격 [count]개. 다른 복습이 없는 날로 계산한다. */
    fun steadyIntervals(count: Int): List<Int> {
        var state = start(wordId = 0, Rating.GOOD, today = 0)
        return List(count) { i ->
            if (i > 0) state = review(state, Rating.GOOD, today = state.dueDay) { 0 }
            (state.dueDay - state.lastReviewDay).toInt()
        }
    }

    /** 자유 연습에서 틀린 단어는 내일로 당기기만 한다. 시기와 FSRS 값은 그대로. */
    fun pullToTomorrow(state: WordState, today: Long): WordState =
        state.copy(dueDay = min(state.dueDay, today + 1))

    /** 간격을 옮길 수 있는 범위. 식은 py-fsrs의 fuzz 범위와 같다. */
    fun spreadRange(interval: Int): IntRange {
        if (interval < config.minSpreadIntervalDays) return interval..interval
        val delta = 1.0 + SPREAD.sumOf { (start, end, factor) -> factor * max(min(interval.toDouble(), end) - start, 0.0) }
        val high = min(Math.rint(interval + delta).toInt(), config.maxIntervalDays)
        val low = max(2, Math.rint(interval - delta).toInt())
        return min(low, high)..high
    }

    /** 범위 안에서 복습이 가장 적은 날. 같으면 [preferred]에 가까운 날. */
    private fun quietest(range: IntRange, preferred: Int, today: Long, reviewsOn: (Long) -> Int): Int =
        range.minWith(compareBy({ reviewsOn(today + it) }, { abs(it - preferred) }))

    private fun newState(wordId: Int, memory: Memory, today: Long, dueDay: Long, stage: Stage) = WordState(
        wordId = wordId,
        stability = memory.stability,
        difficulty = memory.difficulty,
        dueDay = dueDay,
        stage = stage,
        lapses = 0,
        lastReviewDay = today,
        startedDay = today,
    )

    private companion object {
        val SPREAD = listOf(
            Triple(2.5, 7.0, 0.15),
            Triple(7.0, 20.0, 0.1),
            Triple(20.0, Double.POSITIVE_INFINITY, 0.05),
        )
    }
}
