package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.CorrectionKind
import io.github.ares_wjd.nihongo.words.Edition
import java.time.Instant
import java.util.TreeMap
import java.util.TreeSet

/** 가상 단어. 읽기 길이는 1~8글자를 돌아가며 쓴다. */
class FakeCatalog(size: Int) : WordCatalog {
    override val orderedIds = (1..size).toList()
    override fun contains(wordId: Int) = wordId in 1..orderedIds.size
    override fun kanaLength(wordId: Int) = wordId % 8 + 1

    /** 단어별 정정. n번째가 정정 번호 n */
    val corrections = HashMap<Int, List<Set<CorrectionKind>>>()
    override val correctedIds get() = corrections.keys
    override fun correction(wordId: Int) = corrections[wordId]?.size ?: 0
    override fun correctedKinds(wordId: Int, after: Int) = corrections[wordId].orEmpty().drop(after).flatten().toSet()
}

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
    override fun prepareFor(edition: Edition) = error("판 처리는 Room 저장소에서 시험한다")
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
    override fun saveDay(record: DayRecord) { check(dayRecords.put(record.day, record) == null) }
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
}

const val DAY0 = 20_000L

fun noonOf(day: Long): Instant = Instant.ofEpochSecond(day * 86_400 + 43_200)

fun wordState(id: Int, due: Long, stage: Stage = Stage.REVIEW_3, stability: Double = 10.0, last: Long = due - 10) =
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
