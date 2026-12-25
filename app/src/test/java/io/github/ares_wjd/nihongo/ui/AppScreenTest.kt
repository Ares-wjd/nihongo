package io.github.ares_wjd.nihongo.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.data.AppUpdate
import io.github.ares_wjd.nihongo.data.UpdateState
import io.github.ares_wjd.nihongo.data.WordUpdateState
import io.github.ares_wjd.nihongo.ink.Ink
import io.github.ares_wjd.nihongo.sound.VoiceStatus
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.BuildQuiz
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.KanaCandidates
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.TypingQuiz
import io.github.ares_wjd.nihongo.study.WordState
import io.github.ares_wjd.nihongo.study.WriteQuiz
import io.github.ares_wjd.nihongo.ui.app.AppModel
import io.github.ares_wjd.nihongo.ui.app.AppScreen
import io.github.ares_wjd.nihongo.ui.app.Screen
import io.github.ares_wjd.nihongo.ui.app.Tab
import io.github.ares_wjd.nihongo.ui.app.duration
import io.github.ares_wjd.nihongo.ui.common.LocalWordPack
import io.github.ares_wjd.nihongo.ui.study.StudyActions
import io.github.ares_wjd.nihongo.ui.study.StudyScreen
import io.github.ares_wjd.nihongo.ui.study.StudyState
import io.github.ares_wjd.nihongo.ui.theme.NihongoTheme
import io.github.ares_wjd.nihongo.words.Example
import io.github.ares_wjd.nihongo.words.Word
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 문제 하나만 볼 때. 후보만 앱처럼 찾는다. */
private class PreviewActions(private val app: TestApp) : StudyActions {
    override fun cardSeen(from: StudyState) = Unit
    override fun alreadyKnown(from: StudyState) = Unit
    override fun choose(from: StudyState, option: Word) = Unit
    override fun build(from: StudyState, kana: String) = Unit
    override suspend fun kanaCandidates(word: Word, ink: Ink, before: String) = KanaCandidates.pick(app.recognizer.recognize(ink, before), false)
    override fun cannotWrite(from: StudyState) = Unit
    override fun type(from: StudyState, text: String) = Unit
    override fun dontKnow(from: StudyState) = Unit
    override fun listenLater(from: StudyState) = Unit
    override fun skipListening(from: StudyState) = Unit
    override fun next(from: StudyState) = Unit
    override fun speak(word: Word) = Unit
    override fun speakExample(example: Example) = Unit
    override fun takeExampleHint() = false
    override fun exampleOpened() = Unit
}

/** 앱 전체를 띄우는 화면 시험의 공통 부분. 동시에 돌리려고 시험을 두 클래스로 나눈다. */
abstract class AppScreens {
    @get:Rule
    val rule = createComposeRule()
    protected var app = TestApp()
    protected var model by mutableStateOf<AppModel?>(null)
    /** 있으면 앱 대신 이 문제 하나만 보여 준다. */
    protected var preview by mutableStateOf<StudyState?>(null)
    protected var dark by mutableStateOf(false)
    protected var fontScale by mutableStateOf(1f)
    protected var theme by mutableStateOf(AppTheme.SKY)

    @After
    fun close() = app.close()

    protected fun open(dark: Boolean = false, fontScale: Float = 1f) {
        this.dark = dark
        this.fontScale = fontScale
        // 창(Dialog)은 LocalDensity가 아니라 기기의 글자 크기를 따른다.
        org.robolectric.RuntimeEnvironment.setFontScale(fontScale)
        model = AppModel(app.graph)
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, this.fontScale), LocalWordPack provides app.graph.book.pack) {
                NihongoTheme(theme, this.dark) {
                    val step = preview
                    if (step != null) StudyScreen(step, PreviewActions(app)) {} else model?.let { key(it) { AppScreen(it) } }
                }
            }
        }
        rule.waitForIdle()
    }

    /** 이름마다 밝음과 어두움을 나란히 둔 모음 사진. */
    protected fun sheet(shots: List<Pair<String, List<Bitmap>>>, columns: Int = 6): Bitmap {
        val (w, h, gap, title) = listOf(270, 555, 14, 34)
        val rows = (shots.size + columns - 1) / columns
        val sheet = Bitmap.createBitmap(columns * (2 * w + 3 * gap), rows * (h + title + gap) + gap, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(android.graphics.Color.rgb(176, 184, 190)) }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 21f; color = android.graphics.Color.BLACK }
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        shots.forEachIndexed { i, (name, pair) ->
            val x = i % columns * (2 * w + 3 * gap) + gap
            val y = i / columns * (h + title + gap)
            canvas.drawText(name, x.toFloat(), y + 26f, text)
            pair.forEachIndexed { n, shot ->
                // 반으로 두 번 줄여야 글자가 뭉개지지 않는다.
                val half = Bitmap.createScaledBitmap(shot, shot.width / 2, shot.height / 2, true)
                val left = (x + n * (w + gap)).toFloat()
                canvas.drawBitmap(half, Rect(0, 0, half.width, half.height), RectF(left, (y + title).toFloat(), left + w, (y + title + h).toFloat()), smooth)
            }
        }
        return sheet
    }

    /** 앱을 강제로 껐다가 같은 기록으로 다시 연다. */
    protected fun restart(voice: VoiceStatus = VoiceStatus.READY) {
        app = TestApp(voice, before = app)
        model = AppModel(app.graph)
        rule.waitForIdle()
    }

    /** 다른 스레드에서 하는 일(내려받기)이 끝나 화면에 닿을 때까지 기다린다. */
    protected fun waitFor(done: () -> Boolean) {
        val until = System.currentTimeMillis() + 20_000
        while (!done()) {
            check(System.currentTimeMillis() < until) { "20초 안에 끝나지 않음" }
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        rule.waitForIdle()
    }

    protected val today get() = app.graph.today()

    protected fun save(id: Int, due: Long, stage: Stage = Stage.REVIEW_3, lapses: Int = 0) =
        app.graph.store.saveState(WordState(id, 8.0, 5.0, due, stage, lapses, today - 3, today - 20))

    protected fun tap(text: String) {
        rule.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()
        rule.waitForIdle()
    }

    /** 공부 화면을 끝까지 푼다. [wrong]인 단어는 처음에 한 번 틀린다. */
    protected fun studyAll(wrong: Set<Int> = emptySet(), until: (StudyState) -> Boolean = { false }) {
        val study = model!!.study!!
        val missed = mutableSetOf<Int>()
        repeat(2_000) {
            val now = study.state.value
            if (now == StudyState.Finished || until(now)) { rule.waitForIdle(); return }
            app.elapsed += 5_000
            when (now) {
                is StudyState.CardStep -> study.cardSeen(now)
                is StudyState.AnswerStep -> study.next(now)
                is StudyState.QuizStep -> if (now.word.id in wrong && missed.add(now.word.id)) study.dontKnow(now) else when (val quiz = now.quiz) {
                    is ChoiceQuiz -> study.choose(now, quiz.word)
                    is TypingQuiz -> study.type(now, quiz.word.meanings.first())
                    is BuildQuiz, is WriteQuiz -> study.build(now, quiz.word.kana)
                }
                else -> rule.waitForIdle()
            }
        }
        error("끝나지 않음")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class AppScreenTest : AppScreens() {
    @Test
    fun `오늘 화면에서 시작해 완료 화면까지`() {
        repeat(5) { save(101 + it, today) }
        open()
        rule.onNodeWithText("시작").assertIsDisplayed()
        tap("시작")
        assertEquals(Screen.Study, model!!.screens.value.last())
        studyAll { it is StudyState.AnswerStep }
        rule.onNodeWithContentDescription("닫기").performClick()
        rule.onNodeWithText("이어서 하기").assertIsDisplayed()
        tap("이어서 하기")
        studyAll(wrong = setOf(103))
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        rule.onNodeWithText("오늘 완료").assertIsDisplayed()
        rule.onNodeWithText("15").assertExists() // 푼 단어: 복습 5, 새 단어 10
        rule.onNodeWithText("93%").assertExists()
        rule.onNodeWithText("한 번이라도 틀린 단어 1개").assertExists()
        rule.onNodeWithText("새 단어 5개 더 하기").assertExists()
        rule.onNodeWithText("이어서 복습", substring = true).assertDoesNotExist()
        rule.saveScreen("app_done")
        tap("마치기")
        rule.onNodeWithText("오늘 완료").assertIsDisplayed()
        rule.onNodeWithText("이번 주 끝낸 날 1일").assertExists()
        assertNull(model!!.study)
        tap("새 단어 5개 더 하기")
        studyAll()
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        assertEquals(20, (model!!.screens.value.last() as Screen.DayDone).summary.words)
    }

    @Test
    fun `밀린 복습은 이어서 복습으로 하고 그동안 더 하기는 잠긴다`() {
        repeat(70) { save(101 + it, today - 1) }
        open()
        tap("시작")
        studyAll()
        rule.onNodeWithText("밀린 복습을 먼저 마치면 새 단어를 더 할 수 있어요.").assertExists()
        rule.onNodeWithText("이어서 복습 (10개 남음)").assertExists()
        tap("이어서 복습 (10개 남음)")
        studyAll()
        rule.onNodeWithText("이어서 복습", substring = true).assertDoesNotExist()
    }

    @Test
    fun `남겨 둔 듣기는 오늘 화면과 완료 화면에 나온다`() {
        repeat(25) { save(101 + it, today) }
        open()
        tap("시작")
        val study = model!!.study!!
        studyAll { it is StudyState.QuizStep && (it.quiz as? ChoiceQuiz)?.type == QuestionType.LISTENING_CHOICE }
        study.listenLater(study.state.value)
        rule.waitForIdle()
        studyAll()
        val left = app.graph.store.postponed().size
        assertTrue(left > 0)
        rule.onNodeWithText("남은 듣기 문제 ${left}개").assertExists()
        tap("마치기")
        tap("남은 듣기 문제 ${left}개")
        studyAll()
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        rule.onNodeWithText("남은 듣기 문제", substring = true).assertDoesNotExist()
    }

    private val isListening = { it: StudyState -> it is StudyState.QuizStep && (it.quiz as? ChoiceQuiz)?.type == QuestionType.LISTENING_CHOICE }

    @Test
    fun `오늘 몫이 남았는데 남은 듣기만 풀면 오늘 화면으로 돌아온다`() {
        repeat(25) { save(101 + it, today) }
        open()
        tap("시작")
        studyAll(until = isListening)
        rule.onNodeWithText("지금은 못 들어요").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("나중에 할게요").saveScreen("app_cannot_listen")
        rule.onNode(hasText("나중에 할게요") and hasClickAction()).performClick()
        rule.waitForIdle()
        model!!.back()
        rule.waitForIdle()
        tap("남은 듣기 문제 1개")
        studyAll()
        assertEquals(listOf(Screen.Main(Tab.TODAY)), model!!.screens.value)
        rule.onNodeWithText("이어서 하기").assertExists()
    }

    @Test
    fun `4시를 넘겨 끝내면 시작한 날의 결과를 보여 준다`() {
        app.now = java.time.Instant.parse("2027-01-05T03:50:00Z")
        open()
        tap("시작")
        studyAll { it is StudyState.AnswerStep }
        app.now += Duration.ofMinutes(20)
        studyAll()
        assertEquals(10, (model!!.screens.value.last() as Screen.DayDone).summary.words)
        rule.onNodeWithText("새 단어", substring = true).assertDoesNotExist() // 새 날의 몫은 아직이다.
    }

    @Test
    fun `완료 화면은 큰 글자에서도 버튼을 모두 누를 수 있다`() {
        repeat(80) { save(101 + it, today - 1) }
        open(fontScale = 1.8f)
        tap("시작")
        studyAll(until = isListening)
        model!!.study!!.run { listenLater(state.value) }
        studyAll(wrong = setOf(1, 2, 3))
        rule.saveScreen("app_done_large")
        rule.onNodeWithText("남은 듣기 문제", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("마치기").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `자유 연습은 주제를 고르고 끝나면 결과를 보여 준다`() {
        (1..30).forEach { save(it, today + 4) }
        open()
        tap("자유 연습")
        rule.onNodeWithText("맞혀도 복습 날짜는 그대로, 틀린 단어만 내일 다시").assertExists()
        rule.onNodeWithText("연습 시작").assertIsNotEnabled()
        val topics = model!!.topics.value!!
        assertEquals(30, topics.sumOf { it.words })
        val (a, b) = topics.filter { it.words >= 2 }
        tap("${a.topic} ${a.words}")
        tap("${b.topic} ${b.words}")
        rule.saveScreen("app_practice")
        rule.onNodeWithText("고른 단어 ${a.words + b.words}개").assertExists()
        rule.onNodeWithText("연습 시작").assertIsEnabled()
        tap("연습 시작")
        val first = generateSequence { model!!.study!!.state.value }.first { it is StudyState.Step } as StudyState.Step
        assertTrue(first.word.topic in listOf(a.topic, b.topic))
        studyAll(wrong = setOf(first.word.id))
        rule.onNodeWithText("자유 연습 끝").assertIsDisplayed()
        rule.onNodeWithText("틀린 단어 1개").assertExists()
        assertEquals(today + 1, app.graph.store.state(first.word.id)!!.dueDay)
        tap("마치기")
        assertEquals(listOf(Screen.Main(Tab.TODAY)), model!!.screens.value)
    }

    @Test
    fun `하루가 지나 돌아오면 어제 공부를 닫고 오늘 화면을 보여 준다`() {
        open()
        tap("시작")
        model!!.onBackground()
        app.now += Duration.ofMinutes(5)
        model!!.onForeground()
        rule.waitForIdle()
        assertEquals(Screen.Study, model!!.screens.value.last())
        model!!.onBackground()
        app.now += Duration.ofHours(20)
        model!!.onForeground()
        rule.waitForIdle()
        assertEquals(listOf(Screen.Main(Tab.TODAY)), model!!.screens.value)
        assertNull(model!!.study)
    }

    @Test
    fun `뒤로 가기는 앞 화면, 다른 메뉴에서는 오늘로`() {
        open()
        assertFalse(model!!.back())
        model!!.select(Tab.SETTINGS)
        model!!.openCredits()
        assertTrue(model!!.back())
        assertEquals(listOf(Screen.Main(Tab.SETTINGS)), model!!.screens.value)
        assertTrue(model!!.back())
        assertEquals(listOf(Screen.Main(Tab.TODAY)), model!!.screens.value)
        assertEquals("45초", duration(45_400))
        assertEquals("10분", duration(9 * 60_000L + 40_000))
    }

    @Test
    fun `이번 주와 앞으로 7일은 화면 읽기로도 구분된다`() {
        app.now += Duration.ofDays(3) // 목요일
        val day = { ago: Int, finished: Boolean? -> app.graph.store.saveDay(io.github.ares_wjd.nihongo.study.DayRecord(today - ago, 10, 60, finished)) }
        day(3, true); day(2, false); day(1, null)
        (5..9).forEach { day(it, true) } // 일요일은 쉬었다.
        repeat(4) { save(101 + it, today + 2) }
        open()
        for (theme in io.github.ares_wjd.nihongo.data.AppTheme.entries) {
            this.theme = theme
            rule.waitForIdle()
            rule.onNodeWithText("이번 주 끝낸 날 2일").assertExists()
            rule.onNodeWithText("연속 8일").assertExists()
            rule.onNodeWithText("이번 달 유지권 1개").assertExists()
            for (text in listOf("월요일 끝냄", "화요일 하다 멈춤", "수요일 끝냄", "목요일 공부 안 함")) rule.onNodeWithContentDescription(text).assertExists()
        }
        tap("시작")
        model!!.study!!.run { cardSeen(state.value) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("닫기").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("목요일 공부 안 함").assertExists() // 카드만 보고 닫았다.
        model!!.openRecords()
        rule.waitForIdle()
        rule.onNodeWithText("가장 길었던 연속").assertExists()
        rule.onNodeWithText("8일").assertExists()
        rule.onNodeWithText("연한 막대는 매일 오늘 몫을 끝낼 때 늘어날 복습이에요.").assertExists()
        val soon = app.graph.engine().records(today).upcoming[1]
        assertEquals(4, soon.scheduled)
        assertTrue(soon.expected > 4)
        rule.onNodeWithContentDescription("${io.github.ares_wjd.nihongo.ui.app.shortDate(today + 2)} 약 ${soon.expected}개, 이미 잡힌 복습 4개").assertExists()
    }

    @Test
    fun `끊기면 아무 말 없이 숨기고, 다시 공부하면 1일부터`() {
        app.now += Duration.ofDays(4) // 금요일
        app.graph.store.saveDay(io.github.ares_wjd.nihongo.study.DayRecord(today - 4, 10, 60, true))
        open()
        rule.onNodeWithText("연속", substring = true).assertDoesNotExist()
        rule.onNodeWithText("유지권", substring = true).assertDoesNotExist()
        for (text in listOf("월요일 끝냄", "화요일 유지권으로 쉼", "수요일 유지권으로 쉼", "목요일 공부 안 함")) rule.onNodeWithContentDescription(text).assertExists()
        tap("시작")
        studyAll()
        tap("마치기")
        rule.onNodeWithText("연속 1일").assertExists()
        rule.onNodeWithText("이번 달 유지권 0개").assertExists()
    }

    @Test
    fun `화면을 그림으로 남긴다`() {
        repeat(24) { save(101 + it, today) }
        app.now += Duration.ofDays(3)
        listOf(1L, 2L, 3L).forEach { app.graph.store.saveDay(io.github.ares_wjd.nihongo.study.DayRecord(today - it, 10, 60, finished = true)) }
        open(dark = true)
        rule.saveScreen("app_today_dark")
        listOf(Tab.WORDS, Tab.SETTINGS).forEach { model!!.select(it); rule.waitForIdle(); rule.saveScreen("app_${it.name.lowercase()}_dark") }
        model!!.select(Tab.TODAY)
        rule.waitForIdle()
        assertFalse(AppUpdate.LATEST.isEmpty())
    }

    @Test
    fun `큰 글자에서도 버튼까지 스크롤할 수 있다`() {
        repeat(24) { save(101 + it, today) }
        open(fontScale = 1.8f)
        rule.saveScreen("app_today_large")
        rule.onNodeWithText("기록").performScrollTo().assertIsDisplayed()
        model!!.select(Tab.SETTINGS)
        rule.waitForIdle()
        rule.saveScreen("app_settings_large")
        rule.onNodeWithText("단어와 예문 출처").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `처음 연 오늘 화면`() {
        open()
        rule.saveScreen("app_today")
        rule.onNodeWithText("남은 복습").assertExists()
        assertEquals(1, rule.onAllNodesWithText("시작").fetchSemanticsNodes().size)
    }

    @Test
    fun `공부 중에 앱을 껐다 켜도 이어진다`() {
        repeat(20) { save(101 + it, today) }
        open()
        val planned = app.graph.engine().plan(today).run { newWords + reviews.map { it.wordId } }.toSet()
        assertEquals(28, planned.size) // 복습 20개와 남은 시간에 맞춘 새 단어 8개
        val answers = { app.graph.store.answers(today..today, AnswerSource.STUDY) }
        var restarts = 0
        while (true) {
            tap(if (answers().isEmpty()) "시작" else "이어서 하기")
            var steps = 0
            val before = answers().size
            studyAll(wrong = if (restarts == 0) setOf(101, 102, 3) else emptySet()) { answers().size >= before + 7 || steps++ > 200 }
            if (model!!.screens.value.last() is Screen.DayDone) break
            val done = answers()
            restart() // 답 화면이나 문제를 보던 채로 꺼진다.
            assertEquals(done, answers())
            restarts++
        }
        assertTrue("$restarts", restarts >= 5)
        val firsts = answers().filter { it.firstOfDay }
        assertEquals(planned, firsts.map { it.wordId }.toSet())
        assertEquals(28, firsts.size)
        // 새 단어는 껐다 켠 것과 관계없이 정한 만큼만 나온다.
        for (id in 1..8) assertEquals("$id", 3, answers().count { it.wordId == id && it.correct })
    }

    @Test
    fun `음성이 없는 기기에서도 끝까지 풀리고 듣기는 나오지 않는다`() {
        app = TestApp(VoiceStatus.MISSING)
        repeat(20) { save(101 + it, today) }
        open()
        tap("시작")
        rule.waitForIdle()
        model!!.study!!.closeVoiceNotice()
        studyAll(wrong = setOf(101, 104, 107, 2, 5))
        assertTrue(model!!.screens.value.last() is Screen.DayDone)
        tap("새 단어 5개 더 하기")
        studyAll()
        tap("자유 연습")
        val topic = model!!.topics.value!!.maxBy { it.words }
        tap("${topic.topic} ${topic.words}")
        tap("연습 시작")
        studyAll()
        assertTrue(model!!.screens.value.last() is Screen.PracticeDone)
        val all = AnswerSource.entries.flatMap { app.graph.store.answers(today..today, it) }
        assertTrue(all.size > 60 && all.none { it.type == QuestionType.LISTENING_CHOICE })
    }

    @Test
    fun `인터넷이 없어도 모든 공부가 되고, 업데이트 확인만 실패한다`() {
        val used = mutableListOf<java.net.URI>()
        val original = java.net.ProxySelector.getDefault()
        java.net.ProxySelector.setDefault(object : java.net.ProxySelector() {
            override fun select(uri: java.net.URI): List<java.net.Proxy> { used += uri; error("인터넷 없음") }
            override fun connectFailed(uri: java.net.URI, address: java.net.SocketAddress, e: java.io.IOException) = Unit
        })
        try {
            repeat(65) { save(101 + it, today - 1) }
            open()
            tap("시작")
            studyAll(until = isListening)
            model!!.study!!.run { listenLater(state.value) }
            studyAll(wrong = setOf(101, 2))
            tap("이어서 복습 (5개 남음)")
            studyAll()
            tap("새 단어 5개 더 하기")
            studyAll()
            rule.onNodeWithText("남은 듣기 문제", substring = true).performScrollTo().performClick()
            studyAll()
            tap("자유 연습")
            val topic = model!!.topics.value!!.maxBy { it.words }
            tap("${topic.topic} ${topic.words}")
            tap("연습 시작")
            studyAll()
            Tab.entries.forEach { model!!.select(it); rule.waitForIdle() }
            model!!.openRecords()
            rule.waitForIdle()
            assertEquals(emptyList<java.net.URI>(), used)

            model!!.checkUpdate()
            waitFor { app.graph.wordUpdate.state.value == WordUpdateState.Failed }
            assertEquals(UpdateState.Failed(null), app.graph.update.state.value)
            assertEquals(2, used.size) // 앱과 단어를 함께 확인한다.
            model!!.select(Tab.SETTINGS)
            rule.waitForIdle()
            rule.onNodeWithText("확인하지 못했어요.").assertExists()
            model!!.home()
            rule.waitForIdle()
            rule.onNodeWithText("오늘 완료").assertIsDisplayed()
        } finally {
            java.net.ProxySelector.setDefault(original)
        }
    }

    @Test
    fun `인터넷을 쓰는 코드는 업데이트와 드라이브뿐이다`() {
        val files = java.io.File("src/main/java").walk().filter { it.extension == "kt" }
            .filter { file -> file.readText().let { "java.net" in it || "openConnection" in it || "Socket" in it || "WebView" in it } }
        assertEquals(setOf("Http.kt", "DriveFolder.kt"), files.map { it.name }.toSet())
        val callers = java.io.File("src/main/java").walk().filter { it.extension == "kt" && "httpGet(" in it.readText() }.map { it.name }.toSet()
        assertEquals(setOf("Http.kt", "AppUpdate.kt", "WordUpdate.kt"), callers)
    }

    @Test
    fun `앱에서 공부를 시작하면 조정한 비율이 저장되고 다시 열어도 남는다`() {
        val store = app.graph.store
        repeat(40) { store.addAnswer(io.github.ares_wjd.nihongo.study.AnswerLog(0, 0, today - 1, it + 1, QuestionType.MEANING_TYPING, Stage.REVIEW_1, io.github.ares_wjd.nihongo.study.Rating.AGAIN, 1, 0, io.github.ares_wjd.nihongo.study.AnswerSource.STUDY, true)) }
        open()
        tap("시작")
        val saved = app.graph.settings.ratios.load()!!
        assertEquals(today, saved.day)
        assertEquals(50, saved.ratios.getValue(Stage.REVIEW_1).getValue(QuestionType.MEANING_TYPING))
        restart()
        assertEquals(saved, app.graph.settings.ratios.load())
        // 읽을 수 없는 글자는 없는 것으로 본다.
        val prefs = app.context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
        for (bad in listOf("{", "{}", prefs.getString("ratios", "")!!.replace("KANA_BUILD", "NEW_TYPE"))) {
            prefs.edit().putString("ratios", bad).commit()
            assertNull(app.graph.settings.ratios.load())
        }
        tap("시작")
        assertEquals(50, app.graph.settings.ratios.load()!!.ratios.getValue(Stage.REVIEW_1).getValue(QuestionType.MEANING_TYPING))
    }
}
