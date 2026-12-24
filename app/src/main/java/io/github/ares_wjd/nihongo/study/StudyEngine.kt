package io.github.ares_wjd.nihongo.study

import java.time.Instant
import kotlin.random.Random

/** 오늘 할 일. */
data class DayPlan(
    val day: Long,
    /** 남은 복습. 오래 밀린 것부터. */
    val reviews: List<WordState>,
    val reviewsDone: Int,
    /** 오늘 시작할 새 단어 수(이미 시작한 것 포함). */
    val newWordQuota: Int,
    /** 오늘 이미 시작한 단어 수. "이미 알아요"와 더 하기 포함. */
    val newWordsStarted: Int,
    /** 오늘 몫에서 아직 시작하지 않은 새 단어. */
    val newWords: List<String>,
    val timing: Timing,
)

/** 더 하기를 누를 수 있는지. */
sealed interface Extra {
    data class Available(val words: List<String>) : Extra
    data object TodayNotFinished : Extra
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
        val reviews = store.dueUntil(day).filter { it.wordId in catalog }
        val done = store.answers(day..day, AnswerSource.STUDY).count { it.firstOfDay && it.stage != Stage.FIRST_DAY }
        // 오늘 답 때문에 하루 중에 새 단어 수가 흔들리지 않도록 어제까지의 기록만 쓴다.
        val timing = rules.timing(store.answers(day - config.timingWindowDays until day, AnswerSource.STUDY))
        val quota = rules.newWordQuota(reviews.size + done, timing)
        val started = store.startedCount(day)
        return DayPlan(day, reviews, done, quota, started, newWords(quota - started), timing)
    }

    /** 오늘 공부를 시작하거나 이어서 한다. 04:00을 넘겨도 이 묶음의 답은 [day]에 기록된다. */
    fun startSession(day: Long, random: Random, capabilities: Capabilities = Capabilities()): StudySession {
        val plan = plan(day)
        return session(day, plan.reviews, plan.newWords, random, capabilities)
    }

    fun extra(day: Long): Extra {
        val plan = plan(day)
        if (plan.reviews.isNotEmpty() || plan.newWords.isNotEmpty() || unfinished(day).isNotEmpty()) return Extra.TodayNotFinished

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
    fun practiceWords(day: Long, random: Random, include: (String) -> Boolean = { true }): List<WordState> =
        store.allStates().filter { it.dueDay > day && it.wordId in catalog && include(it.wordId) }.shuffled(random)

    fun answerPractice(wordId: String, type: QuestionType, correct: Boolean, durationMillis: Long, day: Long, at: Instant) =
        store.transaction {
            val state = checkNotNull(store.state(wordId)) { "배우지 않은 단어: $wordId" }
            log(Question(wordId, type, state.stage, AnswerSource.PRACTICE), correct, durationMillis, 0, day, at)
            if (!correct) store.saveState(scheduler.pullToTomorrow(state, day))
        }

    /** 답을 기록하고, 그날 첫 답이면 다음 복습일을 정한다. */
    internal fun record(q: Question, correct: Boolean, durationMillis: Long, cardMillis: Long, day: Long, at: Instant) =
        store.transaction {
            val first = log(q, correct, durationMillis, cardMillis, day, at)
            if (first && q.source == AnswerSource.STUDY) {
                val state = store.state(q.wordId)
                store.saveState(
                    if (state == null) {
                        scheduler.start(q.wordId, correct, day)
                    } else {
                        val counts by lazy { store.dueCounts(day + 1..day + config.maxIntervalDays) }
                        scheduler.review(state, correct, day) { counts[it] ?: 0 }
                    },
                )
            }
        }

    internal fun recordKnown(wordId: String, day: Long) =
        store.transaction { store.saveState(scheduler.startKnown(wordId, day)) }

    private fun log(q: Question, correct: Boolean, durationMillis: Long, cardMillis: Long, day: Long, at: Instant): Boolean {
        val first = !store.hasAnswer(q.wordId, day, q.source)
        store.addAnswer(
            AnswerLog(
                answeredAtMillis = at.toEpochMilli(),
                studyDay = day,
                wordId = q.wordId,
                type = q.type,
                stage = q.stage,
                correct = correct,
                durationMillis = durationMillis,
                cardMillis = cardMillis,
                source = q.source,
                firstOfDay = first,
            ),
        )
        return first
    }

    private fun session(day: Long, reviews: List<WordState>, newWords: List<String>, random: Random, capabilities: Capabilities) =
        StudySession(day, this, config, catalog, QuestionPicker(config, capabilities, random), reviews, newWords, unfinished(day))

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

    private fun newWords(count: Int): List<String> {
        if (count <= 0) return emptyList()
        val started = store.startedWordIds()
        return catalog.orderedIds.asSequence().filter { it !in started }.take(count).toList()
    }
}
