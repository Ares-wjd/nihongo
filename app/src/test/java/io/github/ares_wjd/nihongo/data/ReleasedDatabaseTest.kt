package io.github.ares_wjd.nihongo.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.backup.ReleasedDatabase
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.DayMark
import io.github.ares_wjd.nihongo.study.ListeningMode
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.finish
import io.github.ares_wjd.nihongo.words.Edition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 배포한 판의 기록이 지금 앱에서 그대로 열리는지. src/test/resources/released의 구조 파일은 배포할 때 저장한 것이라 고치지 않는다.
 * DB 구조를 바꾸면 StudyDatabase의 버전을 올리고 마이그레이션을 넣어야 통과한다. DB 구조가 바뀐 판을 배포하면 그 구조 파일을 여기에 더한다.
 */
@RunWith(RobolectricTestRunner::class)
class ReleasedDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `0_2_0부터 0_4_2까지 쌓은 기록이 업데이트 뒤에도 그대로다`() = check("0.2.0")

    @Test
    fun `0_5_2부터 쌓은 기록이 업데이트 뒤에도 그대로다`() = check("0.5.2")

    private fun check(release: String) {
        ReleasedDatabase.create(context.getDatabasePath("study.db"), release)
        val store = RoomStudyStore(StudyDatabase.open(context))
        kotlin.concurrent.thread {
            store.prepareFor(Edition.TRIAL)
        }.join()
        lateinit var problems: List<String>
        kotlin.concurrent.thread {
            problems = buildList {
                fun check(name: String, ok: Boolean) { if (!ok) add(name) }
                val state = store.allStates().single()
                check("단어 상태", state.wordId == 7 && state.stage == Stage.REVIEW_4 && state.dueDay == 20_010L && state.lapses == 4 && state.stability == 8.5)
                check("답 기록", store.answers(20_000L..20_000L, AnswerSource.STUDY).single().let { it.wordId == 7 && it.correct && it.firstOfDay })
                check("공부한 날", store.day(20_000)!!.run { scheduledReviews == 12 && reviewLimit == 60 && finished == null })
                // 0.4.2까지는 끝냈는지 적지 않았다. 지난날은 끝낸 것으로 본다.
                val engine = io.github.ares_wjd.nihongo.study.StudyEngine(store, io.github.ares_wjd.nihongo.study.FakeCatalog(300), 10)
                check("이번 주", engine.marks(19_999L..20_001L, today = 20_001) == listOf(DayMark.NONE, DayMark.FINISHED, DayMark.NONE) && engine.streak(20_001).days == 1)
                check("듣기", store.listeningMode(20_000) == ListeningMode.LATER && store.postponed().single().wordId == 8)
                check("쓴 답", store.unlistedAnswers().single().text == "쓴 말")
                check("메모", store.memo(7) == "메모")
                check("정정", store.relearnWords().single().run { wordId == 9 && meaning && !reading })
                // 바꾼 구조에도 이어서 쓸 수 있다.
                engine.startSession(20_020, kotlin.random.Random(1)).finish()
                check("이어서 공부", store.day(20_020)!!.finished == true && store.answers(20_000L..20_000L, AnswerSource.STUDY).size == 1)
            }
        }.join()
        assertEquals(emptyList<String>(), problems)
        assertTrue(context.getDatabasePath("study.db").exists())
    }
}
