package io.github.ares_wjd.nihongo.study

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class Rating(val value: Int) {
    AGAIN(1),

    /** 뜻 쓰기를 말투나 오타가 아닌 이유로 두 번째에 맞힘. 맞힌 것으로 센다. */
    HARD(2),
    GOOD(3),

    /** "이미 알아요"를 통과함 */
    EASY(4);

    val isCorrect: Boolean get() = this != AGAIN

    companion object {
        fun of(correct: Boolean) = if (correct) GOOD else AGAIN
    }
}

data class Memory(val stability: Double, val difficulty: Double)

/**
 * FSRS-6. 식과 기본값은 py-fsrs 6.3.4를 따른다(THIRD_PARTY_NOTICES.md).
 * 하루에 한 번만 계산하므로 같은 날 반복용 식(단기 안정도)은 넣지 않았다.
 */
class Fsrs(
    private val desiredRetention: Double = 0.9,
    private val w: DoubleArray = DEFAULT_PARAMETERS,
) {
    init {
        require(w.size == 21) { "FSRS-6 매개변수는 21개여야 함: ${w.size}" }
    }

    private val decay = -w[20]
    private val factor = 0.9.pow(1 / decay) - 1

    fun first(rating: Rating) = Memory(
        stability = max(w[rating.value - 1], MIN_STABILITY),
        difficulty = initialDifficulty(rating).coerceIn(1.0, 10.0),
    )

    fun next(memory: Memory, elapsedDays: Long, rating: Rating): Memory {
        val r = retrievability(memory.stability, elapsedDays)
        val s = if (rating == Rating.AGAIN) forgetStability(memory, r) else recallStability(memory, r, rating)
        return Memory(max(s, MIN_STABILITY), nextDifficulty(memory.difficulty, rating))
    }

    /** 목표 기억률에 닿는 날까지의 일수. 상한과 날짜 조정은 [WordScheduler]가 한다. */
    fun intervalDays(stability: Double): Int =
        max(1, Math.rint(stability / factor * (desiredRetention.pow(1 / decay) - 1)).toInt())

    fun retrievability(stability: Double, elapsedDays: Long): Double =
        (1 + factor * max(elapsedDays, 0) / stability).pow(decay)

    private fun initialDifficulty(rating: Rating) = w[4] - exp(w[5] * (rating.value - 1)) + 1

    private fun nextDifficulty(difficulty: Double, rating: Rating): Double {
        val delta = -(w[6] * (rating.value - 3))
        val damped = difficulty + (10.0 - difficulty) * delta / 9.0
        return (w[7] * initialDifficulty(Rating.EASY) + (1 - w[7]) * damped).coerceIn(1.0, 10.0)
    }

    private fun recallStability(m: Memory, r: Double, rating: Rating): Double {
        val hardPenalty = if (rating == Rating.HARD) w[15] else 1.0
        val easyBonus = if (rating == Rating.EASY) w[16] else 1.0
        return m.stability * (1 + exp(w[8]) * (11 - m.difficulty) * m.stability.pow(-w[9]) *
            (exp((1 - r) * w[10]) - 1) * hardPenalty * easyBonus)
    }

    private fun forgetStability(m: Memory, r: Double): Double = min(
        w[11] * m.difficulty.pow(-w[12]) * ((m.stability + 1).pow(w[13]) - 1) * exp((1 - r) * w[14]),
        m.stability / exp(w[17] * w[18]),
    )

    companion object {
        private const val MIN_STABILITY = 0.001

        val DEFAULT_PARAMETERS = doubleArrayOf(
            0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796,
            1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
        )
    }
}
