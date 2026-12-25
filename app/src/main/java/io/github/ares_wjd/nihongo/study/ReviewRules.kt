package io.github.ares_wjd.nihongo.study

/** "복습 규칙" 화면에 보여 줄 숫자. 화면에 따로 적지 않고 실제로 쓰는 계산에서 가져온다. */
data class ReviewRules(
    /** 계속 맞혔을 때의 간격(일) */
    val intervals: List<Int>,
    val maxIntervalDays: Int,
    val steps: List<Step>,
    val newWords: IntRange,
    val dailyReviews: Int,
    val minNewWordsWhenBusy: Int,
    val extraBatchSize: Int,
    /** 더 하기까지 합쳐 하루에 배우는 새 단어 */
    val maxNewWordsWithExtra: Int,
    /** 같은 날 이만큼 틀리면 그날은 그만한다. */
    val maxWrongPerDay: Int,
    /** 문제 비율을 이 날마다 맞춘다. */
    val ratioAdjustDays: Int,
) {
    /** 앞 시기보다 [afterDays]일 뒤에 새로 늘어나는 문제. 첫날은 0일. */
    data class Step(val afterDays: Int, val type: QuestionType)

    companion object {
        fun of(config: StudyConfig, goalMinutes: Int): ReviewRules {
            val day = DayRules(config, goalMinutes)
            val intervals = WordScheduler(config).steadyIntervals(4)
            val reviews = listOf(Stage.REVIEW_1, Stage.REVIEW_2, Stage.REVIEW_3)
            val steps = reviews.mapIndexed { i, stage ->
                val before = reviews.getOrNull(i - 1)?.let(config.reviewRatios::getValue).orEmpty()
                Step(intervals[i], config.reviewRatios.getValue(stage).maxBy { (type, share) -> share - (before[type] ?: 0) }.key)
            }
            return ReviewRules(
                intervals, config.maxIntervalDays,
                // 첫날의 첫 문제는 늘 뜻 고르기다(QuestionPicker.forFirstDay).
                listOf(Step(0, QuestionType.MEANING_CHOICE)) + steps,
                newWords = config.minNewWords..day.maxNewWords, dailyReviews = day.reviewBatch,
                minNewWordsWhenBusy = config.minNewWordsWhenBusy, extraBatchSize = config.extraBatchSize,
                maxNewWordsWithExtra = day.extraDailyCap, maxWrongPerDay = config.maxWrongPerDay, ratioAdjustDays = config.ratioAdjustDays,
            )
        }
    }
}
