package io.github.ares_wjd.nihongo.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.ares_wjd.nihongo.backup.DamagedBackup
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
import java.io.File

/** 학습 기록 DB. 구조를 바꿀 때는 버전을 올리고 마이그레이션을 쓴다. 기록을 지우는 방식은 쓰지 않는다. */
@Database(
    entities = [
        WordState::class, AnswerLog::class, DayRecord::class, ListeningDay::class, PostponedListening::class, UnlistedAnswer::class,
        WordMemo::class, RelearnWord::class, RecordInfo::class,
    ],
    version = StudyDatabase.VERSION,
)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun dao(): StudyDao

    companion object {
        /** 구조를 바꾸면 올리고 마이그레이션을 [build]에 넣는다. 드라이브에 저장된 옛 기록도 같은 마이그레이션으로 읽는다. */
        const val VERSION = 2

        /** 2: 오늘 몫을 끝낸 날인지 적는다. 이미 있던 날은 알 수 없으므로 비워 둔다. */
        private val FROM_1 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE study_day ADD COLUMN finished INTEGER")
        }

        fun open(context: Context): StudyDatabase =
            build(context, "study.db")

        private fun build(context: Context, name: String) = Room.databaseBuilder(context, StudyDatabase::class.java, name).addMigrations(FROM_1).build()

        /** DB 폴더에 풀어 둔 기록을 연다. 온전하지 않으면 [DamagedBackup]. */
        fun openCopy(context: Context, file: File): StudyDatabase {
            try {
                // 기본 처리기는 망가진 파일을 지우므로 아무것도 하지 않게 한다.
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE) { }.use { db ->
                    val result = db.rawQuery("PRAGMA integrity_check", null).use { if (it.moveToFirst()) it.getString(0) else "" }
                    if (result != "ok" || db.version !in 1..VERSION) throw DamagedBackup("DB가 온전하지 않음")
                }
                return build(context, file.name).also { it.openHelper.writableDatabase }
            } catch (e: SQLiteException) {
                throw DamagedBackup("DB를 열 수 없음")
            } catch (e: IllegalStateException) {
                throw DamagedBackup("DB 구조가 다름")
            }
        }
    }
}

data class DayCount(val day: Long, val count: Int)

/** 답 기록(answer_log)은 추가와 조회만 있다. 지우는 것은 시험판 기록과, 저장해 둔 기록으로 통째로 바꿀 때뿐이다. */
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

    @Upsert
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

    @Query("SELECT MAX(answeredAtMillis) FROM answer_log")
    fun lastAnsweredAt(): Long?

    // ---- 저장해 둔 기록으로 바꿀 때만 쓴다(RoomStudyStore.replaceWith).

    @Query("SELECT * FROM answer_log WHERE id > :after ORDER BY id LIMIT :count")
    fun answersAfter(after: Long, count: Int): List<AnswerLog>

    @Query("SELECT * FROM study_day")
    fun allDays(): List<DayRecord>

    @Query("SELECT * FROM listening_day")
    fun allListening(): List<ListeningDay>

    @Query("SELECT * FROM word_memo")
    fun allMemos(): List<WordMemo>

    @Query("DELETE FROM word_state") fun clearStates()
    @Query("DELETE FROM answer_log") fun clearAnswers()
    @Query("DELETE FROM study_day") fun clearDays()
    @Query("DELETE FROM listening_day") fun clearListening()
    @Query("DELETE FROM postponed_listening") fun clearPostponed()
    @Query("DELETE FROM unlisted_answer") fun clearUnlisted()
    @Query("DELETE FROM word_memo") fun clearMemos()
    @Query("DELETE FROM relearn_word") fun clearRelearn()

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

    override fun prepareFor(edition: Edition): Boolean = transaction {
        val recorded = dao.edition()
        val empties = recorded == Edition.TRIAL && edition == Edition.RELEASE
        if (empties) {
            dao.deleteTrialStates()
            dao.deleteTrialAnswers()
            dao.deleteTrialDays()
            dao.deleteTrialUnlisted()
            dao.deleteTrialPostponed()
            dao.deleteTrialMemos()
            dao.deleteTrialRelearn()
        }
        if (recorded != Edition.RELEASE) dao.saveInfo(RecordInfo(edition))
        empties
    }

    fun lastAnsweredAt(): Long? = dao.lastAnsweredAt()

    /** 지금 기록을 [file]에 복사한다. 다른 곳에서 DB를 쓰지 않을 때 불러야 한다. */
    fun copyTo(file: File) {
        val database = db.openHelper.writableDatabase
        // 아직 DB 파일에 옮겨지지 않은 변경을 모두 옮긴다.
        val busy = database.query("PRAGMA wal_checkpoint(TRUNCATE)").use { !it.moveToFirst() || it.getInt(0) != 0 }
        check(!busy) { "기록을 쓰는 중" }
        File(checkNotNull(database.path)).copyTo(file, overwrite = true)
    }

    /** 기록을 [other]의 것으로 통째로 바꾼다. 중간에 실패하면 전부 그대로다. */
    fun replaceWith(other: StudyDatabase) = transaction {
        val from = other.dao()
        dao.clearStates(); dao.clearAnswers(); dao.clearDays(); dao.clearListening()
        dao.clearPostponed(); dao.clearUnlisted(); dao.clearMemos(); dao.clearRelearn()

        from.allStates().forEach(dao::saveState)
        var some = from.answersAfter(0, 2_000)
        while (some.isNotEmpty()) {
            some.forEach(dao::addAnswer)
            some = from.answersAfter(some.last().id, 2_000)
        }
        from.allDays().forEach(dao::saveDay)
        from.allListening().forEach(dao::saveListening)
        from.postponed().forEach(dao::addPostponed)
        from.unlistedAnswers().asReversed().forEach(dao::addUnlisted)
        from.allMemos().forEach(dao::saveMemo)
        from.relearnWords().forEach(dao::saveRelearn)
        from.edition()?.let { dao.saveInfo(RecordInfo(it)) }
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
