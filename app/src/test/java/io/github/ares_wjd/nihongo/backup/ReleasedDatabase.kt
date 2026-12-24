package io.github.ares_wjd.nihongo.backup

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/** 배포한 판의 구조 파일(src/test/resources/released)로 그때의 DB를 만든다. */
object ReleasedDatabase {
    /** 구조 파일대로 만든 DB에 한 줄씩 넣는다. */
    fun create(file: File, release: String) {
        file.run { parentFile!!.mkdirs(); delete() }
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
}
