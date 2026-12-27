package io.github.ares_wjd.nihongo.ui.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ares_wjd.nihongo.AppGraph
import io.github.ares_wjd.nihongo.backup.Backup
import io.github.ares_wjd.nihongo.data.Release
import io.github.ares_wjd.nihongo.data.UpdateState
import io.github.ares_wjd.nihongo.data.WordBook
import io.github.ares_wjd.nihongo.data.WordUpdateState
import io.github.ares_wjd.nihongo.sound.Effect
import io.github.ares_wjd.nihongo.study.DayMark
import io.github.ares_wjd.nihongo.study.DaySummary
import io.github.ares_wjd.nihongo.study.MatchBoard
import io.github.ares_wjd.nihongo.study.MatchGame
import io.github.ares_wjd.nihongo.study.MatchPick
import io.github.ares_wjd.nihongo.study.PracticeSession
import io.github.ares_wjd.nihongo.study.Records
import io.github.ares_wjd.nihongo.study.Streak
import io.github.ares_wjd.nihongo.study.StudyFlow
import io.github.ares_wjd.nihongo.study.StudySession
import io.github.ares_wjd.nihongo.study.Today
import io.github.ares_wjd.nihongo.study.UnlistedAnswer
import io.github.ares_wjd.nihongo.ui.study.StudyModel
import io.github.ares_wjd.nihongo.ui.study.StudyState
import io.github.ares_wjd.nihongo.words.TOPICS
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordPack
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Tab(val title: String) { TODAY("오늘"), WORDS("단어장"), SETTINGS("설정") }

sealed interface Screen {
    data class Main(val tab: Tab) : Screen
    data object Study : Screen
    data class DayDone(val summary: DaySummary, val wrong: List<Word>) : Screen
    data class PracticeDone(val words: Int, val correct: Int, val wrong: List<Word>) : Screen
    data object PracticeSetup : Screen
    data object Match : Screen
    data object RecordBook : Screen
    data class Detail(val wordId: Int) : Screen
    data object Rules : Screen
    data object Credits : Screen
}

enum class StudyKind { TODAY, MORE_REVIEWS, EXTRA, LISTENING }

data class TodayData(val today: Today, val streak: Streak, /** 월요일부터 */ val week: List<WeekDay>)

data class WeekDay(val name: String, val mark: DayMark, val isToday: Boolean)

/** 주제와 배운 단어 수(오늘 연습할 수 있는 것) */
data class TopicCount(val topic: String, val words: Int)

enum class WordTab(val title: String) { ALL("전체"), WRONG("오답 노트"), TYPED("내가 쓴 답") }

/** [word]는 화면에 보일 때 읽는다. */
class WordRow(val id: Int, /** 다음 복습. "내일", "6일 뒤", "안 배움" */ val next: String, private val book: WordBook) {
    val word: Word get() = book[id]!!
}

data class TypedRow(val answer: UnlistedAnswer, val word: Word?, val date: LocalDate)

data class WordList(val tab: WordTab, val topic: String?, val query: String, val rows: List<WordRow>, val typed: List<TypedRow>)

/** 짝 맞추기 한 판과 거기 나온 단어. */
data class MatchView(val board: MatchBoard, val words: Map<Int, Word>)

/** [memo]는 오답 노트 단어도 아니고 적어 둔 것도 없으면 null. */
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

    private val mutableWordsInfo = MutableStateFlow<WordsInfo?>(null)
    val wordsInfo = mutableWordsInfo.asStateFlow()
    private val mutableMatch = MutableStateFlow<MatchView?>(null)
    val match = mutableMatch.asStateFlow()
    private var game: MatchGame? = null
    private var matchSounds = false
    private var matchDay = 0L

    var study: StudyModel? = null
        private set

    /** 연 공부를 마치면 완료음을 낼지. 아직 끝내지 않은 오늘 몫을 풀 때만 true다. [work] 안에서만 쓴다. */
    private var soundsWhenDone = false
    private var searching: Job? = null

    init {
        refresh()
        work { graph.book.pack.warmUp() }
        viewModelScope.launch { graph.update.findDownloaded() }
    }

    private fun work(block: suspend () -> Unit) = viewModelScope.launch(graph.worker) { block() }

    // ---- 이동

    fun select(tab: Tab) {
        if (screens.value.last() == Screen.Match) graph.speaker.stop()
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
        val left = study?.session.takeIf { now.last() == Screen.Study }
        if (now.last() == Screen.Study) leaveStudy()
        if (now.last() == Screen.Match) graph.speaker.stop()
        refresh()
        soundIfDoneToday(left)
        return true
    }

    /** 오늘 화면으로 돌아간다. */
    fun home() = select(Tab.TODAY)

    /** 알림을 눌러 들어왔다. 하던 공부는 닫고(기록은 남는다) 오늘 화면을 보여 준다. */
    fun openFromReminder() {
        val left = study?.session
        if (study != null) leaveStudy()
        home()
        soundIfDoneToday(left)
    }

    // ---- 공부

    fun startStudy(kind: StudyKind) = openStudy {
        StudyModel(graph, viewModelScope) { day, capabilities ->
            soundsWhenDone = kind == StudyKind.TODAY && store.day(day)?.finished != true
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
            soundsWhenDone = false
            engine().startPractice(day, random, capabilities) { it in book && book.pack.topic(it) in topics }
        }
    }

    /** 짝 맞추기. 기록을 남기지 않으므로 하던 판은 저장하지 않는다. */
    fun startMatch(topics: Set<String>) {
        val from = screens.value
        work {
            val book = graph.book
            matchDay = graph.today()
            val words = graph.engine().practiceWords(matchDay, graph.random) { it in book && book.pack.topic(it) in topics }.map { it.wordId }
            // 준비하는 사이에 다른 화면으로 갔으면 끌고 오지 않는다.
            if (words.isEmpty() || screens.value != from) return@work
            // 듣기를 미루거나 건너뛴 날에는 소리를 내지 않는다.
            matchSounds = graph.engine().soundsByItself(matchDay)
            game = MatchGame(words, graph.config.matchPairs, graph.random, book.judge::sharesMeaning)
            dealMatch()
            mutableScreens.value = listOf(Screen.Main(Tab.TODAY), Screen.Match)
        }
    }

    /** 두 번 눌려도 한 판만 낸다. */
    fun nextMatch() = work { if (match.value?.board?.done == true) dealMatch() }

    private fun dealMatch() {
        val board = checkNotNull(game).next()
        mutableMatch.value = MatchView(board, board.words.associateWith { graph.book[it]!! })
    }

    fun pickMatch(pick: MatchPick) {
        val view = match.value ?: return
        val board = view.board.pick(pick)
        mutableMatch.value = view.copy(board = board)
        if (matchSounds && board.matched.size > view.board.matched.size) graph.speaker.speak(view.words.getValue(pick.wordId).kana)
    }

    /** 잘못 이은 표시를 지운다. 그 사이 다른 것을 눌렀으면 그대로 둔다. */
    fun clearWrong(shown: MatchBoard) = mutableMatch.update { if (it?.board === shown) it.copy(board = shown.clearWrong()) else it }

    private fun openStudy(create: () -> StudyModel) {
        if (study != null) return
        graph.backup.changed()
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
            if (result is Screen.DayDone) soundDone(session)
            useNewWords()
            loadToday()
        }
    }

    /** 04:00을 넘겨 끝냈으면 시작한 날의 결과. 남은 듣기만 먼저 풀어 오늘 몫이 남았으면 null. */
    private fun dayDone(day: Long): Screen.DayDone? {
        val engine = graph.engine()
        if (day == graph.today() && !engine.today(day).done) return null
        val summary = engine.summary(day)
        return Screen.DayDone(summary, summary.wrongWords.mapNotNull(graph.book::get))
    }

    /** 마지막 답 화면에서 닫으면 완료 화면 대신 오늘 화면에서 "오늘 완료"를 처음 본다. */
    private fun soundIfDoneToday(left: StudyFlow?) {
        if (left != null) work { if (today.value?.today?.done == true) soundDone(left) }
    }

    /** 오늘 몫을 마친 소리. 한 번만 나고, "지금은 못 들어요"를 고른 날에는 나지 않는다. */
    private fun soundDone(session: StudyFlow?) {
        if (soundsWhenDone && session is StudySession && session.remaining == 0 && graph.engine().soundsByItself(session.day)) graph.speaker.play(Effect.DONE)
        soundsWhenDone = false
    }

    private fun leaveStudy() {
        study = null
        graph.speaker.stop()
        saveToDrive()
    }

    fun onForeground() {
        study?.let {
            // 하루가 지나 돌아왔으면 어제 하던 공부를 닫고 오늘 화면부터 보여 준다.
            if (it.day < graph.today()) back() else it.onForeground()
        }
        // 짝 맞추기도 단어와 소리를 그날 것으로 다시 고르게 한다.
        if (screens.value.last() == Screen.Match && matchDay < graph.today()) home()
        graph.speaker.recheck()
        graph.reminder.opened()
        refresh()
        if (study == null) saveToDrive()
    }

    fun onBackground() {
        graph.reminder.closed()
        study?.onBackground()
        if (screens.value.last().let { it == Screen.Match || it is Screen.DayDone }) graph.speaker.stop()
    }

    // ---- 화면에 보여 줄 값

    fun refresh() {
        work {
            useNewWords()
            loadToday()
            if (Screen.PracticeSetup in screens.value) loadTopics()
        }
    }

    private fun loadToday() {
        mutableWordsInfo.value = graph.book.pack.run { WordsInfo(date, shownIds.size) }
        val day = graph.today()
        val engine = graph.engine()
        val monday = LocalDate.ofEpochDay(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()
        val today = engine.today(day) // 끝낸 날인지가 여기서 정해지므로 먼저
        val streak = engine.streak(day)
        val marks = engine.marks(monday..monday + 6, day, streak)
        mutableToday.value = TodayData(
            today = today,
            streak = streak,
            week = "월화수목금토일".mapIndexed { i, name -> WeekDay(name.toString(), marks[i], monday + i == day) },
        )
    }

    fun openPractice() {
        mutableTopics.value = null
        push(Screen.PracticeSetup)
        work { loadTopics() }
    }

    private fun loadTopics() {
        val counts = graph.engine().practiceWords(graph.today(), graph.random).groupingBy { graph.book.pack.topic(it.wordId) }.eachCount()
        mutableTopics.value = TOPICS.map { TopicCount(it, counts[it] ?: 0) }
    }

    fun openRecords() {
        mutableRecords.value = null
        push(Screen.RecordBook)
        work { mutableRecords.value = graph.engine().records(graph.today(), laterGoalMinutes = graph.settings.chosenGoal) }
    }

    fun openRules() = push(Screen.Rules)

    fun openCredits() = push(Screen.Credits)

    private var lastSearch: Triple<String, WordTab, String?>? = null

    fun search(query: String, tab: WordTab, topic: String?) {
        lastSearch = Triple(query, tab, topic)
        searching?.cancel()
        searching = work {
            val states = graph.store.allStates().associateBy { it.wordId }
            val today = graph.today()
            fun rows(wanted: (Int) -> Boolean) = graph.book.pack.search(query).filter(wanted).map { WordRow(it, nextReview(states[it]?.dueDay, today), graph.book) }
            mutableWords.value = when (tab) {
                WordTab.ALL -> WordList(tab, topic, query, rows { topic == null || graph.book.pack.topic(it) == topic }, emptyList())
                WordTab.WRONG -> WordList(tab, topic, query, rows { isWrongNote(states[it]?.lapses) }, emptyList())
                WordTab.TYPED -> WordList(tab, topic, query, emptyList(), typedRows(query))
            }
        }
    }

    private fun typedRows(query: String): List<TypedRow> {
        val key = WordPack.searchKey(query)
        val found = graph.book.pack.search(query).toSet()
        return graph.store.unlistedAnswers().filter { key.isEmpty() || it.wordId in found || key in WordPack.searchKey(it.text) }
            .map { TypedRow(it, graph.book[it.wordId], graph.dateOf(it.answeredAtMillis)) }
    }

    fun removeTyped(answer: UnlistedAnswer, query: String) {
        work { graph.store.removeUnlisted(answer.id) }
        search(query, WordTab.TYPED, null)
    }

    fun openWord(id: Int) {
        mutableDetail.value = null
        push(Screen.Detail(id))
        work { loadDetail(id) }
    }

    private fun loadDetail(id: Int) {
        val state = graph.store.state(id)
        // 정정으로 다시 배우는 단어처럼 오답 노트에서 빠져도 적어 둔 메모는 보여 준다.
        val memo = graph.store.memo(id).takeIf { isWrongNote(state?.lapses) || it.isNotEmpty() }
        mutableDetail.value = WordDetail(graph.book[id]!!, nextReview(state?.dueDay, graph.today()), memo)
    }

    fun saveMemo(id: Int, text: String) {
        // 앱을 닫는 중이어도 저장한다.
        viewModelScope.launch(graph.worker + NonCancellable) { graph.store.saveMemo(id, text) }
    }

    private fun isWrongNote(lapses: Int?) = (lapses ?: 0) >= graph.config.wrongNoteLapses

    // ---- 드라이브

    /** 공부가 끝났거나 앱을 열었을 때. 조용히 하고 실패해도 학습에는 영향이 없다. */
    private fun saveToDrive() {
        graph.background.launch { graph.backup.saveQuietly() }
    }

    /** 설정에서 누른 것. 되돌린 뒤 다른 화면의 값도 새로 읽는다. */
    fun backup(action: suspend Backup.() -> Unit) {
        graph.background.launch {
            graph.backup.action()
            // 되돌리는 사이에 시작한 공부는 전의 기록으로 만든 것이라 닫는다.
            if (graph.backup.state.value.restored && study != null) viewModelScope.launch { back() }
            refresh()
        }
    }

    // ---- 업데이트

    fun checkUpdate() {
        viewModelScope.launch {
            graph.update.check()
            // 앱이 새로우면 단어도 함께 들어 있으므로 앱만 받는다.
            if (graph.update.state.value.let { it is UpdateState.UpToDate || it == UpdateState.Failed(null) }) {
                graph.wordUpdate.check { graph.book.pack }
                refresh()
            }
        }
    }

    /** 받아 둔 단어가 있으면 바꾼다. 하던 공부나 짝 맞추기가 있으면 끝난 뒤에 한다. */
    private fun useNewWords() {
        if (graph.wordUpdate.state.value != WordUpdateState.Waiting || study != null || screens.value.last() == Screen.Match) return
        val before = graph.book.pack.dataVersion
        graph.useNewWords()
        graph.wordUpdate.changed(graph.book.pack.run { shownIds.size.takeIf { dataVersion != before } })
        // 열려 있던 단어장과 단어 화면도 새 단어로 다시 읽는다.
        lastSearch?.let { (query, tab, topic) -> search(query, tab, topic) }
        (screens.value.last() as? Screen.Detail)?.let { loadDetail(it.wordId) }
    }

    fun download(release: Release) {
        viewModelScope.launch { graph.update.download(release) }
    }

    companion object {
        fun nextReview(dueDay: Long?, today: Long): String = when {
            dueDay == null -> "안 배움"
            dueDay <= today -> "오늘"
            dueDay == today + 1 -> "내일"
            else -> "${dueDay - today}일 뒤"
        }
    }
}
