package io.github.ares_wjd.nihongo.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ares_wjd.nihongo.AppGraph
import io.github.ares_wjd.nihongo.backup.FakeDrive
import io.github.ares_wjd.nihongo.backup.FakeLogin
import io.github.ares_wjd.nihongo.backup.Login
import io.github.ares_wjd.nihongo.data.RoomStudyStore
import io.github.ares_wjd.nihongo.data.StudyDatabase
import io.github.ares_wjd.nihongo.ink.Ink
import io.github.ares_wjd.nihongo.ink.InkData
import io.github.ares_wjd.nihongo.ink.KanaRecognizer
import io.github.ares_wjd.nihongo.sound.Effect
import io.github.ares_wjd.nihongo.sound.EffectPlayer
import io.github.ares_wjd.nihongo.sound.Speaker
import io.github.ares_wjd.nihongo.sound.VoiceStatus
import io.github.ares_wjd.nihongo.data.AppUpdate
import io.github.ares_wjd.nihongo.data.WordStore
import io.github.ares_wjd.nihongo.data.WordUpdate
import io.github.ares_wjd.nihongo.study.StudyConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import kotlin.random.Random

/** 낸 효과음을 적어 두는 가짜 효과음. [heard]는 읽은 말과 효과음을 난 차례대로 적은 것. */
class FakeEffects(private val heard: MutableList<String>) : EffectPlayer {
    val played = mutableListOf<Effect>()
    /** false면 [end]를 부를 때까지 울리는 중이다. */
    var endsAtOnce = true
    private var waiting: (() -> Unit)? = null
    val sounding get() = waiting != null
    override fun play(effect: Effect, onEnd: () -> Unit) {
        played += effect
        heard += effect.name
        if (endsAtOnce) onEnd() else waiting = onEnd
    }
    fun end() = checkNotNull(waiting).let { waiting = null; it() }
    override fun stop() { waiting = null }
}

/** 읽은 말을 적어 두는 가짜 소리. */
class FakeSpeaker(voice: VoiceStatus = VoiceStatus.READY, private val heard: MutableList<String> = mutableListOf()) : Speaker {
    override val status = MutableStateFlow(voice)
    val spoken = mutableListOf<String>()
    override fun speak(text: String) { if (status.value == VoiceStatus.READY) { spoken += text; heard += text } }
    var stops = 0
    override fun stop() { stops++ }
    var slowNow = false
    override fun setSlow(slow: Boolean) { slowNow = slow }
    override fun recheck() = Unit
}

/** 다른 스레드에서 돌리고 끝날 때까지 기다린다. 되돌리기는 실제 앱처럼 메인 스레드에서 할 수 없다. */
private val OTHER_THREAD = java.util.concurrent.Executor { work -> kotlin.concurrent.thread { work.run() }.join() }.asCoroutineDispatcher()

/** 정해 둔 글자를 돌려주는 가짜 인식기. */
class FakeRecognizer(state: InkData = InkData.Missing) : KanaRecognizer {
    override val data = MutableStateFlow(state)
    var results: List<String> = emptyList()
    val seen = mutableListOf<Pair<Ink, String>>()
    override fun download() { data.value = InkData.Downloading }
    override fun delete() { data.value = InkData.Missing }
    override suspend fun recognize(ink: Ink, before: String): List<String> { seen += ink to before; return results }
}

/** 실제 단어 파일과 메모리 DB로 만든 앱. 시계는 직접 돌린다. */
class TestApp(voice: VoiceStatus = VoiceStatus.READY, seed: Int = 1, /** 껐다 켠 것처럼 이 앱의 기록으로 다시 연다. */ before: TestApp? = null, /** 파일 DB. 드라이브에 저장할 때 필요하다. */ file: Boolean = false, config: StudyConfig = StudyConfig(), /** 받을 단어를 올려 둔 곳 */ wordAddress: String = "http://127.0.0.1:1", /** 앱의 최신 릴리스 */ appAddress: String = "http://127.0.0.1:1/latest") {
    val context: Context = ApplicationProvider.getApplicationContext()
    /** 읽은 말과 효과음을 난 차례대로 */
    val heard = mutableListOf<String>()
    val speaker = FakeSpeaker(voice, heard)
    val effects = FakeEffects(heard)
    val login = FakeLogin(Login.Failed)
    val drive = FakeDrive()
    val recognizer: FakeRecognizer = FakeRecognizer(before?.recognizer?.data?.value ?: InkData.Missing)
    var now: Instant = before?.now ?: Instant.parse("2027-01-04T10:00:00Z")
    var elapsed = 0L
    private val db: StudyDatabase = before?.db ?: if (file) Room.databaseBuilder(context, StudyDatabase::class.java, "test.db").allowMainThreadQueries().build() else Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).allowMainThreadQueries().build()
    private val words = WordStore(context)
    val graph = AppGraph(
        context, worker = if (file) OTHER_THREAD else Dispatchers.Main.immediate, clock = { now }, zone = { ZoneOffset.UTC }, elapsed = { elapsed }, random = Random(seed),
        openStore = { RoomStudyStore(db) }, createSpeaker = { speaker }, createEffects = { effects }, createRecognizer = { recognizer }, login = login, openDrive = { drive }, io = Dispatchers.Main.immediate, config = config, wordStore = words, wordUpdate = WordUpdate(words, wordAddress), update = AppUpdate(context, appAddress),
    )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    fun close() {
        scope.cancel()
        db.close()
    }
}

/** 화면 그대로의 그림. 창이 떠 있으면 그 창만. */
fun SemanticsNodeInteraction.picture(): Bitmap {
    val view = (fetchSemanticsNode().root as ViewRootForTest).view
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    InstrumentationRegistry.getInstrumentation().runOnMainSync { view.draw(Canvas(bitmap)) }
    return bitmap
}

fun Bitmap.save(file: File) {
    file.parentFile!!.mkdirs()
    file.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
}

/** 화면을 build/screens에 그림으로 남긴다. 눈으로 확인할 때 쓴다. */
fun ComposeContentTestRule.saveScreen(name: String) = onRoot().saveScreen(name)

/** 창이 떠 있으면 그 창에 있는 것으로 부른다. */
fun SemanticsNodeInteraction.saveScreen(name: String) = picture().save(File("build/screens/$name.png"))
