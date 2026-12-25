package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.words.WordFiles
import io.github.ares_wjd.nihongo.words.WordPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 저장소의 단어 모두로 앱 시작, 단어 목록, 검색이 빠른지. 첫 300개만 있을 때와 나란히 출력한다. */
class RealWordsTest {
    /** 여러 번 재어 가운데 값(밀리초). */
    private fun median(block: () -> Unit): Double = List(15) { val start = System.nanoTime(); block(); (System.nanoTime() - start) / 1e6 }.sorted()[7]

    private fun measure(count: Int): Map<String, Double> {
        val file = WordServer.FILE.copy(words = WordServer.FILE.words.take(count))
        val groups = WordServer.GROUPS.map { it.copy(ids = it.ids.filter { id -> id <= count }) }.filter { it.ids.size > 1 }
        val files = WordPack.build(file, groups, WordServer.ART)
        fun open() = WordBook(WordPack(WordFiles.of(files)))
        val book = open()
        val queries = listOf("たべる", "人", "먹다", "가", "없는말없는말")
        for (query in queries) {
            val key = WordPack.searchKey(query)
            val expected = file.words.filter { w -> (listOf(w.word, w.kana) + w.meanings).any { key in WordPack.searchKey(it) } }.map { it.id }
            assertEquals(query, expected, book.pack.search(query))
        }
        return mapOf(
            "앱 시작" to median { open() },
            "미리 읽기" to median { open().pack.warmUp() },
            "단어 목록(모두 넘기기)" to median { open().run { orderedIds.forEach { this[it]!! } } },
            "검색" to median { for (query in queries) book.pack.search(query) } / queries.size,
        )
    }

    @Test
    fun `단어가 늘어도 앱 시작과 목록, 검색이 느려지지 않는다`() {
        val all = WordServer.FILE.words.size
        measure(all) // 처음 한 번은 준비 운동
        val few = measure(300)
        val many = measure(all)
        for ((name, millis) in many) println("[$all] %s: %.2fms (300개 %.2fms)".format(name, millis, few.getValue(name)))
        val limits = mapOf("앱 시작" to 100, "미리 읽기" to 200, "단어 목록(모두 넘기기)" to 1_000, "검색" to 30)
        for ((name, limit) in limits) assertTrue("$name ${many[name]}ms", many.getValue(name) < limit)
    }
}
