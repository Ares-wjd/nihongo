package io.github.ares_wjd.nihongo.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 가나 쓰기를 내는 규칙. */
class WritingTest {
    private val config = StudyConfig()
    private val able = Capabilities(kanaWriting = true)

    private fun share(stage: Stage, length: Int, capabilities: Capabilities, type: QuestionType): Double {
        val picker = QuestionPicker(config, capabilities, Random(1))
        return (1..20_000).count { picker.forReview(stage, length) == type } / 200.0
    }

    @Test
    fun `시기별 비율은 표와 같고 못 쓰면 그 몫을 가나 조립으로 낸다`() {
        val table = mapOf(Stage.REVIEW_1 to (0 to 10), Stage.REVIEW_2 to (0 to 50), Stage.REVIEW_3 to (15 to 35), Stage.REVIEW_4 to (15 to 35), Stage.REVIEW_5_PLUS to (25 to 30))
        for ((stage, shares) in table) {
            val (write, build) = shares
            assertEquals("$stage", write.toDouble(), share(stage, 5, able, QuestionType.KANA_WRITE), 1.2)
            assertEquals("$stage", build.toDouble(), share(stage, 5, able, QuestionType.KANA_BUILD), 1.5)
            // 6글자 이상이거나 인식 자료가 없을 때
            for ((length, capabilities) in listOf(6 to able, 9 to able, 3 to Capabilities())) {
                assertEquals(0.0, share(stage, length, capabilities, QuestionType.KANA_WRITE), 0.0)
                assertEquals("$stage", (write + build).toDouble(), share(stage, length, capabilities, QuestionType.KANA_BUILD), 1.5)
            }
        }
    }

    /** 가나 쓰기가 나온 묶음. 복습 단어는 모두 5번째 복습. */
    private fun untilWriting(store: MemoryStore): Pair<StudyEngine, StudySession> {
        repeat(40) { store.saveState(wordState(101 + it, DAY0, Stage.REVIEW_5_PLUS)) }
        val engine = StudyEngine(store, FakeCatalog(300), 10)
        val session = engine.startSession(DAY0, Random(2), able)
        while (true) {
            when (val item = session.next()!!) {
                is Card -> session.cardSeen(1)
                is Question -> if (item.type == QuestionType.KANA_WRITE) return engine to session else session.answer(true, 1, noonOf(DAY0))
            }
        }
    }

    @Test
    fun `가나 조립으로 바꾸면 그 문제만 바뀌고 벌점이 없다`() {
        val store = MemoryStore()
        val (_, session) = untilWriting(store)
        val answers = store.log.size
        val word = session.next()!!.wordId
        session.buildInsteadOfWriting()
        assertEquals(Question(word, QuestionType.KANA_BUILD, Stage.REVIEW_5_PLUS), session.next())
        assertEquals(answers, store.log.size)
        assertThrows(IllegalStateException::class.java) { session.buildInsteadOfWriting() }
        session.answer(true, 1, noonOf(DAY0))
        assertTrue(store.log.last().correct)
        assertTrue(session.finish().any { it is Question && it.type == QuestionType.KANA_WRITE }) // 다른 단어는 계속 쓴다.
    }

    @Test
    fun `틀리면 가나 조립으로 다시 나온다`() {
        val (_, session) = untilWriting(MemoryStore())
        val word = session.next()!!.wordId
        session.answer(false, 1, noonOf(DAY0))
        assertEquals(QuestionType.KANA_BUILD, (session.finish().first { it.wordId == word } as Question).type)
    }

    @Test
    fun `쓰는 중에 껐다 켜면 답하지 않은 단어로 다시 나온다`() {
        val store = MemoryStore()
        val (engine, session) = untilWriting(store)
        val word = session.next()!!.wordId
        val before = store.log.toList()
        // 자료를 지운 뒤 다시 열어도 다른 문제로 이어진다.
        val again = engine.startSession(DAY0, Random(3)).finish().filterIsInstance<Question>()
        assertTrue(word in again.map { it.wordId })
        assertFalse(again.any { it.type == QuestionType.KANA_WRITE })
        assertEquals(before, store.log.take(before.size))
        assertTrue(engine.isTodayDone(DAY0))
    }
}
