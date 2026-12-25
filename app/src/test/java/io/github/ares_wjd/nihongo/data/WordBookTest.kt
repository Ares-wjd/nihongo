package io.github.ares_wjd.nihongo.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.Card
import io.github.ares_wjd.nihongo.study.PostponedListening
import io.github.ares_wjd.nihongo.study.Rating
import io.github.ares_wjd.nihongo.study.RelearnWord
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.TypingHint
import io.github.ares_wjd.nihongo.study.TypingStep
import io.github.ares_wjd.nihongo.study.UnlistedAnswer
import io.github.ares_wjd.nihongo.study.applyCorrections
import io.github.ares_wjd.nihongo.study.noonOf
import io.github.ares_wjd.nihongo.study.DAY0
import io.github.ares_wjd.nihongo.study.StudyEngine
import io.github.ares_wjd.nihongo.study.finish
import io.github.ares_wjd.nihongo.words.Correction
import io.github.ares_wjd.nihongo.words.CorrectionKind
import io.github.ares_wjd.nihongo.words.Edition
import io.github.ares_wjd.nihongo.words.Verdict
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordJson
import io.github.ares_wjd.nihongo.words.WordCheck
import io.github.ares_wjd.nihongo.words.WordFile
import io.github.ares_wjd.nihongo.words.WordPack
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.random.Random

/** 앱에 든 실제 단어 파일과 학습 기록을 함께 시험한다. */
@RunWith(RobolectricTestRunner::class)
class WordBookTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val book = WordBook(WordStore(context).open())
    private val words = book.orderedIds.map { book[it]!! }.sortedBy { it.id }
    private val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).allowMainThreadQueries().build()
    private val store = RoomStudyStore(db)
    private val allDays = DAY0..DAY0 + 100

    @After
    fun close() = db.close()

    /** 정답률 90%로 처음 [count]개를 모두 시작할 때까지 쓴다. 마지막 날을 돌려준다. */
    private fun learn(count: Int): Long {
        val book = WordBook(WordPack.of(words.take(count)))
        val random = Random(4)
        var day = DAY0
        while (store.startedWordIds().size < count) {
            StudyEngine(store, book, 10).startSession(day, random).finish { random.nextDouble() < 0.9 }
            day++
        }
        return day - 1
    }

    @Test
    fun `정식판 단어는 파일의 것이 모두 있고 두 번호가 같으며 순서대로 나온다`() {
        assertEquals(Edition.RELEASE, book.edition)
        assertEquals(WordServer.FILE.words, words)
        assertEquals((1..words.size).toList(), book.orderedIds)
        assertTrue(words.all { it.id == it.order })
        val first = StudyEngine(store, book, 10).startSession(DAY0, Random(1)).finish().filterIsInstance<Card>().map { it.wordId }
        assertEquals((1..10).toList(), first)
    }

    @Test
    fun `실제 단어로 채점하고 목록에 없던 답을 저장한다`() {
        val engine = StudyEngine(store, book, 10)
        fun type(id: Int, vararg texts: String): TypingStep =
            engine.meaningTyping(book.judge, id, store.startedWordIds()::contains) { noonOf(DAY0) }.let { t -> texts.map(t::submit).last() }
        fun idOf(word: String) = words.single { it.word == word }.id
        val taberu = idOf("食べる")
        assertEquals(TypingStep.Correct(Rating.GOOD), type(taberu, "먹는"))
        assertEquals(TypingStep.TryAgain(TypingHint.TONE), type(idOf("ありがとう"), "감사합니다"))
        assertEquals(TypingStep.TryAgain(TypingHint.TONE), type(idOf("大丈夫"), "괜찮아요"))
        assertEquals(TypingStep.TryAgain(TypingHint.TONE), type(idOf("だめ"), "안 돼요"))
        assertEquals(TypingStep.TryAgain(TypingHint.TONE), type(idOf("よろしく"), "잘 부탁합니다"))
        listOf("잘 먹었습니다", "잘 먹었어요", "잘 먹었어").forEach { assertEquals(TypingStep.Correct(Rating.GOOD), type(idOf("ごちそうさま"), it)) }

        assertEquals(TypingStep.Wrong("물은 다른 단어의 뜻이에요."), type(taberu, "물", "물"))
        learn(20) // 水는 17번
        assertEquals(TypingStep.Wrong("물은 水(みず)예요."), type(taberu, "물", "물"))
        assertEquals(TypingStep.Wrong("왔다는 来た(きた)예요."), type(idOf("来る"), "왔다", "왔다"))

        assertTrue(store.unlistedAnswers().isEmpty())
        type(taberu, "식사하다", "먹다")
        type(idOf("水"), "생수", "H2O")
        assertEquals(listOf("H2O", "생수", "식사하다"), store.unlistedAnswers().map { it.text })
        assertEquals(noonOf(DAY0).toEpochMilli(), store.unlistedAnswers().last().answeredAtMillis)
    }

    @Test
    fun `모든 인정 뜻과 비슷한말은 정답이고 다른 형태는 정답이 아니다`() {
        val forms = WordJson.readForms(File("../words/data/forms.json").readText())
        for (word in words) for (text in word.accepted) assertEquals("${word.word} $text", Verdict.Correct, book.judge.judge(word.id, text))
        for (form in forms) {
            form.same.forEach { assertEquals(Verdict.Correct, book.judge.judge(form.id, it)) }
            form.polite?.ko.orEmpty().forEach { assertEquals(it, Verdict.Tone(form.polite!!), book.judge.judge(form.id, it)) }
            form.past?.ko.orEmpty().forEach { assertEquals(it, Verdict.OtherForm(form.past!!), book.judge.judge(form.id, it)) }
            form.negative?.ko.orEmpty().forEach { assertEquals(it, Verdict.OtherForm(form.negative!!), book.judge.judge(form.id, it)) }
        }
        val predicates = words.filter { it.pos.name.startsWith("VERB") || it.pos.name.startsWith("ADJECTIVE") }
        assertTrue(forms.map { it.id }.containsAll(predicates.map { it.id }))
    }

    @Test
    fun `단어의 그림이 앱에 든 묶음에서 열린다`() {
        val pictured = words.filter { it.image != null }
        assertTrue(pictured.size > WordServer.PICTURES) // 母와 お母さん처럼 같은 그림을 쓰는 단어가 있다.
        assertEquals(WordServer.PICTURES, book.pack.pictureCount)
        for (word in words) assertEquals(word.word, word.image != null, book.pack.picture(word.id) != null)
    }

    @Test
    fun `50개를 배운 뒤 뒤에 붙인 단어는 맨 뒤에 나오고 앞의 순서와 기록은 그대로`() {
        val last = learn(50)
        val states = store.allStates()
        val answers = store.answers(allDays, AnswerSource.STUDY)
        assertEquals((1..50).toList(), states.map { it.wordId }.sorted())

        val next = words.size + 1
        val added = words.single { it.word == "食べる" }.copy(id = next, order = next, word = "新しい語", kana = "あたらしいご", meanings = listOf("새 단어"), importance = 6, topic = "생활")
        val updated = words + added // 중요도가 높아도 앞으로 오지 않는다.
        assertTrue(WordCheck.check(WordFile(Edition.RELEASE, updated), book.pack.groups).all { "예문 위치" in it || "배우는 단어의 사전형" in it }) // 빌려 온 예문이라 이것만 걸린다.

        val engine = StudyEngine(store, WordBook(WordPack.of(updated, book.pack.groups)), 10)
        assertEquals((1..next).toList(), WordBook(WordPack.of(updated, book.pack.groups)).orderedIds)
        assertEquals(51, engine.plan(last + 1).newWords.first())
        assertEquals(states, store.allStates())
        assertEquals(answers, store.answers(allDays, AnswerSource.STUDY))
        engine.startSession(last + 1, Random(2)).finish()
        assertEquals(last + 1, store.state(51)!!.startedDay)
    }

    @Test
    fun `인정 뜻만 늘면 기록과 복습 날짜가 그대로이고, 뜻을 정정하면 그 단어만 되돌린다`() {
        val last = learn(20)
        val states = store.allStates()
        // 고치기 전의 뜻이 다른 단어의 정답이기도 하면 채점이 그 단어를 가리키므로, 그렇지 않은 단어로 본다.
        val target = words.take(20).first { w -> words.none { it.id != w.id && w.meanings.first() in it.meanings + it.synonyms } }
        fun open(change: (Word) -> Word) = WordBook(WordPack.of(words.map { if (it.id == target.id) change(it) else it }, book.pack.groups)).also { applyCorrections(store, it, last + 1) }

        val wider = open { it.copy(meanings = it.meanings + "새로 안 뜻") }
        assertEquals(states, store.allStates())
        assertEquals(Verdict.Correct, wider.judge.judge(target.id, "새로 안 뜻"))

        val fixed = open { it.copy(meanings = listOf("고친 뜻"), corrections = listOf(Correction(1, listOf(CorrectionKind.MEANING)))) }
        assertEquals(states.filter { it.wordId != target.id }, store.allStates())
        assertEquals(target.id, StudyEngine(store, fixed, 10).plan(last + 1).newWords.first())
        assertEquals(Verdict.Unlisted, fixed.judge.judge(target.id, target.meanings.first()))
    }

    @Test
    fun `숨긴 단어는 새 단어와 복습에 나오지 않고 기록은 남는다`() {
        val last = learn(20)
        val hiddenBook = WordBook(WordPack.of(words.map { if (it.id in listOf(3, 25)) it.copy(hidden = true, order = null) else it }))
        val engine = StudyEngine(store, hiddenBook, 10)
        for (day in last + 1..last + 30) {
            val items = engine.startSession(day, Random(day)).finish().map { it.wordId }
            assertFalse(3 in items || 25 in items)
        }
        assertEquals(3, store.state(3)!!.wordId)
    }

    @Test
    fun `시험판 기록은 정식판에서 비워지고 정식판 기록은 이후에도 그대로`() {
        store.prepareFor(Edition.TRIAL)
        learn(20)
        store.addUnlisted(UnlistedAnswer(wordId = 1, text = "식사", answeredAtMillis = 0))
        store.saveMemo(1, "메모")
        store.saveRelearn(RelearnWord(2, 1, meaning = true, reading = false, fromDay = DAY0))
        store.addPostponed(PostponedListening(day = DAY0, wordId = 1, stage = Stage.REVIEW_1, step = 0, retry = false, answersBefore = 0))
        val trial = store.allStates()
        store.prepareFor(Edition.TRIAL) // 시험판끼리 업데이트
        assertEquals(trial, store.allStates())

        store.prepareFor(Edition.RELEASE)
        assertTrue(store.allStates().isEmpty())
        assertTrue(store.daysBefore(DAY0 + 100, 100).isEmpty())
        assertTrue(store.unlistedAnswers().isEmpty() && store.postponed().isEmpty() && store.memo(1).isEmpty() && store.relearnWords().isEmpty())
        AnswerSource.entries.forEach { assertTrue(store.answers(allDays, it).isEmpty()) }

        learn(20)
        val states = store.allStates()
        val answers = store.answers(allDays, AnswerSource.STUDY)
        val days = store.daysBefore(DAY0 + 100, 100)
        assertTrue(answers.isNotEmpty() && days.isNotEmpty())
        // 다음 업데이트, 그리고 잘못해서 시험판 파일이 들어온 경우까지.
        listOf(Edition.RELEASE, Edition.TRIAL, Edition.RELEASE).forEach { store.prepareFor(it) }
        db.dao().deleteTrialStates()
        db.dao().deleteTrialAnswers()
        db.dao().deleteTrialDays()
        db.dao().deleteTrialUnlisted()
        assertEquals(days, store.daysBefore(DAY0 + 100, 100))
        assertEquals(states, store.allStates())
        assertEquals(answers, store.answers(allDays, AnswerSource.STUDY))
    }
}
