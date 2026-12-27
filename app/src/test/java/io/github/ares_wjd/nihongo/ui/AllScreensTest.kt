package io.github.ares_wjd.nihongo.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpRect
import io.github.ares_wjd.nihongo.backup.BackupFile
import io.github.ares_wjd.nihongo.backup.FakeDrive
import io.github.ares_wjd.nihongo.backup.Login
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.data.WordServer
import io.github.ares_wjd.nihongo.ink.InkData
import io.github.ares_wjd.nihongo.sound.VoiceStatus
import io.github.ares_wjd.nihongo.study.BuildQuiz
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.MatchPick
import io.github.ares_wjd.nihongo.study.MatchSide
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.RelearnWord
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.TypingQuiz
import io.github.ares_wjd.nihongo.study.UnlistedAnswer
import io.github.ares_wjd.nihongo.study.WriteQuiz
import io.github.ares_wjd.nihongo.ui.app.Screen
import io.github.ares_wjd.nihongo.ui.app.Tab
import io.github.ares_wjd.nihongo.ui.study.StudyState
import io.github.ares_wjd.nihongo.words.TOPICS
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 모든 화면을 차례로 돌며 사진을 찍고, 가장 큰 글자에서 버튼이 가려지지 않는지 본다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class AllScreensTest : AppScreens() {
    private val study get() = model!!.study!!
    private val state get() = study.state.value

    private fun typeOf(s: StudyState): QuestionType? = when (val quiz = (s as? StudyState.QuizStep)?.quiz) {
        is ChoiceQuiz -> quiz.type
        is TypingQuiz -> QuestionType.MEANING_TYPING
        is BuildQuiz -> QuestionType.KANA_BUILD
        is WriteQuiz -> QuestionType.KANA_WRITE
        null -> null
    }

    /** [shown]은 화면이 준비될 때마다 이름과 함께 부른다. 창이 떠 있으면 dialog가 true. */
    private fun visit(shown: (name: String, dialog: Boolean) -> Unit) {
        app.recognizer.data.value = InkData.Ready
        repeat(24) { save(101 + it, today, if (it % 2 == 0) Stage.REVIEW_3 else Stage.REVIEW_5_PLUS, lapses = if (it < 3) 4 else 0) }
        (31..60).forEach { save(it, today + 2 + it % 6) }
        // 가나 쓰기 사진은 그림이 있는 단어로 찍는다.
        val pictured = app.graph.book.words.filter { it.image != null && it.kana.length in 2..5 && it.id in 61..100 }.take(12) // 복습이 너무 많으면 새 단어가 나오지 않는다.
        pictured.forEach { save(it.id, today, Stage.REVIEW_5_PLUS) }
        app.graph.store.saveMemo(41, "헷갈리면 예문을 떠올리기")
        listOf(9 to "식사하다", 102 to "아무 말").forEach { (id, text) -> app.graph.store.addUnlisted(UnlistedAnswer(wordId = id, text = text, answeredAtMillis = app.now.toEpochMilli())) }
        app.graph.store.saveRelearn(RelearnWord(1, 1, meaning = true, reading = false, fromDay = today))
        save(41, today + 9, lapses = 5)
        listOf(1L, 2L).forEach { app.graph.store.saveDay(io.github.ares_wjd.nihongo.study.DayRecord(today - it, 10, 60, finished = true)) }
        model!!.refresh()
        rule.waitForIdle()
        shown("오늘", false)

        tap("시작")
        shown("카드(정정된 단어)", false)
        studyAll { it is StudyState.CardStep && it.word.id != 1 && it.word.image != null }
        shown("카드", false)
        rule.onAllNodesWithTag("chunk")[1].performScrollTo().performClick()
        rule.waitForIdle()
        shown("예문을 눌렀을 때", false)

        val left = mutableSetOf(QuestionType.MEANING_CHOICE, QuestionType.WORD_CHOICE, QuestionType.LISTENING_CHOICE, QuestionType.MEANING_TYPING, QuestionType.KANA_BUILD, QuestionType.KANA_WRITE)
        val names = mapOf(
            QuestionType.MEANING_CHOICE to "뜻 고르기", QuestionType.WORD_CHOICE to "일본어 고르기", QuestionType.LISTENING_CHOICE to "듣고 고르기",
            QuestionType.MEANING_TYPING to "뜻 쓰기", QuestionType.KANA_BUILD to "가나 조립", QuestionType.KANA_WRITE to "가나 쓰기",
        )
        while (left.isNotEmpty()) {
            studyAll { typeOf(it) in left && (typeOf(it) != QuestionType.KANA_WRITE || (it as StudyState.QuizStep).word.let { w -> w.image != null && w.kana.length > 1 }) }
            val type = checkNotNull(model!!.study?.let { typeOf(it.state.value) }) { "나오지 않은 유형: $left" }
            left -= type
            if (type == QuestionType.KANA_WRITE) writeOne()
            shown(names.getValue(type), false)
            if (type == QuestionType.KANA_WRITE) {
                val house = app.graph.book[100]!!
                preview = (state as StudyState.QuizStep).copy(id = -1, quiz = WriteQuiz(house), notice = "うち도 맞아요. 이번에는 다른 읽기로 써 보세요")
                rule.waitForIdle()
                shown("가나 쓰기(다른 읽기를 썼을 때)", false)
                preview = null
                rule.waitForIdle()
            }
            val now = state as StudyState.QuizStep
            when (type) {
                QuestionType.MEANING_CHOICE -> {
                    study.choose(now, (now.quiz as ChoiceQuiz).options.first { it.id != now.word.id })
                    rule.waitForIdle()
                    shown("틀린 답", false)
                }
                QuestionType.WORD_CHOICE -> {
                    study.choose(now, now.word)
                    rule.waitForIdle()
                    shown("맞은 답", false)
                }
                QuestionType.LISTENING_CHOICE -> {
                    rule.onNodeWithText("지금은 못 들어요").performScrollTo().performClick()
                    rule.waitForIdle()
                    shown("지금은 못 들어요", true)
                    // 나머지 화면도 봐야 하므로 이 문제만 먼저 남긴다.
                    rule.onNode(hasText("나중에 할게요") and hasClickAction()).performClick()
                    rule.waitForIdle()
                }
                else -> Unit
            }
        }
        studyAll(wrong = setOf(5, 104))
        shown("오늘 완료", false)
        tap("마치기")
        shown("오늘(다 했을 때)", false)

        tap("자유 연습")
        model!!.topics.value!!.filter { it.words > 0 }.take(3).forEach { tap("${it.topic} ${it.words}") }
        shown("자유 연습", false)
        tap("연습 시작")
        studyAll(wrong = setOf(103))
        assertTrue(model!!.screens.value.last() is Screen.PracticeDone)
        shown("자유 연습 끝", false)
        tap("마치기")
        model!!.startMatch(TOPICS.toSet())
        rule.waitForIdle()
        model!!.match.value!!.board.words.take(3).let { (a, b) ->
            for (pick in listOf(MatchPick(MatchSide.WORD, a), MatchPick(MatchSide.MEANING, a), MatchPick(MatchSide.WORD, b))) model!!.pickMatch(pick)
            rule.waitForIdle()
            shown("짝 맞추기", false)
            model!!.pickMatch(MatchPick(MatchSide.WORD, b))
        }
        model!!.match.value!!.board.words.forEach { id -> MatchSide.entries.forEach { model!!.pickMatch(MatchPick(it, id)) } }
        rule.waitForIdle()
        shown("짝 맞추기(다 이었을 때)", false)
        model!!.home()
        rule.waitForIdle()

        tap("기록")
        shown("기록", false)
        model!!.back()
        model!!.select(Tab.WORDS)
        rule.waitForIdle()
        shown("단어장", false)
        rule.onNodeWithTag("search").performTextReplacement("たべ")
        rule.waitForIdle()
        shown("단어장 검색", false)
        rule.onNodeWithTag("search").performTextReplacement("")
        rule.onNodeWithText("오답 노트").performClick()
        rule.waitForIdle()
        shown("오답 노트", false)
        rule.onNodeWithText("내가 쓴 답").performClick()
        rule.waitForIdle()
        shown("내가 쓴 답", false)
        app.graph.store.unlistedAnswers().forEach { model!!.removeTyped(it, "") }
        rule.waitForIdle()
        shown("내가 쓴 답(비었을 때)", false)
        model!!.openWord(41)
        rule.waitForIdle()
        shown("단어와 메모", false)
        model!!.select(Tab.SETTINGS)
        rule.waitForIdle()
        shown("설정", false)
        rule.onAllNodesWithText("켜기")[0].performScrollTo().performClick() // 뒤의 것은 효과음
        rule.waitForIdle()
        rule.onNodeWithText("매일 알림").performScrollTo()
        shown("설정(매일 알림을 켰을 때)", false)
        tap("오후 8:00")
        shown("알림 시각 고르기", true)
        rule.onNodeWithText("이 시각으로").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("종이 아이콘").performScrollTo().performClick()
        rule.waitForIdle()
        shown("앱 아이콘 바꾸기", true)
        rule.onNodeWithText("그대로 두기").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("업데이트 확인").performScrollTo()
        shown("설정(아래쪽)", false)
        app.login.answer = Login.Allowed("t")
        val content = ByteArray(9)
        val about = mapOf(
            "format" to "1", "database" to "1", "savedAt" to "${app.now.toEpochMilli() - 86_400_000}", "words" to "84", "edition" to "TRIAL", "device" to "other",
            "sha256" to File.createTempFile("content", null).run { writeBytes(content); BackupFile.sha256(this) },
        )
        app.drive.files += FakeDrive.Stored("other", app.now, content, about)
        tap("구글 드라이브 연결")
        rule.onNodeWithText("연결 끊기").performScrollTo()
        shown("드라이브 기록 고르기", false)
        tap("복습 규칙")
        shown("복습 규칙", false)
        tap("참고한 연구")
        rule.onNodeWithText("이 앱이 정한 값이에요", substring = true).performScrollTo()
        shown("복습 규칙(아래쪽, 연구를 펼쳤을 때)", false)
        model!!.back()
        rule.waitForIdle()
        tap("단어와 예문 출처")
        shown("출처", false)

        // 음성이 없는 기기에서 처음 시작할 때
        app.now += Duration.ofDays(1)
        restart(VoiceStatus.MISSING)
        tap("시작")
        shown("일본어 음성 안내", true)
    }

    /** 첫 글자를 고르고 둘째 글자의 후보가 나온 모습. */
    private fun writeOne() {
        fun draw(vararg strokes: Pair<Offset, Offset>) {
            for ((from, to) in strokes) rule.onNodeWithTag("ink").performScrollTo().performTouchInput {
                swipe(Offset(width * from.x, height * from.y), Offset(width * to.x, height * to.y), 200)
            }
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(1_000)
            rule.waitForIdle()
        }
        val kana = (state as StudyState.QuizStep).word.kana
        if (kana.length > 1) {
            app.recognizer.results = listOf(kana.take(1))
            draw(Offset(0.4f, 0.2f) to Offset(0.6f, 0.8f))
            rule.onAllNodes(hasText(kana.take(1)) and hasClickAction())[0].performClick()
            rule.waitForIdle()
        }
        app.recognizer.results = listOf("い", "り", "こ")
        draw(Offset(0.38f, 0.25f) to Offset(0.42f, 0.75f), Offset(0.6f, 0.3f) to Offset(0.64f, 0.6f))
        rule.onNodeWithText("다시 쓸게요").assertExists()
    }

    @Test
    fun `모든 화면을 밝음과 어두움으로 찍어 한 장으로 모은다`() {
        open()
        val shots = mutableListOf<Pair<String, List<Bitmap>>>()
        visit { name, dialog ->
            val (light, night) = listOf(false, true).map { mode ->
                dark = mode
                rule.waitForIdle()
                if (dialog) withDialog(rule.onAllNodes(hasAnyAncestor(isDialog()) and hasClickAction())[0]) else firstRoot().picture()
            }
            dark = false
            rule.waitForIdle()
            shots += name to listOf(light, night)
            val number = "%02d".format(shots.size)
            light.save(File("build/screens/all/$number-light.png"))
            night.save(File("build/screens/all/$number-dark.png"))
        }
        assertEquals(37, shots.size)
        sheet(shots).save(File("build/screens/screens.png"))
    }

    private fun firstRoot(): SemanticsNodeInteraction = rule.onAllNodes(androidx.compose.ui.test.isRoot())[0]

    /** 창과 그 뒤의 화면을 겹쳐 그린다. */
    private fun withDialog(inside: SemanticsNodeInteraction): Bitmap {
        val back = firstRoot().picture()
        val dialog = inside.picture()
        Canvas(back).run {
            drawColor(Color.argb(110, 0, 0, 0))
            drawBitmap(dialog, (back.width - dialog.width) / 2f, (back.height - dialog.height) / 2f, null)
        }
        return back
    }

    @Test
    fun `누르는 곳은 모두 48dp 이상이다`() {
        open()
        val small = mutableListOf<String>()
        visit { name, dialog ->
            val nodes = rule.onAllNodes(if (dialog) hasClickAction() and hasAnyAncestor(isDialog()) else hasClickAction())
            for (i in nodes.fetchSemanticsNodes().indices) {
                val bounds = nodes[i].getUnclippedBoundsInRoot()
                val node = nodes[i].fetchSemanticsNode()
                // 예문의 덩어리는 글을 끊지 않으려고 글자 너비 그대로다. 높이만 본다.
                val inline = node.config.getOrNull(SemanticsProperties.TestTag) == "chunk"
                if ((bounds.bottom - bounds.top).value < 47.5f || (!inline && (bounds.right - bounds.left).value < 47.5f)) small += "$name ${node.config.getOrNull(SemanticsProperties.Text)} $bounds"
            }
        }
        assertEquals(emptyList<String>(), small.distinct())
    }

    @Test
    fun `가장 큰 글자에서도 모든 버튼이 가려지지 않는다`() = checkButtons(AppTheme.SKY)

    @Test
    fun `종이에서도 모든 버튼이 가려지지 않는다`() = checkButtons(AppTheme.PAPER)

    @Test
    fun `젤리에서도 모든 버튼이 가려지지 않는다`() = checkButtons(AppTheme.JELLY)

    @Test
    fun `여백에서도 모든 버튼이 가려지지 않는다`() = checkButtons(AppTheme.PLAIN)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `작은 화면에 가장 큰 글자여도 모든 버튼이 가려지지 않는다`() = checkButtons(AppTheme.SKY)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `종이의 작은 화면에서도 모든 버튼이 가려지지 않는다`() = checkButtons(AppTheme.PAPER)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `젤리의 작은 화면에서도 모든 버튼이 가려지지 않는다`() = checkButtons(AppTheme.JELLY)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `여백의 작은 화면에서도 모든 버튼이 가려지지 않는다`() = checkButtons(AppTheme.PLAIN)

    /** 스크롤해서 갈 수 있고, 갔을 때 버튼 전체가 보이는지. 안드로이드의 가장 큰 글자는 2배다. */
    private fun checkButtons(theme: AppTheme) {
        this.theme = theme
        val shots = File("build/screens/largest/${theme.name.lowercase()}-${org.robolectric.RuntimeEnvironment.getApplication().resources.configuration.screenWidthDp}")
        open(fontScale = 2f)
        var buttons = 0
        val problems = mutableListOf<String>()
        visit { name, dialog ->
            (if (dialog) withDialog(rule.onAllNodes(hasAnyAncestor(isDialog()) and hasClickAction())[0]) else firstRoot().picture()).save(File(shots, "$name.png"))
            val matcher = if (dialog) hasClickAction() and hasAnyAncestor(isDialog()) else hasClickAction()
            val nodes = rule.onAllNodes(matcher)
            // 긴 목록은 보이는 줄의 끝이 잘리는 것이 당연하므로 스크롤되는 만큼만 본다.
            // 내리는 동안 지나간 줄이 지워져 차례가 밀리므로 항목마다의 번호로 찾는다.
            for (id in nodes.fetchSemanticsNodes().map { it.id }) {
                val node = rule.onNode(SemanticsMatcher("항목 $id") { it.id == id })
                val semantics = node.fetchSemanticsNode()
                val label = (semantics.config.getOrNull(SemanticsProperties.Text) ?: semantics.config.getOrNull(SemanticsProperties.ContentDescription)).toString()
                if (generateSequence(semantics.parent) { it.parent }.any { SemanticsActions.ScrollBy in it.config }) node.performScrollTo()
                val visible = node.getBoundsInRoot()
                val whole = node.getUnclippedBoundsInRoot()
                if (!same(visible, whole)) problems += "$name $label: 보이는 부분 $visible, 전체 $whole"
                buttons++
            }
        }
        assertEquals(emptyList<String>(), problems)
        assertTrue("$buttons", buttons > 120)
    }

    private fun same(a: DpRect, b: DpRect) = listOf(a.left - b.left, a.top - b.top, a.right - b.right, a.bottom - b.bottom).all { it.value in -1f..1f }

    @Test
    fun `뜻을 묻는 문제에서는 답하기 전에 그림이 나오지 않는다`() {
        // 그림이 있는 단어만 복습으로 낸다.
        val pictured = app.graph.book.orderedIds.filter { app.graph.book[it]!!.image != null }
        assertEquals(WordServer.FILE.words.filter { it.image != null }.map { it.id }, pictured)
        pictured.filter { it > 12 }.forEach { save(it, today) } // 앞 번호는 새 단어로 나온다.
        open()
        tap("시작")
        val seen = mutableMapOf<QuestionType, Int>()
        while (true) {
            studyAll { typeOf(it) != null && (it as StudyState.QuizStep).word.image != null }
            val now = state0() ?: break
            val type = typeOf(now)!!
            val asksMeaning = type in listOf(QuestionType.MEANING_CHOICE, QuestionType.LISTENING_CHOICE, QuestionType.MEANING_TYPING)
            val picture = rule.onNodeWithTag("picture")
            if (asksMeaning) picture.assertDoesNotExist() else picture.assertExists()
            // 틀려서 다시 나올 때와 한 번 더 쓸 때도 본다.
            if (type == QuestionType.MEANING_TYPING) {
                study.type(now, "엉뚱한 말")
                rule.waitForIdle()
                picture.assertDoesNotExist()
                study.dontKnow(state)
            } else {
                studyOnce(now, correct = seen[type] != 1)
            }
            rule.waitForIdle()
            assertTrue(state is StudyState.AnswerStep)
            picture.assertExists()
            seen.merge(type, 1, Int::plus)
        }
        assertEquals(QuestionType.entries.toSet() - QuestionType.KANA_WRITE, seen.keys)
    }

    private fun state0(): StudyState.QuizStep? = model!!.study?.state?.value as? StudyState.QuizStep

    private fun studyOnce(now: StudyState.QuizStep, correct: Boolean) = when (val quiz = now.quiz) {
        is ChoiceQuiz -> if (correct) study.choose(now, now.word) else study.dontKnow(now)
        is BuildQuiz, is WriteQuiz -> study.build(now, quiz.word.kana)
        is TypingQuiz -> error("위에서 처리")
    }
}
