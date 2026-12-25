package io.github.ares_wjd.nihongo.data

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.backup.nobody
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class AppUpdateTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val apk = ByteArray(200_000) { it.toByte() }
    private var body = ""
    private var status = 200
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val base = "http://127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) runCatching { server.accept().use(::reply) }
        }
    }

    /** 한 요청에 한 번 답하고 끊는 작은 서버. */
    private fun reply(socket: Socket) {
        val lines = generateSequence(socket.getInputStream().bufferedReader()::readLine).takeWhile { it.isNotEmpty() }.toList()
        val (code, content) = when (lines.first().split(" ")[1]) {
            "/latest" -> status to body.toByteArray()
            "/app.apk" -> 200 to apk
            else -> 404 to ByteArray(0)
        }
        socket.getOutputStream().run {
            write("HTTP/1.1 $code X\r\nContent-Length: ${content.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(content)
            flush()
        }
    }

    private val update = AppUpdate(context, "$base/latest")

    @After
    fun stop() = server.close()

    private fun json(tag: String, size: Long = apk.size.toLong()) =
        """{"tag_name":"$tag","assets":[{"name":"notes.txt","browser_download_url":"https://x/n"},{"name":"nihongo-$tag.apk","size":$size,"browser_download_url":"https://github.com/a.apk"}]}"""

    private fun install(version: String) {
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).versionName = version
    }

    /** 받은 파일에서 읽힐 앱 정보. */
    private fun archive(version: String, code: Int, name: String = context.packageName) {
        val info = android.content.pm.PackageInfo().apply { packageName = name; versionName = version; versionCode = code }
        shadowOf(context.packageManager).setPackageArchiveInfo(file.path, info)
    }
    private val file get() = java.io.File(context.cacheDir, "updates/nihongo.apk")

    private fun check(json: String, version: String = "0.1.0", address: String = base): UpdateState {
        install(version)
        body = json
        return AppUpdate(context, "$address/latest").let { runBlocking { it.check() }; it.state.value }
    }

    @Test
    fun `새 버전과 최신을 가린다`() {
        assertEquals("0.2.0", (check(json("v0.2.0")) as UpdateState.Available).release.version.toString())
        assertEquals(UpdateState.UpToDate, check(json("v0.2.0"), "0.2.0"))
        assertEquals(UpdateState.UpToDate, check(json("v0.2.0"), "0.10.0"))
        assertTrue(check(json("v0.10.0"), "0.9.9") is UpdateState.Available)
        // 셋째 숫자는 단어 자료의 번호라, 그것만 다르면 앱은 최신이다.
        assertEquals(UpdateState.UpToDate, check(json("v0.4.9"), "0.4.2"))
        assertTrue(check(json("v0.5.2"), "0.4.9") is UpdateState.Available)
        assertTrue(check(json("v1.0.2"), "0.9.9") is UpdateState.Available)
    }

    @Test
    fun `실패하거나 응답 형식이 달라도 꺼지지 않는다`() {
        for (bad in listOf("", "<html>", "[]", "{}", """{"tag_name":"dev-latest","assets":[]}""", """{"tag_name":"v0.2.0","assets":[]}""", """{"tag_name":"v0.2.0"}""")) {
            assertEquals(bad, UpdateState.Failed(null), check(bad))
        }
        status = 404
        assertEquals(UpdateState.Failed(null), check(json("v0.2.0")))
        assertEquals(UpdateState.Failed(null), check(json("v0.2.0"), address = nobody()))
    }

    @Test
    fun `내려받고 크기를 확인한다`() {
        archive("0.2.0", 9)
        val release = Release(AppVersion(0, 2, 0), "$base/app.apk", apk.size.toLong())
        runBlocking { update.download(release) }
        val ready = update.state.value as UpdateState.Ready
        assertArrayEquals(apk, ready.apk.readBytes())

        runBlocking { update.download(release.copy(size = 5)) }
        assertTrue(update.state.value is UpdateState.Failed)
        runBlocking { update.download(release.copy(apkUrl = "$base/none")) }
        assertEquals("다시 시도하면 같은 것을 받는다", "$base/none", (update.state.value as UpdateState.Failed).release!!.apkUrl)
    }

    @Test
    fun `내려받는 중에 화면을 닫아도 멈춘 채 남지 않는다`() = runBlocking {
        archive("0.2.0", 9)
        val job = launch(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { update.download(Release(AppVersion(0, 2, 0), "$base/app.apk", apk.size.toLong())) }
        job.cancelAndJoin()
        assertTrue(update.state.value is UpdateState.Ready)
    }

    @Test
    fun `설치를 허용하지 않았으면 그 설정부터 연다`() {
        archive("0.2.0", 9)
        val release = Release(AppVersion(0, 2, 0), "$base/app.apk", apk.size.toLong())
        runBlocking { update.download(release) }
        val file = (update.state.value as UpdateState.Ready).apk
        shadowOf(context.packageManager).setCanRequestPackageInstalls(false)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, update.installIntent(file).action)
        shadowOf(context.packageManager).setCanRequestPackageInstalls(true)
        val intent = update.installIntent(file)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("content", intent.data!!.scheme)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    private fun reopen() = AppUpdate(context, "$base/latest").also { runBlocking { it.findDownloaded() } }.state.value

    @Test
    fun `받은 뒤 앱이 꺼져도 다시 열면 바로 설치할 수 있다`() {
        archive("0.2.0", 9)
        runBlocking { update.download(Release(AppVersion(0, 2, 0), "$base/app.apk", apk.size.toLong())) }
        server.close() // 다시 받지 않는다.
        val ready = reopen() as UpdateState.Ready
        assertEquals("0.2.0", ready.version)
        assertArrayEquals(apk, ready.apk.readBytes())
    }

    @Test
    fun `설치가 끝났거나 온전하지 않은 파일은 지운다`() {
        fun leave() = file.run { parentFile!!.mkdirs(); writeBytes(apk) }
        leave()
        archive("0.2.0", 0) // 지금 버전과 같거나 낮다.
        assertEquals(UpdateState.Idle, reopen())
        assertTrue(!file.exists())
        leave()
        archive("0.2.0", 9, name = "other.app")
        assertEquals(UpdateState.Idle, reopen())
        assertTrue(!file.exists())
        leave()
        shadowOf(context.packageManager).setPackageArchiveInfo(file.path, null) // 받다 만 파일은 읽히지 않는다.
        assertEquals(UpdateState.Idle, reopen())
        assertTrue(!file.exists())
    }

    @Test
    fun `받아 둔 것이 최신이면 확인해도 다시 받지 않고, 더 새 버전이 있으면 받게 한다`() {
        archive("0.2.0", 9)
        file.run { parentFile!!.mkdirs(); writeBytes(apk) }
        assertTrue(check(json("v0.2.0")) is UpdateState.Ready)
        assertTrue(check(json("v0.3.0")) is UpdateState.Available)
    }

    @Test
    fun `버전과 주소 읽기`() {
        assertEquals(AppVersion(0, 0, 0), AppVersion.parse("0.0.0-dev"))
        assertNull(AppVersion.parse("dev-latest"))
        assertTrue(AppVersion.parse("v1.2.10")!! > AppVersion.parse("1.2.9")!!)
        assertThrows(Exception::class.java) { AppUpdate.parse(json("v0.2.0").replace("https://github.com", "http://github.com")) }
    }
}
