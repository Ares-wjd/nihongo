package io.github.ares_wjd.nihongo.study

import java.time.Instant

/** 가상 단어. 읽기 길이는 1~8글자를 돌아가며 쓴다. */
class FakeCatalog(size: Int) : WordCatalog {
    override val orderedIds = List(size) { "w%04d".format(it) }
    private val ids = orderedIds.toSet()
    override fun contains(wordId: String) = wordId in ids
    override fun kanaLength(wordId: String) = wordId.drop(1).toInt() % 8 + 1
}

class MemoryStore : StudyStore {
    val states = HashMap<String, WordState>()
    val log = ArrayList<AnswerLog>()
    private val logByDay = HashMap<Long, MutableList<AnswerLog>>()

    override fun <T> transaction(block: () -> T): T = block()
    override fun state(wordId: String) = states[wordId]
    override fun saveState(state: WordState) { states[state.wordId] = state }
    override fun allStates() = states.values.sortedBy { it.wordId }
    override fun startedWordIds(): Set<String> = states.keys
    override fun startedCount(day: Long) = states.values.count { it.startedDay == day }
    override fun dueUntil(day: Long) = states.values.filter { it.dueDay <= day }.sortedWith(compareBy({ it.dueDay }, { it.wordId }))
    override fun dueCounts(days: LongRange) = states.values.filter { it.dueDay in days }.groupingBy { it.dueDay }.eachCount()
    override fun addAnswer(answer: AnswerLog) {
        val saved = answer.copy(id = log.size + 1L)
        log += saved
        logByDay.getOrPut(saved.studyDay) { mutableListOf() } += saved
    }
    override fun hasAnswer(wordId: String, day: Long, source: AnswerSource) =
        logByDay[day].orEmpty().any { it.wordId == wordId && it.source == source }
    override fun answers(days: LongRange, source: AnswerSource) =
        days.flatMap { logByDay[it].orEmpty() }.filter { it.source == source }
}

const val DAY0 = 20_000L

fun noonOf(day: Long): Instant = Instant.ofEpochSecond(day * 86_400 + 43_200)

fun wordState(id: String, due: Long, stage: Stage = Stage.REVIEW_3, stability: Double = 10.0, last: Long = due - 10) =
    WordState(id, stability, 5.0, due, stage, 0, last, last)

/** 끝까지 풀고 나온 순서를 돌려준다. */
fun StudySession.finish(correct: (Question) -> Boolean = { true }): List<StudyItem> = buildList {
    while (true) {
        val item = next() ?: break
        add(item)
        when (item) {
            is Card -> cardSeen(15_000)
            is Question -> answer(correct(item), 10_000, noonOf(day))
        }
        check(size < 100_000) { "끝나지 않음" }
    }
}
