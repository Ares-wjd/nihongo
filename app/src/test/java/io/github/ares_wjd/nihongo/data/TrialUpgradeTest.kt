package io.github.ares_wjd.nihongo.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.AppGraph
import io.github.ares_wjd.nihongo.backup.ReleasedDatabase
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.RatioAdjuster
import io.github.ares_wjd.nihongo.study.StudyConfig
import io.github.ares_wjd.nihongo.study.finish
import io.github.ares_wjd.nihongo.words.Edition
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Instant
import java.time.LocalTime
import kotlin.random.Random

/** 시험판을 쓰던 휴대폰에 이 저장소의 앱(정식판 단어)을 깔았을 때. 단어, DB, 설정 모두 실제 앱이 여는 대로 연다. */
@RunWith(RobolectricTestRunner::class)
class TrialUpgradeTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun <T> elsewhere(block: () -> T): T {
        var result: Result<T>? = null
        kotlin.concurrent.thread { result = runCatching(block) }.join()
        return result!!.getOrThrow()
    }

    @Test
    fun `0_5_2의 기록은 비우고 테마, 아이콘, 시간 같은 설정은 남긴다`() = check("0.5.2")

    @Test
    fun `0_4_2까지의 기록도 비우고 설정은 남긴다`() = check("0.2.0")

    private fun check(release: String) {
        // ---- 시험판이 남긴 것
        ReleasedDatabase.create(context.getDatabasePath("study.db"), release)
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putInt("goal", 20).putString("theme", "DARK").putString("look", "PAPER").putString("icon", "JELLY").putBoolean("slowVoice", true)
            .putBoolean("reminder", true).putInt("reminderMinute", 7 * 60 + 30).putBoolean("voiceNoticeShown", true).putInt("exampleHints", 5).commit()
        context.getSharedPreferences("backup", Context.MODE_PRIVATE).edit().putBoolean("connected", true).putString("base", "file-1").commit()
        Settings(context).ratios.save(RatioAdjuster(StudyConfig()).adjust(null, 20_000) { emptyList() }!!)
        val received = File(context.filesDir, "words").apply { mkdirs() }
        val old = javaClass.getResource("/released/words-0.5.2.zip")!!.readBytes()
        File(received, "2-${io.github.ares_wjd.nihongo.words.WordBundle.sha256(old)}.zip").writeBytes(old)

        // ---- 업데이트한 앱을 처음 연다
        val now = Instant.ofEpochSecond(20_020L * 86_400 + 43_200)
        fun open() = AppGraph(context, clock = { now }, zone = { java.time.ZoneOffset.UTC })
        val app = open()
        fun everything(store: RoomStudyStore) = listOf(
            store.allStates(), AnswerSource.entries.flatMap { store.answers(0L..90_000L, it) }, store.daysBefore(90_000, 1_000), store.postponed(), store.unlistedAnswers(), store.relearnWords(),
        )
        elsewhere {
            assertEquals(Edition.RELEASE to WordServer.FILE.words.size, app.book.edition to app.book.orderedIds.size)
            assertEquals(emptyList<Any>(), everything(app.store).flatten())
            assertEquals("", app.store.memo(7))
            assertEquals(emptyList<File>(), received.listFiles()!!.toList()) // 받아 둔 시험판 단어
        }

        fun assertSettings(settings: Settings) {
            assertEquals(listOf(20, 20), listOf(settings.chosenGoal, settings.goalMinutes(app.today())))
            assertEquals(ThemeMode.DARK to AppTheme.PAPER, settings.theme.value to settings.look.value)
            assertEquals(AppIcon.JELLY, AppIcons(context).chosen.value)
            assertEquals(true to LocalTime.of(7, 30), settings.reminderOn to settings.reminderTime)
            assertEquals(listOf(true, true, false), listOf(settings.slowVoice, settings.voiceNoticeShown, settings.takeExampleHint()))
        }
        assertSettings(app.settings)
        assertSettings(Settings(context))
        assertEquals(true, app.backup.state.value.connected)
        assertEquals(null, app.settings.ratios.load()) // 시험판의 답으로 조정한 문제 비율

        // ---- 1번부터 새로 배우고, 다시 열어도 정식판의 기록은 남는다
        val learned = elsewhere {
            app.engine().startSession(app.today(), Random(1)).finish()
            assertEquals((1..app.store.allStates().size).toList(), app.store.allStates().map { it.wordId }.sorted())
            everything(app.store)
        }
        val ratios = app.settings.ratios.load()
        val again = open()
        elsewhere { assertEquals(learned, everything(again.store)) }
        assertEquals(ratios, again.settings.ratios.load())
        assertSettings(again.settings)
    }
}
