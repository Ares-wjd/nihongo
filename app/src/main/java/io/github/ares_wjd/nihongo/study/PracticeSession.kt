package io.github.ares_wjd.nihongo.study

import java.time.Instant
import kotlin.random.Random

/** 공부 화면이 푸는 문제의 흐름. */
sealed interface StudyFlow {
    val day: Long
    val remaining: Int

    /** 진행 정도(0~1) */
    val progress: Float

    /** 지금 풀 것. 넘기기 전에는 같은 것을 돌려준다. 끝났으면 null. */
    fun next(): StudyItem?
    fun answer(rating: Rating, durationMillis: Long, at: Instant): AnswerResult
}

/** 자유 연습. 고른 단어를 한 번씩, 문제 5종을 섞어 낸다. 틀린 단어만 내일 복습으로 당긴다. */
class PracticeSession internal constructor(
    override val day: Long,
    private val engine: StudyEngine,
    words: List<WordState>,
    private var listening: Boolean,
    private val random: Random,
) : StudyFlow {
    private val words = ArrayDeque(words)
    private val total = words.size
    private var current: Question? = null

    var correct = 0
        private set
    private val mutableWrong = mutableListOf<Int>()
    val wrongWords: List<Int> get() = mutableWrong
    val answered: Int get() = correct + mutableWrong.size

    override val remaining get() = total - answered
    override val progress get() = if (total == 0) 1f else answered.toFloat() / total

    override fun next(): Question? {
        if (current == null) current = words.removeFirstOrNull()?.let { Question(it.wordId, pickType(), it.stage, AnswerSource.PRACTICE) }
        return current
    }

    private fun pickType() = TYPES.filter { listening || it != QuestionType.LISTENING_CHOICE }.random(random)

    /** 이 연습에서는 듣기를 내지 않는다. 오늘 공부의 듣기에는 영향이 없다. */
    fun skipListening() {
        listening = false
        current = current?.copy(type = QuestionType.MEANING_CHOICE)
    }

    override fun answer(rating: Rating, durationMillis: Long, at: Instant): AnswerResult {
        val question = checkNotNull(current) { "낼 문제가 없음" }
        engine.answerPractice(question.wordId, question.type, rating, durationMillis, day, at)
        current = null
        if (rating.isCorrect) {
            correct++
            return AnswerResult.CORRECT
        }
        mutableWrong += question.wordId
        return AnswerResult.PRACTICE_WRONG
    }

    private companion object {
        val TYPES = QuestionType.entries - QuestionType.KANA_WRITE
    }
}
