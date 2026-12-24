package io.github.ares_wjd.nihongo.ui.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ares_wjd.nihongo.AppGraph
import io.github.ares_wjd.nihongo.sound.VoiceStatus
import io.github.ares_wjd.nihongo.study.AnswerResult
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.BuildQuiz
import io.github.ares_wjd.nihongo.study.Capabilities
import io.github.ares_wjd.nihongo.study.Card
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.MeaningTyping
import io.github.ares_wjd.nihongo.study.Question
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.Quiz
import io.github.ares_wjd.nihongo.study.Rating
import io.github.ares_wjd.nihongo.study.StudySession
import io.github.ares_wjd.nihongo.study.TypingHint
import io.github.ares_wjd.nihongo.study.TypingQuiz
import io.github.ares_wjd.nihongo.study.TypingStep
import io.github.ares_wjd.nihongo.words.Word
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

    data class CardStep(override val id: Int, override val header: Header, override val word: Word) : Step

    /** [hint]는 뜻 쓰기의 첫 번째가 정답이 아닐 때의 안내. */
    data class QuizStep(override val id: Int, override val header: Header, val quiz: Quiz, val hint: TypingHint? = null) : Step {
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

/** 공부 화면. 순서와 채점은 StudySession, QuizMaker, MeaningTyping이 하고 여기서는 화면에 옮기기만 한다. */
class StudyViewModel(private val graph: AppGraph, private val open: AppGraph.(Long, Capabilities) -> StudySession?) : ViewModel(), StudyActions {
    private val mutableState = MutableStateFlow<StudyState>(StudyState.Loading)
    val state = mutableState.asStateFlow()

    private val mutableVoiceNotice = MutableStateFlow(false)

    /** 일본어 음성 설치 안내를 띄울지. */
    val voiceNotice = mutableVoiceNotice.asStateFlow()

    private lateinit var session: StudySession
    private lateinit var question: Question
    private var typing: MeaningTyping? = null
    private var lastId = 0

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
        val opened = graph.open(graph.today(), Capabilities(listening = voice == VoiceStatus.READY))
        if (opened == null) {
            mutableState.value = StudyState.Finished
        } else {
            session = opened
            showNext()
        }
    }

    override fun cardSeen(from: StudyState) = act<StudyState.CardStep>(from) {
        session.cardSeen(spent())
        showNext()
    }

    override fun alreadyKnown(from: StudyState) = act<StudyState.CardStep>(from) {
        session.alreadyKnown(spent())
        showNext()
    }

    override fun choose(from: StudyState, option: Word) = act<StudyState.QuizStep>(from) { step ->
        val quiz = step.quiz as ChoiceQuiz
        val correct = option.id == quiz.word.id
        if (quiz.type == QuestionType.WORD_CHOICE) {
            finish(Rating.of(correct), option.label(), picked = true) { graph.book.judge.explainJapaneseChoice(option.id) }
        } else {
            finish(Rating.of(correct), option.meanings.first(), picked = true) { graph.book.judge.explainMeaningChoice(option.id, learned()) }
        }
    }

    override fun build(from: StudyState, kana: String) = act<StudyState.QuizStep>(from) { step ->
        finish(Rating.of(kana == step.word.kana), kana, picked = false) { null }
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

    /** "지금은 못 들어요" */
    override fun cannotListen(from: StudyState) = act<StudyState.QuizStep>(from) {
        session.stopListening()
        showNext()
    }

    override fun next(from: StudyState) = act<StudyState.AnswerStep>(from) { showNext() }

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

    override fun onCleared() = graph.speaker.stop()

    private fun showNext() {
        val item = session.next()
        val header = Header(session.progress, session.remaining)
        shownAt = graph.elapsed()
        when (item) {
            null -> mutableState.value = StudyState.Finished
            is Card -> {
                val word = graph.book[item.wordId]!!
                mutableState.value = StudyState.CardStep(++lastId, header, word)
                speak(word)
            }
            is Question -> {
                question = item
                val quiz = graph.quizMaker.make(item, learned(), graph.random)
                typing = if (quiz is TypingQuiz) graph.engine().meaningTyping(graph.book.judge, item.wordId, graph::now) else null
                mutableState.value = StudyState.QuizStep(++lastId, header, quiz)
                // 한국어를 보고 일본어를 떠올리는 문제는 소리가 답이므로 답한 뒤에만 들려준다.
                if (item.type != QuestionType.WORD_CHOICE && quiz !is BuildQuiz) speak(quiz.word)
            }
        }
    }

    private fun finish(rating: Rating, mine: String?, picked: Boolean, explanation: () -> String?) {
        val word = graph.book[question.wordId]!!
        // 답을 기록하면 이 단어도 배운 단어가 되므로 설명을 먼저 만든다.
        val line = if (rating.isCorrect) null else explanation()
        val result = session.answer(rating, spent(), graph.now())
        // 이미 알아요의 가나 조립이 남았으면 답을 보여 주지 않고 바로 낸다.
        if (question.source == AnswerSource.KNOWN_CHECK && result == AnswerResult.CORRECT && question.type == QuestionType.MEANING_TYPING) return showNext()
        mutableState.value = StudyState.AnswerStep(
            id = ++lastId,
            header = Header(session.progress, session.remaining),
            word = word,
            correct = rating.isCorrect,
            mine = mine.takeIf { !rating.isCorrect },
            picked = picked,
            explanation = line,
            note = when (result) {
                AnswerResult.CORRECT -> null
                AnswerResult.WRONG_RETRY -> "조금 뒤에 다시 나와요."
                AnswerResult.WRONG_FINISHED -> "오늘은 그만 나오고 내일 다시 나와요."
                AnswerResult.LEARN_AS_NEW -> "새 단어로 배울게요. 조금 뒤에 다시 나와요."
            },
        )
        speak(word)
    }

    private fun spent() = (graph.elapsed() - shownAt).coerceAtLeast(0)

    private fun learned(): (Int) -> Boolean = graph.store.startedWordIds().let { ids -> ids::contains }

    /** 화면에 보이는 [from]에서 누른 것만 받는다. 두 번 눌러도 한 번만 처리된다. */
    private inline fun <reified S : StudyState> act(from: StudyState, crossinline block: (S) -> Unit) = work {
        if (state.value === from && from is S) block(from)
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch(graph.worker) { block() }
    }

    private companion object {
        const val VOICE_WAIT_MILLIS = 3_000L
    }
}

/** 水(みず). 가나 단어는 한 번만. */
fun Word.label() = if (word == kana) word else "$word($kana)"
