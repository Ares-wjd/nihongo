package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.ares_wjd.nihongo.backup.FakeDrive
import io.github.ares_wjd.nihongo.backup.FakeLogin
import io.github.ares_wjd.nihongo.backup.Login
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.ui.app.Screen
import io.github.ares_wjd.nihongo.ui.app.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** 설정의 구글 드라이브 칸. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class BackupScreenTest : AppScreens() {
    private fun settings() { model!!.select(Tab.SETTINGS); rule.waitForIdle() }
    private fun shows(text: String) = rule.onNodeWithText(text, substring = true).performScrollTo().assertExists()

    @Test
    fun `등록 전에는 실패만 알리고 공부는 그대로다`() {
        open()
        settings()
        tap("구글 드라이브 연결")
        shows("연결하지 못했어요. 공부는 그대로 할 수 있어요.")
        model!!.home()
        tap("시작")
        studyAll()
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        assertEquals(0, app.drive.uploads)
    }

    @Test
    fun `연결하면 공부가 끝날 때마다 저장하고, 끊겨도 공부와 화면은 그대로다`() {
        app = TestApp(file = true)
        app.login.answer = Login.Allowed(FakeLogin.TOKEN)
        open()
        settings()
        tap("구글 드라이브 연결")
        shows("아직 저장하지 않았어요.")
        model!!.home()
        tap("시작")
        studyAll()
        assertEquals(1, app.drive.uploads)
        app.now += Duration.ofHours(1)
        app.drive.offline = true
        tap("새 단어 5개 더 하기")
        studyAll()
        rule.onNode(isDialog()).assertDoesNotExist()
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        settings()
        shows("마지막 저장: 1월 4일 오전 10:00")
        shows("드라이브에 연결하지 못했어요. 다음에 앱을 열 때 다시 할게요.")
        app.drive.offline = false
        tap("지금 저장")
        shows("마지막 저장: 1월 4일 오전 11:00")

        tap("되돌리기")
        rule.onNode(hasText("1월 4일 오전 10:00", substring = true) and hasClickAction()).performScrollTo().performClick()
        rule.waitForIdle()
        shows("이 휴대폰: 1월 4일 오전 11:00\n배운 단어 15개")
        rule.onNodeWithText("이어서 할게요").saveScreen("backup_choice")
        tap("이어서 할게요")
        shows("되돌렸어요.")
        assertEquals(10, app.graph.store.startedWordIds().size)
        assertEquals(30, app.graph.store.answers(today..today, AnswerSource.STUDY).size)
        tap("연결 끊기")
        shows("구글 드라이브 연결")
    }

    @Test
    fun `다른 휴대폰의 기록이 있으면 양쪽을 보여 주고 고르게 한다`() {
        app = TestApp(file = true)
        app.login.answer = Login.Allowed(FakeLogin.TOKEN)
        open()
        tap("시작")
        studyAll()
        // 다른 휴대폰이 저장한 것처럼 기기 표시만 바꾼다.
        settings()
        tap("구글 드라이브 연결")
        val mine = app.drive.files.single()
        app.drive.files[0] = FakeDrive.Stored("other", mine.createdAt, mine.content, mine.about + ("device" to "another"))
        tap("지금 저장")
        shows("드라이브에 다른 휴대폰의 기록이 있어요")
        shows("드라이브: 1월 4일 오전 10:00\n배운 단어 10개")
        shows("이 휴대폰: 1월 4일 오전 10:00\n배운 단어 10개")
        rule.onNodeWithText("지금 저장").assertDoesNotExist()
        rule.onNodeWithText("이 휴대폰의 기록을 쓸게요").performScrollTo()
        rule.saveScreen("backup_question")
        tap("이 휴대폰의 기록을 쓸게요")
        shows("지금 저장")
        assertEquals(2, app.drive.files.size)
    }
}
