package io.github.ares_wjd.nihongo.backup

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.Instant
import kotlin.concurrent.thread

/** 드라이브에 보내는 요청의 모양. 문서대로 답하는 작은 서버로 시험한다. */
@RunWith(RobolectricTestRunner::class)
class GoogleDriveFolderTest {
    private class Request(val line: String, val headers: Map<String, String>, val body: ByteArray)

    private val seen = mutableListOf<Request>()
    private var answer: (Request) -> Triple<Int, Map<String, String>, ByteArray> = { Triple(200, emptyMap(), ByteArray(0)) }
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val base = "http://127.0.0.1:${server.localPort}"
    private val drive = GoogleDriveFolder("the-token", base)

    init {
        thread(isDaemon = true) { while (!server.isClosed) runCatching { server.accept().use(::reply) } }
    }

    @After
    fun close() = server.close()

    private fun InputStream.line() = buildString { while (true) { val c = read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) append(c.toChar()) } }

    private fun reply(socket: Socket) {
        val input = socket.getInputStream()
        val line = input.line()
        val headers = generateSequence { input.line().ifEmpty { null } }.associate { it.substringBefore(":").lowercase() to it.substringAfter(": ") }
        val body = ByteArray(headers["content-length"]?.toInt() ?: 0).also { java.io.DataInputStream(input).readFully(it) }
        val request = Request(line, headers, body).also { seen += it }
        val (code, extra, content) = answer(request)
        socket.getOutputStream().run {
            write(("HTTP/1.1 $code X\r\n" + extra.map { "${it.key}: ${it.value}\r\n" }.joinToString("") + "Content-Length: ${content.size}\r\nConnection: close\r\n\r\n").toByteArray())
            write(content)
            flush()
        }
    }

    private fun json(text: String, code: Int = 200) = Triple(code, emptyMap<String, String>(), text.toByteArray())

    @Test
    fun `앱 전용 폴더만, 여러 쪽을 이어서 읽는다`() {
        answer = {
            if ("pageToken" !in it.line) json("""{"nextPageToken":"n 1","files":[{"id":"a","createdTime":"2027-01-01T00:00:00.123Z","sha256Checksum":"ff","appProperties":{"words":"3"}}]}""")
            else json("""{"files":[{"id":"b","createdTime":"2027-01-02T00:00:00Z"}]}""")
        }
        assertEquals(
            listOf(DriveFile("a", Instant.parse("2027-01-01T00:00:00.123Z"), "ff", mapOf("words" to "3")), DriveFile("b", Instant.parse("2027-01-02T00:00:00Z"), null, emptyMap())),
            drive.list(),
        )
        assertTrue(seen.all { "spaces=appDataFolder" in it.line && it.headers["authorization"] == "Bearer the-token" })
        assertFalse(seen.any { "the-token" in it.line }) // 주소에는 토큰을 넣지 않는다.
        assertTrue("pageToken=n+1" in seen[1].line)
    }

    @Test
    fun `올릴 때는 주소를 받아 내용을 보낸다`() {
        val file = File.createTempFile("upload", ".zip").apply { writeBytes(ByteArray(300_000) { (it % 251).toByte() }) }
        answer = { if (it.line.startsWith("POST")) Triple(200, mapOf("Location" to "$base/session/1"), ByteArray(0)) else json("""{"id":"new"}""") }
        assertEquals("new", drive.upload(file, "n.zip", mapOf("format" to "1")))
        val (start, content) = seen
        assertTrue(start.line.startsWith("POST /upload/drive/v3/files?uploadType=resumable"))
        val meta = JSONObject(String(start.body))
        assertEquals("appDataFolder", meta.getJSONArray("parents").getString(0))
        assertEquals("1", meta.getJSONObject("appProperties").getString("format"))
        assertTrue(content.line.startsWith("PUT /session/1"))
        assertArrayEquals(file.readBytes(), content.body)
    }

    @Test
    fun `받기와 지우기`() {
        answer = { if (it.line.startsWith("GET")) json("내용") else json("", 204) }
        val target = File.createTempFile("down", null)
        drive.download("x/y", target)
        assertEquals("내용", target.readText())
        drive.delete("x")
        assertTrue(seen[0].line.startsWith("GET /drive/v3/files/x%2Fy?alt=media"))
        assertTrue(seen[1].line.startsWith("DELETE /drive/v3/files/x "))
    }

    @Test
    fun `만료, 거절, 다른 응답, 끊김을 가린다`() {
        answer = { json("{}", 401) }
        assertThrows(LoginExpiredException::class.java) { drive.list() }
        answer = { json("{}", 403) }
        assertThrows(IOException::class.java) { drive.list() }.let { assertFalse(it is OfflineException) }
        answer = { json("<html>") }
        assertThrows(IOException::class.java) { drive.list() }
        // 모르는 곳으로는 기록을 보내지 않는다.
        answer = { Triple(200, mapOf("Location" to "https://example.com/x"), ByteArray(0)) }
        assertThrows(IOException::class.java) { drive.upload(File.createTempFile("empty", null), "a", emptyMap()) }
        assertThrows(OfflineException::class.java) { GoogleDriveFolder("t", nobody()).list() }
    }
}

/** 아무도 듣지 않는 주소. 돌고 있는 가짜 서버를 닫는 방법은, 기다리던 스레드가 닫힌 뒤에도 한 번 답할 수 있어 쓰지 않는다. */
fun nobody(): String = "http://127.0.0.1:${ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }}"
