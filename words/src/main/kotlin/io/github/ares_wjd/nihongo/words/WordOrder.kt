package io.github.ares_wjd.nihongo.words

/** 순서 번호를 매긴다. 같은 입력이면 항상 같은 결과가 나온다. */
class WordOrder(groups: List<ConfusableGroup>) {
    /** 단어 → 떨어져야 하는 단어와 칸 수. 여러 묶음에 있으면 큰 칸 수. */
    private val distances: Map<Int, Map<Int, Int>> = buildMap<Int, MutableMap<Int, Int>> {
        for (group in groups) for (a in group.ids) for (b in group.ids) {
            if (a != b) getOrPut(a) { mutableMapOf() }.merge(b, group.distance, ::maxOf)
        }
    }

    /** 숨기지 않은 단어의 고유 번호를 나올 순서대로 돌려준다. */
    fun arrange(words: List<Word>): List<Int> {
        val left = words.filter { !it.hidden }.sortedWith(compareBy({ -it.importance }, { it.id })).toMutableList()
        val placed = ArrayList<Word>(left.size)
        val placeOf = HashMap<Int, Int>()

        fun apart(word: Word, divisor: Int) = distances[word.id].orEmpty().all { (other, distance) ->
            val place = placeOf[other]
            place == null || placed.size - place >= distance / divisor
        }

        while (left.isNotEmpty()) {
            val recentTopics = placed.takeLast(TOPIC_WINDOW).groupingBy { it.topic }.eachCount()
            fun topicFits(word: Word) = (recentTopics[word.topic] ?: 0) < MAX_SAME_TOPIC

            var index = left.indexOfFirst { topicFits(it) && apart(it, 1) }
            if (index < 0) index = left.indexOfFirst { topicFits(it) && apart(it, 2) }
            if (index < 0) index = left.indexOfFirst { apart(it, 2) }
            if (index < 0) index = 0

            val word = left.removeAt(index)
            placeOf[word.id] = placed.size
            placed += word
        }
        return placed.map { it.id }
    }

    fun renumber(words: List<Word>): List<Word> {
        val order = arrange(words).withIndex().associate { (i, id) -> id to i + 1 }
        return words.map { it.copy(order = order[it.id]) }
    }

    private companion object {
        const val TOPIC_WINDOW = 9
        const val MAX_SAME_TOPIC = 2
    }
}
