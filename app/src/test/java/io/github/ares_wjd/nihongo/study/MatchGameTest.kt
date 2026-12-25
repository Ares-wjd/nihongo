package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MatchGameTest {
    private fun word(id: Int) = MatchPick(MatchSide.WORD, id)
    private fun meaning(id: Int) = MatchPick(MatchSide.MEANING, id)

    @Test
    fun `하나씩 눌러 잇고, 틀리면 표시한 뒤 다시 고른다`() {
        var board = MatchBoard(listOf(1, 2, 3), listOf(3, 1, 2))
        board = board.pick(word(1))
        assertEquals(word(1), board.picked)
        board = board.pick(word(2)) // 같은 쪽을 누르면 바꿔 고른다.
        assertEquals(word(2), board.picked)
        board = board.pick(meaning(1))
        assertEquals(word(2) to meaning(1), board.wrong)
        assertNull(board.picked)
        assertEquals(1, board.misses)
        assertNull(board.clearWrong().wrong)
        board = board.pick(meaning(1)) // 표시가 남아 있어도 바로 고를 수 있고, 뜻부터 골라도 된다.
        assertNull(board.wrong)
        board = board.pick(word(1))
        assertEquals(setOf(1), board.matched)
        assertEquals(board, board.pick(word(1))) // 이은 것은 다시 고를 수 없다.
        assertEquals(board, board.pick(meaning(1)))
        assertEquals(board, board.pick(word(9)))
        assertNull(board.pick(word(2)).pick(word(2)).picked) // 또 누르면 그만둔다.
        for (id in listOf(2, 3)) { assertFalse(board.done); board = board.pick(word(id)).pick(meaning(id)) }
        assertTrue(board.done)
        assertEquals(1, board.misses)
    }

    @Test
    fun `다 나올 때까지 새 단어부터 내고, 겹치는 뜻은 한 판에 없다`() {
        // 1과 2, 3과 4…가 서로 뜻이 겹친다.
        val overlaps = { a: Int, b: Int -> (a - 1) / 2 == (b - 1) / 2 }
        for (seed in 1..30) {
            val game = MatchGame((1..20).toList(), 5, Random(seed), overlaps)
            val boards = List(8) { game.next() }
            for (board in boards) {
                assertEquals(5, board.words.size)
                assertEquals(board.words.sorted(), board.meanings.sorted())
                assertEquals(5, board.words.map { (it - 1) / 2 }.toSet().size)
            }
            // 겹침 때문에 미뤄져도 여섯 판 안에는 모두 나온다.
            assertEquals("$seed", (1..20).toSet(), boards.take(6).flatMap { it.words }.toSet())
            assertTrue(boards.any { it.words != it.meanings })
        }
    }

    @Test
    fun `단어가 모자라면 그만큼만 낸다`() {
        val all = { _: Int, _: Int -> true }
        val none = { _: Int, _: Int -> false }
        assertEquals(3, MatchGame(listOf(1, 2, 3), 5, Random(1), none).next().words.size)
        assertEquals(1, MatchGame(listOf(1, 2, 3), 5, Random(1), all).next().words.size)
        val game = MatchGame(listOf(1, 2, 3), 5, Random(1), none)
        repeat(5) { assertEquals(setOf(1, 2, 3), game.next().words.toSet()) }
    }
}
