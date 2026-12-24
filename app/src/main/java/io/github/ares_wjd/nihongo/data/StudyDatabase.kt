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
import io.github.ares_wjd.nihongo.study.DayRecord
import io.github.ares_wjd.nihongo.study.ListeningDay
import io.github.ares_wjd.nihongo.study.ListeningMode
import io.github.ares_wjd.nihongo.study.PostponedListening
import io.github.ares_wjd.nihongo.study.RecordInfo
import io.github.ares_wjd.nihongo.study.RelearnWord
import io.github.ares_wjd.nihongo.study.StudyStore
import io.github.ares_wjd.nihongo.study.UnlistedAnswer
import io.github.ares_wjd.nihongo.study.WordMemo
import io.github.ares_wjd.nihongo.study.WordState
import io.github.ares_wjd.nihongo.words.Edition

/** 학습 기록 DB. 구조를 바꿀 때는 버전을 올리고 마이그레이션을 쓴다. 기록을 지우는 방식은 쓰지 않는다. */
@Database(
    entities = [
        WordState::class, AnswerLog::class, DayRecord::class, ListeningDay::class, PostponedListening::class, UnlistedAnswer::class,
        WordMemo::class, RelearnWord::class, RecordInfo::class,
    ],
    version = 1,
)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun dao(): StudyDao

    companion object {
        fun open(context: Context): StudyDatabase =
            Room.databaseBuilder(context, StudyDatabase::class.java, "study.db").build()
    }
}

data class DayCount(val day: Long, val count: Int)

/** 답 기록(answer_log)은 추가와 조회만 있다. 지우는 것은 시험판 기록뿐이다. */
@Dao
interface StudyDao {
    @Query("SELECT * FROM word_state WHERE wordId = :wordId")
    fun state(wordId: Int): WordState?

    @Upsert
    fun saveState(state: WordState)

    @Query("DELETE FROM word_state WHERE wordId = :wordId")
    fun removeState(wordId: Int)

    @Query("SELECT * FROM relearn_word WHERE wordId = :wordId")
    fun relearn(wordId: Int): RelearnWord?

    @Query("SELECT * FROM relearn_word")
    fun relearnWords(): List<RelearnWord>

    @Upsert
    fun saveRelearn(word: RelearnWord)

    @Query("DELETE FROM relearn_word WHERE wordId = :wordId")
    fun removeRelearn(wordId: Int)

    @Query("SELECT * FROM word_state")
    fun allStates(): List<WordState>

    @Query("SELECT wordId FROM word_state")
    fun startedWordIds(): List<Int>

    @Query("SELECT * FROM word_state WHERE dueDay <= :day ORDER BY dueDay, wordId")
    fun dueUntil(day: Long): List<WordState>

    @Query("SELECT dueDay AS day, COUNT(*) AS count FROM word_state WHERE dueDay BETWEEN :from AND :to GROUP BY dueDay")
    fun dueCounts(from: Long, to: Long): List<DayCount>

    @Insert
    fun addAnswer(answer: AnswerLog)

    @Query("SELECT EXISTS(SELECT 1 FROM answer_log WHERE wordId = :wordId AND studyDay = :day AND source = :source)")
    fun hasAnswer(wordId: Int, day: Long, source: AnswerSource): Boolean

    @Query("SELECT * FROM answer_log WHERE studyDay BETWEEN :from AND :to AND source = :source ORDER BY id")
    fun answers(from: Long, to: Long, source: AnswerSource): List<AnswerLog>

    @Query("SELECT * FROM study_day WHERE day = :day")
    fun day(day: Long): DayRecord?

    @Insert
    fun saveDay(record: DayRecord)

    @Query("SELECT * FROM study_day WHERE day < :day ORDER BY day DESC LIMIT :count")
    fun daysBefore(day: Long, count: Int): List<DayRecord>

    @Query("SELECT mode FROM listening_day WHERE day = :day")
    fun listeningMode(day: Long): ListeningMode?

    @Upsert
    fun saveListening(choice: ListeningDay)

    @Query("SELECT * FROM postponed_listening ORDER BY id")
    fun postponed(): List<PostponedListening>

    @Insert
    fun addPostponed(item: PostponedListening)

    @Query("DELETE FROM postponed_listening WHERE id IN (:ids)")
    fun removePostponed(ids: List<Long>)

    @Insert
    fun addUnlisted(answer: UnlistedAnswer)

    @Query("SELECT * FROM unlisted_answer ORDER BY id DESC")
    fun unlistedAnswers(): List<UnlistedAnswer>

    @Query("DELETE FROM unlisted_answer WHERE id = :id")
    fun removeUnlisted(id: Long)

    @Query("SELECT text FROM word_memo WHERE wordId = :wordId")
    fun memo(wordId: Int): String?

    @Upsert
    fun saveMemo(memo: WordMemo)

    @Query("SELECT edition FROM record_info WHERE id = 1")
    fun edition(): Edition?

    @Upsert
    fun saveInfo(info: RecordInfo)

    // 잘못 불러도 정식판 기록은 지워지지 않도록 조건을 SQL에 넣었다.
    @Query("DELETE FROM word_state WHERE (SELECT edition FROM record_info WHERE id = 1) = 'TRIAL'")
    fun deleteTrialStates()

    @Query("DELETE FROM answer_log WHERE (SELECT edition FROM record_info WHERE id = 1) = 'TRIAL'")
    fun deleteTrialAnswers()

    @Query("DELETE FROM study_day WHERE (SELECT edition FROM record_info WHERE id = 1) = 'TRIAL'")
    fun deleteTrialDays()

    @Query("DELETE FROM unlisted_answer WHERE (SELECT edition FROM record_info WHERE id = 1) = 'TRIAL'")
    fun deleteTrialUnlisted()

    @Query("DELETE FROM postponed_listening WHERE (SELECT edition FROM record_info WHERE id = 1) = 'TRIAL'")
    fun deleteTrialPostponed()

    @Query("DELETE FROM word_memo WHERE (SELECT edition FROM record_info WHERE id = 1) = 'TRIAL'")
    fun deleteTrialMemos()

    @Query("DELETE FROM relearn_word WHERE (SELECT edition FROM record_info WHERE id = 1) = 'TRIAL'")
    fun deleteTrialRelearn()
}

class RoomStudyStore(private val db: StudyDatabase) : StudyStore {
    private val dao = db.dao()

    override fun <T> transaction(block: () -> T): T = db.runInTransaction<T> { block() }

    override fun prepareFor(edition: Edition) = transaction {
        val recorded = dao.edition()
        if (recorded == Edition.TRIAL && edition == Edition.RELEASE) {
            dao.deleteTrialStates()
            dao.deleteTrialAnswers()
            dao.deleteTrialDays()
            dao.deleteTrialUnlisted()
            dao.deleteTrialPostponed()
            dao.deleteTrialMemos()
            dao.deleteTrialRelearn()
        }
        if (recorded != Edition.RELEASE) dao.saveInfo(RecordInfo(edition))
    }

    override fun state(wordId: Int) = dao.state(wordId)
    override fun saveState(state: WordState) = dao.saveState(state)
    override fun removeState(wordId: Int) = dao.removeState(wordId)
    override fun allStates() = dao.allStates()
    override fun relearn(wordId: Int) = dao.relearn(wordId)
    override fun relearnWords() = dao.relearnWords()
    override fun saveRelearn(word: RelearnWord) = dao.saveRelearn(word)
    override fun removeRelearn(wordId: Int) = dao.removeRelearn(wordId)
    override fun startedWordIds() = dao.startedWordIds().toSet()
    override fun dueUntil(day: Long) = dao.dueUntil(day)
    override fun dueCounts(days: LongRange) = dao.dueCounts(days.first, days.last).associate { it.day to it.count }
    override fun addAnswer(answer: AnswerLog) = dao.addAnswer(answer)
    override fun hasAnswer(wordId: Int, day: Long, source: AnswerSource) = dao.hasAnswer(wordId, day, source)
    override fun day(day: Long) = dao.day(day)
    override fun saveDay(record: DayRecord) = dao.saveDay(record)
    override fun daysBefore(day: Long, count: Int) = dao.daysBefore(day, count)
    override fun listeningMode(day: Long) = dao.listeningMode(day) ?: ListeningMode.NORMAL
    override fun saveListeningMode(day: Long, mode: ListeningMode) = dao.saveListening(ListeningDay(day, mode))
    override fun postponed() = dao.postponed()
    override fun addPostponed(item: PostponedListening) = dao.addPostponed(item)
    override fun removePostponed(ids: List<Long>) = dao.removePostponed(ids)
    override fun addUnlisted(answer: UnlistedAnswer) = dao.addUnlisted(answer)
    override fun unlistedAnswers() = dao.unlistedAnswers()
    override fun removeUnlisted(id: Long) = dao.removeUnlisted(id)
    override fun memo(wordId: Int) = dao.memo(wordId).orEmpty()
    override fun saveMemo(wordId: Int, text: String) = dao.saveMemo(WordMemo(wordId, text))
    override fun answers(days: LongRange, source: AnswerSource) = dao.answers(days.first, days.last, source)
}
