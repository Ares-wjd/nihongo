package io.github.ares_wjd.nihongo.study

/** 문제에 드는 평균 시간(초). 다시 푼 시간까지 단어 하나에 합친다. */
data class Timing(val reviewSeconds: Double, val newWordSeconds: Double)

/** 하루 규칙 중 숫자만으로 정해지는 부분. */
class DayRules(private val config: StudyConfig, private val goalMinutes: Int) {
    /** 하루 몫 복습 수이자 "이어서 복습" 한 번의 수. */
    val reviewBatch = goalMinutes * config.dailyReviewsPerGoalMinute
    val maxNewWords = goalMinutes * config.maxNewWordsPerGoalMinute
    val extraDailyCap = goalMinutes * config.extraMaxPerGoalMinute
    val extraLockReviews = goalMinutes * config.extraLockReviewsPerGoalMinute

    /** [reviewShare]는 하루 몫 복습 수. 이어서 한 복습은 넣지 않는다. [minimum]은 [minNewWords]의 결과. */
    fun newWordQuota(reviewShare: Int, timing: Timing, minimum: Int = config.minNewWords): Int {
        val left = goalMinutes * 60 - reviewShare * timing.reviewSeconds
        return (left / timing.newWordSeconds).toInt()
            .coerceIn(minimum, maxNewWords)
    }

    /** 최소 새 단어 수. [previous]는 오늘보다 앞서 공부한 날들로, 가까운 날부터 [StudyConfig.busyDays] - 1개. */
    fun minNewWords(today: DayRecord, previous: List<DayRecord>): Int {
        val busy = today.isBusy && previous.size == config.busyDays - 1 && previous.all { it.isBusy }
        return if (busy) config.minNewWordsWhenBusy else config.minNewWords
    }

    /** [answers]는 STUDY 기록. */
    fun timing(answers: List<AnswerLog>): Timing {
        val (first, reviews) = answers.partition { it.stage == Stage.FIRST_DAY }
        fun average(logs: List<AnswerLog>, minSamples: Int, initial: Double): Double {
            val words = logs.count { it.firstOfDay }
            if (words < minSamples) return initial
            return logs.sumOf { counted(it.durationMillis) + counted(it.cardMillis) } / 1000.0 / words
        }
        return Timing(
            reviewSeconds = average(reviews, config.minReviewSamples, config.initialReviewSeconds),
            newWordSeconds = average(first, config.minNewWordSamples, config.initialNewWordSeconds),
        )
    }

    /** 자리를 비운 시간이 섞이지 않게 줄인 시간. */
    fun counted(millis: Long) = millis.coerceIn(0, config.maxCountedMillisPerAnswer)
}
