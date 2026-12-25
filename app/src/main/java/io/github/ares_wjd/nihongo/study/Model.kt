package io.github.ares_wjd.nihongo.study

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.ares_wjd.nihongo.words.Edition

/** 문제 유형. 쉬운 것부터 적은 순서이며, 틀렸을 때 이 순서로 한 단계 쉬운 유형을 고른다. */
enum class QuestionType { MEANING_CHOICE, WORD_CHOICE, LISTENING_CHOICE, MEANING_TYPING, KANA_BUILD, KANA_WRITE }

/** 시기. 단어 상태에는 "다음에 풀 때의 시기"를 저장한다. */
enum class Stage {
    FIRST_DAY, REVIEW_1, REVIEW_2, REVIEW_3, REVIEW_4, REVIEW_5_PLUS;

    fun next(): Stage = entries[minOf(ordinal + 1, entries.lastIndex)]
}

/** 답이 나온 곳. 간격 계산과 시간 평균에는 STUDY만 쓴다. */
enum class AnswerSource { STUDY, KNOWN_CHECK, PRACTICE }

/** 단어별 학습 상태. 단어 파일의 고유 번호에만 연결한다. 한 번이라도 답한 단어만 있다. 날짜는 모두 학습일(04:00 기준)의 epoch day. */
@Entity(tableName = "word_state", indices = [Index("dueDay")])
data class WordState(
    @PrimaryKey val wordId: Int,
    val stability: Double,
    val difficulty: Double,
    val dueDay: Long,
    val stage: Stage,
    /** 복습에서 틀린 횟수(하루에 최대 1번). */
    val lapses: Int,
    val lastReviewDay: Long,
    val startedDay: Long,
    /** 배우기 시작할 때 단어 파일의 정정 번호 */
    val correction: Int = 0,
)

/** 뜻이나 읽기가 정정되어 다시 배울 단어. 카드에 한 번 알리고, 답하기 시작하면 지운다. */
@Entity(tableName = "relearn_word")
data class RelearnWord(
    @PrimaryKey val wordId: Int,
    /** 여기까지 처리한 정정 번호 */
    val correction: Int,
    val meaning: Boolean,
    val reading: Boolean,
    /** 이 학습일부터 새 단어로 낸다. */
    val fromDay: Long,
)

/** 공부한 날. 그날 첫 답을 할 때 시작 상태를 쓰고, 오늘 몫을 끝내면 [finished]만 고친다. 공부하지 않은 날은 없다. */
@Entity(tableName = "study_day")
data class DayRecord(
    @PrimaryKey val day: Long,
    /** 하루 시작 때 예정돼 있던 복습 수(밀린 것 포함). */
    val scheduledReviews: Int,
    /** 그날의 하루 몫(목표 분 × 6). 목표를 바꿔도 지난날의 판단이 바뀌지 않게 함께 남긴다. */
    val reviewLimit: Int,
    /** 오늘 몫을 한 번이라도 끝냈는지. null은 이 값을 적기 전(0.4.2까지)에 공부한 날이라 알 수 없다. */
    val finished: Boolean? = false,
) {
    val isBusy: Boolean get() = scheduledReviews > reviewLimit
}

/** 이번 주 표시에 쓰는 하루의 결과. [RESTED]는 쉬었지만 유지권으로 연속이 이어진 날. */
enum class DayMark { NONE, RESTED, STARTED, FINISHED }

/** 이 기록이 시험판 번호에 연결된 것인지 정식판 번호에 연결된 것인지. 한 줄만 있다. */
@Entity(tableName = "record_info")
data class RecordInfo(val edition: Edition, @PrimaryKey val id: Int = 1)

/** 모든 답의 기록. 추가만 하고 고치거나 지우지 않는다(시험판에서 정식판으로 바뀔 때 한 번만 비운다). */
@Entity(tableName = "answer_log", indices = [Index("studyDay", "source"), Index("wordId", "studyDay")])
data class AnswerLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val answeredAtMillis: Long,
    val studyDay: Long,
    val wordId: Int,
    val type: QuestionType,
    val stage: Stage,
    val rating: Rating,
    val durationMillis: Long,
    /** 이 답 바로 앞에 단어 카드를 본 시간. 새 단어 하나에 드는 시간을 재는 데 쓴다. */
    val cardMillis: Long,
    val source: AnswerSource,
    /** 그날 그 단어의 첫 답인지(source별로 따로 셈). */
    val firstOfDay: Boolean,
) {
    val correct: Boolean get() = rating.isCorrect
}

/** 오답 노트 단어에 적은 메모. */
@Entity(tableName = "word_memo")
data class WordMemo(@PrimaryKey val wordId: Int, val text: String)

/** 그날 듣고 고르기를 어떻게 할지. 다음 날에는 처음([NORMAL])으로 돌아간다. */
enum class ListeningMode {
    NORMAL,

    /** "나중에 할게요": 듣기만 남겨 둔다. */
    LATER,

    /** "오늘은 건너뛸게요": 다른 문제로 바꿔 낸다. */
    SKIP,
}

@Entity(tableName = "listening_day")
data class ListeningDay(@PrimaryKey val day: Long, val mode: ListeningMode)

/** 나중에 하려고 남겨 둔 듣기 문제 하나. 답하면 지운다. */
@Entity(tableName = "postponed_listening")
data class PostponedListening(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val wordId: Int,
    val stage: Stage,
    /** 첫날 단계(0부터). 복습에서는 0 */
    val step: Int,
    /** 틀려서 다시 나온 문제인지 */
    val retry: Boolean,
    /** 남겨 둘 때까지 그날 그 단어에 답한 수. 다시 낼 차례인지 가리는 데 쓴다. */
    val answersBefore: Int,
) {
    /** 그날 답이 하나도 없는 복습. 날이 지나면 다음에 공부하는 날 먼저 낸다. */
    val isUnansweredReview: Boolean get() = stage != Stage.FIRST_DAY && !retry
}

/** 뜻 쓰기에서 목록에 없던 답. 단어장에서 모아 보고, 비슷한말을 더할 때 참고한다. */
@Entity(tableName = "unlisted_answer")
data class UnlistedAnswer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val wordId: Int,
    val text: String,
    val answeredAtMillis: Long,
)
