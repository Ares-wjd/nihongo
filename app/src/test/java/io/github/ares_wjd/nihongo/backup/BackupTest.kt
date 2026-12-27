package io.github.ares_wjd.nihongo.backup

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.backup.SavedRecord.Status
import io.github.ares_wjd.nihongo.study.StudyConfig
import io.github.ares_wjd.nihongo.study.RatioAdjuster
import io.github.ares_wjd.nihongo.study.AnswerLog
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.DAY0
import io.github.ares_wjd.nihongo.study.DayRecord
import io.github.ares_wjd.nihongo.study.FakeCatalog
import io.github.ares_wjd.nihongo.study.ListeningMode
import io.github.ares_wjd.nihongo.study.PostponedListening
import io.github.ares_wjd.nihongo.study.Question
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Rating
import io.github.ares_wjd.nihongo.study.RelearnWord
import io.github.ares_wjd.nihongo.study.Card
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.StudyEngine
import io.github.ares_wjd.nihongo.study.UnlistedAnswer
import io.github.ares_wjd.nihongo.study.finish
import io.github.ares_wjd.nihongo.study.noonOf
import io.github.ares_wjd.nihongo.study.wordState
import io.github.ares_wjd.nihongo.words.Edition
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Duration
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val base = ApplicationProvider.getApplicationContext<Context>()
    private val drive = FakeDrive()
    private fun phone(name: String, edition: Edition = Edition.TRIAL) = Phone(base, name, drive, edition)

    /** Room은 메인 스레드에서 쓸 수 없으므로 휴대폰 일은 모두 다른 스레드에서 한다. */
    private fun test(block: suspend () -> Unit) {
        var failure: Throwable? = null
        kotlin.concurrent.thread { try { runBlocking { block() } } catch (e: Throwable) { failure = e } }.join()
        failure?.let { throw it }
    }

    private fun Phone.study(day: Long = DAY0) {
        StudyEngine(store, FakeCatalog(300), 10).startSession(day, Random(day)).finish { it.wordId % 7 != 0 }
        backup.changed()
    }

    /** 한 휴대폰의 기록 전부를 글로. */
    private fun Phone.everything() = listOf(
        store.allStates(), AnswerSource.entries.map { store.answers(0L..90_000L, it) }, store.daysBefore(90_000, 1_000), store.postponed().map { it.copy(id = 0) },
        store.listeningMode(DAY0), store.unlistedAnswers().map { it.text to it.answeredAtMillis }, store.memo(3), store.relearnWords(),
    ).toString()

    @Test
    fun `새 휴대폰에서 이어서 하면 모든 기록과 설정, 하던 공부가 그대로다`() = test {
        val old = phone("old")
        val engine = StudyEngine(old.store, FakeCatalog(300), 10)
        val session = engine.startSession(DAY0, Random(1))
        repeat(17) { when (session.next()!!) { is Card -> session.cardSeen(1); is Question -> session.answer(it % 6 != 0, 1_000, noonOf(DAY0)) } }
        old.store.saveMemo(3, "메모")
        old.store.addUnlisted(UnlistedAnswer(wordId = 1, text = "첫째", answeredAtMillis = 5))
        old.store.addUnlisted(UnlistedAnswer(wordId = 2, text = "둘째", answeredAtMillis = 6))
        old.store.saveListeningMode(DAY0, ListeningMode.LATER)
        old.store.addPostponed(PostponedListening(day = DAY0, wordId = 2, stage = Stage.FIRST_DAY, step = 2, retry = false, answersBefore = 2))
        old.store.saveRelearn(RelearnWord(250, 1, meaning = true, reading = false, fromDay = DAY0))
        old.settings.chooseGoal(20, DAY0)
        old.settings.slowVoice = true
        old.settings.effects = false
        val ratios = RatioAdjuster(StudyConfig()).adjust(null, DAY0) { List(40) { i -> AnswerLog(0, 0, DAY0 - 1, i, QuestionType.KANA_BUILD, Stage.REVIEW_3, Rating.AGAIN, 1, 0, AnswerSource.STUDY, true) } }!!
        assertTrue(ratios.ratios != ratios.base && ratios.since.isNotEmpty())
        old.settings.ratios.save(ratios)
        old.backup.connect()
        assertEquals(old.now, old.state.lastSaved)
        assertEquals(1, drive.files.size)

        val new = phone("new")
        new.now = old.now + Duration.ofDays(3)
        new.settings.ratios.save(ratios.copy(day = 1)) // 새 휴대폰에서 따로 조정한 것
        new.backup.connect()
        val question = new.state.question!!
        assertEquals(old.now, question.saved.savedAt)
        assertEquals(old.store.startedWordIds().size, question.saved.words)
        assertEquals(PhoneRecord(null, 0), question.phone)
        assertTrue(new.store.allStates().isEmpty()) // 누르기 전에는 바꾸지 않는다.

        new.backup.restore(question.saved)
        assertTrue("${new.state}", new.state.restored && new.state.question == null)
        assertEquals(old.everything(), new.everything())
        assertEquals(20, new.settings.goalMinutes(DAY0))
        assertTrue(new.settings.slowVoice)
        assertFalse(new.settings.effects)
        assertEquals(ratios, new.settings.ratios.load())
        assertEquals(1, new.corrected)
        val left = StudyEngine(old.store, FakeCatalog(300), 10).today(DAY0)
        assertEquals(left, StudyEngine(new.store, FakeCatalog(300), 10).today(DAY0))
        assertTrue(left.inProgress)
        // 이어받은 뒤에는 묻지 않고 저장한다.
        new.study(DAY0 + 1)
        new.backup.saveQuietly()
        assertNull(new.state.question)
        assertEquals(2, drive.files.size)
    }

    @Test
    fun `인터넷이 끊기면 조용히 두고 다음에 앱을 열 때 저장한다`() = test {
        val phone = phone("a")
        phone.backup.connect()
        assertTrue(drive.files.isEmpty()) // 아직 배운 단어가 없다.
        drive.offline = true
        phone.study()
        phone.backup.saveQuietly()
        assertEquals(Problem.OFFLINE, phone.state.problem)
        assertNull(phone.state.lastSaved)
        phone.study(DAY0 + 1) // 공부는 그대로 된다.

        phone.restart()
        drive.offline = false
        phone.backup.saveQuietly()
        assertNull(phone.state.problem)
        assertEquals(1, drive.files.size)
        // 바뀐 것이 없으면 다시 올리지 않는다.
        phone.backup.saveQuietly()
        assertEquals(1, drive.uploads)
    }

    @Test
    fun `공부하다 앱이 꺼져도 다음에 열 때 올린다`() = test {
        val phone = phone("a")
        phone.study()
        phone.backup.connect()
        phone.backup.changed() // 공부를 시작함
        phone.restart()
        phone.backup.saveQuietly()
        assertEquals(2, drive.uploads)
    }

    @Test
    fun `최근 3개만 남긴다`() = test {
        val phone = phone("a")
        phone.study()
        phone.backup.connect()
        repeat(5) { phone.now += Duration.ofHours(1); phone.backup.saveNow() }
        assertEquals(listOf("file-4", "file-5", "file-6"), drive.files.map { it.id })
        phone.backup.loadChoices()
        assertEquals(listOf("file-6", "file-5", "file-4"), phone.state.choices!!.first.map { it.id })
        assertEquals(phone.now, phone.state.lastSaved)
    }

    @Test
    fun `반쯤 올라간 파일은 쓰지 않고 온전한 것을 지우지 않는다`() = test {
        val phone = phone("a")
        phone.study()
        phone.backup.connect()
        repeat(2) { phone.backup.saveNow() }
        val good = drive.files.map { it.id }
        val saved = phone.state.lastSaved

        phone.now += Duration.ofHours(1)
        drive.cutNextTo = 500
        phone.backup.saveNow()
        assertEquals(Problem.OTHER, phone.state.problem)
        assertEquals(good, drive.files.map { it.id })
        assertEquals(saved, phone.state.lastSaved)

        // 확인하기 전에 앱이 꺼져 잘린 파일이 남은 경우
        drive.files += FakeDrive.Stored("half", drive.files.last().createdAt.plusSeconds(5), drive.files.last().content.copyOf(300), drive.files.last().about)
        phone.backup.loadChoices()
        assertFalse("half" in phone.state.choices!!.first.map { it.id })
        phone.restart()
        phone.backup.saveQuietly() // 아까 못 한 저장
        assertNull(phone.state.problem)
        assertEquals(3, drive.files.size)
        assertFalse("half" in drive.files.map { it.id })
    }

    @Test
    fun `망가진 파일로는 되돌리지 않고 휴대폰의 기록은 그대로다`() = test {
        val old = phone("old")
        old.study()
        old.backup.connect()
        val new = phone("new")
        new.study(DAY0 + 1)
        val before = new.everything()
        new.backup.connect()
        val saved = new.state.question!!.saved

        val stored = drive.files.single()
        val good = stored.content
        // 목록을 받은 뒤 내용이 망가짐
        val bad = good.copyOf().also { for (i in 200 until 400) it[i] = 0 }
        stored.content = bad
        new.backup.restore(saved)
        assertEquals(Problem.DAMAGED, new.state.problem)
        assertEquals(before, new.everything())
        assertNotNull(new.state.question) // 다시 고를 수 있다.

        // 받은 그대로이지만 안의 DB가 망가졌거나 표가 빠진 경우
        for ((name, spoil) in listOf<Pair<String, (File) -> Unit>>(
            "망가짐" to { it.writeBytes(ByteArray(5_000) { 7 }) },
            "빠진 표" to { file -> SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.execSQL("DROP TABLE word_memo") } },
        )) {
            val (zip, db) = File(base.cacheDir, "x.zip") to File(base.cacheDir, "x.db")
            zip.writeBytes(good)
            val info = BackupFile.extract(zip, db)
            spoil(db)
            BackupFile.write(info, db, zip)
            drive.files.clear()
            drive.files += FakeDrive.Stored("spoiled", stored.createdAt, zip.readBytes(), stored.about + ("sha256" to BackupFile.sha256(zip)))
            new.backup.loadChoices()
            new.backup.restore(new.state.choices!!.first.first { it.id == "spoiled" })
            assertTrue(name, new.state.problem in listOf(Problem.DAMAGED, Problem.OTHER))
            assertEquals(name, before, new.everything())
        }
    }

    @Test
    fun `두 휴대폰을 번갈아 쓰면 묻고, 고르기 전에는 올리지 않는다`() = test {
        val a = phone("a")
        a.study()
        a.backup.connect()
        val b = phone("b")
        b.study(DAY0 + 1)
        b.study(DAY0 + 2)
        b.backup.connect()
        val question = b.state.question!!
        assertEquals(a.store.startedWordIds().size, question.saved.words)
        assertEquals(b.store.startedWordIds().size, question.phone.words)
        assertEquals(noonOf(DAY0 + 2), question.phone.lastStudied)
        repeat(2) { b.backup.changed(); b.backup.saveQuietly(); b.backup.saveNow() }
        b.restart()
        b.backup.saveQuietly()
        assertEquals(1, drive.uploads)
        assertNotNull(b.state.question)

        // b의 기록을 쓰기로 함. a의 기록은 바로 지워지지 않는다.
        b.backup.keepPhone()
        assertNull(b.state.question)
        assertEquals(listOf("file-1", "file-2"), drive.files.map { it.id })

        // a는 다음에 올리려 할 때 b의 기록을 보고 묻는다.
        a.study(DAY0 + 3)
        val before = a.everything()
        a.backup.saveQuietly()
        assertEquals("file-2", a.state.question!!.saved.id)
        assertEquals(before, a.everything())
        a.backup.restore(a.state.question!!.saved)
        assertEquals(b.everything(), a.everything())
        a.study(DAY0 + 4)
        a.backup.saveQuietly()
        assertNull(a.state.question)
        assertEquals(3, drive.uploads)
    }

    @Test
    fun `기록이 빈 휴대폰은 드라이브를 덮지 못한다`() = test {
        val old = phone("old")
        old.study()
        old.backup.connect()
        val content = drive.files.single().content.copyOf()
        val empty = phone("empty")
        empty.backup.connect()
        repeat(2) { empty.backup.saveNow(); empty.backup.changed(); empty.backup.saveQuietly(); empty.restart() }
        empty.backup.saveNow()
        empty.backup.keepPhone() // 화면에는 없는 버튼이지만 불러도 올라가지 않는다.
        assertEquals(1, drive.uploads)
        assertTrue(content.contentEquals(drive.files.single().content))
        assertEquals(Problem.NOTHING_TO_SAVE, empty.state.problem)
    }

    @Test
    fun `덮기 전의 기록을 하나 남기고 다시 되돌릴 수 있다`() = test {
        val old = phone("old")
        old.study()
        old.backup.connect()
        val phone = phone("p")
        phone.study(DAY0 + 1)
        phone.study(DAY0 + 2)
        val mine = phone.everything()
        phone.backup.connect()
        phone.backup.restore(phone.state.question!!.saved)
        assertEquals(old.everything(), phone.everything())

        phone.backup.loadChoices()
        val kept = phone.state.choices!!.first.single { it.id == null }
        phone.backup.restore(kept)
        assertNull(phone.state.problem)
        assertEquals(mine, phone.everything())
        // 되돌린 기록이 다시 최근 것으로 저장된다.
        phone.backup.saveQuietly()
        assertNull(phone.state.question)
        assertEquals(kept.words, drive.files.last().about["words"]!!.toInt())
    }

    @Test
    fun `로그인이 만료되면 새 토큰으로 한 번 더 하고, 그래도 안 되면 다시 연결하게 한다`() = test {
        val phone = phone("a")
        phone.study()
        phone.backup.connect()
        drive.expired = 1
        phone.backup.saveNow()
        assertNull(phone.state.problem)
        assertEquals(listOf(FakeLogin.TOKEN), phone.login.forgotten)
        assertEquals(2, drive.uploads)

        drive.expired = 9
        phone.backup.changed()
        phone.backup.saveQuietly()
        assertEquals(Problem.LOGIN_EXPIRED, phone.state.problem)
        drive.expired = 0
        // 다시 허락이 필요해도 공부가 끝난 뒤에 로그인 화면을 띄우지 않는다.
        val screen = PendingIntent.getActivity(base, 0, Intent("x"), PendingIntent.FLAG_IMMUTABLE)
        phone.login.answer = Login.NeedsConsent(screen)
        phone.backup.saveQuietly()
        assertEquals(Problem.LOGIN_EXPIRED, phone.state.problem)
        assertNull(phone.state.consent)
        // 다시 연결을 누르면 그때 띄우고, 돌아오면 저장한다.
        phone.backup.connect()
        assertEquals(screen, phone.state.consent)
        phone.backup.consentShown()
        phone.login.answer = Login.Allowed("new")
        phone.backup.consented(Intent())
        assertNull(phone.state.problem)
        assertEquals(3, drive.uploads)
    }

    @Test
    fun `등록 전이거나 취소하면 연결 실패만 알린다`() = test {
        val phone = phone("a")
        phone.login.answer = Login.Failed
        phone.study()
        phone.backup.connect()
        assertEquals(Problem.CANNOT_CONNECT, phone.state.problem)
        assertFalse(phone.state.connected)
        phone.backup.changed()
        phone.backup.saveQuietly()
        assertEquals(0, drive.uploads)
        phone.restart()
        assertFalse(phone.state.connected)
    }

    @Test
    fun `더 새로운 앱의 형식이면 되돌리지 않고 덮지도 않는다`() = test {
        val new = phone("new")
        new.study()
        new.backup.connect()
        val stored = drive.files.single()
        for (key in listOf("format", "database")) {
            drive.files[0] = FakeDrive.Stored(stored.id, stored.createdAt, stored.content, stored.about + (key to "99"))
            val old = phone("old-$key")
            old.study(DAY0 + 1)
            val before = old.everything()
            old.backup.connect()
            val question = old.state.question!!
            assertEquals(Status.NEEDS_UPDATE, question.saved.status)
            old.backup.restore(question.saved)
            old.backup.keepPhone()
            old.backup.saveNow()
            assertEquals(before, old.everything())
            assertEquals(1, drive.uploads)
        }
    }

    @Test
    fun `옛 판에서 저장한 형식도 읽는다`() = test {
        // 0.2.0의 DB 구조로 만들고, 지금은 없는 항목이 있거나 나중에 더한 항목이 빠진 정보 파일
        val db = File(base.cacheDir, "old.db").also { it.delete() }
        ReleasedDatabase.create(db, "0.2.0")
        val zip = File(base.cacheDir, "old.zip")
        java.util.zip.ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(java.util.zip.ZipEntry("info.json"))
            it.write("""{"app":"0.2.0","savedAt":1000,"database":1,"edition":"trial","words":1,"device":"d","gone":[1]}""".toByteArray())
            it.putNextEntry(java.util.zip.ZipEntry("study.db"))
            it.write(db.readBytes())
        }
        val about = mapOf("format" to "1", "database" to "1", "savedAt" to "1000", "words" to "1", "edition" to "TRIAL", "device" to "d", "sha256" to BackupFile.sha256(zip))
        drive.files += FakeDrive.Stored("old", java.time.Instant.EPOCH, zip.readBytes(), about)
        val phone = phone("p")
        phone.settings.ratios.save(RatioAdjuster(StudyConfig()).adjust(null, DAY0) { emptyList() }!!)
        phone.backup.connect()
        phone.backup.restore(phone.state.question!!.saved)
        assertNull(phone.settings.ratios.load()) // 옛 판에는 비율이 없으니 처음부터
        assertNull("${phone.state}", phone.state.problem)
        assertEquals(7, phone.store.allStates().single().wordId)
        assertEquals("메모", phone.store.memo(7))
        assertEquals(DayRecord(20_000, 12, 60, finished = null), phone.store.day(20_000)) // 끝냈는지 적기 전의 날
        assertEquals(10, phone.settings.goalMinutes(DAY0)) // 없는 설정은 그대로
        assertTrue(phone.settings.effects)
    }

    @Test
    fun `시험판의 기록은 정식판에 넣지 않는다`() = test {
        val trial = phone("trial")
        trial.study()
        trial.backup.connect()
        val release = phone("release", Edition.RELEASE)
        release.backup.connect()
        assertNull(release.state.question)
        release.backup.loadChoices()
        val saved = release.state.choices!!.first.single()
        assertEquals(Status.OTHER_EDITION, saved.status)
        release.backup.restore(saved)
        assertTrue(release.store.allStates().isEmpty())
        // 정식판의 기록은 그대로 저장되고, 시험판 앱은 업데이트를 안내한다.
        release.study()
        release.backup.saveQuietly()
        assertEquals(2, drive.uploads)
        trial.backup.changed()
        trial.backup.saveQuietly()
        assertEquals(Status.NEEDS_UPDATE, trial.state.question!!.saved.status)
    }

    @Test
    fun `드라이브에 저장하던 휴대폰을 정식판으로 업데이트하면 시험판의 기록이 돌아오지도, 섞여 올라가지도 않는다`() = test {
        val phone = phone("a")
        phone.study()
        phone.backup.connect()
        phone.study(DAY0 + 1)
        phone.backup.saveQuietly()
        phone.study(DAY0 + 2) // 올리지 못한 공부가 남은 채로 업데이트한다.
        val trial = drive.files.toList()
        assertEquals(2, trial.size)
        val unsaved = phone.store.startedWordIds()

        phone.update()
        phone.backup.saveQuietly() // 앱을 열 때 하는 일
        assertTrue(phone.state.connected)
        assertNull(phone.state.question)
        assertNull(phone.state.problem)
        assertTrue(phone.store.startedWordIds().isEmpty())
        assertEquals(trial, drive.files) // 빈 기록도 시험판의 기록도 올리지 않는다.
        phone.backup.loadChoices()
        assertTrue(phone.state.choices!!.first.all { it.status == Status.OTHER_EDITION })
        for (saved in phone.state.choices!!.first) phone.backup.restore(saved)
        assertTrue(phone.store.allStates().isEmpty())

        phone.study(DAY0 + 3)
        val learned = phone.store.startedWordIds()
        assertTrue(learned.size < unsaved.size)
        phone.backup.saveQuietly()
        val release = drive.files.last()
        assertEquals(listOf("RELEASE", "${learned.size}"), listOf(release.about["edition"], release.about["words"]))

        // 새 휴대폰의 정식판에는 정식판의 기록만 들어간다.
        val new = phone("b", Edition.RELEASE)
        new.backup.connect()
        assertEquals(release.id, new.state.question!!.saved.id)
        new.backup.restore(new.state.question!!.saved)
        assertEquals(phone.everything(), new.everything())
        new.store.prepareFor(Edition.RELEASE)
        assertEquals(phone.everything(), new.everything())
    }

    @Test
    fun `연결을 끊으면 드라이브의 기록은 남고 더 올리지 않는다`() = test {
        val phone = phone("a")
        phone.study()
        phone.backup.connect()
        phone.backup.disconnect()
        phone.study(DAY0 + 1)
        phone.backup.saveQuietly()
        assertEquals(1, drive.files.size)
        assertFalse(phone.state.connected)
        // 같은 휴대폰에서 다시 연결하면 묻지 않고 이어서 저장한다.
        phone.backup.connect()
        assertNull(phone.state.question)
        assertEquals(2, drive.files.size)
    }

    @Test
    fun `토큰은 휴대폰과 저장 파일 어디에도 남지 않고 임시 파일은 지운다`() = test {
        val phone = phone("a")
        phone.study()
        phone.backup.connect()
        phone.backup.loadChoices()
        phone.backup.restore(phone.state.choices!!.first.first())
        val prefs = File(base.applicationInfo.dataDir).walk().filter { it.isFile }.toList()
        for (file in phone.savedFiles() + prefs) assertFalse(file.path, String(file.readBytes(), Charsets.ISO_8859_1).contains(FakeLogin.TOKEN))
        assertTrue(drive.files.none { it.about.values.any { value -> FakeLogin.TOKEN in value } })
        assertEquals(emptyList<File>(), phone.savedFiles().filter { it.name !in listOf("previous.zip", "study.db", "study.db-wal", "study.db-shm", "study.db.lck") })
        assertTrue(drive.files.all { file -> file.about.all { (k, v) -> (k + v).toByteArray().size <= 124 } }) // 드라이브 이름표의 길이 제한
    }

    @Test
    fun `기록이 많아도 빠짐없이 옮긴다`() = test {
        val old = phone("old")
        old.store.transaction {
            for (i in 1..5_500) old.store.addAnswer(AnswerLog(0, i.toLong(), DAY0 + i / 50, i % 200 + 1, QuestionType.KANA_WRITE, Stage.REVIEW_4, Rating.HARD, 9, 1, AnswerSource.STUDY, i % 3 == 0))
            for (id in 1..200) old.store.saveState(wordState(id, DAY0 + id))
            for (d in 0L..110) old.store.saveDay(DayRecord(DAY0 + d, 3, 60, finished = listOf(true, false, null)[(d % 3).toInt()]))
        }
        old.backup.connect()
        val new = phone("new")
        new.backup.connect()
        new.backup.restore(new.state.question!!.saved)
        assertEquals(old.everything(), new.everything())
        assertEquals(5_500, new.store.answers(0L..90_000L, AnswerSource.STUDY).size)
    }
}
