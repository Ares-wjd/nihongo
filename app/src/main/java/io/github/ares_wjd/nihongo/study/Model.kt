package io.github.ares_wjd.nihongo.study

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 문제 유형. 쉬운 것부터 적은 순서이며, 틀렸을 때 이 순서로 한 단계 쉬운 유형을 고른다. */
enum class QuestionType { MEANING_CHOICE, WORD_CHOICE, LISTENING_CHOICE, MEANING_TYPING, KANA_BUILD, KANA_WRITE }

/** 시기. 단어 상태에는 "다음에 풀 때의 시기"를 저장한다. */
enum class Stage {
    FIRST_DAY, REVIEW_1, REVIEW_2, REVIEW_3, REVIEW_4, REVIEW_5_PLUS;

    fun next(): Stage = entries[minOf(ordinal + 1, entries.lastIndex)]
}

/** 답이 나온 곳. 간격 계산과 시간 평균에는 STUDY만 쓴다. */
enum class AnswerSource { STUDY, KNOWN_CHECK, PRACTICE }

/** 단어별 학습 상태. 한 번이라도 답한 단어만 있다. 날짜는 모두 학습일(04:00 기준)의 epoch day. */
@Entity(tableName = "word_state", indices = [Index("dueDay"), Index("startedDay")])
data class WordState(
    @PrimaryKey val wordId: String,
    val stability: Double,
    val difficulty: Double,
    val dueDay: Long,
    val stage: Stage,
    /** 복습에서 틀린 횟수(하루에 최대 1번). */
    val lapses: Int,
    val lastReviewDay: Long,
    val startedDay: Long,
)

/** 모든 답의 기록. 추가만 하고 고치거나 지우지 않는다. */
@Entity(tableName = "answer_log", indices = [Index("studyDay", "source"), Index("wordId", "studyDay")])
data class AnswerLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val answeredAtMillis: Long,
    val studyDay: Long,
    val wordId: String,
    val type: QuestionType,
    val stage: Stage,
    val correct: Boolean,
    val durationMillis: Long,
    /** 이 답 바로 앞에 단어 카드를 본 시간. 새 단어 하나에 드는 시간을 재는 데 쓴다. */
    val cardMillis: Long,
    val source: AnswerSource,
    /** 그날 그 단어의 첫 답인지(source별로 따로 셈). */
    val firstOfDay: Boolean,
)
