package io.github.ares_wjd.nihongo.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import io.github.ares_wjd.nihongo.study.AnswerLog
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.StudyStore
import io.github.ares_wjd.nihongo.study.WordState

/** 학습 기록 DB. 구조를 바꿀 때는 버전을 올리고 마이그레이션을 쓴다. 기록을 지우는 방식은 쓰지 않는다. */
@Database(entities = [WordState::class, AnswerLog::class], version = 1)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun dao(): StudyDao

    companion object {
        fun open(context: Context): StudyDatabase =
            Room.databaseBuilder(context, StudyDatabase::class.java, "study.db").build()
    }
}

data class DayCount(val day: Long, val count: Int)

/** 답 기록은 추가와 조회만 있다. */
@Dao
interface StudyDao {
    @Query("SELECT * FROM word_state WHERE wordId = :wordId")
    fun state(wordId: String): WordState?

    @Upsert
    fun saveState(state: WordState)

    @Query("SELECT * FROM word_state")
    fun allStates(): List<WordState>

    @Query("SELECT wordId FROM word_state")
    fun startedWordIds(): List<String>

    @Query("SELECT COUNT(*) FROM word_state WHERE startedDay = :day")
    fun startedCount(day: Long): Int

    @Query("SELECT * FROM word_state WHERE dueDay <= :day ORDER BY dueDay, wordId")
    fun dueUntil(day: Long): List<WordState>

    @Query("SELECT dueDay AS day, COUNT(*) AS count FROM word_state WHERE dueDay BETWEEN :from AND :to GROUP BY dueDay")
    fun dueCounts(from: Long, to: Long): List<DayCount>

    @Insert
    fun addAnswer(answer: AnswerLog)

    @Query("SELECT EXISTS(SELECT 1 FROM answer_log WHERE wordId = :wordId AND studyDay = :day AND source = :source)")
    fun hasAnswer(wordId: String, day: Long, source: AnswerSource): Boolean

    @Query("SELECT * FROM answer_log WHERE studyDay BETWEEN :from AND :to AND source = :source ORDER BY id")
    fun answers(from: Long, to: Long, source: AnswerSource): List<AnswerLog>
}

class RoomStudyStore(private val db: StudyDatabase) : StudyStore {
    private val dao = db.dao()

    override fun <T> transaction(block: () -> T): T = db.runInTransaction<T> { block() }
    override fun state(wordId: String) = dao.state(wordId)
    override fun saveState(state: WordState) = dao.saveState(state)
    override fun allStates() = dao.allStates()
    override fun startedWordIds() = dao.startedWordIds().toSet()
    override fun startedCount(day: Long) = dao.startedCount(day)
    override fun dueUntil(day: Long) = dao.dueUntil(day)
    override fun dueCounts(days: LongRange) = dao.dueCounts(days.first, days.last).associate { it.day to it.count }
    override fun addAnswer(answer: AnswerLog) = dao.addAnswer(answer)
    override fun hasAnswer(wordId: String, day: Long, source: AnswerSource) = dao.hasAnswer(wordId, day, source)
    override fun answers(days: LongRange, source: AnswerSource) = dao.answers(days.first, days.last, source)
}
