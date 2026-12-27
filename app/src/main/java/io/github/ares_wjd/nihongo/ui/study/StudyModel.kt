package io.github.ares_wjd.nihongo.ui.study

import io.github.ares_wjd.nihongo.AppGraph
import io.github.ares_wjd.nihongo.ink.Ink
import io.github.ares_wjd.nihongo.ink.InkData
import io.github.ares_wjd.nihongo.sound.Effect
import io.github.ares_wjd.nihongo.sound.VoiceStatus
import io.github.ares_wjd.nihongo.study.AnswerResult
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.BuildQuiz
import io.github.ares_wjd.nihongo.study.Capabilities
import io.github.ares_wjd.nihongo.study.Card
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.KanaCandidates
import io.github.ares_wjd.nihongo.study.KanaQuiz
import io.github.ares_wjd.nihongo.study.ListeningMode
import io.github.ares_wjd.nihongo.study.MeaningTyping
import io.github.ares_wjd.nihongo.study.PracticeSession
import io.github.ares_wjd.nihongo.study.Question
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Quiz
import io.github.ares_wjd.nihongo.study.Rating
import io.github.ares_wjd.nihongo.study.RelearnWord
import io.github.ares_wjd.nihongo.study.StudyFlow
import io.github.ares_wjd.nihongo.study.StudySession
import io.github.ares_wjd.nihongo.study.alternativeOf
import io.github.ares_wjd.nihongo.study.TypingHint
import io.github.ares_wjd.nihongo.study.TypingQuiz
import io.github.ares_wjd.nihongo.study.WriteQuiz
import io.github.ares_wjd.nihongo.study.TypingStep
import io.github.ares_wjd.nihongo.words.Example
import io.github.ares_wjd.nihongo.words.Word
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class Header(val progress: Float, val remaining: Int)

sealed interface StudyState {
    data object Loading : StudyState

    /** 낼 것이 더 없음 */
    data object Finished : StudyState

    /** 화면 한 장. [id]는 장마다 다르다. */
    sealed interface Step : StudyState {
        val id: Int
        val header: Header
        val word: Word
    }

    data class CardStep(override val id: Int, override val header: Header, override val word: Word, /** 새 단어 또는 바뀐 것 */ val title: String) : Step

    /** [hint]는 뜻 쓰기의 첫 번째가 정답이 아닐 때의 안내. */
    /** [practice]면 듣기를 나중으로 미룰 수 없다. */
    data class QuizStep(
        override val id: Int, override val header: Header, val quiz: Quiz, val hint: TypingHint? = null, val practice: Boolean = false,
        /** 가나로 다른 읽기나 같은 뜻의 단어를 썼을 때의 안내 */
        val notice: String? = null,
    ) : Step {
        override val word get() = quiz.word
    }

    /** [mine]은 내가 쓰거나 고른 답. 맞았거나 모르겠어요면 null. */
    data class AnswerStep(
        override val id: Int,
        override val header: Header,
        override val word: Word,
        val correct: Boolean,
        val mine: String?,
        val picked: Boolean,
        val explanation: String?,
        val note: String?,
    ) : Step
}

/** 예문의 소리와 안내. 공부와 단어장이 같이 쓴다. */
class GraphExamples(private val graph: AppGraph) : ExampleActions {
    override fun speakExample(example: Example) = graph.speaker.speak(example.ja)
    override fun takeExampleHint() = graph.settings.takeExampleHint()
    override fun exampleOpened() = graph.settings.endExampleHint()
}

/** 공부 화면. 순서와 채점은 StudySession, QuizMaker, MeaningTyping이 하고 여기서는 화면에 옮기기만 한다. */
class StudyModel(
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    private val open: AppGraph.(Long, Capabilities) -> StudyFlow?,
) : StudyActions, ExampleActions by GraphExamples(graph) {
    private val mutableState = MutableStateFlow<StudyState>(StudyState.Loading)
    val state = mutableState.asStateFlow()

    private val mutableVoiceNotice = MutableStateFlow(false)

    /** 일본어 음성 설치 안내를 띄울지. */
    val voiceNotice = mutableVoiceNotice.asStateFlow()

    /** 이 공부가 시작한 날. 04:00을 넘겨도 이 날에 기록된다. */
    val day: Long = graph.today()

    /** 시작하기 전에는 null. */
    var session: StudyFlow? = null
        private set
    private val flow get() = checkNotNull(session)
    private lateinit var question: Question
    private var typing: MeaningTyping? = null
    private var lastId = 0

    /** 배운 단어. 문제마다 DB에서 모두 읽지 않도록 한 번 읽고 답할 때마다 더한다. */
    private val learned by lazy { graph.store.startedWordIds().toMutableSet() }

    // 푼 시간. 다른 앱에 가 있던 동안은 뺀다.
    private var shownAt = 0L
    private var leftAt: Long? = null

    init {
        work { start() }
    }

    private suspend fun start() {
        // 음성 준비가 늦으면 기다리지 않고 듣기 없이 시작한다.
        val voice = withTimeoutOrNull(VOICE_WAIT_MILLIS) { graph.speaker.status.first { it != VoiceStatus.LOADING } }
        if (voice == VoiceStatus.MISSING && !graph.settings.voiceNoticeShown) {
            graph.settings.voiceNoticeShown = true
            mutableVoiceNotice.value = true
        }
        val ink = withTimeoutOrNull(INK_WAIT_MILLIS) { graph.recognizer.data.first { it != InkData.Checking } }
        val opened = graph.open(day, Capabilities(listening = voice == VoiceStatus.READY, kanaWriting = ink == InkData.Ready))
        if (opened == null) {
            mutableState.value = StudyState.Finished
        } else {
            session = opened
            showNext()
        }
    }

    override fun cardSeen(from: StudyState) = act<StudyState.CardStep>(from) {
        (flow as StudySession).cardSeen(spent())
        showNext()
    }

    override fun alreadyKnown(from: StudyState) = act<StudyState.CardStep>(from) {
        (flow as StudySession).alreadyKnown(spent())
        showNext()
    }

    override fun choose(from: StudyState, option: Word) = act<StudyState.QuizStep>(from) { step ->
        val quiz = step.quiz as ChoiceQuiz
        val correct = option.id == quiz.word.id
        if (quiz.type == QuestionType.WORD_CHOICE) {
            finish(Rating.of(correct), option.label(), picked = true) { graph.book.judge.explainJapaneseChoice(option.id) }
        } else {
            finish(Rating.of(correct), option.meanings.first(), picked = true) { graph.book.judge.explainMeaningChoice(option.id, learned::contains) }
        }
    }

    override fun build(from: StudyState, kana: String) = act<StudyState.QuizStep>(from) { step ->
        val alternative = (step.quiz as KanaQuiz).alternativeOf(kana)
        if (alternative == null) {
            finish(Rating.of(kana == step.word.kana), kana, picked = false) { null }
        } else {
            // 틀린 답이 아니므로 기록하지 않고 처음부터 다시 쓰게 한다.
            mutableState.value = step.copy(id = ++lastId, notice = alternative.notice)
        }
    }

    override fun type(from: StudyState, text: String) = act<StudyState.QuizStep>(from) { step ->
        when (val result = checkNotNull(typing).submit(text)) {
            TypingStep.Blank -> Unit
            is TypingStep.TryAgain -> mutableState.value = step.copy(hint = result.hint)
            is TypingStep.Correct -> finish(result.rating, null, picked = false) { null }
            is TypingStep.Wrong -> finish(Rating.AGAIN, text.trim(), picked = false) { result.explanation }
        }
    }

    override fun dontKnow(from: StudyState) = act<StudyState.QuizStep>(from) { finish(Rating.AGAIN, null, picked = false) { null } }

    override fun listenLater(from: StudyState) = act<StudyState.QuizStep>(from) {
        (flow as StudySession).listenLater()
        showNext()
    }

    override fun skipListening(from: StudyState) = act<StudyState.QuizStep>(from) {
        when (val now = flow) {
            is StudySession -> now.skipListening()
            is PracticeSession -> now.skipListening()
        }
        showNext()
    }

    override suspend fun kanaCandidates(word: Word, ink: Ink, before: String): List<Char> =
        KanaCandidates.pick(graph.recognizer.recognize(ink, before), KanaCandidates.isKatakanaWord(word.kana))

    override fun cannotWrite(from: StudyState) = act<StudyState.QuizStep>(from) {
        flow.buildInsteadOfWriting()
        showNext()
    }

    override fun next(from: StudyState) = act<StudyState.AnswerStep>(from) {
        // 효과음이 끝나기 전에 넘기면 지난 단어를 다음 화면에서 읽지 않는다.
        graph.speaker.forgetNext()
        showNext()
    }

    override fun speak(word: Word) = graph.speaker.speak(word.kana)

    fun closeVoiceNotice() {
        mutableVoiceNotice.value = false
    }

    fun onForeground() {
        val now = graph.elapsed()
        work {
            leftAt?.let { shownAt += now - it }
            leftAt = null
        }
        graph.speaker.recheck()
    }

    fun onBackground() {
        val now = graph.elapsed()
        work { leftAt = now }
        graph.speaker.stop()
    }

    private fun showNext() {
        val item = flow.next()
        val header = Header(flow.progress, flow.remaining)
        shownAt = graph.elapsed()
        when (item) {
            null -> mutableState.value = StudyState.Finished
            is Card -> {
                val word = graph.book[item.wordId]!!
                mutableState.value = StudyState.CardStep(++lastId, header, word, cardTitle(graph.store.relearn(word.id)))
                speakByItself(word)
            }
            is Question -> {
                question = item
                val quiz = graph.quizMaker.make(item, learned::contains, graph.random)
                typing = if (quiz is TypingQuiz) graph.engine().meaningTyping(graph.book.judge, item.wordId, learned::contains, graph::now) else null
                mutableState.value = StudyState.QuizStep(++lastId, header, quiz, practice = item.source == AnswerSource.PRACTICE)
                // 한국어를 보고 일본어를 떠올리는 문제는 소리가 답이므로 답한 뒤에만 들려준다.
                if (item.type != QuestionType.WORD_CHOICE && quiz !is BuildQuiz && quiz !is WriteQuiz) speakByItself(quiz.word)
            }
        }
    }

    private fun finish(rating: Rating, mine: String?, picked: Boolean, explanation: () -> String?) {
        val word = graph.book[question.wordId]!!
        // 답을 기록하면 이 단어도 배운 단어가 되므로 설명을 먼저 만든다.
        val line = if (rating.isCorrect) null else explanation()
        val result = flow.answer(rating, spent(), graph.now())
        if (graph.store.state(word.id) != null) learned += word.id
        // 이미 알아요의 가나 조립이 남았으면 답을 보여 주지 않고 바로 낸다.
        if (question.source == AnswerSource.KNOWN_CHECK && result == AnswerResult.CORRECT && question.type == QuestionType.MEANING_TYPING) return showNext()
        mutableState.value = StudyState.AnswerStep(
            id = ++lastId,
            header = Header(flow.progress, flow.remaining),
            word = word,
            correct = rating.isCorrect,
            mine = mine.takeIf { !rating.isCorrect },
            picked = picked,
            explanation = line,
            note = when (result) {
                AnswerResult.CORRECT -> null
                AnswerResult.WRONG_RETRY -> "조금 뒤에 다시 나와요."
                AnswerResult.WRONG_FINISHED -> "오늘은 그만 나오고 내일 다시 나와요."
                AnswerResult.PRACTICE_WRONG -> "내일 복습에 다시 나와요."
                AnswerResult.LEARN_AS_NEW -> "새 단어로 배울게요. 조금 뒤에 다시 나와요."
            },
        )
        if (soundsByItself()) graph.speaker.play(if (rating.isCorrect) Effect.RIGHT else Effect.WRONG, then = word.kana)
    }

    private fun speakByItself(word: Word) {
        if (soundsByItself()) speak(word)
    }

    /**
     * 화면이 바뀔 때 단어 소리와 효과음이 저절로 나오는지. 오늘 "지금은 못 들어요"를 골랐으면 버튼을 눌러야만 나온다.
     * 남은 듣기 문제를 푸는 동안은 들을 수 있는 때이므로 나온다.
     */
    private fun soundsByItself() = when (val now = flow) {
        is StudySession -> now.listeningMode == ListeningMode.NORMAL || (now.listeningOnly && now.listeningMode == ListeningMode.LATER)
        is PracticeSession -> !now.skipped && graph.engine().soundsByItself(day)
    }

    private fun spent() = (graph.elapsed() - shownAt).coerceAtLeast(0)

    /** 화면에 보이는 [from]에서 누른 것만 받는다. 두 번 눌러도 한 번만 처리된다. */
    private inline fun <reified S : StudyState> act(from: StudyState, crossinline block: (S) -> Unit) = work {
        if (state.value === from && from is S) block(from)
    }

    private fun work(block: suspend () -> Unit) {
        scope.launch(graph.worker) { block() }
    }

    private companion object {
        const val VOICE_WAIT_MILLIS = 3_000L
        const val INK_WAIT_MILLIS = 1_000L
    }
}

/** 카드 맨 위의 글. 정정된 단어는 무엇이 바뀌었는지 알린다. */
fun cardTitle(relearn: RelearnWord?): String = listOfNotNull(
    "뜻이 바뀌었어요".takeIf { relearn?.meaning == true },
    "읽는 법이 바뀌었어요".takeIf { relearn?.reading == true },
).joinToString("\n").ifEmpty { "새 단어" }

/** 水(みず). 가나 단어는 한 번만. */
fun Word.label() = if (word == kana) word else "$word($kana)"
