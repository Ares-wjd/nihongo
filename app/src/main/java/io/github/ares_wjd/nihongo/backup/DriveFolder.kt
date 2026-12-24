package io.github.ares_wjd.nihongo.backup

import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant

/** 드라이브에 있는 파일 하나. [about]은 올릴 때 붙인 이름표, [sha256]은 드라이브가 받은 내용으로 계산한 값. */
data class DriveFile(val id: String, val createdAt: Instant, val sha256: String?, val about: Map<String, String>)

/** 앱 전용 폴더. 다른 앱과 드라이브 화면에는 보이지 않는다. 메인 스레드에서 부르지 않는다. */
interface DriveFolder {
    fun list(): List<DriveFile>

    /** 끝까지 올라가야 파일이 생긴다. 새 파일의 번호를 돌려준다. */
    fun upload(file: File, name: String, about: Map<String, String>): String
    fun download(id: String, target: File)
    fun delete(id: String)
}

/** 인터넷에 연결되지 않았거나 끊겼다. */
class OfflineException(cause: Throwable) : IOException(cause)

/** 로그인이 만료되었거나 권한이 없다. */
class LoginExpiredException : IOException("로그인 만료")

/** 구글 드라이브 REST API v3. [token]은 메모리에만 있고 기록하지 않는다. */
class GoogleDriveFolder(private val token: String, private val base: String = "https://www.googleapis.com") : DriveFolder {
    override fun list(): List<DriveFile> = parsing {
        val fields = "nextPageToken,files(id,createdTime,sha256Checksum,appProperties)"
        val files = mutableListOf<DriveFile>()
        var page: String? = null
        do {
            val query = "spaces=appDataFolder&pageSize=100&fields=${encode(fields)}" + (page?.let { "&pageToken=${encode(it)}" } ?: "")
            val answer = JSONObject(call("GET", "$base/drive/v3/files?$query") { it.inputStream.readText() })
            val found = answer.getJSONArray("files")
            for (i in 0 until found.length()) files += read(found.getJSONObject(i))
            page = answer.optString("nextPageToken").ifEmpty { null }
        } while (page != null)
        files
    }

    private fun read(file: JSONObject): DriveFile {
        val about = file.optJSONObject("appProperties")
        return DriveFile(
            id = file.getString("id"),
            createdAt = Instant.parse(file.getString("createdTime")),
            sha256 = file.optString("sha256Checksum").ifEmpty { null },
            about = about?.keys()?.asSequence()?.associateWith { about.getString(it) }.orEmpty(),
        )
    }

    /** 크기 제한이 없는 이어 올리기 방식. 먼저 이름표를 보내 올릴 주소를 받고, 그 주소에 내용을 보낸다. */
    override fun upload(file: File, name: String, about: Map<String, String>): String {
        val body = JSONObject(mapOf("name" to name, "parents" to org.json.JSONArray(listOf("appDataFolder")), "appProperties" to JSONObject(about))).toString()
        val address = call("POST", "$base/upload/drive/v3/files?uploadType=resumable&fields=id", { connection ->
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.setRequestProperty("X-Upload-Content-Type", TYPE)
            connection.setRequestProperty("X-Upload-Content-Length", file.length().toString())
            send(connection, body.toByteArray().inputStream(), body.toByteArray().size.toLong())
        }) { it.getHeaderField("Location") ?: throw IOException("올릴 주소가 없음") }
        // 받은 주소로는 구글 서버에만 보낸다.
        if (URL(address).host != URL(base).host) throw IOException("모르는 주소")
        return parsing { JSONObject(call("PUT", address, { connection ->
            connection.setRequestProperty("Content-Type", TYPE)
            send(connection, file.inputStream(), file.length())
        }) { it.inputStream.readText() }).getString("id") }
    }

    override fun download(id: String, target: File) {
        call("GET", "$base/drive/v3/files/${encode(id)}?alt=media") { connection ->
            connection.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
        }
    }

    override fun delete(id: String) {
        call("DELETE", "$base/drive/v3/files/${encode(id)}") { }
    }

    private fun send(connection: HttpURLConnection, content: java.io.InputStream, size: Long) {
        connection.doOutput = true
        connection.setFixedLengthStreamingMode(size)
        content.use { input -> connection.outputStream.use { input.copyTo(it) } }
    }

    private fun <T> call(method: String, url: String, prepare: (HttpURLConnection) -> Unit = {}, read: (HttpURLConnection) -> T): T {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("Authorization", "Bearer $token")
            val code = try {
                prepare(connection)
                connection.responseCode
            } catch (e: IOException) {
                throw OfflineException(e)
            }
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED) throw LoginExpiredException()
            if (code !in 200..299) throw IOException("드라이브 응답 $code")
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private inline fun <T> parsing(block: () -> T): T = try { block() } catch (e: JSONException) { throw IOException("모르는 응답 형식", e) }
    private fun java.io.InputStream.readText() = bufferedReader().use { it.readText() }
    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")

    private companion object {
        const val TYPE = "application/zip"
    }
}
