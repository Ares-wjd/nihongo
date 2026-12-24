package io.github.ares_wjd.nihongo.ui.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ares_wjd.nihongo.AppGraph
import io.github.ares_wjd.nihongo.data.Release
import io.github.ares_wjd.nihongo.study.DaySummary
import io.github.ares_wjd.nihongo.study.PracticeSession
import io.github.ares_wjd.nihongo.study.Records
import io.github.ares_wjd.nihongo.study.StudyConfig
import io.github.ares_wjd.nihongo.study.StudySession
import io.github.ares_wjd.nihongo.study.Today
import io.github.ares_wjd.nihongo.study.UnlistedAnswer
import io.github.ares_wjd.nihongo.ui.study.StudyModel
import io.github.ares_wjd.nihongo.ui.study.StudyState
import io.github.ares_wjd.nihongo.words.TOPICS
import io.github.ares_wjd.nihongo.words.Word
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class Tab(val title: String) { TODAY("오늘"), WORDS("단어장"), SETTINGS("설정") }

sealed interface Screen {
    data class Main(val tab: Tab) : Screen
    data object Study : Screen
    data class DayDone(val summary: DaySummary, val wrong: List<Word>) : Screen
    data class PracticeDone(val words: Int, val correct: Int, val wrong: List<Word>) : Screen
    data object PracticeSetup : Screen
    data object RecordBook : Screen
    data class Detail(val wordId: Int) : Screen
    data object Credits : Screen
}

enum class StudyKind { TODAY, MORE_REVIEWS, EXTRA, LISTENING }

data class TodayData(val today: Today, /** 월요일부터 */ val week: List<WeekDay>)

data class WeekDay(val name: String, val studied: Boolean, val isToday: Boolean)

/** 주제와 배운 단어 수(오늘 연습할 수 있는 것) */
data class TopicCount(val topic: String, val words: Int)

enum class WordTab(val title: String) { ALL("전체"), WRONG("오답 노트"), TYPED("내가 쓴 답") }

data class WordRow(val word: Word, /** 다음 복습. "내일", "6일 뒤", "안 배움" */ val next: String)

data class TypedRow(val answer: UnlistedAnswer, val word: Word?, val date: LocalDate)

data class WordList(val tab: WordTab, val topic: String?, val query: String, val rows: List<WordRow>, val typed: List<TypedRow>)

/** [memo]는 오답 노트 단어가 아니면 null. */
data class WordDetail(val word: Word, val next: String, val memo: String?)

/** 앱 전체의 화면 이동과, 화면에 보여 줄 값을 읽어 오는 일을 맡는다. */
class AppModel(val graph: AppGraph) : ViewModel() {
    private val mutableScreens = MutableStateFlow<List<Screen>>(listOf(Screen.Main(Tab.TODAY)))
    val screens = mutableScreens.asStateFlow()

    private val mutableToday = MutableStateFlow<TodayData?>(null)
    val today = mutableToday.asStateFlow()
    private val mutableTopics = MutableStateFlow<List<TopicCount>?>(null)
    val topics = mutableTopics.asStateFlow()
    private val mutableWords = MutableStateFlow<WordList?>(null)
    val words = mutableWords.asStateFlow()
    private val mutableRecords = MutableStateFlow<Records?>(null)
    val records = mutableRecords.asStateFlow()
    private val mutableDetail = MutableStateFlow<WordDetail?>(null)
    val detail = mutableDetail.asStateFlow()

    var study: StudyModel? = null
        private set
    private var searching: Job? = null

    init {
        refresh()
    }

    private fun work(block: suspend () -> Unit) = viewModelScope.launch(graph.worker) { block() }

    // ---- 이동

    fun select(tab: Tab) {
        mutableScreens.value = listOf(Screen.Main(tab))
        refresh()
    }

    private fun push(screen: Screen) = mutableScreens.update { it + screen }

    /** 한 화면 뒤로. 첫 화면이면 false. */
    fun back(): Boolean {
        val now = screens.value
        when {
            now.size > 1 -> mutableScreens.value = now.dropLast(1)
            now.last() != Screen.Main(Tab.TODAY) -> mutableScreens.value = listOf(Screen.Main(Tab.TODAY))
            else -> return false
        }
        if (now.last() == Screen.Study) leaveStudy()
        refresh()
        return true
    }

    /** 오늘 화면으로 돌아간다. */
    fun home() = select(Tab.TODAY)

    // ---- 공부

    fun startStudy(kind: StudyKind) = openStudy {
        StudyModel(graph, viewModelScope) { day, capabilities ->
            when (kind) {
                StudyKind.TODAY -> engine().startSession(day, random, capabilities)
                StudyKind.MORE_REVIEWS -> engine().startMoreReviews(day, random, capabilities)
                StudyKind.EXTRA -> engine().startExtra(day, random, capabilities)
                StudyKind.LISTENING -> engine().startListening(day, random, capabilities)
            }
        }
    }

    fun startPractice(topics: Set<String>) = openStudy {
        StudyModel(graph, viewModelScope) { day, capabilities ->
            engine().startPractice(day, random, capabilities) { book[it]?.topic in topics }
        }
    }

    private fun openStudy(create: () -> StudyModel) {
        if (study != null) return
        val opened = create()
        study = opened
        // 완료 화면이나 연습 준비 화면 위에 쌓지 않는다. 뒤로 가면 오늘 화면이다.
        mutableScreens.value = listOf(Screen.Main(Tab.TODAY), Screen.Study)
        viewModelScope.launch {
            opened.state.first { it == StudyState.Finished }
            if (study === opened) finishStudy(opened)
        }
    }

    private fun finishStudy(opened: StudyModel) {
        val session = opened.session
        leaveStudy()
        work {
            loadToday()
            val result = when (session) {
                null -> null
                is PracticeSession -> Screen.PracticeDone(session.answered, session.correct, session.wrongWords.mapNotNull(graph.book::get))
                is StudySession -> dayDone(session.day)
            }
            mutableScreens.value = listOfNotNull(Screen.Main(Tab.TODAY), result)
        }
    }

    /** 04:00을 넘겨 끝냈으면 시작한 날의 결과. 남은 듣기만 먼저 풀어 오늘 몫이 남았으면 null. */
    private fun dayDone(day: Long): Screen.DayDone? {
        val engine = graph.engine()
        if (day == graph.today() && !engine.today(day).done) return null
        val summary = engine.summary(day)
        return Screen.DayDone(summary, summary.wrongWords.mapNotNull(graph.book::get))
    }

    private fun leaveStudy() {
        study = null
        graph.speaker.stop()
    }

    fun onForeground() {
        study?.let {
            // 하루가 지나 돌아왔으면 어제 하던 공부를 닫고 오늘 화면부터 보여 준다.
            if (it.day < graph.today()) back() else it.onForeground()
        }
        graph.speaker.recheck()
        refresh()
    }

    fun onBackground() {
        study?.onBackground()
    }

    // ---- 화면에 보여 줄 값

    fun refresh() {
        work {
            loadToday()
            if (Screen.PracticeSetup in screens.value) loadTopics()
        }
    }

    private fun loadToday() {
        val day = graph.today()
        val engine = graph.engine()
        val monday = LocalDate.ofEpochDay(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()
        val studied = engine.studiedDays(monday..monday + 6)
        mutableToday.value = TodayData(
            today = engine.today(day),
            week = "월화수목금토일".mapIndexed { i, name -> WeekDay(name.toString(), monday + i in studied, monday + i == day) },
        )
    }

    fun openPractice() {
        mutableTopics.value = null
        push(Screen.PracticeSetup)
        work { loadTopics() }
    }

    private fun loadTopics() {
        val counts = graph.engine().practiceWords(graph.today(), graph.random).groupingBy { graph.book[it.wordId]!!.topic }.eachCount()
        mutableTopics.value = TOPICS.map { TopicCount(it, counts[it] ?: 0) }
    }

    fun openRecords() {
        mutableRecords.value = null
        push(Screen.RecordBook)
        work { mutableRecords.value = graph.engine().records(graph.today()) }
    }

    fun openCredits() = push(Screen.Credits)

    fun search(query: String, tab: WordTab, topic: String?) {
        searching?.cancel()
        searching = work {
            val states = graph.store.allStates().associateBy { it.wordId }
            val today = graph.today()
            val key = searchKey(query)
            fun rows(wanted: (Word) -> Boolean) = graph.book.orderedIds.mapNotNull(graph.book::get)
                .filter { wanted(it) && matches(it, key) }.map { WordRow(it, nextReview(states[it.id]?.dueDay, today)) }
            mutableWords.value = when (tab) {
                WordTab.ALL -> WordList(tab, topic, query, rows { topic == null || it.topic == topic }, emptyList())
                WordTab.WRONG -> WordList(tab, topic, query, rows { isWrongNote(states[it.id]?.lapses) }, emptyList())
                WordTab.TYPED -> WordList(tab, topic, query, emptyList(), typedRows(key))
            }
        }
    }

    private fun typedRows(key: String) = graph.store.unlistedAnswers()
        .map { TypedRow(it, graph.book[it.wordId], graph.dateOf(it.answeredAtMillis)) }
        .filter { key.isEmpty() || key in searchKey(it.answer.text) || it.word?.let { w -> matches(w, key) } == true }

    fun removeTyped(answer: UnlistedAnswer, query: String) {
        work { graph.store.removeUnlisted(answer.id) }
        search(query, WordTab.TYPED, null)
    }

    fun openWord(id: Int) {
        mutableDetail.value = null
        push(Screen.Detail(id))
        work {
            val state = graph.store.state(id)
            mutableDetail.value = WordDetail(
                graph.book[id]!!, nextReview(state?.dueDay, graph.today()), if (isWrongNote(state?.lapses)) graph.store.memo(id) else null,
            )
        }
    }

    fun saveMemo(id: Int, text: String) {
        // 앱을 닫는 중이어도 저장한다.
        viewModelScope.launch(graph.worker + NonCancellable) { graph.store.saveMemo(id, text) }
    }

    private fun isWrongNote(lapses: Int?) = (lapses ?: 0) >= CONFIG.wrongNoteLapses

    // ---- 업데이트

    fun checkUpdate() {
        viewModelScope.launch { graph.update.check() }
    }

    fun download(release: Release) {
        viewModelScope.launch { graph.update.download(release) }
    }

    companion object {
        private val CONFIG = StudyConfig()

        fun nextReview(dueDay: Long?, today: Long): String = when {
            dueDay == null -> "안 배움"
            dueDay <= today -> "오늘"
            dueDay == today + 1 -> "내일"
            else -> "${dueDay - today}일 뒤"
        }

        /** 띄어쓰기와 히라가나·가타카나, 대소문자를 가리지 않고 찾는다. */
        fun searchKey(text: String): String =
            text.filterNot { it.isWhitespace() }.lowercase().map { if (it in 'ァ'..'ヶ') it - 0x60 else it }.joinToString("")

        fun matches(word: Word, key: String) =
            key.isEmpty() || key in searchKey(word.word) || key in searchKey(word.kana) || word.meanings.any { key in searchKey(it) }
    }
}
