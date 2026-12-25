package io.github.ares_wjd.nihongo.backup

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import io.github.ares_wjd.nihongo.data.RoomStudyStore
import io.github.ares_wjd.nihongo.data.Settings
import io.github.ares_wjd.nihongo.data.StudyDatabase
import io.github.ares_wjd.nihongo.words.Edition
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.io.IOException
import java.time.Instant

/** 메모리에 있는 드라이브. 여러 휴대폰이 함께 쓴다. */
class FakeDrive : DriveFolder {
    class Stored(val id: String, val createdAt: Instant, var content: ByteArray, val about: Map<String, String>)

    val files = mutableListOf<Stored>()
    var offline = false

    /** 이 횟수만큼 로그인 만료로 답한다. */
    var expired = 0

    /** 다음에 올리는 파일이 이만큼만 올라간다. */
    var cutNextTo: Int? = null
    var uploads = 0
    private var clock = Instant.parse("2027-01-01T00:00:00Z")

    private fun reach() {
        if (offline) throw OfflineException(IOException("끊김"))
        if (expired > 0) { expired--; throw LoginExpiredException() }
    }

    override fun list(): List<DriveFile> { reach(); return files.map { DriveFile(it.id, it.createdAt, sha256(it.content), it.about) } }
    override fun upload(file: File, name: String, about: Map<String, String>): String {
        reach()
        clock = clock.plusSeconds(60)
        val content = file.readBytes().let { all -> cutNextTo?.let { all.copyOf(it) } ?: all }
        cutNextTo = null
        val id = "file-${++uploads}"
        files += Stored(id, clock, content, about)
        return id
    }
    override fun download(id: String, target: File) { reach(); target.writeBytes(files.single { it.id == id }.content) }
    override fun delete(id: String) { reach(); files.removeAll { it.id == id } }

    private fun sha256(bytes: ByteArray) = File.createTempFile("sha", null).run { writeBytes(bytes); BackupFile.sha256(this).also { delete() } }
}

class FakeLogin(var answer: Login = Login.Allowed(TOKEN)) : DriveLogin {
    val forgotten = mutableListOf<String>()
    override suspend fun authorize() = answer
    override fun result(data: Intent?) = answer
    override suspend fun forget(token: String) { forgotten += token }

    companion object { const val TOKEN = "secret-token-value" }
}

/** 저장 공간이 따로인 휴대폰 한 대. */
class Phone(base: Context, private val name: String, val drive: FakeDrive, edition: Edition = Edition.TRIAL) {
    var edition = edition
        private set
    private val root = File(base.cacheDir, "phones/$name").apply { mkdirs() }
    val context: Context = object : ContextWrapper(base) {
        override fun getApplicationContext() = this
        override fun getSharedPreferences(file: String, mode: Int) = super.getSharedPreferences("$name-$file", mode)
        override fun getFilesDir() = File(root, "files").apply { mkdirs() }
        override fun getCacheDir() = File(root, "cache").apply { mkdirs() }
        override fun getDatabasePath(file: String) = if (file.startsWith("/")) File(file) else File(root, "databases/$file").apply { parentFile!!.mkdirs() }
    }
    val login = FakeLogin()
    var now: Instant = Instant.parse("2027-01-04T10:00:00Z")
    var corrected = 0
    var store = openStore()
        private set
    var settings = Settings(context)
        private set
    var backup = create()
        private set

    private fun openStore() = RoomStudyStore(StudyDatabase.open(context)).also { it.prepareFor(edition) }

    private fun create() = Backup(
        context, Dispatchers.Unconfined, Dispatchers.Unconfined, { store }, { edition }, settings, login, { drive }, { now }, "0.3.0", afterRestore = { corrected++ },
    )

    /** 앱을 껐다가 다시 연다. */
    fun restart() {
        settings = Settings(context)
        backup = create()
    }

    /** 정식판으로 업데이트하고 다시 연다. */
    fun update() {
        edition = Edition.RELEASE
        store = openStore()
        restart()
    }

    val state get() = backup.state.value
    fun savedFiles(): List<File> = root.walk().filter { it.isFile }.toList()
}
