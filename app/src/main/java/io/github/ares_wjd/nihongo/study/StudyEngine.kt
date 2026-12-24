package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.MeaningJudge
import java.time.Instant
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
) {
    private val rules = DayRules(config, goalMinutes)
    private val scheduler = WordScheduler(config)

    fun plan(day: Long): DayPlan {
        // 다음 날 꼭 나와야 하는 첫 복습과 틀린 뒤의 복습이 먼저. 정렬은 오래 밀린 순서를 지킨다.
        val due = store.dueUntil(day).filter { it.wordId in catalog }.sortedBy { it.stage != Stage.REVIEW_1 }
        val (startedToday, reviewedToday) = store.answers(day..day, AnswerSource.STUDY)
            .filter { it.firstOfDay }.partition { it.stage == Stage.FIRST_DAY }
        // 복습을 하나 하면 due가 줄고 done이 늘어 합이 같으므로, 이어서 복습해도 하루 몫은 변하지 않는다.
        val done = reviewedToday.size
        val share = minOf(rules.reviewBatch, due.size + done)
        val shareLeft = maxOf(0, share - done)
        // 오늘 답 때문에 하루 중에 새 단어 수가 흔들리지 않도록 어제까지의 기록만 쓴다.
        val timing = rules.timing(store.answers(day - config.timingWindowDays until day, AnswerSource.STUDY))
        val today = DayRecord(day, scheduledReviews = due.size + done, reviewLimit = rules.reviewBatch)
        val minimum = rules.minNewWords(today, store.daysBefore(day, config.busyDays - 1))
        val quota = rules.newWordQuota(share, timing, minimum)
        val started = startedToday.size
        return DayPlan(day, due.take(shareLeft), due.drop(shareLeft), done, quota, started, newWords(quota - started), timing)
    }

    /** "오늘 완료"인지. 하루 몫의 복습과 새 단어를 다시 풀 것까지 모두 마친 상태. */
    fun isTodayDone(day: Long): Boolean = isDone(plan(day))

    /** 오늘 공부를 시작하거나 이어서 한다. 04:00을 넘겨도 이 묶음의 답은 [day]에 기록된다. */
    fun startSession(day: Long, random: Random, capabilities: Capabilities = Capabilities()): StudySession {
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

    fun extra(day: Long): Extra {
        val plan = plan(day)
        if (!isDone(plan)) return Extra.TodayNotFinished
        if (plan.reviewsLeftOver.isNotEmpty()) return Extra.ReviewsLeft(plan.reviewsLeftOver.size)

        val room = rules.extraDailyCap - plan.newWordsStarted
        if (room <= 0) return Extra.DailyCapReached
        val words = newWords(minOf(room, config.extraBatchSize))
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

    /** 자유 연습에 낼 단어. 배운 단어 중 오늘 복습이 남지 않은 것. 주제는 [include]로 고른다. */
    fun practiceWords(day: Long, random: Random, include: (Int) -> Boolean = { true }): List<WordState> =
        store.allStates().filter { it.dueDay > day && it.wordId in catalog && include(it.wordId) }.shuffled(random)

    fun answerPractice(wordId: Int, type: QuestionType, correct: Boolean, durationMillis: Long, day: Long, at: Instant) =
        store.transaction {
            val state = checkNotNull(store.state(wordId)) { "배우지 않은 단어: $wordId" }
            log(Question(wordId, type, state.stage, AnswerSource.PRACTICE), Rating.of(correct), durationMillis, 0, day, at)
            if (!correct) store.saveState(scheduler.pullToTomorrow(state, day))
        }

    /** 뜻 쓰기 문제를 시작한다. 목록에 없던 답은 쓸 때마다 저장된다. */
    fun meaningTyping(judge: MeaningJudge, wordId: Int, clock: () -> Instant): MeaningTyping {
        val learned = store.startedWordIds().toSet()
        return MeaningTyping(judge, wordId, learned::contains) { text ->
            store.addUnlisted(UnlistedAnswer(wordId = wordId, text = text, answeredAtMillis = clock().toEpochMilli()))
        }
    }

    /** 답을 기록하고, 그날 첫 답이면 다음 복습일을 정한다. */
    internal fun record(q: Question, rating: Rating, durationMillis: Long, cardMillis: Long, day: Long, at: Instant) =
        store.transaction {
            if (q.source == AnswerSource.STUDY && store.day(day) == null) {
                // 아직 오늘 복습을 하나도 하지 않았으므로 지금 예정된 수가 하루 시작 때의 수다.
                val scheduled = store.dueUntil(day).count { it.wordId in catalog }
                store.saveDay(DayRecord(day, scheduled, rules.reviewBatch))
            }
            val first = log(q, rating, durationMillis, cardMillis, day, at)
            if (first && q.source == AnswerSource.STUDY) {
                val state = store.state(q.wordId)
                store.saveState(
                    if (state == null) {
                        scheduler.start(q.wordId, rating, day)
                    } else {
                        val counts by lazy { store.dueCounts(day + 1..day + config.maxIntervalDays) }
                        scheduler.review(state, rating, day) { counts[it] ?: 0 }
                    },
                )
            }
        }

    internal fun recordKnown(wordId: Int, day: Long) =
        store.transaction {
            val counts = store.dueCounts(day + config.knownMinDays..day + config.knownMaxDays)
            store.saveState(scheduler.startKnown(wordId, day) { counts[it] ?: 0 })
        }

    /** 통과한 "이미 알아요" 대신 낼 새 단어. [taken]은 이미 이 묶음에 든 단어. */
    internal fun replacement(taken: Set<Int>): Int? = newWords(1, taken).firstOrNull()

    private fun isDone(plan: DayPlan) = plan.reviews.isEmpty() && plan.newWords.isEmpty() && unfinished(plan.day).isEmpty()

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

    private fun session(day: Long, reviews: List<WordState>, newWords: List<Int>, random: Random, capabilities: Capabilities, answered: Int = 0) =
        StudySession(day, this, config, catalog, QuestionPicker(config, capabilities, random), reviews, newWords, unfinished(day), answered)

    /** 오늘 답을 시작했지만 끝내지 못한 단어. 앱을 껐다 켜도 이어지도록 기록에서 되살린다. */
    private fun unfinished(day: Long): List<Pending> =
        store.answers(day..day, AnswerSource.STUDY).groupBy { it.wordId }.mapNotNull { (wordId, logs) ->
            val last = logs.last()
            val wrong = logs.count { !it.correct }
            val step = logs.count { it.correct }
            when {
                wordId !in catalog || wrong >= config.maxWrongPerDay -> null
                !last.correct -> Pending(wordId, last.stage, step, wrong, readyAt = 0, retryAfter = last.type)
                last.stage == Stage.FIRST_DAY && step < config.firstDayGaps.size -> Pending(wordId, last.stage, step, wrong, readyAt = 0)
                else -> null
            }
        }

    private fun newWords(count: Int, except: Set<Int> = emptySet()): List<Int> {
        if (count <= 0) return emptyList()
        val started = store.startedWordIds()
        return catalog.orderedIds.asSequence().filter { it !in started && it !in except }.take(count).toList()
    }
}
