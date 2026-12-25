package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.CorrectionKind
import io.github.ares_wjd.nihongo.words.Edition

/** 학습 기록 저장소. 앱에서는 Room, 가상 사용 테스트에서는 메모리 구현을 쓴다. 메인 스레드에서 부르지 않는다. */
interface StudyStore {
    fun <T> transaction(block: () -> T): T

    /**
     * 앱에 든 단어 파일의 판을 알린다. 앱을 열 때 다른 일보다 먼저 부른다.
     * 단어 파일이 정식판인데 기록이 시험판일 때만 기록을 비운다(고유 번호가 새로 매겨지므로). 정식판 기록은 지우지 않는다.
     * 비웠으면 true.
     */
    fun prepareFor(edition: Edition): Boolean

    fun state(wordId: Int): WordState?
    fun saveState(state: WordState)
    fun removeState(wordId: Int)
    fun allStates(): List<WordState>
    fun startedWordIds(): Set<Int>

    /** 정정되어 다시 배울 단어. */
    fun relearn(wordId: Int): RelearnWord?
    fun relearnWords(): List<RelearnWord>
    fun saveRelearn(word: RelearnWord)
    fun removeRelearn(wordId: Int)

    /** [day]까지 예정된 단어. 오래 밀린 것부터. */
    fun dueUntil(day: Long): List<WordState>

    /** 날짜별 예정된 복습 수. 0인 날은 없을 수 있다. */
    fun dueCounts(days: LongRange): Map<Long, Int>

    fun addAnswer(answer: AnswerLog)
    fun hasAnswer(wordId: Int, day: Long, source: AnswerSource): Boolean

    fun day(day: Long): DayRecord?

    /** 같은 날이 있으면 바꾼다. */
    fun saveDay(record: DayRecord)

    /** [day]보다 앞서 공부한 날. 가까운 날부터 [count]개까지. */
    fun daysBefore(day: Long, count: Int): List<DayRecord>

    /** 고르지 않은 날은 NORMAL. */
    fun listeningMode(day: Long): ListeningMode
    fun saveListeningMode(day: Long, mode: ListeningMode)

    /** 남겨 둔 듣기 전부. 남겨 둔 순서대로. */
    fun postponed(): List<PostponedListening>
    fun addPostponed(item: PostponedListening)
    fun removePostponed(ids: List<Long>)

    fun addUnlisted(answer: UnlistedAnswer)

    /** 최근 것부터. */
    fun unlistedAnswers(): List<UnlistedAnswer>
    fun removeUnlisted(id: Long)

    fun memo(wordId: Int): String
    fun saveMemo(wordId: Int, text: String)

    /** 기록한 순서대로. */
    fun answers(days: LongRange, source: AnswerSource): List<AnswerLog>
}

/** 앱에 든 단어 목록. */
interface WordCatalog {
    /** 새 단어로 낼 수 있는 단어를 순서 번호대로. 새 단어를 고를 때마다 여기서 아직 안 배운 첫 단어를 찾는다. */
    val orderedIds: List<Int>

    /** 앱에 있고 숨기지 않은 단어인지. 아니면 복습에도 내지 않는다(기록은 남는다). */
    operator fun contains(wordId: Int): Boolean
    fun kanaLength(wordId: Int): Int

    /** 정정이 있는 단어. */
    val correctedIds: Set<Int>

    /** 가장 큰 정정 번호. 없으면 0 */
    fun correction(wordId: Int): Int

    /** [after]번 뒤의 정정에서 고친 것. */
    fun correctedKinds(wordId: Int, after: Int): Set<CorrectionKind>
}
