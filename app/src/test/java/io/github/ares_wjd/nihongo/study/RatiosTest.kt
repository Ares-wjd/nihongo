package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.study.QuestionType.KANA_BUILD
import io.github.ares_wjd.nihongo.study.QuestionType.KANA_WRITE
import io.github.ares_wjd.nihongo.study.QuestionType.LISTENING_CHOICE
import io.github.ares_wjd.nihongo.study.QuestionType.MEANING_CHOICE
import io.github.ares_wjd.nihongo.study.QuestionType.MEANING_TYPING
import io.github.ares_wjd.nihongo.study.QuestionType.WORD_CHOICE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 비율 자동 조정. */
class RatiosTest {
    private val config = StudyConfig()
    private val adjuster = RatioAdjuster(config)

    /** [day]에 [type]을 [total]번 풀어 [correct]번 맞힘. */
    private fun answers(type: QuestionType, total: Int, correct: Int, day: Long = DAY0 - 1, stage: Stage = Stage.REVIEW_3, first: Boolean = true) =
        List(total) { AnswerLog(0, 0, day, it + 1, type, stage, Rating.of(it < correct), 1_000, 0, AnswerSource.STUDY, first) }

    private fun adjust(logs: List<AnswerLog>, saved: RatioState? = null, day: Long = DAY0, able: Capabilities = Capabilities(kanaWriting = true)) = adjuster.adjust(saved, day, able) { days -> logs.filter { it.studyDay in days } }
    private fun shares(state: RatioState?, stage: Stage = Stage.REVIEW_3) = state!!.ratios.getValue(stage)

    @Test
    fun `많이 틀리는 유형은 쉬운 쪽으로 10씩 옮긴다`() {
        // 3번째 복습: 듣기 20, 뜻 쓰기 30, 조립 35, 쓰기 15
        val state = adjust(answers(KANA_BUILD, 40, 29)) // 72.5%
        assertEquals(mapOf(LISTENING_CHOICE to 20, MEANING_TYPING to 40, KANA_BUILD to 25, KANA_WRITE to 15), shares(state))
        // 같은 유형을 쓰는 다른 시기도 함께. 그 시기에 원래 내는 유형끼리만 주고받는다.
        assertEquals(mapOf(MEANING_CHOICE to 10, LISTENING_CHOICE to 20, MEANING_TYPING to 70, KANA_BUILD to 0), shares(state, Stage.REVIEW_1))
        assertEquals(mapOf(WORD_CHOICE to 10, LISTENING_CHOICE to 20, MEANING_TYPING to 30, KANA_BUILD to 40), shares(state, Stage.REVIEW_2))
    }

    @Test
    fun `거의 다 맞히는 유형은 어려운 쪽으로 옮긴다`() {
        val state = adjust(answers(MEANING_TYPING, 40, 39)) // 97.5%
        assertEquals(mapOf(LISTENING_CHOICE to 20, MEANING_TYPING to 20, KANA_BUILD to 45, KANA_WRITE to 15), shares(state))
        // 가장 어려운 유형은 더 옮길 곳이 없다.
        assertEquals(config.reviewRatios, adjust(answers(KANA_WRITE, 40, 40))!!.ratios)
        // 가장 쉬운 유형도 마찬가지. 세 번째 복습에는 듣기보다 쉬운 유형이 원래 없다.
        assertEquals(20, shares(adjust(answers(LISTENING_CHOICE, 40, 10))).getValue(LISTENING_CHOICE))
    }

    @Test
    fun `딱 75%와 95%, 30개가 안 되는 유형, 첫날과 다시 푼 답은 조정하지 않는다`() {
        for (logs in listOf(
            answers(KANA_BUILD, 40, 30), answers(KANA_BUILD, 40, 38), answers(KANA_BUILD, 29, 0),
            answers(KANA_BUILD, 40, 0, stage = Stage.FIRST_DAY), answers(KANA_BUILD, 40, 0, first = false),
            answers(KANA_BUILD, 40, 0, day = DAY0), // 오늘 답은 아직 쓰지 않는다.
            answers(KANA_BUILD, 40, 0, day = DAY0 - 31),
        )) assertEquals(config.reviewRatios, adjust(logs)!!.ratios)
        assertNotEquals(config.reviewRatios, adjust(answers(KANA_BUILD, 30, 22))!!.ratios)
    }

    @Test
    fun `남은 몫이 적으면 그만큼만, 듣기는 10을 남긴다`() {
        var state: RatioState? = null
        val seen = mutableListOf<Int>()
        for (week in 0..4) {
            val day = DAY0 + week * 7
            state = adjust(answers(KANA_WRITE, 40, 0, day - 1) + answers(LISTENING_CHOICE, 40, 40, day - 1), state, day)
            seen += shares(state).getValue(KANA_WRITE)
            assertTrue(state!!.ratios.values.all { it.values.sum() == 100 && it.getValue(LISTENING_CHOICE) == 10 })
        }
        assertEquals(listOf(5, 0, 0, 0, 0), seen)
        assertEquals(mapOf(LISTENING_CHOICE to 10, MEANING_TYPING to 40, KANA_BUILD to 50, KANA_WRITE to 0), shares(state))
    }

    @Test
    fun `이웃한 두 유형이 서로 주고받아도 합은 그대로다`() {
        val state = adjust(answers(MEANING_TYPING, 40, 40) + answers(KANA_BUILD, 40, 0))
        assertEquals(config.reviewRatios.getValue(Stage.REVIEW_3), shares(state)) // 10씩 맞바꿈
        assertEquals(mapOf(MEANING_CHOICE to 10, LISTENING_CHOICE to 20, MEANING_TYPING to 60, KANA_BUILD to 10), shares(state, Stage.REVIEW_1))
        val both = adjust(answers(MEANING_TYPING, 40, 0) + answers(KANA_BUILD, 40, 0))
        assertEquals(mapOf(LISTENING_CHOICE to 30, MEANING_TYPING to 30, KANA_BUILD to 25, KANA_WRITE to 15), shares(both))
        assertTrue(both!!.ratios.values.all { it.values.sum() == 100 })
    }

    @Test
    fun `가나 쓰기를 낼 수 없으면 쓰기로 옮기지 않고, 조립을 줄일 때 쓰기 몫까지 줄인다`() {
        val noWriting = Capabilities(kanaWriting = false)
        assertEquals(config.reviewRatios.getValue(Stage.REVIEW_3), shares(adjust(answers(KANA_BUILD, 40, 40), able = noWriting)))
        var state: RatioState? = null
        val builds = (0..5).map { week ->
            state = adjust(answers(KANA_BUILD, 40, 0, DAY0 - 1 + week * 7), state, DAY0 + week * 7, noWriting)
            shares(state).let { it.getValue(KANA_BUILD) + it.getValue(KANA_WRITE) }
        }
        assertEquals(listOf(40, 30, 20, 10, 0, 0), builds) // 실제로 나오던 조립 50%가 꾸준히 준다.
        assertTrue(state!!.ratios.values.all { it.values.sum() == 100 && it.values.all { share -> share >= 0 } })
    }

    @Test
    fun `소리를 들을 수 없으면 듣기로 옮기지 않는다`() {
        val state = adjust(answers(MEANING_TYPING, 40, 0), able = Capabilities(listening = false, kanaWriting = true))
        assertEquals(config.reviewRatios.getValue(Stage.REVIEW_3), shares(state)) // 더 쉬운 유형이 없다.
        assertEquals(mapOf(MEANING_CHOICE to 20, LISTENING_CHOICE to 20, MEANING_TYPING to 50, KANA_BUILD to 10), shares(state, Stage.REVIEW_1))
    }

    @Test
    fun `일주일에 한 번만 하고, 한 번 쓴 답은 다시 쓰지 않는다`() {
        val logs = answers(KANA_BUILD, 40, 0)
        val first = adjust(logs)!!
        for (day in 1L..6L) assertNull(adjust(logs, first, DAY0 + day))
        val second = adjust(logs, first, DAY0 + 7)!!
        assertEquals(first.ratios, second.ratios)
        // 답이 천천히 모이는 유형은 여러 주에 걸쳐 모아서 본다.
        val slow = (0L..2L).map { week -> answers(KANA_WRITE, 12, 0, DAY0 - 1 + week * 7) }.flatten()
        val a = adjust(slow)!!
        val b = adjust(slow, a, DAY0 + 7)!!
        assertEquals(config.reviewRatios, b.ratios)
        assertEquals(5, shares(adjust(slow, b, DAY0 + 14)).getValue(KANA_WRITE))
        // 시계를 앞당겼다가 되돌려도 멈추지 않는다.
        assertEquals(DAY0 - 100, adjust(emptyList(), first, DAY0 - 100)!!.day)
        assertNotEquals(first.ratios, adjust(answers(KANA_BUILD, 40, 0, DAY0 - 101), first, DAY0 - 100)!!.ratios)
    }

    @Test
    fun `앱이 정한 비율이 바뀌었거나 저장한 것이 이상하면 처음 비율로 돌아간다`() {
        val saved = adjust(answers(KANA_BUILD, 40, 0))!!
        assertEquals(saved.ratios, adjuster.current(saved))
        val changed = StudyConfig(reviewRatios = config.reviewRatios + (Stage.REVIEW_1 to mapOf(MEANING_CHOICE to 100)))
        assertEquals(changed.reviewRatios, RatioAdjuster(changed).current(saved))
        for (bad in listOf(emptyMap(), saved.ratios + (Stage.REVIEW_1 to mapOf(MEANING_CHOICE to 100)), saved.ratios + (Stage.REVIEW_3 to mapOf(LISTENING_CHOICE to 20, MEANING_TYPING to 30, KANA_BUILD to 65, KANA_WRITE to -15)), saved.ratios + (Stage.REVIEW_3 to mapOf(LISTENING_CHOICE to 20, MEANING_TYPING to 30, KANA_BUILD to 35, KANA_WRITE to 25)))) {
            assertEquals(config.reviewRatios, adjuster.current(saved.copy(ratios = bad)))
        }
        assertEquals(config.reviewRatios, adjuster.current(null))
    }

    @Test
    fun `공부를 시작할 때 조정되고 그 비율대로 문제가 나온다`() {
        val store = MemoryStore()
        val keeper = MemoryRatios()
        val engine = StudyEngine(store, FakeCatalog(200), 20, config, keeper)
        answers(KANA_BUILD, 60, 0, DAY0 - 1).forEach(store::addAnswer)
        repeat(120) { store.saveState(wordState(it + 1, DAY0, Stage.REVIEW_1, last = DAY0 - 1)) }
        val types = engine.startSession(DAY0, Random(1)).finish { true }.filterIsInstance<Question>().filter { it.stage == Stage.REVIEW_1 }.map { it.type }
        assertEquals(120, types.size)
        assertTrue("$types", KANA_BUILD !in types) // 10%를 모두 뜻 쓰기로 옮겼다.
        assertEquals(DAY0, keeper.load()!!.day)
        // 그날 틀린 답이 더 쌓여도 다시 시작할 때 비율은 그대로다.
        val before = keeper.load()
        answers(MEANING_TYPING, 60, 0, DAY0).forEach(store::addAnswer)
        engine.startSession(DAY0, Random(2))
        assertEquals(before, keeper.load())
    }
}
