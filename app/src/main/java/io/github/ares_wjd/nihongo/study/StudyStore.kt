package io.github.ares_wjd.nihongo.study

/** 학습 기록 저장소. 앱에서는 Room, 가상 사용 테스트에서는 메모리 구현을 쓴다. 메인 스레드에서 부르지 않는다. */
interface StudyStore {
    fun <T> transaction(block: () -> T): T

    fun state(wordId: String): WordState?
    fun saveState(state: WordState)
    fun allStates(): List<WordState>
    fun startedWordIds(): Set<String>
    fun startedCount(day: Long): Int

    /** [day]까지 예정된 단어. 오래 밀린 것부터. */
    fun dueUntil(day: Long): List<WordState>

    /** 날짜별 예정된 복습 수. 0인 날은 없을 수 있다. */
    fun dueCounts(days: LongRange): Map<Long, Int>

    fun addAnswer(answer: AnswerLog)
    fun hasAnswer(wordId: String, day: Long, source: AnswerSource): Boolean

    /** 기록한 순서대로. */
    fun answers(days: LongRange, source: AnswerSource): List<AnswerLog>
}

/** 앱에 든 단어 목록. */
interface WordCatalog {
    /** 새 단어로 낼 순서. */
    val orderedIds: List<String>
    operator fun contains(wordId: String): Boolean
    fun kanaLength(wordId: String): Int
}
