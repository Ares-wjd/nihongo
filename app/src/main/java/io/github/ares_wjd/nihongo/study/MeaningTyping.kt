package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.MeaningJudge
import io.github.ares_wjd.nihongo.words.Verdict

/** 첫 번째가 정답이 아닐 때의 안내. 정답은 보여 주지 않는다. */
enum class TypingHint(val message: String) {
    TONE("말투를 다시 봐 주세요"),
    TYPO("오타가 있는지 봐 주세요"),
    AGAIN("한 번 더 써 보세요"),
}

sealed interface TypingStep {
    /** 쓴 글자가 없어 제출되지 않음 */
    data object Blank : TypingStep
    data class TryAgain(val hint: TypingHint) : TypingStep
    data class Correct(val rating: Rating) : TypingStep

    /** 정답과 함께 [explanation]을 한 줄 더 보여 준다. */
    data class Wrong(val explanation: String?) : TypingStep
}

/** 뜻 쓰기 한 문제. 기회는 두 번이다. [onUnlisted]는 목록에 없던 말을 썼을 때마다 부른다. */
class MeaningTyping(
    private val judge: MeaningJudge,
    private val wordId: Int,
    private val learned: (Int) -> Boolean,
    private val onUnlisted: (String) -> Unit,
) {
    private var firstHint: TypingHint? = null
    private var finished = false

    fun submit(text: String): TypingStep {
        check(!finished) { "이미 끝난 문제" }
        val verdict = judge.judge(wordId, text) ?: return TypingStep.Blank
        if (verdict == Verdict.Unlisted) onUnlisted(text.trim())

        val hint = firstHint
        if (verdict == Verdict.Correct) {
            return finish(TypingStep.Correct(if (hint == TypingHint.AGAIN) Rating.HARD else Rating.GOOD))
        }
        if (hint != null) return finish(TypingStep.Wrong(judge.explain(wordId, text, learned)))

        val next = when (verdict) {
            is Verdict.Tone -> TypingHint.TONE
            Verdict.Typo -> TypingHint.TYPO
            else -> TypingHint.AGAIN
        }
        firstHint = next
        return TypingStep.TryAgain(next)
    }

    /** "모르겠어요". 바로 오답이다. */
    fun dontKnow(): TypingStep {
        check(!finished) { "이미 끝난 문제" }
        return finish(TypingStep.Wrong(null))
    }

    private fun finish(step: TypingStep) = step.also { finished = true }
}
