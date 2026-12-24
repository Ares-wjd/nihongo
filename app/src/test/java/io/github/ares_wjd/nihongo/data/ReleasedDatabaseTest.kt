package io.github.ares_wjd.nihongo.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.ListeningMode
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.words.Edition
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 배포한 판의 기록이 지금 앱에서 그대로 열리는지. src/test/resources/released의 구조 파일은 배포할 때 저장한 것이라 고치지 않는다.
 * DB 구조를 바꾸면 StudyDatabase의 버전을 올리고 마이그레이션을 넣어야 통과한다. DB 구조가 바뀐 판을 배포하면 그 구조 파일을 여기에 더한다.
 */
@RunWith(RobolectricTestRunner::class)
class ReleasedDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** 구조 파일대로 만든 DB에 한 줄씩 넣는다. */
    private fun create(release: String) {
        val file = context.getDatabasePath("study.db").apply { parentFile!!.mkdirs(); delete() }
        val database = Json.parseToJsonElement(javaClass.getResource("/released/$release.json")!!.readText()).jsonObject["database"]!!.jsonObject
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            for (entity in database["entities"]!!.jsonArray.map { it.jsonObject }) {
                val table = entity["tableName"]!!.jsonPrimitive.content
                fun sql(text: String) = text.replace("\${TABLE_NAME}", table)
                db.execSQL(sql(entity["createSql"]!!.jsonPrimitive.content))
                entity["indices"]?.jsonArray?.forEach { db.execSQL(sql(it.jsonObject["createSql"]!!.jsonPrimitive.content)) }
            }
            database["setupQueries"]!!.jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.version = database["version"]!!.jsonPrimitive.content.toInt()
            fun insert(table: String, vararg values: Pair<String, Any>) =
                db.insertOrThrow(table, null, ContentValues().apply { values.forEach { (k, v) -> if (v is String) put(k, v) else put(k, (v as Number).toDouble()) } })
            insert("record_info", "id" to 1, "edition" to "TRIAL")
            insert("word_state", "wordId" to 7, "stability" to 8.5, "difficulty" to 5.0, "dueDay" to 20_010, "stage" to "REVIEW_4", "lapses" to 4, "lastReviewDay" to 20_000, "startedDay" to 19_900, "correction" to 0)
            insert("answer_log", "answeredAtMillis" to 1_000, "studyDay" to 20_000, "wordId" to 7, "type" to "KANA_BUILD", "stage" to "REVIEW_3", "rating" to "GOOD", "durationMillis" to 5_000, "cardMillis" to 0, "source" to "STUDY", "firstOfDay" to 1)
            insert("study_day", "day" to 20_000, "scheduledReviews" to 12, "reviewLimit" to 60)
            insert("listening_day", "day" to 20_000, "mode" to "LATER")
            insert("postponed_listening", "day" to 20_000, "wordId" to 8, "stage" to "REVIEW_2", "step" to 0, "retry" to 0, "answersBefore" to 0)
            insert("unlisted_answer", "wordId" to 7, "text" to "쓴 말", "answeredAtMillis" to 2_000)
            insert("word_memo", "wordId" to 7, "text" to "메모")
            insert("relearn_word", "wordId" to 9, "correction" to 1, "meaning" to 1, "reading" to 0, "fromDay" to 20_001)
        }
    }

    @Test
    fun `0_2_0에서 쌓은 기록이 업데이트 뒤에도 그대로다`() {
        create("0.2.0")
        val store = RoomStudyStore(StudyDatabase.open(context))
        kotlin.concurrent.thread {
            store.prepareFor(Edition.TRIAL)
        }.join()
        lateinit var problems: List<String>
        kotlin.concurrent.thread {
            problems = buildList {
                fun check(name: String, ok: Boolean) { if (!ok) add(name) }
                val state = store.allStates().single()
                check("단어 상태", state.wordId == 7 && state.stage == Stage.REVIEW_4 && state.dueDay == 20_010L && state.lapses == 4 && state.stability == 8.5)
                check("답 기록", store.answers(20_000L..20_000L, AnswerSource.STUDY).single().let { it.wordId == 7 && it.correct && it.firstOfDay })
                check("공부한 날", store.day(20_000)!!.scheduledReviews == 12)
                check("듣기", store.listeningMode(20_000) == ListeningMode.LATER && store.postponed().single().wordId == 8)
                check("쓴 답", store.unlistedAnswers().single().text == "쓴 말")
                check("메모", store.memo(7) == "메모")
                check("정정", store.relearnWords().single().run { wordId == 9 && meaning && !reading })
            }
        }.join()
        assertEquals(emptyList<String>(), problems)
        assertTrue(context.getDatabasePath("study.db").exists())
    }
}
