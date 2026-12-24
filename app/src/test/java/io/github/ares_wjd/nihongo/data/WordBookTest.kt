package io.github.ares_wjd.nihongo.data

import android.content.Context
import android.graphics.drawable.VectorDrawable
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.Card
import io.github.ares_wjd.nihongo.study.DAY0
import io.github.ares_wjd.nihongo.study.StudyEngine
import io.github.ares_wjd.nihongo.study.finish
import io.github.ares_wjd.nihongo.words.Edition
import io.github.ares_wjd.nihongo.words.WordCheck
import io.github.ares_wjd.nihongo.words.WordFile
import io.github.ares_wjd.nihongo.words.WordOrder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/** 앱에 든 실제 단어 파일과 학습 기록을 함께 시험한다. */
@RunWith(RobolectricTestRunner::class)
class WordBookTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val book = WordBook.load(context)
    private val words = book.orderedIds.map { book[it]!! }.sortedBy { it.id }
    private val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).allowMainThreadQueries().build()
    private val store = RoomStudyStore(db)
    private val allDays = DAY0..DAY0 + 100

    @After
    fun close() = db.close()

    /** 정답률 90%로 처음 [count]개를 모두 시작할 때까지 쓴다. 마지막 날을 돌려준다. */
    private fun learn(count: Int): Long {
        val book = WordBook(WordFile(Edition.TRIAL, words.take(count)))
        val random = Random(4)
        var day = DAY0
        while (store.startedWordIds().size < count) {
            StudyEngine(store, book, 10).startSession(day, random).finish { random.nextDouble() < 0.9 }
            day++
        }
        return day - 1
    }

    @Test
    fun `시험판 200개는 두 번호가 같고 순서대로 나온다`() {
        assertEquals(Edition.TRIAL, book.edition)
        assertEquals((1..200).toList(), book.orderedIds)
        assertTrue(words.all { it.id == it.order })
        val first = StudyEngine(store, book, 10).startSession(DAY0, Random(1)).finish().filterIsInstance<Card>().map { it.wordId }
        assertEquals((1..10).toList(), first)
    }

    @Test
    fun `단어의 그림이 앱에 있고 열린다`() {
        val pictures = words.mapNotNull { it.image }
        assertEquals(30, pictures.size)
        for (name in pictures) {
            val id = context.resources.getIdentifier(name, "drawable", context.packageName)
            assertTrue(name, id != 0)
            assertTrue(name, context.getDrawable(id) is VectorDrawable)
        }
    }

    @Test
    fun `50개를 배운 뒤 넣은 중요도 6 단어가 다음에 나오고 기록은 그대로`() {
        val last = learn(50)
        val states = store.allStates()
        val answers = store.answers(allDays, AnswerSource.STUDY)
        assertEquals((1..50).toList(), states.map { it.wordId }.sorted())

        val added = words[0].copy(id = 201, word = "新しい語", kana = "あたらしいご", meanings = listOf("새 단어"), importance = 6, topic = "생활", example = words[0].example)
        val updated = WordOrder(book.groups).renumber(words + added)
        assertTrue(updated.last().order!! < 50)
        assertTrue(WordCheck.check(WordFile(Edition.TRIAL, updated), book.groups).all { "예문 위치" in it }) // 빌려 온 예문이라 이것만 걸린다.

        val engine = StudyEngine(store, WordBook(WordFile(Edition.TRIAL, updated), book.groups), 10)
        assertEquals(201, engine.plan(last + 1).newWords.first())
        assertEquals(states, store.allStates())
        assertEquals(answers, store.answers(allDays, AnswerSource.STUDY))
        engine.startSession(last + 1, Random(2)).finish()
        assertEquals(last + 1, store.state(201)!!.startedDay)
    }

    @Test
    fun `숨긴 단어는 새 단어와 복습에 나오지 않고 기록은 남는다`() {
        val last = learn(20)
        val hiddenBook = WordBook(WordFile(Edition.TRIAL, WordOrder(book.groups).renumber(words.map { if (it.id in listOf(3, 25)) it.copy(hidden = true) else it })))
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
        val trial = store.allStates()
        store.prepareFor(Edition.TRIAL) // 시험판끼리 업데이트
        assertEquals(trial, store.allStates())

        store.prepareFor(Edition.RELEASE)
        assertTrue(store.allStates().isEmpty())
        assertTrue(store.daysBefore(DAY0 + 100, 100).isEmpty())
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
        assertEquals(days, store.daysBefore(DAY0 + 100, 100))
        assertEquals(states, store.allStates())
        assertEquals(answers, store.answers(allDays, AnswerSource.STUDY))
    }
}
