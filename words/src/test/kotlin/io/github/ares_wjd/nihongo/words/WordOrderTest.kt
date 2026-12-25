package io.github.ares_wjd.nihongo.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

fun word(id: Int, topic: String = "동사", importance: Int = 3, hidden: Boolean = false) = Word(
    id = id, order = null, word = "語$id", kana = "ご", meanings = listOf("뜻$id"), pos = PartOfSpeech.NOUN, topic = topic,
    importance = importance, hidden = hidden, example = Example(
        "語${id}です。", "뜻입니다.", 0, 1 + "$id".length, ExampleSource.Own,
        listOf(listOf(ExamplePart(0, 1 + "$id".length, "ご", "뜻"), ExamplePart(1 + "$id".length, 2, ko = "~이에요"))),
    ),
)

class WordOrderTest {
    /** 주제가 순서를 막지 않도록 돌아가며 준다. */
    private fun mixed(count: Int) = (1..count).map { word(it, TOPICS[it % TOPICS.size]) }

    @Test
    fun `중요도 큰 순, 같으면 고유 번호 작은 순`() {
        val words = listOf(word(1, "음식", 2), word(2, "시간", 5), word(3, "생활", 5), word(4, "부사", 6))
        assertEquals(listOf(4, 2, 3, 1), WordOrder(emptyList()).arrange(words))
    }

    @Test
    fun `바로 앞 9개에 같은 주제는 2개까지`() {
        val words = (1..6).map { word(it, "동사", 5) } + (7..40).map { word(it, TOPICS[2 + it % 8], 3) }
        val order = WordOrder(emptyList()).arrange(words)
        val topics = order.map { id -> words[id - 1].topic }
        topics.windowed(10).take(20).forEach { assertTrue("$it", it.count { t -> t == it.last() } <= 2) }
        assertEquals(listOf(1, 2), order.take(2))
    }

    @Test
    fun `묶음은 정한 칸 수만큼, 여러 묶음이면 큰 칸 수만큼 떨어진다`() {
        val groups = listOf(ConfusableGroup(10, listOf(1, 2)), ConfusableGroup(20, listOf(1, 2, 3)))
        val order = WordOrder(groups).arrange(mixed(100))
        assertEquals(0, order.indexOf(1))
        assertEquals(20, order.indexOf(2))
        assertEquals(40, order.indexOf(3))
    }

    @Test
    fun `맞는 단어가 없으면 거리를 절반으로, 그래도 없으면 남은 첫 단어`() {
        // 묶음 거리 4, 절반 2: 1 다음에 3은 바로 놓이고 2는 절반 거리에서 놓인다.
        val half = WordOrder(listOf(ConfusableGroup(4, listOf(1, 2)))).arrange(listOf(word(1, "동사"), word(2, "음식"), word(3, "시간")))
        assertEquals(listOf(1, 3, 2), half)
        val none = WordOrder(listOf(ConfusableGroup(40, listOf(1, 2)))).arrange(listOf(word(1, "동사"), word(2, "음식")))
        assertEquals(listOf(1, 2), none)
    }

    @Test
    fun `숨긴 단어는 순서에서 빠지고 번호가 빈칸 없이 이어진다`() {
        val words = WordOrder(emptyList()).renumber(mixed(20).map { if (it.id == 5) it.copy(hidden = true) else it })
        assertEquals(null, words[4].order)
        assertEquals((1..19).toList(), words.mapNotNull { it.order }.sorted())
    }

    @Test
    fun `단어가 18000개여도 금방 끝나고 다시 해도 같다`() {
        val words = (1..18_000).map { word(it, TOPICS[it * 7 % TOPICS.size], it % 7) }
        val groups = (1..17_000 step 10).map { ConfusableGroup(40, listOf(it, it + 7, it + 70)) }
        val started = System.nanoTime()
        val first = WordOrder(groups).arrange(words)
        val seconds = (System.nanoTime() - started) / 1e9
        println("18,000개 순서 매기기 %.1f초".format(seconds))
        assertEquals(18_000, first.toSet().size)
        assertEquals(first, WordOrder(groups).arrange(words.shuffled(java.util.Random(1))))
        assertTrue("$seconds", seconds < 30)
    }
}
