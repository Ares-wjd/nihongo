package io.github.ares_wjd.nihongo.study

import kotlin.random.Random

/** 지금 기기에서 낼 수 있는 유형. */
data class Capabilities(val listening: Boolean = true, val kanaWriting: Boolean = false)

/** 시기와 비율에 따라 문제 유형을 고른다. */
class QuestionPicker(
    private val config: StudyConfig,
    /** 공부 중에 듣기를 건너뛰면 바뀐다. */
    var capabilities: Capabilities,
    private val random: Random,
) {
    fun forFirstDay(step: Int): QuestionType = when (step) {
        0 -> QuestionType.MEANING_CHOICE
        1 -> if (random.nextDouble() < config.firstDaySecondStepListening) listeningOrMeaning(Stage.FIRST_DAY) else QuestionType.WORD_CHOICE
        else -> if (random.nextDouble() < config.firstDayThirdStepBuild) QuestionType.KANA_BUILD else listeningOrMeaning(Stage.FIRST_DAY)
    }

    fun forReview(stage: Stage, kanaLength: Int, avoidListening: Boolean = false): QuestionType {
        val ratios = config.reviewRatios.getValue(stage)
        var roll = random.nextInt(ratios.values.sum())
        val picked = ratios.entries.first { (_, share) -> roll -= share; roll < 0 }.key
        return when (picked) {
            QuestionType.LISTENING_CHOICE -> if (avoidListening) insteadOfListening(stage) else listeningOrMeaning(stage)
            QuestionType.KANA_WRITE -> if (canWrite(kanaLength)) picked else QuestionType.KANA_BUILD
            else -> picked
        }
    }

    /** 한 단계 쉬운 유형. 가장 쉬운 유형이면 그대로. */
    fun easierThan(type: QuestionType, avoidListening: Boolean = false): QuestionType =
        QuestionType.entries.take(type.ordinal).lastOrNull { it != QuestionType.LISTENING_CHOICE || (capabilities.listening && !avoidListening) } ?: type

    /** 소리를 들을 수 없을 때 대신 낼 유형. */
    fun insteadOfListening(stage: Stage): QuestionType =
        if (stage == Stage.FIRST_DAY) QuestionType.MEANING_CHOICE else QuestionType.MEANING_TYPING

    private fun listeningOrMeaning(stage: Stage) =
        if (capabilities.listening) QuestionType.LISTENING_CHOICE else insteadOfListening(stage)

    private fun canWrite(kanaLength: Int) = capabilities.kanaWriting && kanaLength <= config.kanaWriteMaxLength
}
