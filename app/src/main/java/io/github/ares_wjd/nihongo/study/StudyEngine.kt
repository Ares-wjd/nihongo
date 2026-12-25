package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.MeaningJudge
import java.time.Instant
import kotlin.math.ceil
import kotlin.random.Random

/** 오늘 할 일. */
data class DayPlan(
    val day: Long,
    /** 하루 몫 중 남은 복습. 첫 복습과 틀린 뒤의 복습 먼저, 그 안에서는 오래 밀린 것부터. */
    val reviews: List<WordState>,
    /** 하루 몫을 넘어 밀린 복습. 완료 뒤 "이어서 복습"으로 하거나 다음 날로 넘어간다. */
    val reviewsLeftOver: List<WordState>,
    /** 오늘 한 복습 수(이어서 한 것 포함). */
    val reviewsDone: Int,
    /** 오늘 시작할 새 단어 수(이미 시작한 것 포함). */
    val newWordQuota: Int,
    /** 오늘 이미 시작한 새 단어 수. 더 하기는 포함하고, "이미 알아요"로 통과한 단어는 뺀다. */
    val newWordsStarted: Int,
    /** 오늘 몫에서 아직 시작하지 않은 새 단어. */
    val newWords: List<Int>,
    val timing: Timing,
)

/** 오늘 화면에 보여 줄 것. */
data class Today(
    /** 하루 몫에서 남은 복습 */
    val reviews: Int,
    /** 하루 몫에서 남은 새 단어(하던 것 포함) */
    val newWords: Int,
    /** 남은 예상 시간(분). 올림 */
    val minutes: Int,
    /** 하던 중인지 */
    val inProgress: Boolean,
    val done: Boolean,
    /** 나중에 하려고 남겨 둔 듣기 문제 */
    val listeningLeft: Int,
    /** 하루 몫을 넘어 밀린 복습 */
    val reviewsLeftOver: Int,
    val extra: Extra,
)

/** 하루에 푼 단어 수와 처음에 맞힌 수 */
data class DayResult(val day: Long, val words: Int, val firstTryCorrect: Int)

data class Records(
    val days: List<DayResult>,
    /** 다음에 풀 시기별 단어 수 */
    val stages: Map<Stage, Int>,
    val notStarted: Int,
    val upcoming: List<Upcoming>,
    /** 가장 길었던 연속 학습 일수. 공부한 적이 없으면 0 */
    val bestStreak: Int,
)

/** 하루 동안 공부한 결과. */
data class DaySummary(
    val words: Int,
    /** 그날 처음에 맞힌 단어 수 */
    val firstTryCorrect: Int,
    val millis: Long,
    /** 한 번이라도 틀린 단어 */
    val wrongWords: List<Int>,
)

/** 더 하기를 누를 수 있는지. */
sealed interface Extra {
    data class Available(val words: List<Int>) : Extra
    data object TodayNotFinished : Extra

    /** 밀린 복습이 남아 있다. */
    data class ReviewsLeft(val reviews: Int) : Extra
    data object DailyCapReached : Extra
    data class TooManyReviewsAhead(val day: Long, val reviews: Int) : Extra
    data object NoNewWords : Extra
}

/** 하루 규칙과 기록을 묶는다. 화면은 이 클래스와 [StudySession]만 쓴다. 날짜와 난수는 밖에서 받는다. */
class StudyEngine(
    private val store: StudyStore,
    private val catalog: WordCatalog,
    private val goalMinutes: Int,
    private val config: StudyConfig = StudyConfig(),
    private val ratios: RatioKeeper = MemoryRatios(),
) {
    private val rules = DayRules(config, goalMinutes)
    private val scheduler = WordScheduler(config)
    private val adjuster = RatioAdjuster(config)

    fun plan(day: Long): DayPlan {
        // 다음 날 꼭 나와야 하는 첫 복습과 틀린 뒤의 복습이 먼저. 정렬은 오래 밀린 순서를 지킨다.
        // 듣기로 나왔다가 답 없이 지나간 복습도 함께 먼저 낸다.
        val missed = missedListening(day)
        val due = store.dueUntil(day).filter { it.wordId in catalog }.sortedBy { it.stage != Stage.REVIEW_1 && it.wordId !in missed }
        // 오늘 나중으로 남겨 둔 복습. 하루 몫에는 들어가지만 여기서는 내지 않는다.
        val held = postponed(day).filter { it.isUnansweredReview }.map { it.wordId }.toSet()
        val (startedToday, reviewedToday) = store.answers(day..day, AnswerSource.STUDY)
            .filter { it.firstOfDay }.partition { it.stage == Stage.FIRST_DAY }
        // 복습을 하나 하면 due가 줄고 done이 늘어 합이 같으므로, 이어서 복습해도 하루 몫은 변하지 않는다.
        val done = reviewedToday.size
        val share = minOf(rules.reviewBatch, due.size + done)
        val shareLeft = maxOf(0, share - done - held.size)
        val open = due.filter { it.wordId !in held }
        // 오늘 답 때문에 하루 중에 새 단어 수가 흔들리지 않도록 어제까지의 기록만 쓴다.
        val timing = rules.timing(store.answers(day - config.timingWindowDays until day, AnswerSource.STUDY))
        val today = DayRecord(day, scheduledReviews = due.size + done, reviewLimit = rules.reviewBatch)
        val minimum = rules.minNewWords(today, store.daysBefore(day, config.busyDays - 1))
        val quota = rules.newWordQuota(share, timing, minimum)
        val started = startedToday.size
        return DayPlan(day, open.take(shareLeft), open.drop(shareLeft), done, quota, started, newWords(quota - started, day), timing)
    }

    /** 끝낸 날로 남긴다. 한 번 남기면 더 하기나 이어서 복습을 하다 멈춰도 그대로다. */
    private fun saveFinished(day: Long) {
        val record = store.day(day) ?: return
        if (record.finished != true) store.saveDay(record.copy(finished = true))
    }

    /** 낼 문제가 없어졌을 때 부른다. 오늘 몫이 정말 끝났으면 끝낸 날로 남긴다. */
    internal fun finishIfDone(day: Long) = store.transaction { if (store.day(day)?.finished != true && isTodayDone(day)) saveFinished(day) }

    /** "오늘 완료"인지. 하루 몫의 복습과 새 단어를 다시 풀 것까지 모두 마친 상태. */
    fun isTodayDone(day: Long): Boolean = isDone(plan(day))

    fun today(day: Long): Today {
        val plan = plan(day)
        val unfinished = unfinished(day)
        val (started, retries) = unfinished.partition { it.stage == Stage.FIRST_DAY }
        val steps = config.firstDayGaps.size
        val partlyDone = started.sumOf { if (it.single) 1.0 / steps else (steps - it.step).toDouble() / steps }
        val reviews = plan.reviews.size + retries.size
        val seconds = reviews * plan.timing.reviewSeconds + (plan.newWords.size + partlyDone) * plan.timing.newWordSeconds
        val done = isDone(plan, unfinished)
        if (done) saveFinished(day)
        return Today(
            reviews = reviews,
            newWords = plan.newWords.size + started.map { it.wordId }.distinct().size,
            minutes = ceil(seconds / 60).toInt(),
            inProgress = !done && store.day(day) != null,
            done = done,
            listeningLeft = if (store.listeningMode(day) == ListeningMode.SKIP) 0 else postponed(day).size,
            reviewsLeftOver = plan.reviewsLeftOver.size,
            extra = extra(plan, done),
        )
    }

    fun summary(day: Long): DaySummary {
        val answers = store.answers(day..day, AnswerSource.STUDY)
        return DaySummary(
            words = answers.count { it.firstOfDay },
            firstTryCorrect = answers.count { it.firstOfDay && it.correct },
            millis = answers.sumOf { rules.counted(it.durationMillis) + rules.counted(it.cardMillis) },
            wrongWords = answers.filter { !it.correct }.map { it.wordId }.distinct(),
        )
    }

    /** 오늘 공부를 시작하거나 이어서 한다. 04:00을 넘겨도 이 묶음의 답은 [day]에 기록된다. */
    fun startSession(day: Long, random: Random, capabilities: Capabilities = Capabilities()): StudySession {
        removeExpiredListening(day)
        // 하던 날의 비율은 바뀌지 않는다. 조정에는 어제까지의 답만 쓰고, 한 번 하면 일주일 동안 다시 하지 않는다.
        adjuster.adjust(ratios.load(), day, capabilities) { store.answers(it, AnswerSource.STUDY) }?.let(ratios::save)
        val plan = plan(day)
        val answered = store.answers(day..day, AnswerSource.STUDY).size
        return session(day, plan.reviews, plan.newWords, random, capabilities, answered)
    }

    /** "이어서 복습". 오늘 완료 뒤 밀린 복습을 하루 몫과 같은 수만큼 더 낸다. 아직이거나 남은 복습이 없으면 null. */
    fun startMoreReviews(day: Long, random: Random, capabilities: Capabilities = Capabilities()): StudySession? {
        val plan = plan(day)
        if (!isDone(plan) || plan.reviewsLeftOver.isEmpty()) return null
        return session(day, plan.reviewsLeftOver.take(rules.reviewBatch), emptyList(), random, capabilities)
    }

    fun extra(day: Long): Extra = plan(day).let { extra(it, isDone(it)) }

    private fun extra(plan: DayPlan, done: Boolean): Extra {
        val day = plan.day
        if (!done) return Extra.TodayNotFinished
        if (plan.reviewsLeftOver.isNotEmpty()) return Extra.ReviewsLeft(plan.reviewsLeftOver.size)

        val room = rules.extraDailyCap - plan.newWordsStarted
        if (room <= 0) return Extra.DailyCapReached
        val words = newWords(minOf(room, config.extraBatchSize), day)
        if (words.isEmpty()) return Extra.NoNewWords

        // 새로 시작하는 단어의 첫 복습은 모두 내일이다.
        val ahead = store.dueCounts(day + 1..day + config.extraLookaheadDays)
        for (d in day + 1..day + config.extraLookaheadDays) {
            val reviews = (ahead[d] ?: 0) + if (d == day + 1) words.size else 0
            if (reviews > rules.extraLockReviews) return Extra.TooManyReviewsAhead(d, reviews)
        }
        return Extra.Available(words)
    }

    /** 더 하기를 시작한다. 할 수 없으면 null. */
    fun startExtra(day: Long, random: Random, capabilities: Capabilities = Capabilities()): StudySession? =
        (extra(day) as? Extra.Available)?.let { session(day, emptyList(), it.words, random, capabilities) }

    /** 남겨 둔 듣기만 낸다. 없으면 null. */
    fun startListening(day: Long, random: Random, capabilities: Capabilities = Capabilities()): StudySession? {
        if (store.listeningMode(day) == ListeningMode.SKIP) return null
        val items = heldAsPending(day).ifEmpty { return null }
        return StudySession(
            day, this, config, catalog, QuestionPicker(config.copy(reviewRatios = adjuster.current(ratios.load())), capabilities, random), emptyList(), emptyList(), items,
            answered = 0, listening = ListeningMode.LATER, listeningOnly = true, avoidListening = emptySet(),
        )
    }

    /** 자유 연습에 낼 단어. 배운 단어 중 오늘 복습이 남지 않은 것. 주제는 [include]로 고른다. */
    fun practiceWords(day: Long, random: Random, include: (Int) -> Boolean = { true }): List<WordState> =
        store.allStates().filter { it.dueDay > day && it.wordId in catalog && include(it.wordId) }.shuffled(random)

    /** 그날 소리가 저절로 나와도 되는지. 듣기를 미루거나 건너뛴 날에는 누를 때만 나온다. */
    fun soundsByItself(day: Long): Boolean = store.listeningMode(day) == ListeningMode.NORMAL

    /** 자유 연습을 시작한다. 오늘 듣기를 미루거나 건너뛰었으면 연습에도 듣기를 내지 않는다. 낼 단어가 없으면 null. */
    fun startPractice(day: Long, random: Random, capabilities: Capabilities = Capabilities(), include: (Int) -> Boolean = { true }): PracticeSession? {
        val words = practiceWords(day, random, include).ifEmpty { return null }
        return PracticeSession(day, this, words, capabilities.listening && store.listeningMode(day) == ListeningMode.NORMAL,
            canWrite = { capabilities.kanaWriting && catalog.kanaLength(it) <= config.kanaWriteMaxLength }, random)
    }

    /** 기록 화면에 보여 줄 것. [days]일치 기록은 오늘부터 거꾸로. [laterGoalMinutes]는 내일부터 쓸 목표 시간. */
    fun records(day: Long, days: Int = 30, ahead: Int = 7, laterGoalMinutes: Int = goalMinutes): Records {
        val byDay = store.answers(day - days + 1..day, AnswerSource.STUDY).filter { it.firstOfDay }.groupBy { it.studyDay }
        val states = store.allStates().filter { it.wordId in catalog }
        val counts = states.groupingBy { it.dueDay }.eachCount()
        return Records(
            days = (0 until days).map { day - it }.map { d -> byDay[d].orEmpty().let { DayResult(d, it.size, it.count { a -> a.correct }) } },
            stages = Stage.entries.drop(1).associateWith { s -> states.count { it.stage == s } },
            notStarted = catalog.orderedIds.size - states.size,
            upcoming = Forecast(store, catalog, config).reviews(day, goalMinutes, laterGoalMinutes, ahead).mapIndexed { i, expected -> Upcoming(day + 1 + i, counts[day + 1 + i] ?: 0, expected) },
            bestStreak = streak(day).best,
        )
    }

    /** 연속 학습. 끝낸 날과 하다 멈춘 날을 모두 센다. 자유 연습만 한 날은 공부한 날이 아니다. */
    fun streak(today: Long): Streak = Streak.of(store.daysBefore(today + 1, Int.MAX_VALUE).map { it.day }, today, config)

    /**
     * [days]의 하루하루. 공부하지 않은 날 가운데 [streak]에서 유지권을 쓴 날은 [DayMark.RESTED].
     * 끝냈는지 적기 전에 공부한 날은 끝낸 것으로 보되, 아직 할 것이 남은 [today]는 아니다.
     */
    fun marks(days: LongRange, today: Long, streak: Streak = streak(today)): List<DayMark> {
        val studied = store.daysBefore(days.last + 1, (days.last - days.first + 1).toInt()).associateBy { it.day }
        return days.map { day ->
            val record = studied[day]
            when {
                record != null -> if (record.finished ?: (day != today)) DayMark.FINISHED else DayMark.STARTED
                day in streak.restedDays -> DayMark.RESTED
                else -> DayMark.NONE
            }
        }
    }

    fun answerPractice(wordId: Int, type: QuestionType, rating: Rating, durationMillis: Long, day: Long, at: Instant) =
        store.transaction {
            val state = checkNotNull(store.state(wordId)) { "배우지 않은 단어: $wordId" }
            log(Question(wordId, type, state.stage, AnswerSource.PRACTICE), rating, durationMillis, 0, day, at)
            if (!rating.isCorrect) store.saveState(scheduler.pullToTomorrow(state, day))
        }

    /** 뜻 쓰기 문제를 시작한다. 목록에 없던 답은 쓸 때마다 저장된다. */
    fun meaningTyping(judge: MeaningJudge, wordId: Int, learned: (Int) -> Boolean, clock: () -> Instant) =
        MeaningTyping(judge, wordId, learned) { text ->
            store.addUnlisted(UnlistedAnswer(wordId = wordId, text = text, answeredAtMillis = clock().toEpochMilli()))
        }

    /** 답을 기록하고, 그날 첫 답이면 다음 복습일을 정한다. */
    internal fun record(q: Question, rating: Rating, durationMillis: Long, cardMillis: Long, day: Long, at: Instant, postponedId: Long? = null) =
        store.transaction {
            if (q.source == AnswerSource.STUDY) {
                markStudied(day)
                // 답했으므로 남겨 둔 듣기와, 지난번에 답 없이 지나갔다는 표시를 지운다.
                store.removePostponed(store.postponed().filter { it.id == postponedId || (it.wordId == q.wordId && it.day < day) }.map { it.id })
            }
            val first = log(q, rating, durationMillis, cardMillis, day, at)
            if (first && q.source == AnswerSource.STUDY) {
                val state = store.state(q.wordId)
                if (state == null) {
                    startWord(scheduler.start(q.wordId, rating, day))
                } else {
                    val counts by lazy { store.dueCounts(day + 1..day + config.maxIntervalDays) }
                    store.saveState(scheduler.review(state, rating, day) { counts[it] ?: 0 })
                }
            }
        }

    internal fun chooseListening(day: Long, mode: ListeningMode) = store.saveListeningMode(day, mode)

    internal fun postpone(word: Pending, day: Long) = store.transaction {
        markStudied(day)
        val answers = store.answers(day..day, AnswerSource.STUDY).count { it.wordId == word.wordId }
        store.addPostponed(PostponedListening(day = day, wordId = word.wordId, stage = word.stage, step = word.step, retry = word.retryAfter != null, answersBefore = answers))
    }

    internal fun dropPostponed(wordId: Int, day: Long) =
        store.removePostponed(postponed(day).filter { it.wordId == wordId }.map { it.id })

    /** 공부한 날로 남긴다. 아직 오늘 복습을 하나도 하지 않았으므로 지금 예정된 수가 하루 시작 때의 수다. */
    private fun markStudied(day: Long) {
        store.day(day)?.let {
            // 끝냈는지 적지 않던 판에서 시작한 날을 이어서 하면, 이제부터는 알 수 있다.
            if (it.finished == null) store.saveDay(it.copy(finished = false))
            return
        }
        store.saveDay(DayRecord(day, scheduledReviews = store.dueUntil(day).count { it.wordId in catalog }, reviewLimit = rules.reviewBatch))
    }

    /** 오늘 남겨 둔 듣기. */
    private fun postponed(day: Long) = store.postponed().filter { it.day == day && it.wordId in catalog }

    /** 지난날 듣기로 나왔다가 답 없이 지나간 복습 단어. */
    private fun missedListening(day: Long): Set<Int> =
        store.postponed().filter { it.day < day && it.isUnansweredReview }.map { it.wordId }.toSet()

    /** 날이 지난 듣기를 오답 없이 지운다. 답이 없던 복습은 답할 때까지 표시로 남겨 둔다. */
    private fun removeExpiredListening(day: Long) =
        store.removePostponed(store.postponed().filter { it.day < day && !it.isUnansweredReview }.map { it.id })

    private fun heldAsPending(day: Long): List<Pending> {
        val wrong = store.answers(day..day, AnswerSource.STUDY).filter { !it.correct }.groupingBy { it.wordId }.eachCount()
        return postponed(day).map {
            Pending(
                it.wordId, it.stage, it.step, wrong[it.wordId] ?: 0, readyAt = 0,
                retryAfter = if (it.retry) QuestionType.MEANING_TYPING else null, postponedId = it.id, single = true,
            )
        }
    }

    internal fun recordKnown(wordId: Int, day: Long) =
        store.transaction {
            val counts = store.dueCounts(day + config.knownMinDays..day + config.knownMaxDays)
            startWord(scheduler.startKnown(wordId, day) { counts[it] ?: 0 })
        }

    /** 지금 단어 파일의 뜻과 읽기로 배우기 시작했다. 정정 안내는 더 보여 주지 않는다. */
    private fun startWord(state: WordState) {
        store.saveState(state.copy(correction = catalog.correction(state.wordId)))
        store.removeRelearn(state.wordId)
    }

    /** 통과한 "이미 알아요" 대신 낼 새 단어. [taken]은 이미 이 묶음에 든 단어. */
    internal fun replacement(taken: Set<Int>, day: Long): Int? = newWords(1, day, taken).firstOrNull()

    private fun isDone(plan: DayPlan, unfinished: List<Pending> = unfinished(plan.day)) =
        plan.reviews.isEmpty() && plan.newWords.isEmpty() && unfinished.isEmpty()

    private fun log(q: Question, rating: Rating, durationMillis: Long, cardMillis: Long, day: Long, at: Instant): Boolean {
        val first = !store.hasAnswer(q.wordId, day, q.source)
        store.addAnswer(
            AnswerLog(
                answeredAtMillis = at.toEpochMilli(),
                studyDay = day,
                wordId = q.wordId,
                type = q.type,
                stage = q.stage,
                rating = rating,
                durationMillis = durationMillis,
                cardMillis = cardMillis,
                source = q.source,
                firstOfDay = first,
            ),
        )
        return first
    }

    private fun session(day: Long, reviews: List<WordState>, newWords: List<Int>, random: Random, capabilities: Capabilities, answered: Int = 0): StudySession {
        val mode = store.listeningMode(day)
        val able = if (mode == ListeningMode.SKIP) capabilities.copy(listening = false) else capabilities
        return StudySession(
            day, this, config, catalog, QuestionPicker(config.copy(reviewRatios = adjuster.current(ratios.load())), able, random), reviews, newWords, unfinished(day),
            answered, mode, listeningOnly = false, avoidListening = missedListening(day),
        )
    }

    /** 오늘 답을 시작했지만 끝내지 못한 단어. 앱을 껐다 켜도 이어지도록 기록에서 되살린다. */
    private fun unfinished(day: Long): List<Pending> {
        val held = postponed(day).groupBy { it.wordId }
        // 오늘 답한 뒤 정정된 단어는 다음 학습일에 새 단어로 나온다.
        val relearn = store.relearnWords().map { it.wordId }.toSet()
        val fromAnswers = store.answers(day..day, AnswerSource.STUDY).groupBy { it.wordId }.mapNotNull { (wordId, logs) ->
            val last = logs.last()
            val wrong = logs.count { !it.correct }
            val postponed = held[wordId].orEmpty()
            // 남겨 둔 듣기도 지나간 단계다.
            val step = logs.count { it.correct } + postponed.size
            val retryPostponed = postponed.any { it.retry && it.answersBefore == logs.size }
            when {
                wordId !in catalog || wordId in relearn || wrong >= config.maxWrongPerDay -> null
                !last.correct && !retryPostponed -> Pending(wordId, last.stage, step, wrong, readyAt = 0, retryAfter = last.type)
                last.stage == Stage.FIRST_DAY && step < config.firstDayGaps.size -> Pending(wordId, last.stage, step, wrong, readyAt = 0)
                else -> null
            }
        }
        // 건너뛰기로 했으면 남겨 둔 것도 오늘 할 문제다.
        return if (store.listeningMode(day) == ListeningMode.SKIP) fromAnswers + heldAsPending(day) else fromAnswers
    }

    private fun newWords(count: Int, day: Long, except: Set<Int> = emptySet()): List<Int> {
        if (count <= 0) return emptyList()
        val started = store.startedWordIds()
        val later = store.relearnWords().filter { it.fromDay > day }.map { it.wordId }.toSet()
        return catalog.orderedIds.asSequence().filter { it !in started && it !in except && it !in later }.take(count).toList()
    }
}
