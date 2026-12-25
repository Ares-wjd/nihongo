package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.CorrectionKind
import java.time.Instant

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
