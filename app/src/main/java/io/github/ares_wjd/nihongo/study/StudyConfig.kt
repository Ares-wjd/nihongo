package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.study.QuestionType.KANA_BUILD
import io.github.ares_wjd.nihongo.study.QuestionType.KANA_WRITE
import io.github.ares_wjd.nihongo.study.QuestionType.LISTENING_CHOICE
import io.github.ares_wjd.nihongo.study.QuestionType.MEANING_CHOICE
import io.github.ares_wjd.nihongo.study.QuestionType.MEANING_TYPING
import io.github.ares_wjd.nihongo.study.QuestionType.WORD_CHOICE

/**
 * 학습 규칙의 숫자를 모두 모아 둔 곳. 전부 시작값이며 여기서만 바꾼다.
 * 규칙 설명은 docs/plan.md "학습 기능".
 */
data class StudyConfig(
    // 하루
    val dayStartHour: Int = 4,
    val defaultGoalMinutes: Int = 10,
    val goalMinuteOptions: List<Int> = listOf(10, 15, 20),

    // 연속 학습: 매월 1일에 채워지는 유지권 수. 쉰 날에 하나씩 쓰인다.
    val restsPerMonth: Int = 2,

    // 하루 몫 복습. "이어서 복습"도 한 번에 같은 수씩 낸다.
    val dailyReviewsPerGoalMinute: Int = 6,

    // 새 단어 수
    val initialReviewSeconds: Double = 10.0,
    val initialNewWordSeconds: Double = 45.0,
    val minNewWords: Int = 3,
    /** 예정된 복습이 하루 몫을 넘는 날이 [busyDays]일 이어지면 그날부터 최소 새 단어 수를 이만큼으로 줄인다. */
    val minNewWordsWhenBusy: Int = 1,
    val busyDays: Int = 7,
    val maxNewWordsPerGoalMinute: Int = 1,

    // 실제 평균 시간: 최근 N일 기록을 쓰고, 표본이 모자라면 시작값을 쓴다.
    val timingWindowDays: Int = 30,
    val minReviewSamples: Int = 30,
    val minNewWordSamples: Int = 10,
    /** 화면을 켜 둔 채 자리를 비운 답이 평균을 망치지 않도록 한 답을 이 시간까지만 센다. */
    val maxCountedMillisPerAnswer: Long = 60_000,

    // 더 하기
    val extraBatchSize: Int = 5,
    val extraMaxPerGoalMinute: Int = 2,
    val extraLookaheadDays: Int = 7,
    val extraLockReviewsPerGoalMinute: Int = 6,

    // 간격
    val desiredRetention: Double = 0.9,
    val maxIntervalDays: Int = 365,
    /** "이미 알아요"를 통과한 단어의 첫 확인: 이 범위에서 복습이 가장 적은 날, 같으면 [knownPreferredDays]에 가까운 날. */
    val knownMinDays: Int = 5,
    val knownMaxDays: Int = 15,
    val knownPreferredDays: Int = 10,
    /** 이 간격부터 복습이 적은 날로 옮긴다. */
    val minSpreadIntervalDays: Int = 3,

    // 첫날: 단계 사이에 끼울 다른 문제 수와 유형 확률
    val firstDayGaps: List<Int> = listOf(3, 8, 15),
    val firstDaySecondStepListening: Double = 0.5,
    val firstDayThirdStepBuild: Double = 0.6,

    // 오답
    val retryGap: Int = 5,
    val maxWrongPerDay: Int = 3,
    val wrongNoteLapses: Int = 4,

    // 보기: 틀린 보기 수와, 이 시기부터 그중 비슷한 단어의 수
    val wrongOptions: Int = 3,
    val similarOptions: Int = 2,
    val similarOptionsFrom: Stage = Stage.REVIEW_2,

    // 가나 조립 타일: 글자 수의 배수
    val tiles: Double = 1.5,
    val moreTiles: Double = 2.0,
    val moreTilesFrom: Stage = Stage.REVIEW_3,

    // 짝 맞추기 한 판의 쌍 수
    val matchPairs: Int = 5,

    // 가나 쓰기는 이 글자 수까지만
    val kanaWriteMaxLength: Int = 5,

    // 비율 자동 조정: 정한 날마다, 답이 이만큼 모인 유형의 첫 시도 정답률이 이 사이를 벗어나면 몫(%p)을 옆 유형으로 옮긴다.
    val ratioAdjustDays: Int = 7,
    val ratioMinAnswers: Int = 30,
    val ratioWindowDays: Int = 30,
    val ratioLowRate: Double = 0.75,
    val ratioHighRate: Double = 0.95,
    val ratioStep: Int = 10,
    /** 듣고 고르기는 이만큼 남긴다. */
    val ratioListeningFloor: Int = 10,

    /** 복습 시기별 문제 비율(%). 첫날은 순서가 정해져 있어 여기에 없다. 자동 조정은 여기서 시작한다. */
    val reviewRatios: Map<Stage, Map<QuestionType, Int>> = run {
        val thirdToFourth = mapOf(LISTENING_CHOICE to 20, MEANING_TYPING to 30, KANA_BUILD to 35, KANA_WRITE to 15)
        mapOf(
            Stage.REVIEW_1 to mapOf(MEANING_CHOICE to 10, LISTENING_CHOICE to 20, MEANING_TYPING to 60, KANA_BUILD to 10),
            Stage.REVIEW_2 to mapOf(WORD_CHOICE to 10, LISTENING_CHOICE to 20, MEANING_TYPING to 20, KANA_BUILD to 50),
            Stage.REVIEW_3 to thirdToFourth,
            Stage.REVIEW_4 to thirdToFourth,
            Stage.REVIEW_5_PLUS to mapOf(LISTENING_CHOICE to 20, MEANING_TYPING to 25, KANA_BUILD to 30, KANA_WRITE to 25),
        )
    },
)
