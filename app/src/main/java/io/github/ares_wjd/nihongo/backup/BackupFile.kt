package io.github.ares_wjd.nihongo.backup

import io.github.ares_wjd.nihongo.words.Edition
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** 저장한 기록이 어떤 것인지. 새 항목을 더할 때는 기본값을 두어 옛 파일도 읽히게 한다. */
@Serializable
data class BackupInfo(
    /** 파일 형식 번호. 옛 앱이 읽을 수 없게 바뀔 때만 올린다. */
    val format: Int = FORMAT,
    val app: String,
    /** 저장한 시각(밀리초) */
    val savedAt: Long,
    /** 기록 DB의 버전. 더 옛 버전은 앱이 옮겨서 읽는다. */
    val database: Int,
    val edition: Edition,
    /** 배운 단어 수 */
    val words: Int,
    /** 저장한 휴대폰. 앱을 설치할 때마다 새로 정하는 임의의 글자이고 기기 정보가 아니다. */
    val device: String,
    val settings: Map<String, String> = emptyMap(),
) {
    companion object {
        const val FORMAT = 1
    }
}

/** 파일이 온전하지 않다. */
class DamagedBackup(message: String) : IOException(message)

/** 기록 DB와 설정을 한 파일(zip)로 묶고 푼다. */
object BackupFile {
    private const val INFO = "info.json"
    private const val DATABASE = "study.db"
    private val json = Json { ignoreUnknownKeys = true }

    fun write(info: BackupInfo, database: File, target: File) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(INFO))
            zip.write(json.encodeToString(info).toByteArray())
            zip.putNextEntry(ZipEntry(DATABASE))
            database.inputStream().use { it.copyTo(zip) }
        }
    }

    fun readInfo(file: File): BackupInfo = open(file) { zip -> info(zip) }

    /** [database]에 기록 DB를 푼다. DB가 온전한지는 열 때 확인한다. */
    fun extract(file: File, database: File): BackupInfo = open(file) { zip ->
        val entry = zip.getEntry(DATABASE) ?: throw DamagedBackup("기록이 없음")
        zip.getInputStream(entry).use { input -> database.outputStream().use { input.copyTo(it) } }
        info(zip)
    }

    private fun info(zip: ZipFile): BackupInfo {
        val entry = zip.getEntry(INFO) ?: throw DamagedBackup("정보가 없음")
        return json.decodeFromString(zip.getInputStream(entry).use { it.readBytes() }.decodeToString())
    }

    private fun <T> open(file: File, block: (ZipFile) -> T): T = try {
        ZipFile(file).use(block)
    } catch (e: IOException) {
        throw e as? DamagedBackup ?: DamagedBackup("압축 파일이 망가짐")
    } catch (_: SerializationException) {
        throw DamagedBackup("정보를 읽을 수 없음")
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
