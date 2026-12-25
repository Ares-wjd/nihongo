package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.words.Edition
import io.github.ares_wjd.nihongo.words.WordManifest
import io.github.ares_wjd.nihongo.words.WordPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface WordUpdateState {
    data object Idle : WordUpdateState
    data object Checking : WordUpdateState
    data object UpToDate : WordUpdateState
    data class Downloading(val progress: Float) : WordUpdateState

    /** 다 받아 확인했다. 하던 공부가 끝나면 바뀐다. */
    data object Waiting : WordUpdateState
    data class Changed(val words: Int) : WordUpdateState

    /** 이 앱이 모르는 형식이라 앱부터 업데이트해야 한다. */
    data object NeedsApp : WordUpdateState
    data object Failed : WordUpdateState
}

/** 단어만 따로 받기. 설정에서 누를 때만 저장소의 안내표를 읽고, 번호가 지금 것보다 클 때만 가진 것과 다른 조각을 받는다. */
class WordUpdate(private val store: WordStore, private val address: String = ADDRESS) {
    private val mutableState = MutableStateFlow<WordUpdateState>(WordUpdateState.Idle)
    val state = mutableState.asStateFlow()

    /** [now]는 지금 쓰는 단어. 인터넷이 없거나 받은 것이 틀리면 실패로만 알리고 단어는 그대로다. 화면을 닫아도 끝까지 한다. */
    suspend fun check(now: () -> WordPack) {
        if (state.value.let { it is WordUpdateState.Checking || it is WordUpdateState.Downloading || it == WordUpdateState.Waiting }) return
        mutableState.value = WordUpdateState.Checking
        withContext(Dispatchers.IO + NonCancellable) {
            mutableState.value = runCatching { download(now()) }.getOrElse { WordUpdateState.Failed }
        }
    }

    private fun download(now: WordPack): WordUpdateState {
        val text = httpGet("$address/${WordManifest.NAME}", 10_000) { it.readBytes(WordManifest.LARGEST).decodeToString() }
        // 형식이 다르면 나머지 항목의 뜻도 다를 수 있으므로 형식 번호부터 본다.
        val head = Json.parseToJsonElement(text).jsonObject
        val number = head.getValue("dataVersion").jsonPrimitive.int
        if (number <= now.dataVersion) return WordUpdateState.UpToDate
        val format = head.getValue("format").jsonPrimitive.int
        // 새 앱을 내고 새 단어를 올리기 전에는 옛 형식이나 시험판의 단어가 아직 올라가 있다. 정식판은 번호를 새로 세므로 번호로는 알 수 없다.
        if (format < WordPack.FORMAT) return WordUpdateState.UpToDate
        if (format != WordPack.FORMAT) return WordUpdateState.NeedsApp
        val manifest = WordManifest.read(text)
        if (manifest.edition == Edition.TRIAL && now.edition == Edition.RELEASE) return WordUpdateState.UpToDate
        // 정식판의 단어는 정식판 앱과 함께 온다.
        if (manifest.edition != now.edition) return WordUpdateState.NeedsApp
        mutableState.value = WordUpdateState.Downloading(0f)
        var done = 0L
        store.install(text, manifest, now) { chunk, total ->
            httpGet("$address/${chunk.file}", 30_000, reuse = true) { connection ->
                connection.readBytes(chunk.size) { mutableState.value = WordUpdateState.Downloading((done + it).toFloat() / total) }
            }.also { done += it.size }
        }
        return WordUpdateState.Waiting
    }

    /** 받은 단어로 바꾼 뒤. [words]가 null이면 받은 것을 열지 못해 쓰던 단어 그대로다. */
    fun changed(words: Int?) {
        mutableState.value = if (words == null) WordUpdateState.Failed else WordUpdateState.Changed(words)
    }

    companion object {
        const val ADDRESS = "https://raw.githubusercontent.com/Ares-wjd/nihongo/main/words/dist"
    }
}
