package io.github.ares_wjd.nihongo.study

/** 문제에 드는 평균 시간(초). 다시 푼 시간까지 단어 하나에 합친다. */
data class Timing(val reviewSeconds: Double, val newWordSeconds: Double)

/** 하루 규칙 중 숫자만으로 정해지는 부분. */
class DayRules(private val config: StudyConfig, private val goalMinutes: Int) {
    val extraDailyCap = goalMinutes * config.extraMaxPerGoalMinute
    val extraLockReviews = goalMinutes * config.extraLockReviewsPerGoalMinute

    fun newWordQuota(reviewsToday: Int, timing: Timing): Int {
        val left = goalMinutes * 60 - reviewsToday * timing.reviewSeconds
        return (left / timing.newWordSeconds).toInt()
            .coerceIn(config.minNewWords, goalMinutes * config.maxNewWordsPerGoalMinute)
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

    private fun counted(millis: Long) = millis.coerceIn(0, config.maxCountedMillisPerAnswer)
}
