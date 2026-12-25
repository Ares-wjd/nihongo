package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.StudyConfig
import io.github.ares_wjd.nihongo.ui.app.Tab
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 복습 규칙 화면. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class RulesScreenTest : AppScreens() {
    private fun openRules() {
        open()
        model!!.select(Tab.SETTINGS)
        rule.waitForIdle()
        tap("복습 규칙")
    }

    private fun has(vararg texts: String) = texts.forEach { rule.onNodeWithText(it, substring = true).assertExists() }
    private fun timeline(text: String) = rule.onNode(hasContentDescription(text)).assertExists()

    @Test
    fun `지금 규칙을 보여 준다`() {
        openRules()
        has(
            "이렇게 복습해요", "3~10개", "60개까지", "새 단어를 1개까지 줄여요",
            "계속 맞히면 다음 복습까지 쉬는 날이 이렇게 길어져요. 단어마다 조금씩 다르고, 길어도 1년 안에는 다시 나와요.",
            "시기마다 새로 늘어나는 문제예요. 앞에서 나온 문제도 계속 섞여 나와요. 가나 쓰기는 설정에서 인식 자료를 받으면 짧은 단어에 나와요.",
            "일주일에 한 번, 많이 틀리는 유형은 줄이고 더 쉬운 유형을 늘려요. 거의 다 맞히는 유형은 줄이고 더 어려운 유형을 늘려요.",
            "정답을 본 뒤 다른 문제를 몇 개 풀면 다시 나와요. 다음 날에도 한 번 더 나와요. 하루에 세 번 틀리면 그날은 그만하고 다음 날 다시 만나요.",
            "더 하기: 오늘 몫을 끝내면 새 단어를 5개씩 더 배워요. 하루 20개까지이고, 복습이 밀렸거나 곧 몰릴 것 같으면 잠겨요.",
            "자유 연습: 배운 단어를 마음껏 풀어요. 복습 날짜는 그대로이고, 틀린 단어만 내일 다시 나와요. 오늘 복습할 단어는 빼고 나와요.",
        )
        timeline("1일, 7일, 32일, 118일")
        for (text in listOf("첫날", "고르기", "다음 날", "뜻 쓰기", "1주 뒤", "가나 조립", "1개월 뒤", "가나 쓰기")) rule.onNodeWithText(text).assertExists()

        // 연구는 접혀 있다가 누르면 펼쳐지고, 다시 누르면 접힌다.
        val paper = "Karpicke & Roediger (2008), Science"
        rule.onAllNodesWithText(paper).assertCountEquals(0)
        tap("참고한 연구")
        rule.onNodeWithText(paper).assertExists()
        tap("참고한 연구")
        rule.onAllNodesWithText(paper).assertCountEquals(0)
    }

    /** 화면 전체를 한 장에 담아 눈으로 볼 때 쓴다. */
    private fun whole(name: String, scale: Float = 1f, night: Boolean = false) {
        open(dark = night, fontScale = scale)
        model!!.openRules()
        rule.waitForIdle()
        tap("참고한 연구")
        rule.saveScreen(name)
    }

    @Test
    @Config(qualifiers = "w360dp-h1700dp-xhdpi")
    fun `전체 모습`() = whole("rules")

    @Test
    @Config(qualifiers = "w360dp-h1700dp-xhdpi")
    fun `전체 모습, 어두움`() = whole("rules_dark", night = true)

    @Test
    @Config(qualifiers = "w320dp-h1800dp-xhdpi")
    fun `전체 모습, 작은 화면`() = whole("rules_small")

    @Test
    @Config(qualifiers = "w320dp-h3400dp-xhdpi")
    fun `전체 모습, 작은 화면에 가장 큰 글자`() = whole("rules_small_largest", scale = 2f)

    @Test
    fun `하루 양은 고른 목표 시간을 따른다`() {
        app.graph.settings.chooseGoal(20, today)
        openRules()
        has("3~20개", "120개까지", "하루 40개까지이고")
    }

    @Test
    fun `규칙이 바뀌면 화면도 바뀐다`() {
        val now = StudyConfig()
        app.close()
        app = TestApp(
            config = now.copy(
                maxIntervalDays = 90, minNewWords = 4, maxNewWordsPerGoalMinute = 2, dailyReviewsPerGoalMinute = 7, minNewWordsWhenBusy = 2, extraBatchSize = 6, extraMaxPerGoalMinute = 3, maxWrongPerDay = 4, ratioAdjustDays = 14,
                reviewRatios = now.reviewRatios + (Stage.REVIEW_3 to mapOf(QuestionType.LISTENING_CHOICE to 100)),
            ),
        )
        openRules()
        has("길어도 90일 안에는", "4~20개", "70개까지", "새 단어를 2개까지 줄여요", "새 단어를 6개씩 더 배워요", "하루 30개까지이고", "하루에 네 번 틀리면", "14일에 한 번, 많이 틀리는 유형은")
        timeline("1일, 7일, 32일, 90일")
        rule.onAllNodesWithText("고르기").assertCountEquals(2)
        rule.onAllNodesWithText("가나 쓰기").assertCountEquals(0)
    }
}
