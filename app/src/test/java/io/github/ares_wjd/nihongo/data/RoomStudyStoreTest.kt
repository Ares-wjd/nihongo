package io.github.ares_wjd.nihongo.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.DAY0
import io.github.ares_wjd.nihongo.study.FakeCatalog
import io.github.ares_wjd.nihongo.study.MemoryStore
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.StudyEngine
import io.github.ares_wjd.nihongo.study.StudyStore
import io.github.ares_wjd.nihongo.study.finish
import io.github.ares_wjd.nihongo.study.noonOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class RoomStudyStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).allowMainThreadQueries().build()

    @After
    fun close() = db.close()

    private fun use(store: StudyStore, days: Int) {
        val engine = StudyEngine(store, FakeCatalog(100), 10)
        val random = Random(3)
        for (day in DAY0 until DAY0 + days) {
            engine.startSession(day, random).finish { random.nextDouble() < 0.85 }
            engine.startExtra(day, random)?.finish { random.nextDouble() < 0.85 }
            engine.practiceWords(day, random).take(3).forEach {
                engine.answerPractice(it.wordId, QuestionType.WORD_CHOICE, random.nextBoolean(), 1_000, day, noonOf(day))
            }
        }
    }

    @Test
    fun `Room과 메모리 저장소의 결과가 같다`() {
        val room = RoomStudyStore(db)
        val memory = MemoryStore()
        use(room, 25)
        use(memory, 25)
        assertTrue(memory.log.size > 500)
        assertEquals(memory.allStates(), room.allStates().sortedBy { it.wordId })
        AnswerSource.entries.forEach { source ->
            val days = DAY0..DAY0 + 25
            assertEquals(memory.answers(days, source), room.answers(days, source))
        }
    }

    @Test
    fun `저장 중 실패하면 답과 상태가 함께 취소된다`() {
        val room = RoomStudyStore(db)
        use(room, 1)
        val states = room.allStates()
        val answers = room.answers(DAY0..DAY0, AnswerSource.STUDY)
        runCatching {
            room.transaction {
                room.addAnswer(answers.first().copy(id = 0))
                room.saveState(states.first().copy(lapses = 99))
                error("중단")
            }
        }
        assertEquals(states, room.allStates())
        assertEquals(answers, room.answers(DAY0..DAY0, AnswerSource.STUDY))
    }

    @Test
    fun `파일 DB를 닫았다 열어도 남아 있다`() {
        StudyDatabase.open(context).run {
            Thread { use(RoomStudyStore(this), 2) }.apply { start(); join() }
            close()
        }
        val reopened = StudyDatabase.open(context)
        var started = 0
        Thread { started = RoomStudyStore(reopened).startedWordIds().size }.apply { start(); join() }
        reopened.close()
        assertTrue(started > 0)
    }
}
