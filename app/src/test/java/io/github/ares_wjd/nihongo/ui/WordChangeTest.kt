package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import io.github.ares_wjd.nihongo.data.UpdateState
import io.github.ares_wjd.nihongo.data.WordServer
import io.github.ares_wjd.nihongo.data.WordUpdateState
import io.github.ares_wjd.nihongo.ui.app.AppModel
import io.github.ares_wjd.nihongo.ui.app.Screen
import io.github.ares_wjd.nihongo.ui.app.Tab
import io.github.ares_wjd.nihongo.ui.study.StudyState
import io.github.ares_wjd.nihongo.words.Correction
import io.github.ares_wjd.nihongo.words.CorrectionKind
import io.github.ares_wjd.nihongo.words.TOPICS
import io.github.ares_wjd.nihongo.words.Word
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 받은 단어로 바뀌는 때와 바뀐 뒤의 기록. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class WordChangeTest : AppScreens() {
    private val server = WordServer()
    private val now = WordServer.FILE.dataVersion
    private val count = WordServer.FILE.words.size
    private val added = count + 1
    private val nowText = java.time.LocalDate.parse(WordServer.FILE.date).run { "단어 자료 ${year}년 ${monthValue}월 ${dayOfMonth}일, ${count}개" }
    private val update get() = app.graph.wordUpdate.state.value

    @After
    fun stop() = server.close()

    /** 7번의 뜻을 정정하고 301번을 더한 자료. */
    private fun publish(version: Int = now + 1, corrections: Int = 1) = server.publish(
        WordServer.FILE.copy(
            dataVersion = version, date = "2027-01-03",
            words = WordServer.FILE.words.map { if (it.id == 7) it.copy(meanings = listOf("고친 뜻$corrections"), corrections = List(corrections) { n -> Correction(n + 1, listOf(CorrectionKind.MEANING)) }) else it } +
                WordServer.FILE.words.single { it.word == "食べる" }.copy(id = added, order = added, word = "新しい語", kana = "あたらしいご", meanings = listOf("새 말")),
        ),
        keep = "latest",
    )

    /** [release]가 있으면 앱의 최신 릴리스. 시험에서 설치된 앱의 버전은 0.0.x다. */
    private fun start(release: String? = null) {
        release?.let { server.files["latest"] = """{"tag_name":"$it","assets":[{"name":"n.apk","size":9,"browser_download_url":"https://example.com/n.apk"}]}""".toByteArray() }
        app.close()
        app = TestApp(wordAddress = server.address, appAddress = "${server.address}/latest")
    }

    private fun check() {
        fun manifests() = server.asked.count { it == "manifest.json" }
        val asked = manifests()
        model!!.checkUpdate()
        waitFor { manifests() > asked && (update != WordUpdateState.Waiting || model!!.study != null || model!!.screens.value.last() == Screen.Match) && update.let { it != WordUpdateState.Idle && it != WordUpdateState.Checking && it !is WordUpdateState.Downloading } }
        rule.waitForIdle()
    }

    @Test
    fun `공부 중이 아니면 바로 바뀌고, 정정된 단어만 한 번 새 단어로 돌아간다`() {
        start()
        listOf(3, 7, 9).forEach { save(it, today + 5) }
        app.graph.store.saveMemo(7, "메모")
        publish()
        open()
        val others = app.graph.store.allStates().filter { it.wordId != 7 }
        model!!.select(Tab.SETTINGS)
        rule.waitForIdle()
        rule.onNodeWithText(nowText).assertExists()
        check()
        assertEquals(WordUpdateState.Changed(added), update)
        rule.onNodeWithText("새 단어로 바꿨어요. 이제 ${added}개예요.").performScrollTo().assertExists()
        rule.onNodeWithText("앱의 새 버전은 확인하지 못했어요.").assertExists() // 시험에서는 인터넷이 없다.
        rule.onNodeWithText("단어 자료 2027년 1월 3일, ${added}개").assertExists()

        assertEquals("고친 뜻1", app.graph.book[7]!!.meanings.first())
        assertEquals("新しい語", app.graph.book[added]!!.word)
        assertEquals(others, app.graph.store.allStates()) // 다른 기록은 그대로
        assertEquals(1, app.graph.store.relearn(7)!!.correction)
        assertEquals("메모", app.graph.store.memo(7))

        // 다시 배운 뒤에는 앱을 껐다 켜도, 같은 정정이 든 다음 자료를 받아도 또 돌아가지 않는다.
        app.graph.engine().run { app.graph.store.removeRelearn(7) }
        app.graph.store.saveState(io.github.ares_wjd.nihongo.study.WordState(7, 8.0, 5.0, today + 5, io.github.ares_wjd.nihongo.study.Stage.REVIEW_1, 0, today, today, correction = 1))
        app = TestApp(before = app, wordAddress = server.address)
        model = AppModel(app.graph)
        rule.waitForIdle()
        assertEquals(now + 1, app.graph.book.pack.dataVersion)
        assertNotNull(app.graph.store.state(7))
        publish(now + 2)
        check()
        assertEquals(now + 2, app.graph.book.pack.dataVersion)
        assertNotNull(app.graph.store.state(7))
        assertNull(app.graph.store.relearn(7))
        publish(now + 3, corrections = 2) // 새 정정은 다시 처리한다.
        check()
        assertNull(app.graph.store.state(7))
        assertEquals(2, app.graph.store.relearn(7)!!.correction)
    }

    @Test
    fun `하던 공부가 있으면 끝난 뒤에 바뀐다`() {
        start()
        publish()
        open()
        tap("시작")
        val study = model!!.study!!
        studyAll { it is StudyState.AnswerStep || it is StudyState.QuizStep }
        val shown = study.state.value
        check()
        assertEquals(WordUpdateState.Waiting, update)
        assertEquals(now, app.graph.book.pack.dataVersion)
        assertEquals(shown, study.state.value)
        model!!.onForeground() // 앱을 나갔다 와도 공부 중에는 그대로
        rule.waitForIdle()
        assertEquals(now, app.graph.book.pack.dataVersion)
        val seen = mutableSetOf<Word>()
        studyAll { state -> if (state is StudyState.Step) seen += state.word; false }
        assertEquals(emptyList<Word>(), seen.filter { it != WordServer.FILE.words[it.id - 1] })
        assertEquals(WordUpdateState.Changed(added), update)
        assertEquals(now + 1, app.graph.book.pack.dataVersion)
        rule.onNodeWithText("오늘 완료").assertExists()

        // 한 번 더: 공부를 닫거나 짝 맞추기에서 나와도 바뀐다.
        publish(now + 2)
        model!!.startMatch(TOPICS.toSet())
        rule.waitForIdle()
        check()
        assertEquals(WordUpdateState.Waiting, update)
        model!!.back()
        rule.waitForIdle()
        assertEquals(now + 2, app.graph.book.pack.dataVersion)
    }

    @Test
    fun `받은 뒤 바뀌기 전에 앱이 꺼져도 다시 열면 새 단어다`() {
        start()
        save(7, today + 5)
        publish()
        open()
        tap("시작")
        check()
        assertEquals(WordUpdateState.Waiting, update)
        app = TestApp(before = app, wordAddress = server.address)
        model = AppModel(app.graph)
        rule.waitForIdle()
        assertEquals(now + 1, app.graph.book.pack.dataVersion)
        assertNull(app.graph.store.state(7))
        assertEquals(1, app.graph.store.relearn(7)!!.correction)
    }

    @Test
    fun `모르는 형식과 실패를 글로 알리고 쓰던 단어는 그대로다`() {
        start()
        open()
        model!!.select(Tab.SETTINGS)
        rule.waitForIdle()
        server.files["manifest.json"] = """{"format": 9, "dataVersion": 99}""".toByteArray()
        check()
        rule.onNodeWithText("새 단어를 쓰려면 앱을 먼저 업데이트해야 해요.").performScrollTo().assertExists()
        publish()
        server.cutAt = 100
        check()
        waitFor { update == WordUpdateState.Failed }
        rule.waitForIdle()
        rule.onNodeWithText("확인하지 못했어요.").performScrollTo().assertExists()
        assertEquals(now, app.graph.book.pack.dataVersion)
        server.cutAt = null
        tap("다시 시도")
        waitFor { update is WordUpdateState.Changed }
        rule.onAllNodesWithText("확인하지 못했어요.").assertCountEquals(0)
    }

    @Test
    fun `앱이 최신이면 단어를 확인하고, 앱이 새로우면 앱만 받게 한다`() {
        start(release = "v0.0.99") // 셋째 숫자만 큰 것은 단어의 번호다.
        publish()
        open()
        model!!.select(Tab.SETTINGS)
        rule.waitForIdle()
        check()
        assertEquals(UpdateState.UpToDate, app.graph.update.state.value)
        assertEquals(WordUpdateState.Changed(added), update)
        rule.onAllNodesWithText("앱의 새 버전은 확인하지 못했어요.").assertCountEquals(0)
        rule.saveScreen("words_changed")
        check()
        rule.onNodeWithText("최신이에요.").assertExists()

        server.files["latest"] = server.files["latest"]!!.decodeToString().replace("v0.0.99", "v0.1.3").toByteArray()
        server.publish(WordServer.FILE.copy(dataVersion = now + 9, words = WordServer.FILE.words), keep = "latest")
        server.asked.clear()
        model!!.checkUpdate()
        waitFor { app.graph.update.state.value is UpdateState.Available }
        rule.onNodeWithText("새 버전 받기 (0.1.3)").performScrollTo().assertExists()
        assertEquals(listOf("latest"), server.asked.toList())
    }

    @Test
    fun `받은 단어를 배운 뒤 앱에 든 단어로 돌아가도 기록이 남고, 다시 받으면 이어진다`() {
        start()
        publish()
        open()
        check()
        save(added, today + 5, lapses = 2)
        val state = app.graph.store.state(added)!!
        app.context.filesDir.resolve("words").listFiles()!!.single().writeBytes(ByteArray(10)) // 받은 파일이 깨졌다.
        app = TestApp(before = app, wordAddress = server.address)
        model = AppModel(app.graph)
        rule.waitForIdle()
        assertEquals(now, app.graph.book.pack.dataVersion)
        assertNull(app.graph.book[added])
        assertEquals(state, app.graph.store.state(added))
        for (tab in Tab.entries) { model!!.select(tab); rule.waitForIdle() }
        app.graph.engine().run { plan(today); records(today); practiceWords(today, kotlin.random.Random(1)) }
        check()
        assertEquals(state, app.graph.store.state(added))
        assertEquals("新しい語", app.graph.book[added]!!.word)
    }

    @Test
    fun `열려 있던 단어장과 단어 화면도 새 단어로 바뀐다`() {
        start()
        publish()
        open()
        model!!.select(Tab.WORDS)
        rule.waitForIdle()
        model!!.openWord(7)
        rule.waitForIdle()
        check()
        assertEquals("고친 뜻1", model!!.detail.value!!.word.meanings.first())
        model!!.back()
        rule.waitForIdle()
        assertEquals("고친 뜻1", model!!.words.value!!.rows.first { it.word.id == 7 }.word.meanings.first())
        assertEquals(added, model!!.words.value!!.rows.size)
    }

    @Test
    fun `그림이 없던 단어에 그림이 더해진 자료를 받으면 설치하지 않아도 보이고, 기록은 그대로다`() {
        val plain = WordServer.FILE.words.first { it.image == null }.id
        start()
        save(plain, today + 5)
        app.graph.store.saveMemo(plain, "메모")
        open()
        val states = app.graph.store.allStates()
        fun show() { model!!.openWord(plain); rule.waitForIdle() }
        show()
        rule.onAllNodesWithTag("picture").assertCountEquals(0)
        rule.saveScreen("picture_before")
        server.publish(WordServer.FILE.copy(dataVersion = now + 1, words = WordServer.FILE.words.map { if (it.id == plain) it.copy(image = "pic_ie") else it }), keep = "latest")
        model!!.home()
        model!!.select(Tab.SETTINGS)
        rule.waitForIdle()
        check()
        assertEquals(WordUpdateState.Changed(count), update)
        show()
        rule.onAllNodesWithTag("picture").assertCountEquals(1)
        rule.saveScreen("picture_after")
        assertEquals(states, app.graph.store.allStates()) // 복습 날짜와 시기
        assertEquals(emptyList<Any>(), app.graph.store.relearnWords())
        assertEquals("메모", app.graph.store.memo(plain))
        server.close() // 인터넷 없이 다시 켜도
        restart()
        show()
        rule.onAllNodesWithTag("picture").assertCountEquals(1)
    }

    @Test
    fun `그림이 망가져 있으면 글자만 보여 준다`() {
        // 확인을 거치지 않은 파일이 놓인 경우. 해시는 맞지만 그림을 그릴 수 없다.
        val id = WordServer.FILE.words.first { it.image == "pic_neko" }.id
        val bytes = io.github.ares_wjd.nihongo.words.WordBundle.write(WordServer.FILE.copy(dataVersion = now + 1), WordServer.GROUPS, WordServer.ART + ("pic_neko" to ByteArray(50) { 5 }))
        val folder = java.io.File(app.context.filesDir, "words").apply { mkdirs() }
        java.io.File(folder, "${now + 1}-${io.github.ares_wjd.nihongo.words.WordBundle.sha256(bytes)}.zip").writeBytes(bytes)
        start()
        open()
        assertEquals(now + 1, app.graph.book.pack.dataVersion)
        for ((word, pictures) in listOf(id to 0, 1 to 1)) {
            model!!.openWord(word)
            rule.waitForIdle()
            rule.onAllNodesWithTag("picture").assertCountEquals(pictures)
            rule.onNodeWithText(app.graph.book[word]!!.meanings.first()).assertExists()
            model!!.home()
        }
    }
}
