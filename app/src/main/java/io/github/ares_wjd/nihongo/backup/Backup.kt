package io.github.ares_wjd.nihongo.backup

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.ares_wjd.nihongo.data.RoomStudyStore
import io.github.ares_wjd.nihongo.data.Settings
import io.github.ares_wjd.nihongo.data.StudyDatabase
import io.github.ares_wjd.nihongo.words.Edition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID

/** 저장된 기록 하나. [id]가 null이면 되돌리기 전에 이 휴대폰에 남겨 둔 것. */
data class SavedRecord(val id: String?, val savedAt: Instant, val words: Int, val status: Status) {
    enum class Status {
        USABLE,

        /** 더 새로운 앱에서 저장했다. */
        NEEDS_UPDATE,

        /** 시험판의 기록이라 정식판에 넣을 수 없다. */
        OTHER_EDITION,
    }
}

/** 지금 휴대폰의 기록. [lastStudied]는 마지막으로 답한 시각 */
data class PhoneRecord(val lastStudied: Instant?, val words: Int)

/** 드라이브에 다른 휴대폰의 기록이 있어 사용자가 골라야 한다. */
data class Question(val saved: SavedRecord, val phone: PhoneRecord)

enum class Work { CONNECTING, SAVING, LOADING, RESTORING }

enum class Problem {
    /** 연결하지 못함(등록 전, 구글 서비스 없음, 취소) */
    CANNOT_CONNECT,
    LOGIN_EXPIRED,
    OFFLINE,

    /** 되돌리려는 파일이 망가짐 */
    DAMAGED,
    NOTHING_TO_SAVE,
    OTHER,
}

data class BackupState(
    val connected: Boolean,
    val lastSaved: Instant?,
    val work: Work? = null,
    val problem: Problem? = null,
    /** 열어야 할 구글 허락 화면 */
    val consent: PendingIntent? = null,
    val question: Question? = null,
    /** 되돌리기를 눌렀을 때 고를 수 있는 것과 지금 기록 */
    val choices: Pair<List<SavedRecord>, PhoneRecord>? = null,
    /** 방금 되돌렸는지 */
    val restored: Boolean = false,
)

/**
 * 학습 기록을 구글 드라이브의 앱 전용 폴더에 저장하고 되돌린다.
 *
 * 지키는 것
 * - 학습을 막지 않는다. 저장하지 못하면 표시만 남기고 다음에 앱을 열 때 다시 한다.
 * - 묻지 않고 덮지 않는다. 드라이브의 최근 기록이 이 휴대폰이 저장하거나 되돌린 것이 아니면 [Question]으로 묻고, 고를 때까지 올리지 않는다.
 * - 배운 단어가 없는 휴대폰은 올리지 않는다.
 * - 새 파일을 다시 읽어 온전한지 확인한 뒤에만 오래된 것을 지운다.
 */
class Backup(
    private val context: Context,
    private val worker: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
    private val store: () -> RoomStudyStore,
    private val edition: () -> Edition,
    private val settings: Settings,
    private val login: DriveLogin,
    private val open: (token: String) -> DriveFolder,
    private val now: () -> Instant,
    private val appVersion: String,
    /** 되돌린 뒤 지금 단어 파일의 정정을 다시 적용한다. */
    private val afterRestore: () -> Unit,
) {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val folder = File(context.filesDir, "backup")

    /** 되돌리기 직전의 기록. 하나만 둔다. */
    private val previous = File(folder, "previous.zip")

    private val device: String
        get() = prefs.getString("device", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("device", it).apply() }

    /** 이 휴대폰의 기록이 이어받은 드라이브 파일. */
    private var base: String?
        get() = prefs.getString("base", null)
        set(value) = prefs.edit().putString("base", value).apply()

    private var pending: Boolean
        get() = prefs.getBoolean("pending", false)
        set(value) = prefs.edit().putBoolean("pending", value).apply()

    private val mutableState = MutableStateFlow(
        BackupState(connected = prefs.getBoolean("connected", false), lastSaved = prefs.getLong("lastSaved", 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)),
    )
    val state = mutableState.asStateFlow()

    // ---- 화면이 부르는 것

    suspend fun connect() = work(Work.CONNECTING) { connected(login.authorize()) }

    /** 허락 화면에서 돌아왔을 때. */
    suspend fun consented(data: Intent?) = work(Work.CONNECTING) { connected(login.result(data)) }

    fun consentShown() = mutableState.update { it.copy(consent = null) }

    private suspend fun connected(result: Login) {
        when (result) {
            Login.Failed -> fail(Problem.CANNOT_CONNECT)
            is Login.NeedsConsent -> mutableState.update { it.copy(consent = result.screen) }
            is Login.Allowed -> {
                prefs.edit().putBoolean("connected", true).apply()
                mutableState.update { it.copy(connected = true) }
                token = result.token
                pending = true
                save(open(result.token), explicit = false)
            }
        }
    }

    /** 이 휴대폰에서만 연결을 끊는다. 드라이브의 기록은 지우지 않는다. */
    suspend fun disconnect() = mutex.withLock {
        prefs.edit().remove("connected").remove("base").remove("lastSaved").remove("pending").apply()
        mutableState.value = BackupState(connected = false, lastSaved = null)
    }

    /** 공부를 시작하면 올릴 것이 생긴 것으로 적어 둔다. 중간에 앱이 꺼져도 다음에 열 때 올린다. */
    fun changed() {
        if (state.value.connected) pending = true
    }

    /** 공부를 마쳤거나 앱을 열었을 때. 조용히 하고, 올릴 것이 없거나 연결하지 않았으면 아무것도 하지 않는다. */
    suspend fun saveQuietly() {
        if (!state.value.connected || !pending || state.value.question != null) return
        work(Work.SAVING) { drive()?.let { save(it, explicit = false) } }
    }

    suspend fun saveNow() = work(Work.SAVING) {
        pending = true
        drive()?.let { save(it, explicit = true) }
    }

    /** 다른 휴대폰의 기록 대신 이 휴대폰의 기록을 쓰기로 골랐다. 드라이브의 기록은 최근 3개 안에 남는다. */
    suspend fun keepPhone() = work(Work.SAVING) {
        val asked = state.value.question ?: return@work
        if (asked.saved.status == SavedRecord.Status.NEEDS_UPDATE) return@work
        val drive = drive() ?: return@work
        base = asked.saved.id
        mutableState.update { it.copy(question = null) }
        save(drive, explicit = true)
    }

    suspend fun loadChoices() = work(Work.LOADING) {
        val drive = drive() ?: return@work
        val saved = complete(drive).map(::record) + listOfNotNull(localRecord())
        mutableState.update { it.copy(choices = saved to phone()) }
    }

    fun closeChoices() = mutableState.update { it.copy(choices = null, restored = false) }

    /** 사용자가 "이어서 할게요"를 누른 기록으로 바꾼다. 온전한지 확인하기 전에는 휴대폰의 기록을 건드리지 않는다. */
    suspend fun restore(saved: SavedRecord) = work(Work.RESTORING) {
        if (saved.status != SavedRecord.Status.USABLE) return@work
        val zip = temporary("restore.zip")
        val database = context.getDatabasePath("restore.db").also(::clean)
        try {
            var latest: String? = null
            if (saved.id == null) {
                previous.copyTo(zip, overwrite = true)
            } else {
                val drive = drive() ?: return@work
                val files = complete(drive)
                val file = files.firstOrNull { it.id == saved.id } ?: throw DamagedBackup("파일이 없어짐")
                latest = files.first().id
                drive.download(file.id, zip)
                if (BackupFile.sha256(zip) != file.about["sha256"]) throw DamagedBackup("내용이 다름")
            }
            val info = BackupFile.extract(zip, database)
            if (statusOf(info.format, info.database, info.edition) != SavedRecord.Status.USABLE) throw DamagedBackup("쓸 수 없는 형식")

            withContext(worker) {
                // 옛 판의 기록이면 여기서 지금 구조로 옮겨진다.
                val opened = StudyDatabase.openCopy(context, database)
                try {
                    if (phoneRecord().words > 0) keepPrevious()
                    store().replaceWith(opened)
                } finally {
                    opened.close()
                }
                settings.import(info.settings)
                afterRestore()
            }
            if (latest != null) base = latest
            // 최근 것이 아닌 기록으로 되돌렸으면 다음에 올려서 최근 것이 되게 한다.
            pending = saved.id == null || saved.id != latest
            mutableState.update { it.copy(question = null, choices = null, restored = true, lastSaved = if (saved.id == null) it.lastSaved else saved.savedAt) }
            saved.id?.let { prefs.edit().putLong("lastSaved", saved.savedAt.toEpochMilli()).apply() }
        } finally {
            zip.delete()
            clean(database)
        }
    }

    // ---- 저장

    private suspend fun save(drive: DriveFolder, explicit: Boolean) {
        val files = complete(drive)
        val latest = files.firstOrNull { statusOf(it) != SavedRecord.Status.OTHER_EDITION }
        val phone = phone()
        if (latest != null && latest.id != base && latest.about["device"] != device) {
            mutableState.update { it.copy(question = Question(record(latest), phone)) }
            return
        }
        if (phone.words == 0) {
            pending = false
            if (explicit) fail(Problem.NOTHING_TO_SAVE)
            return
        }

        val zip = temporary("save.zip")
        val check = temporary("check.zip")
        try {
            val info = withContext(worker) { pack(zip) }
            val hash = BackupFile.sha256(zip)
            val about = mapOf(
                "format" to "${info.format}", "database" to "${info.database}", "savedAt" to "${info.savedAt}", "words" to "${info.words}",
                "edition" to info.edition.name, "device" to info.device, "app" to info.app.take(40), "sha256" to hash,
            )
            val id = drive.upload(zip, "nihongo-${info.savedAt}.zip", about)
            drive.download(id, check)
            if (BackupFile.sha256(check) != hash) {
                runCatching { drive.delete(id) }
                throw IOException("올린 내용이 다름")
            }
            base = id
            pending = false
            val savedAt = Instant.ofEpochMilli(info.savedAt)
            prefs.edit().putLong("lastSaved", info.savedAt).apply()
            mutableState.update { it.copy(lastSaved = savedAt) }
            removeOld(drive, id)
        } finally {
            zip.delete()
            check.delete()
        }
    }

    /** 방금 확인한 [saved]를 넣어 최근 3개만 남긴다. 지우지 못해도 저장은 된 것이다. */
    private fun removeOld(drive: DriveFolder, saved: String) {
        runCatching {
            val all = drive.list()
            val good = all.filter(::isComplete).sortedWith(compareBy({ it.id != saved }, { -it.createdAt.toEpochMilli() }))
            val old = good.drop(KEEP) + all.filterNot(::isComplete)
            old.forEach { drive.delete(it.id) }
        }
    }

    /** 온전히 올라간 파일. 최근 것부터. */
    private fun complete(drive: DriveFolder) = drive.list().filter(::isComplete).sortedByDescending { it.createdAt }

    /** 드라이브가 받은 내용과 올릴 때의 내용이 같은지. */
    private fun isComplete(file: DriveFile) = file.sha256 != null && file.sha256 == file.about["sha256"] && file.about["savedAt"]?.toLongOrNull() != null

    private fun statusOf(file: DriveFile) = statusOf(
        file.about["format"]?.toIntOrNull() ?: Int.MAX_VALUE, file.about["database"]?.toIntOrNull() ?: Int.MAX_VALUE,
        Edition.entries.firstOrNull { it.name == file.about["edition"] },
    )

    private fun statusOf(format: Int, database: Int, saved: Edition?): SavedRecord.Status = when {
        format > BackupInfo.FORMAT || database > StudyDatabase.VERSION || (saved == Edition.RELEASE && edition() == Edition.TRIAL) || saved == null -> SavedRecord.Status.NEEDS_UPDATE
        saved == Edition.TRIAL && edition() == Edition.RELEASE -> SavedRecord.Status.OTHER_EDITION
        else -> SavedRecord.Status.USABLE
    }

    private fun record(file: DriveFile) =
        SavedRecord(file.id, Instant.ofEpochMilli(file.about.getValue("savedAt").toLong()), file.about["words"]?.toIntOrNull() ?: 0, statusOf(file))

    private fun localRecord(): SavedRecord? = runCatching {
        BackupFile.readInfo(previous.takeIf { it.exists() } ?: return null).let { SavedRecord(null, Instant.ofEpochMilli(it.savedAt), it.words, statusOf(it.format, it.database, it.edition)) }
    }.getOrNull()

    // ---- 휴대폰의 기록. worker에서만 부른다.

    private suspend fun phone() = withContext(worker) { phoneRecord() }

    private fun phoneRecord() = PhoneRecord(store().lastAnsweredAt()?.let(Instant::ofEpochMilli), store().startedWordIds().size)

    private fun pack(target: File): BackupInfo {
        val copy = temporary("copy.db")
        try {
            store().copyTo(copy)
            val info = BackupInfo(
                app = appVersion, savedAt = now().toEpochMilli(), database = StudyDatabase.VERSION, edition = edition(),
                words = phoneRecord().words, device = device, settings = settings.export(),
            )
            BackupFile.write(info, copy, target)
            return info
        } finally {
            clean(copy)
        }
    }

    private fun keepPrevious() {
        folder.mkdirs()
        val writing = File(folder, "previous.tmp")
        pack(writing)
        BackupFile.readInfo(writing)
        if (!writing.renameTo(previous)) throw IOException("휴대폰의 기록을 남기지 못함")
    }

    private fun temporary(name: String) = File(File(context.cacheDir, "backup").apply { mkdirs() }, name).also(::clean)

    private fun clean(database: File) = run {
        listOf("", "-wal", "-shm", "-journal").forEach { File(database.path + it).delete() }
        File(context.cacheDir, "${database.name}.lck").delete() // Room이 만드는 잠금 파일
        Unit
    }

    // ---- 공통

    private var token: String? = null

    private suspend fun drive(): DriveFolder? = when (val result = login.authorize()) {
        is Login.Allowed -> { token = result.token; open(result.token) }
        // 공부하던 사람에게 로그인 화면을 띄우지 않는다. 설정에서 다시 연결하게 한다.
        is Login.NeedsConsent -> null.also { fail(Problem.LOGIN_EXPIRED) }
        // 오프라인일 때도 실패하므로 만료로 단정하지 않는다.
        Login.Failed -> null.also { fail(Problem.OFFLINE) }
    }

    private fun fail(problem: Problem) = mutableState.update { it.copy(problem = problem) }

    /** 한 번에 하나씩. 어떤 실패도 밖으로 내보내지 않는다. */
    private suspend fun work(kind: Work, block: suspend () -> Unit) = mutex.withLock {
        mutableState.update { it.copy(work = kind, problem = null, restored = false) }
        try {
            withContext(io) {
                try {
                    block()
                } catch (_: LoginExpiredException) {
                    // 기기에 남아 있던 토큰이 만료됐을 수 있으므로 버리고 한 번만 다시 한다.
                    token?.let { login.forget(it) }
                    block()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: LoginExpiredException) {
            fail(Problem.LOGIN_EXPIRED)
        } catch (_: OfflineException) {
            fail(Problem.OFFLINE)
        } catch (_: DamagedBackup) {
            fail(Problem.DAMAGED)
        } catch (_: Exception) {
            fail(Problem.OTHER)
        } finally {
            mutableState.update { it.copy(work = null) }
        }
    }

    private companion object {
        const val KEEP = 3
    }
}
