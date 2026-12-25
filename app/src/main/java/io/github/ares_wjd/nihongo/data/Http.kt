package io.github.ares_wjd.nihongo.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 업데이트를 확인하고 받을 때 쓰는 연결. 200이 아니면 예외. [reuse]면 끝까지 읽은 연결을 끊지 않아 같은 곳에서 여러 개를 받을 때 다시 연결하지 않는다. */
internal fun <T> httpGet(url: String, timeout: Int, reuse: Boolean = false, block: (HttpURLConnection) -> T): T {
    val connection = URL(url).openConnection() as HttpURLConnection
    var done = false
    try {
        connection.connectTimeout = timeout
        connection.readTimeout = timeout
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("응답 ${connection.responseCode}")
        return block(connection).also { done = true }
    } finally {
        if (!reuse || !done) connection.disconnect()
    }
}

/** 많아도 [limit]바이트까지 읽는다. 더 길면 예외. */
internal fun HttpURLConnection.readBytes(limit: Int, onProgress: (Int) -> Unit = {}): ByteArray = inputStream.use { input ->
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        out.write(buffer, 0, read)
        if (out.size() > limit) throw IOException("너무 김")
        onProgress(out.size())
    }
    out.toByteArray()
}
