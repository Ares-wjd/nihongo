package io.github.ares_wjd.nihongo

import android.app.Application
import android.content.Context
import android.os.SystemClock
import io.github.ares_wjd.nihongo.backup.Backup
import io.github.ares_wjd.nihongo.backup.DriveFolder
import io.github.ares_wjd.nihongo.backup.DriveLogin
import io.github.ares_wjd.nihongo.backup.GoogleDriveFolder
import io.github.ares_wjd.nihongo.backup.GoogleDriveLogin
import io.github.ares_wjd.nihongo.data.AppIcons
import io.github.ares_wjd.nihongo.data.AppUpdate
import io.github.ares_wjd.nihongo.data.RoomStudyStore
import io.github.ares_wjd.nihongo.data.Settings
import io.github.ares_wjd.nihongo.data.StudyDatabase
import io.github.ares_wjd.nihongo.data.WordBook
import io.github.ares_wjd.nihongo.data.WordStore
import io.github.ares_wjd.nihongo.data.WordUpdate
import io.github.ares_wjd.nihongo.ink.KanaRecognizer
import io.github.ares_wjd.nihongo.ink.MlKitRecognizer
import io.github.ares_wjd.nihongo.remind.Reminder
import io.github.ares_wjd.nihongo.sound.AndroidEffects
import io.github.ares_wjd.nihongo.sound.AndroidSpeaker
import io.github.ares_wjd.nihongo.sound.EffectPlayer
import io.github.ares_wjd.nihongo.sound.EffectSpeaker
import io.github.ares_wjd.nihongo.sound.Speaker
import io.github.ares_wjd.nihongo.study.QuizMaker
import io.github.ares_wjd.nihongo.study.ReviewRules
import io.github.ares_wjd.nihongo.study.StudyConfig
import io.github.ares_wjd.nihongo.study.StudyEngine
import io.github.ares_wjd.nihongo.study.applyCorrections
import io.github.ares_wjd.nihongo.study.studyDayOf
import io.github.ares_wjd.nihongo.words.WordPack
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class NihongoApp : Application() {
    val graph by lazy { AppGraph(this) }
}

/** 앱이 함께 쓰는 것들. [book]부터 [engine]까지는 파일과 DB를 열므로 [worker]에서만 부른다. */
class AppGraph(
    context: Context,
    /** 학습 기록은 한 번에 하나씩만 다룬다. */
    val worker: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val clock: () -> Instant = Clock.systemUTC()::instant,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** 기기를 켠 뒤 흐른 시간(밀리초). 시계를 바꿔도 푼 시간을 바르게 잰다. */
    val elapsed: () -> Long = SystemClock::elapsedRealtime,
    val random: Random = Random.Default,
    openStore: (Context) -> RoomStudyStore = { RoomStudyStore(StudyDatabase.open(it)) },
    createSpeaker: (Context) -> Speaker = ::AndroidSpeaker,
    createEffects: (Context) -> EffectPlayer = ::AndroidEffects,
    createRecognizer: (Context) -> KanaRecognizer = ::MlKitRecognizer,
    login: DriveLogin = GoogleDriveLogin(context),
    openDrive: (String) -> DriveFolder = { GoogleDriveFolder(it) },
    io: CoroutineDispatcher = Dispatchers.IO,
    private val wordStore: WordStore = WordStore(context),
    val wordUpdate: WordUpdate = WordUpdate(wordStore),
    val update: AppUpdate = AppUpdate(context),
    /** 앱 전체가 같은 규칙을 쓴다. */
    val config: StudyConfig = StudyConfig(),
) {
    val settings = Settings(context, config)
    val icons = AppIcons(context)
    val speaker by lazy { EffectSpeaker(createSpeaker(context), createEffects(context)) { settings.effects }.also { it.setSlow(settings.slowVoice) } }
    val recognizer: KanaRecognizer by lazy { createRecognizer(context) }

    /** 지금 쓰는 단어. 새 단어를 받으면 [useNewWords]에서 바뀌므로, 한 가지 일을 하는 동안에는 한 번만 읽어 쓴다. */
    val book: WordBook get() = opened ?: synchronized(this) { opened ?: WordBook(wordStore.open()).also(::use) }
    @Volatile private var opened: WordBook? = null
    private val mutablePack = MutableStateFlow<WordPack?>(null)

    /** 화면이 그림을 읽는 묶음. 아직 열지 않았으면 null이고, 여는 것은 [book]이 한다. */
    val pack = mutablePack.asStateFlow()

    private fun use(book: WordBook) {
        opened = book
        mutablePack.value = book.pack
    }

    val store: RoomStudyStore by lazy { openStore(context).also {
        // 문제 비율은 시험판의 기록에 맞춰 조정한 것이라 기록과 함께 버린다. 다른 설정은 남긴다.
        if (it.prepareFor(book.edition)) settings.forgetRatios()
        applyCorrections(it, book, today())
    } }
    val backup = Backup(
        context, worker, io, store = { store }, edition = { book.edition }, settings, login, openDrive, clock, update.installed,
        afterRestore = { applyCorrections(store, book, today()) },
    )

    val reminder by lazy { Reminder(context, settings, clock, zone) }

    /** 화면을 닫아도 끝까지 하는 일(드라이브에 저장). */
    val background = CoroutineScope(SupervisorJob() + io)

    val quizMaker: QuizMaker get() = book.let { now -> maker?.takeIf { it.first === now }?.second ?: QuizMaker(now.pack, now.judge, config).also { maker = now to it } }
    @Volatile private var maker: Pair<WordBook, QuizMaker>? = null

    /** 받아 둔 단어로 바꾼다. 공부하던 단어가 도중에 바뀌지 않도록 열린 공부가 없을 때 [worker]에서 부른다. 정정은 앱을 업데이트했을 때와 똑같이 한 번만 처리된다. */
    fun useNewWords() {
        val next = WordBook(wordStore.open())
        next.pack.warmUp()
        val store = store
        synchronized(this) { use(next) }
        applyCorrections(store, next, today())
    }

    /** 목표 시간을 바꾸면 달라지므로 쓸 때마다 만든다. */
    fun engine() = StudyEngine(store, book, settings.goalMinutes(today()), config, settings.ratios)

    /** 고른 목표 시간으로 계산한 복습 규칙. */
    fun reviewRules() = ReviewRules.of(config, settings.chosenGoal)

    fun now(): Instant = clock()
    fun zoneNow(): ZoneId = zone()
    fun today(): Long = studyDayOf(now(), zone(), config)
    fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone()).toLocalDate()
}
