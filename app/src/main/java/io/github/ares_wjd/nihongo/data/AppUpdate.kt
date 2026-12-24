package io.github.ares_wjd.nihongo.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class AppVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion) = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
    override fun toString() = "$major.$minor.$patch"

    companion object {
        /** v0.2.0, 0.2.0, 0.0.0-dev. 다른 형식이면 null. */
        fun parse(text: String): AppVersion? = "v?(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})(-.*)?".toRegex().matchEntire(text.trim())
            ?.destructured?.let { (a, b, c) -> AppVersion(a.toInt(), b.toInt(), c.toInt()) }
    }
}

data class Release(val version: AppVersion, val apkUrl: String, val size: Long)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState

    /** [progress]는 0~1. 크기를 모르면 null. */
    data class Downloading(val release: Release, val progress: Float?) : UpdateState
    data class Ready(val version: String, val apk: File) : UpdateState

    /** [release]가 있으면 내려받다가 실패한 것 */
    data class Failed(val release: Release?) : UpdateState
}

/** 앱에서 인터넷을 쓰는 유일한 곳. 설정에서 누를 때만 GitHub 최신 릴리스를 확인하고 APK를 받는다. */
class AppUpdate(private val context: Context, private val latestUrl: String = LATEST) {
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state = mutableState.asStateFlow()

    val installed: String = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"

    suspend fun check() {
        if (state.value is UpdateState.Checking || state.value is UpdateState.Downloading) return
        mutableState.value = UpdateState.Checking
        attempt(null) {
            val release = parse(open(latestUrl, 10_000).use { it.inputStream.bufferedReader().readText() })
            val current = AppVersion.parse(installed)
            when {
                current != null && release.version <= current -> UpdateState.UpToDate
                else -> downloaded()?.takeIf { it.version == "${release.version}" } ?: UpdateState.Available(release)
            }
        }
    }

    suspend fun download(release: Release) {
        if (state.value is UpdateState.Downloading) return
        mutableState.value = UpdateState.Downloading(release, 0f)
        attempt(release) {
            folder.mkdirs()
            folder.listFiles()?.forEach { it.delete() }
            val apk = File(folder, "nihongo.apk")
            open(release.apkUrl, 30_000).use { connection ->
                connection.inputStream.use { input -> apk.outputStream().use { copy(input, it, release) } }
            }
            if (release.size > 0 && apk.length() != release.size) throw IOException("크기가 다름")
            downloaded() ?: throw IOException("앱 파일이 아님")
        }
    }

    /**
     * 앱을 열 때 부른다. 설치 허용을 켜면 앱이 꺼지는 기기가 있으므로, 받아 둔 새 버전이 있으면 다시 받지 않고 설치부터 이어서 하게 한다.
     * 인터넷은 쓰지 않는다. 이미 설치했거나 온전하지 않은 파일은 지운다.
     */
    suspend fun findDownloaded() {
        if (state.value != UpdateState.Idle) return
        withContext(Dispatchers.IO) {
            val found = runCatching { downloaded() }.getOrNull()
            if (found != null) mutableState.compareAndSet(UpdateState.Idle, found) else if (state.value == UpdateState.Idle) folder.listFiles()?.forEach { it.delete() }
        }
    }

    private val folder = File(context.cacheDir, "updates")

    /** 받아 둔 파일이 이 앱의 더 새로운 버전이고 온전하면 돌려준다. 받다 만 파일은 앱 정보가 읽히지 않는다. */
    @Suppress("DEPRECATION")
    private fun downloaded(): UpdateState.Ready? {
        val apk = File(folder, "nihongo.apk").takeIf { it.exists() } ?: return null
        val packages = context.packageManager
        val info = packages.getPackageArchiveInfo(apk.path, 0) ?: return null
        val now = PackageInfoCompat.getLongVersionCode(packages.getPackageInfo(context.packageName, 0))
        return if (info.packageName == context.packageName && PackageInfoCompat.getLongVersionCode(info) > now) UpdateState.Ready(info.versionName ?: "새 버전", apk) else null
    }

    private fun copy(input: java.io.InputStream, output: java.io.OutputStream, release: Release) {
        val buffer = ByteArray(64 * 1024)
        var copied = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            copied += read
            mutableState.value = UpdateState.Downloading(release, if (release.size > 0) (copied.toFloat() / release.size).coerceAtMost(1f) else null)
        }
    }

    /** 인터넷이 없거나 응답 형식이 달라도 실패로만 알린다. 화면을 닫아도 끝까지 해서 "내려받는 중"에 멈추지 않는다. */
    private suspend fun attempt(release: Release?, block: () -> UpdateState) = withContext(Dispatchers.IO + NonCancellable) {
        mutableState.value = runCatching(block).getOrElse { UpdateState.Failed(release) }
    }

    private fun open(url: String, timeout: Int): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = timeout
        connection.readTimeout = timeout
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            throw IOException("응답 ${connection.responseCode}")
        }
        return connection
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T = try { block(this) } finally { disconnect() }

    /** 설치 화면. 이 앱의 설치를 허용하지 않았으면 그 설정 화면을 먼저 연다. */
    fun installIntent(apk: File): Intent {
        if (!context.packageManager.canRequestPackageInstalls()) {
            return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    companion object {
        const val LATEST = "https://api.github.com/repos/Ares-wjd/nihongo/releases/latest"

        /** 버전이나 APK가 없으면 예외. */
        fun parse(json: String): Release {
            val release = JSONObject(json)
            val version = AppVersion.parse(release.getString("tag_name")) ?: throw IOException("모르는 버전 형식")
            val assets = release.getJSONArray("assets")
            val apk = (0 until assets.length()).map(assets::getJSONObject).firstOrNull { it.getString("name").endsWith(".apk") } ?: throw IOException("APK가 없음")
            val url = apk.getString("browser_download_url")
            if (!url.startsWith("https://")) throw IOException("모르는 주소")
            return Release(version, url, apk.optLong("size", 0))
        }
    }
}
