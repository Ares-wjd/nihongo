package io.github.ares_wjd.nihongo.ui

import android.content.ClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.ares_wjd.nihongo.study.UnlistedAnswer
import io.github.ares_wjd.nihongo.words.ExampleSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
/** 단어장, 기록, 설정, 출처 화면. */
class OtherScreensTest : AppScreens() {
    @Test
    fun `단어장 검색과 거르기, 오답 노트 메모`() {
        save(1, today + 1)
        save(2, today + 6, lapses = 4)
        open()
        rule.onNodeWithText("단어장").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("食べる").assertExists()
        rule.onNodeWithText("내일").assertExists()
        rule.onNodeWithText("6일 뒤").assertExists()
        rule.saveScreen("app_words")
        fun found(query: String): List<String> {
            rule.onNodeWithTag("search").performTextReplacement(query)
            rule.waitForIdle()
            return model!!.words.value!!.rows.map { it.word.word }
        }
        assertEquals(listOf("電話"), found("でんわ"))
        assertEquals(listOf("ホテル"), found("ほてる")) // 히라가나로도 찾는다.
        assertEquals(listOf("学校"), found("학교"))
        assertTrue(found("없는말").isEmpty())
        rule.onNodeWithText("찾는 단어가 없어요").assertExists()
        found("")
        tap("음식")
        assertTrue(model!!.words.value!!.rows.all { it.word.topic == "음식" })

        rule.onNodeWithText("오답 노트").performClick()
        rule.waitForIdle()
        assertEquals(listOf(2), model!!.words.value!!.rows.map { it.word.id })
        rule.onNodeWithText("三").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("memo").performScrollTo().performTextInput("さん은 三人에서도")
        rule.waitForIdle()
        rule.onNodeWithContentDescription("뒤로").performClick()
        rule.waitForIdle()
        assertEquals("さん은 三人에서도", app.graph.store.memo(2))
        assertEquals(listOf(2), model!!.words.value!!.rows.map { it.word.id }) // 보던 탭으로 돌아온다.
        rule.onNodeWithText("전체").performClick()
        rule.waitForIdle()
        tap("모든 주제")
        rule.onNodeWithText("食べる").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("memo").assertDoesNotExist() // 오답 노트 단어만
        rule.onNodeWithText("다음 복습: 내일").assertExists()
    }

    @Test
    fun `내가 쓴 답을 지우고 모두 복사한다`() {
        val at = app.now.toEpochMilli()
        listOf(1 to "식사하다", 18 to "생수").forEach { (id, text) -> app.graph.store.addUnlisted(UnlistedAnswer(wordId = id, text = text, answeredAtMillis = at)) }
        open()
        rule.onNodeWithText("단어장").performClick()
        rule.onNodeWithText("내가 쓴 답").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("목록에 없던 답이에요").assertIsDisplayed()
        rule.saveScreen("app_typed")
        rule.onNodeWithText("모두 복사").performClick()
        val clip = app.context.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text
        assertEquals("水(みず)\t생수\t2027-01-04\n食べる(たべる)\t식사하다\t2027-01-04", clip.toString())
        rule.onAllNodesWithTextDescription("이 답 지우기").performClick()
        rule.waitForIdle()
        assertEquals(listOf("식사하다"), app.graph.store.unlistedAnswers().map { it.text })
        rule.onNodeWithText("생수").assertDoesNotExist()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextDescription(text: String) =
        onAllNodes(androidx.compose.ui.test.hasContentDescription(text)).onFirst()

    @Test
    fun `설정은 목표를 다음 날부터 바꾸고 소리 속도는 바로 바꾼다`() {
        open()
        rule.onNodeWithText("설정").performClick()
        tap("20분")
        rule.onNodeWithText("내일부터 20분으로 바뀌어요.").assertExists()
        rule.saveScreen("app_settings")
        assertEquals(10, app.graph.settings.goalMinutes(today))
        assertEquals(20, app.graph.settings.goalMinutes(today + 1))
        tap("느리게")
        assertTrue(app.speaker.slowNow && app.graph.settings.slowVoice)
        tap("소리 확인")
        assertEquals(listOf("こんにちは"), app.speaker.spoken)
        app.now += Duration.ofDays(1)
        assertEquals(20, app.graph.settings.goalMinutes(today))
        tap("15분")
        assertEquals(20, app.graph.settings.goalMinutes(today))
        tap("20분") // 되돌리면 그대로
        assertEquals(20, app.graph.settings.goalMinutes(today + 1))
    }

    @Test
    fun `출처 화면에 모든 예문의 출처와 라이선스가 있다`() {
        open()
        rule.onNodeWithText("설정").performClick()
        tap("단어와 예문 출처")
        rule.onNodeWithText("CC BY 2.0 FR 라이선스 열기").assertExists()
        rule.onNodeWithText("한국어 번역, 읽는 법, 뜻 풀이와 직접 쓴 예문 3개는 이 앱이 만든 것이에요.").assertExists()
        rule.saveScreen("app_credits")
        val notices = app.context.assets.open("notices.md").bufferedReader().use { it.readText() }
        assertTrue("py-fsrs" in notices && "MIT License" in notices && "Permission is hereby granted" in notices)
        assertEquals(197, app.graph.book.words.count { it.example!!.source is ExampleSource.Tatoeba })
    }

    @Test
    fun `기록 화면`() {
        repeat(8) { save(101 + it, today) }
        open()
        tap("시작")
        studyAll(wrong = setOf(101, 102))
        tap("마치기")
        tap("기록")
        rule.onNodeWithText("앞으로 7일 복습 예정").assertExists()
        rule.onNodeWithText("18개, 89%").assertExists()
        rule.saveScreen("app_records")
    }
}
