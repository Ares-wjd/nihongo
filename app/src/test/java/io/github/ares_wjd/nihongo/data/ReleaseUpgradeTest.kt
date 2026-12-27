package io.github.ares_wjd.nihongo.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.AppGraph
import io.github.ares_wjd.nihongo.backup.FakeDrive
import io.github.ares_wjd.nihongo.backup.FakeLogin
import io.github.ares_wjd.nihongo.backup.Phone
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.finish
import io.github.ares_wjd.nihongo.words.Edition
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.util.zip.ZipFile
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 정식판 1.0.0을 쓰던 휴대폰에 이 저장소의 앱을 깔았을 때 기록, 설정, 드라이브 연결이 모두 남는지.
 * src/test/resources/released/phone-1.0.0.zip은 v1.0.0 태그의 코드로 닷새 공부하고(마지막 날은 하다 멈춤) 드라이브에 저장해 만든
 * DB, 설정 파일, 드라이브의 파일이다. 배포한 판이 남긴 것이라 고치지 않는다.
 */
@RunWith(RobolectricTestRunner::class)
class ReleaseUpgradeTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val now = Instant.ofEpochSecond(20_818L * 86_400 + 50_000) // 하다 멈춘 날의 오후
    private val drive = FakeDrive()

    private fun <T> elsewhere(block: () -> T): T {
        var result: Result<T>? = null
        kotlin.concurrent.thread { result = runCatching(block) }.join()
        return result!!.getOrThrow()
    }

    /** 1.0.0이 남긴 것을 그 자리에 놓는다. */
    private fun install() = ZipFile(File(javaClass.getResource("/released/phone-1.0.0.zip")!!.toURI())).use { zip ->
        fun read(name: String) = zip.getInputStream(zip.getEntry(name)).use { it.readBytes() }
        for (name in zip.entries().toList().map { it.name }) when {
            name == "study.db" -> context.getDatabasePath(name).run { parentFile!!.mkdirs(); writeBytes(read(name)) }
            name.startsWith("shared_prefs/") -> File(context.dataDir, name).run { parentFile!!.mkdirs(); writeBytes(read(name)) }
            name.endsWith(".zip") -> {
                val about = read(name.replace(".zip", ".txt")).decodeToString().lines().associate { it.substringBefore('=') to it.substringAfter('=') }
                drive.files += FakeDrive.Stored(File(name).nameWithoutExtension, Instant.parse(about["createdAt"]).minusSeconds(86_400), read(name), about - "createdAt")
            }
        }
        drive.uploads = drive.files.size
    }

    /** DB의 모든 표와 모든 줄. */
    private fun rows(): Map<String, List<List<String?>>> = SQLiteDatabase.openDatabase(context.getDatabasePath("study.db").path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
        fun query(sql: String) = db.rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) } }
        query("SELECT name FROM sqlite_master WHERE type = 'table'").map { it[0]!! }.associateWith { query("SELECT * FROM `$it`") }
    }

    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toMap()

    private fun open() = AppGraph(context, clock = { now }, zone = { java.time.ZoneOffset.UTC }, login = FakeLogin(), openDrive = { drive })

    private fun everything(store: RoomStudyStore) = listOf(
        store.allStates(), AnswerSource.entries.flatMap { store.answers(0L..90_000L, it) }, store.daysBefore(90_000, 1_000), store.postponed(),
        store.unlistedAnswers().map { it.wordId to it.text }, store.relearnWords(), listOf(store.memo(3)),
    )

    @Test
    fun `1_0_0의 기록과 설정과 드라이브 연결이 그대로 남고 이어서 공부한다`() {
        install()
        val before = rows()
        assertEquals(listOf(5, 1, 1, 1, 1, 1), listOf("study_day", "listening_day", "postponed_listening", "unlisted_answer", "word_memo", "relearn_word").map { before.getValue(it).size })
        assertTrue(before.getValue("word_state").size > 40 && before.getValue("answer_log").size > 150)
        val (settings, backup) = prefs("settings") to prefs("backup")
        assertTrue(settings.size >= 12 && backup.keys == setOf("connected", "pending", "device", "lastSaved", "base"))

        val app = open()
        elsewhere {
            assertEquals(Edition.RELEASE, app.book.edition)
            assertEquals(before.getValue("word_state").size, app.store.allStates().size)
        }
        assertEquals(before, rows())
        assertEquals(settings, prefs("settings"))
        assertEquals(backup, prefs("backup"))

        // 앱이 읽는 값으로도 본다.
        app.settings.run {
            assertEquals(listOf(10, 20), listOf(goalMinutes(app.today()), goalMinutes(app.today() + 1)))
            assertEquals(ThemeMode.DARK to AppTheme.PAPER, theme.value to look.value)
            assertEquals(true to LocalTime.of(7, 30), reminderOn to reminderTime)
            assertTrue(slowVoice && voiceNoticeShown)
            assertNotNull(ratios.load())
            assertTrue(effects) // 새 설정은 처음 값
        }
        assertEquals(AppIcon.JELLY, app.icons.chosen.value)
        val saved = app.backup.state.value
        assertTrue(saved.connected && saved.lastSaved == Instant.ofEpochMilli(backup["lastSaved"] as Long))

        // 하다 멈춘 공부를 이어서 끝낸다.
        elsewhere {
            assertTrue(app.engine().today(app.today()).run { inProgress && !done })
            assertEquals(5, app.engine().streak(app.today()).days) // 하다 멈춘 오늘도 센다
            app.engine().startSession(app.today(), Random(1)).finish()
            assertTrue(app.engine().today(app.today()).done)
            assertTrue(app.store.answers(0L..90_000L, AnswerSource.STUDY).size > before.getValue("answer_log").size)
        }

        // 묻지 않고 같은 드라이브에 이어서 저장한다.
        val old = drive.files.map { it.id }
        runBlocking { app.backup.saveQuietly() }
        val state = app.backup.state.value
        assertTrue("$state", state.connected && state.problem == null && state.question == null)
        assertEquals(now, state.lastSaved)
        assertEquals(old + "file-3", drive.files.map { it.id })
    }

    @Test
    fun `1_0_0이 드라이브에 저장한 기록을 새 휴대폰에서 되돌린다`() {
        install()
        val phone = elsewhere {
            Phone(context, "new", drive, Edition.RELEASE).also {
                runBlocking {
                    it.backup.connect()
                    it.backup.restore(it.state.question!!.saved)
                }
            }
        }
        assertTrue("${phone.state}", phone.state.restored && phone.state.problem == null)
        val restored = elsewhere { everything(phone.store) }
        assertEquals(4, (restored[2] as List<*>).size)
        assertTrue(phone.settings.slowVoice && phone.settings.effects)
        assertNotNull(phone.settings.ratios.load())
        assertNull(phone.state.question)
        assertFalse(restored[0].isEmpty() || restored[1].isEmpty())
    }
}
