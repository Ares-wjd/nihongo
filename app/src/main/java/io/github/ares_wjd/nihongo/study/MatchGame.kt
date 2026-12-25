package io.github.ares_wjd.nihongo.study

import kotlin.random.Random

/** 짝 맞추기의 어느 쪽인지. */
enum class MatchSide { WORD, MEANING }

data class MatchPick(val side: MatchSide, val wordId: Int)

/** 한 판. 왼쪽은 일본어, 오른쪽은 뜻이고 순서는 따로 섞는다. */
data class MatchBoard(
    val words: List<Int>,
    val meanings: List<Int>,
    val picked: MatchPick? = null,
    val matched: Set<Int> = emptySet(),
    /** 방금 잘못 이은 둘. 잠깐 보여 주고 지운다. */
    val wrong: Pair<MatchPick, MatchPick>? = null,
    val misses: Int = 0,
) {
    val done: Boolean get() = matched.size == words.size

    /** 하나를 누른다. 같은 쪽을 다시 누르면 바꿔 고르고, 고른 것을 또 누르면 그만둔다. */
    fun pick(pick: MatchPick): MatchBoard {
        if (pick.wordId in matched || pick.wordId !in words) return this
        val first = picked
        return when {
            first == pick -> copy(picked = null, wrong = null)
            first == null || first.side == pick.side -> copy(picked = pick, wrong = null)
            first.wordId == pick.wordId -> copy(picked = null, wrong = null, matched = matched + pick.wordId)
            else -> copy(picked = null, wrong = first to pick, misses = misses + 1)
        }
    }

    fun clearWrong(): MatchBoard = copy(wrong = null)
}

/** 고른 단어를 한 판에 [size]쌍씩 낸다. 학습 기록에는 아무것도 남기지 않는다. */
class MatchGame(words: List<Int>, private val size: Int, private val random: Random, /** 뜻이 겹쳐 짝이 둘이 될 수 있는지 */ private val overlaps: (Int, Int) -> Boolean) {
    private val all = words
    private val left = ArrayDeque<Int>()

    /** 아직 안 나온 단어부터 낸다. 다 나왔으면 다시 섞는다. 겹치지 않는 단어가 모자라면 그만큼 적게 낸다. */
    fun next(): MatchBoard {
        val chosen = mutableListOf<Int>()
        fun take(from: List<Int>) {
            for (id in from) if (chosen.size < size && id !in chosen && chosen.none { overlaps(it, id) }) chosen += id
        }
        take(left)
        left.removeAll(chosen)
        if (chosen.size < size) {
            val again = all.shuffled(random)
            take(again.filter { it !in left })
            left.addAll(again.filter { it !in chosen && it !in left })
        }
        return MatchBoard(chosen.shuffled(random), chosen.shuffled(random))
    }
}
