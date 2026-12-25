package io.github.ares_wjd.nihongo.study

import java.time.Instant

sealed interface StudyItem {
    val wordId: Int
}

/** 새 단어를 처음 보여 주는 카드. */
data class Card(override val wordId: Int) : StudyItem

data class Question(
    override val wordId: Int,
    val type: QuestionType,
    val stage: Stage,
    val source: AnswerSource = AnswerSource.STUDY,
) : StudyItem

/** 오늘 다시 나올 단어. */
internal data class Pending(
    val wordId: Int,
    val stage: Stage,
    /** 첫날 단계(0부터). 복습에서는 쓰지 않는다. */
    val step: Int,
    val wrongToday: Int,
    /** 이 순번부터 낼 수 있다. */
    val readyAt: Int,
    /** 틀려서 다시 내는 경우 직전에 틀린 유형. */
    val retryAfter: QuestionType? = null,
    val cardMillis: Long = 0,
    /** 남겨 두었던 듣기의 번호. 답하면 지운다. */
    val postponedId: Long? = null,
    /** 남겨 두었던 문제라 맞혀도 다음 단계가 없는지. */
    val single: Boolean = false,
    /** 지난번에 듣기로 나왔다가 답 없이 지나간 복습. 계속 미뤄지지 않게 듣기로 내지 않는다. */
    val avoidListening: Boolean = false,
)

/** 답한 뒤 화면이 할 일. */
enum class AnswerResult {
    CORRECT,

    /** 정답을 보여 준다. 나중에 다시 나온다. */
    WRONG_RETRY,

    /** "이미 알아요" 확인에서 틀리거나 어렵게 맞혔다. 틀렸으면 정답을 보여 주고, 보통 새 단어로 배운다. */
    LEARN_AS_NEW,

    /** 오늘 너무 많이 틀렸다. 카드만 보여 주고 오늘은 끝낸다. */
    WRONG_FINISHED,

    /** 자유 연습에서 틀렸다. 내일 복습에 나온다. */
    PRACTICE_WRONG,
}

/**
 * 하루 공부의 순서를 정한다. [next]로 문제를 받고 [cardSeen], [alreadyKnown], [answer] 중 하나로 넘긴다.
 *
 * 순서: 낼 때가 된 단어 → 새 카드와 복습을 번갈아 → 둘 다 없으면 아직 때가 안 된 단어를 앞당김.
 */
class StudySession internal constructor(
    override val day: Long,
    private val engine: StudyEngine,
    private val config: StudyConfig,
    private val catalog: WordCatalog,
    private val picker: QuestionPicker,
    reviews: List<WordState>,
    newWords: List<Int>,
    unfinished: List<Pending>,
    /** 오늘 이 묶음을 열기 전에 푼 문제 수. 다시 열어도 진행 막대가 이어진다. */
    private var answered: Int,
    listening: ListeningMode,
    /** 남겨 둔 듣기만 푸는 묶음인지. */
    val listeningOnly: Boolean,
    private val avoidListening: Set<Int>,
) : StudyFlow {
    /** 오늘 듣기를 어떻게 하기로 했는지. */
    var listeningMode = listening
        private set
    private val reviews = ArrayDeque(reviews)
    private val newWords = ArrayDeque(newWords)

    /** 이 묶음에서 새 단어로 꺼낸 단어. */
    private val taken = newWords.toMutableSet()
    private val pending = unfinished.toMutableList()

    /** 지금까지 끝낸 카드와 문제 수. */
    private var position = 0
    private var lastWasCard = false
    private var lastWordId: Int? = null

    private var current: StudyItem? = null
    private var active: Pending? = null
    private var knownCardMillis = 0L

    /** 남은 문제 수. 새 단어의 뒤 문제까지 센다. */
    override val remaining: Int
        get() = reviews.size + newWords.size * config.firstDayGaps.size + pending.sumOf(::questionsLeft) + when (current) {
            null -> 0
            is Card -> config.firstDayGaps.size
            is Question -> active?.let(::questionsLeft) ?: config.firstDayGaps.size
        }

    /** 진행 정도(0~1). 틀려서 문제가 늘어도 뒤로 가지 않는다. */
    override var progress: Float = 0f
        private set
        get() {
            val total = answered + remaining
            field = maxOf(field, if (total == 0) 1f else answered.toFloat() / total)
            return field
        }

    private fun questionsLeft(word: Pending) = if (word.stage == Stage.FIRST_DAY && !word.single) config.firstDayGaps.size - word.step else 1

    /** 지금 풀 것. 넘기기 전에는 같은 것을 돌려준다. 끝났으면 null. */
    override fun next(): StudyItem? {
        while (current == null) {
            val item = pick()
            if (item == null) {
                engine.finishIfDone(day) // 마지막 문제를 듣기로 남겨 두었을 때
                return null
            }
            if (item is Question && item.type == QuestionType.LISTENING_CHOICE && listeningMode == ListeningMode.LATER && !listeningOnly) {
                postpone(checkNotNull(active))
            } else {
                current = item
            }
        }
        return current
    }

    private fun pick(): StudyItem? {
        val ready = pending.filter { it.readyAt <= position && it.wordId != lastWordId }.minByOrNull { it.readyAt }
        return when {
            ready != null -> ask(ready)
            newWords.isNotEmpty() && (reviews.isEmpty() || !lastWasCard) -> Card(newWords.removeFirst())
            reviews.isNotEmpty() -> reviews.removeFirst().let { ask(Pending(it.wordId, it.stage, 0, 0, position, avoidListening = it.wordId in avoidListening)) }
            else -> pending.minWithOrNull(compareBy({ it.wordId == lastWordId }, { it.readyAt }))?.let(::ask)
        }
    }

    /** 듣기를 남겨 둔다. 첫날 단어는 기다리지 않고 다음 단계로 간다. */
    private fun postpone(word: Pending) {
        engine.postpone(word, day)
        active = null
        scheduleNextStep(word)
    }

    private fun scheduleNextStep(word: Pending) {
        val step = word.step + 1
        if (word.stage == Stage.FIRST_DAY && !word.single && step < config.firstDayGaps.size) {
            pending += word.copy(step = step, readyAt = position + config.firstDayGaps[step], retryAfter = null, cardMillis = 0)
        }
    }

    /** 카드를 다 봤다. [viewMillis]는 카드를 본 시간. */
    fun cardSeen(viewMillis: Long) {
        val card = current as? Card ?: error("카드가 아님: $current")
        finishItem(card)
        pending += Pending(card.wordId, Stage.FIRST_DAY, 0, 0, position + config.firstDayGaps[0], cardMillis = viewMillis)
    }

    /** 카드에서 "이미 알아요"를 눌렀다. 바로 뜻 쓰기, 가나 조립을 낸다. [viewMillis]는 카드를 본 시간. */
    fun alreadyKnown(viewMillis: Long) {
        val card = current as? Card ?: error("카드가 아님: $current")
        knownCardMillis = viewMillis
        current = Question(card.wordId, KNOWN_CHECKS.first(), Stage.FIRST_DAY, AnswerSource.KNOWN_CHECK)
    }

    /** "지금은 못 들어요" → "나중에 할게요". 오늘 남은 듣기를 모두 남겨 두고 나머지를 이어서 낸다. */
    fun listenLater() {
        val word = activeListening()
        listeningMode = ListeningMode.LATER
        engine.chooseListening(day, listeningMode)
        current = null
        if (listeningOnly) {
            // 이미 남겨 둔 것들이므로 저장된 그대로 두고 이 묶음에서만 뺀다.
            active = null
            pending.removeAll { it.postponedId != null }
        } else {
            postpone(word)
        }
    }

    /** "지금은 못 들어요" → "오늘은 건너뛸게요". 지금 문제부터 오늘 남은 듣기를 모두 다른 문제로 바꾼다. */
    fun skipListening() {
        val word = activeListening()
        listeningMode = ListeningMode.SKIP
        engine.chooseListening(day, listeningMode)
        picker.capabilities = picker.capabilities.copy(listening = false)
        current = (current as Question).copy(type = insteadOfListening(word))
    }

    override fun buildInsteadOfWriting() {
        val question = current as? Question
        check(question?.type == QuestionType.KANA_WRITE) { "가나 쓰기가 아님: $current" }
        current = question?.copy(type = QuestionType.KANA_BUILD)
    }

    private fun activeListening(): Pending {
        check((current as? Question)?.type == QuestionType.LISTENING_CHOICE) { "듣고 고르기가 아님: $current" }
        return checkNotNull(active)
    }

    /** 고르기와 조립의 답. */
    fun answer(correct: Boolean, durationMillis: Long, at: Instant): AnswerResult = answer(Rating.of(correct), durationMillis, at)

    /** 뜻 쓰기는 [MeaningTyping]이 준 점수로 답한다. */
    override fun answer(rating: Rating, durationMillis: Long, at: Instant): AnswerResult {
        val result = record(rating, durationMillis, at)
        // 마지막 답을 하는 순간 끝낸 날이 된다. 답 화면에서 앱을 꺼도 남는다.
        if (remaining == 0) engine.finishIfDone(day)
        return result
    }

    private fun record(rating: Rating, durationMillis: Long, at: Instant): AnswerResult {
        require(rating != Rating.EASY) { "EASY는 이미 알아요에서만 쓴다" }
        val question = current as? Question ?: error("문제가 아님: $current")
        if (question.source == AnswerSource.KNOWN_CHECK) return answerKnownCheck(question, rating, durationMillis, at)

        val word = checkNotNull(active)
        engine.record(question, rating, durationMillis, word.cardMillis, day, at, word.postponedId)
        answered++
        finishItem(question)

        if (rating.isCorrect) {
            scheduleNextStep(word)
            return AnswerResult.CORRECT
        }
        val wrong = word.wrongToday + 1
        if (wrong >= config.maxWrongPerDay) {
            // 오늘은 끝낸 단어이므로 남겨 둔 듣기도 없앤다.
            engine.dropPostponed(word.wordId, day)
            pending.removeAll { it.wordId == word.wordId }
            return AnswerResult.WRONG_FINISHED
        }
        pending += word.copy(wrongToday = wrong, readyAt = position + config.retryGap, retryAfter = question.type, cardMillis = 0, postponedId = null)
        return AnswerResult.WRONG_RETRY
    }

    private fun answerKnownCheck(question: Question, rating: Rating, durationMillis: Long, at: Instant): AnswerResult {
        engine.record(question, rating, durationMillis, knownCardMillis, day, at)
        knownCardMillis = 0
        if (rating != Rating.GOOD) {
            // 앞서 본 카드(틀렸으면 정답까지)가 새 단어의 카드를 대신하고, 이후는 보통 새 단어와 같다.
            finishItem(question)
            pending += Pending(question.wordId, Stage.FIRST_DAY, 0, 0, position + config.firstDayGaps[0])
            return AnswerResult.LEARN_AS_NEW
        }
        val nextCheck = KNOWN_CHECKS.getOrNull(KNOWN_CHECKS.indexOf(question.type) + 1)
        if (nextCheck != null) {
            current = question.copy(type = nextCheck)
        } else {
            engine.recordKnown(question.wordId, day)
            // 통과한 단어는 새 단어 수에 넣지 않으므로 그 자리를 다른 새 단어로 채운다.
            engine.replacement(taken, day)?.let { newWords += it; taken += it }
            finishItem(question)
        }
        return AnswerResult.CORRECT
    }

    private fun ask(word: Pending): Question {
        pending.remove(word)
        active = word
        return Question(word.wordId, typeOf(word), word.stage)
    }

    /** 듣기 대신 낼 유형. 틀려서 다시 나온 문제는 듣기보다 한 단계 쉬운 유형, 아니면 뜻 문제. */
    private fun insteadOfListening(word: Pending) =
        if (word.retryAfter != null) picker.easierThan(word.retryAfter, avoidListening = true) else picker.insteadOfListening(word.stage)

    private fun typeOf(word: Pending): QuestionType = when {
        word.postponedId != null -> if (picker.capabilities.listening) QuestionType.LISTENING_CHOICE else insteadOfListening(word)
        word.retryAfter != null -> picker.easierThan(word.retryAfter, word.avoidListening)
        word.stage == Stage.FIRST_DAY -> picker.forFirstDay(word.step)
        else -> picker.forReview(word.stage, catalog.kanaLength(word.wordId), word.avoidListening)
    }

    private fun finishItem(item: StudyItem) {
        position++
        lastWasCard = item is Card
        lastWordId = item.wordId
        current = null
        active = null
    }

    private companion object {
        val KNOWN_CHECKS = listOf(QuestionType.MEANING_TYPING, QuestionType.KANA_BUILD)
    }
}
