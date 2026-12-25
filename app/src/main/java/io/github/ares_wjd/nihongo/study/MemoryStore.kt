package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.Edition
import java.util.TreeMap
import java.util.TreeSet

/** 메모리에만 있는 기록. 앞으로를 미리 해 보는 데([Forecast])와 가상 사용 테스트에 쓴다. */
class MemoryStore : StudyStore {
    val states = HashMap<Int, WordState>()
    private val modes = HashMap<Long, ListeningMode>()
    private val held = ArrayList<PostponedListening>()
    private var lastHeld = 0L
    private val memos = HashMap<Int, String>()
    private val unlisted = ArrayList<UnlistedAnswer>()
    private val dayRecords = TreeMap<Long, DayRecord>()
    private val byDue = TreeMap<Long, TreeSet<Int>>()
    val log = ArrayList<AnswerLog>()
    private val logByDay = HashMap<Long, MutableList<AnswerLog>>()

    override fun <T> transaction(block: () -> T): T = block()
    override fun prepareFor(edition: Edition): Boolean = error("판 처리는 Room 저장소에서 시험한다")
    override fun state(wordId: Int) = states[wordId]
    override fun saveState(state: WordState) {
        states.put(state.wordId, state)?.let { old -> byDue.getValue(old.dueDay).remove(old.wordId) }
        byDue.getOrPut(state.dueDay) { TreeSet() } += state.wordId
    }
    override fun removeState(wordId: Int) { states.remove(wordId)?.let { byDue.getValue(it.dueDay).remove(wordId) } }
    private val relearn = HashMap<Int, RelearnWord>()
    override fun relearn(wordId: Int) = relearn[wordId]
    override fun relearnWords() = relearn.values.toList()
    override fun saveRelearn(word: RelearnWord) { relearn[word.wordId] = word }
    override fun removeRelearn(wordId: Int) { relearn.remove(wordId) }
    override fun allStates() = states.values.sortedBy { it.wordId }
    override fun startedWordIds(): Set<Int> = states.keys
    override fun dueUntil(day: Long) = byDue.headMap(day, true).values.flatten().map(states::getValue)
    override fun dueCounts(days: LongRange) = byDue.subMap(days.first, true, days.last, true).mapValues { it.value.size }
    override fun addAnswer(answer: AnswerLog) {
        val saved = answer.copy(id = log.size + 1L)
        log += saved
        logByDay.getOrPut(saved.studyDay) { mutableListOf() } += saved
    }
    override fun hasAnswer(wordId: Int, day: Long, source: AnswerSource) =
        logByDay[day].orEmpty().any { it.wordId == wordId && it.source == source }
    override fun day(day: Long) = dayRecords[day]
    override fun saveDay(record: DayRecord) { dayRecords[record.day] = record }
    override fun daysBefore(day: Long, count: Int) = dayRecords.headMap(day, false).descendingMap().values.take(count)
    override fun listeningMode(day: Long) = modes[day] ?: ListeningMode.NORMAL
    override fun saveListeningMode(day: Long, mode: ListeningMode) { modes[day] = mode }
    override fun postponed(): List<PostponedListening> = held.toList()
    override fun addPostponed(item: PostponedListening) { held += item.copy(id = ++lastHeld) }
    override fun removePostponed(ids: List<Long>) { held.removeAll { it.id in ids } }
    override fun addUnlisted(answer: UnlistedAnswer) { unlisted += answer.copy(id = unlisted.size + 1L) }
    override fun unlistedAnswers() = unlisted.reversed()
    override fun removeUnlisted(id: Long) { unlisted.removeAll { it.id == id } }
    override fun memo(wordId: Int) = memos[wordId].orEmpty()
    override fun saveMemo(wordId: Int, text: String) { memos[wordId] = text }
    override fun answers(days: LongRange, source: AnswerSource) =
        days.flatMap { logByDay[it].orEmpty() }.filter { it.source == source }

    companion object {
        /** [store]에서 앞으로의 하루 규칙에 필요한 것만 옮긴다. [store]는 읽기만 한다. */
        fun copyOf(store: StudyStore, answerDays: LongRange, dayRecords: Int) = MemoryStore().apply {
            store.transaction {
                store.allStates().forEach(::saveState)
                store.answers(answerDays, AnswerSource.STUDY).forEach(::addAnswer)
                store.daysBefore(answerDays.last + 1, dayRecords).forEach(::saveDay)
                store.relearnWords().forEach(::saveRelearn)
                store.postponed().forEach(::addPostponed)
                saveListeningMode(answerDays.last, store.listeningMode(answerDays.last))
            }
        }
    }
}
