package io.github.ares_wjd.nihongo.ui.study

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.ink.Ink
import io.github.ares_wjd.nihongo.study.BuildQuiz
import io.github.ares_wjd.nihongo.study.ChoiceQuiz
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.TypingHint
import io.github.ares_wjd.nihongo.study.TypingQuiz
import io.github.ares_wjd.nihongo.study.WriteQuiz
import io.github.ares_wjd.nihongo.study.endsEarly
import io.github.ares_wjd.nihongo.ui.common.ActionIcon
import io.github.ares_wjd.nihongo.ui.common.Japanese
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.MainButton
import io.github.ares_wjd.nihongo.ui.common.Panel
import io.github.ares_wjd.nihongo.ui.common.PanelButton
import io.github.ares_wjd.nihongo.ui.common.QuietButton
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.common.WordPicture
import io.github.ares_wjd.nihongo.ui.common.WordTitle
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.words.Word

/** 화면에서 누를 수 있는 것. */
interface StudyActions {
    fun cardSeen(from: StudyState)
    fun alreadyKnown(from: StudyState)
    fun choose(from: StudyState, option: Word)
    fun build(from: StudyState, kana: String)

    /** 가나 쓰기의 후보. [before]는 앞에 쓴 글자. */
    suspend fun kanaCandidates(word: Word, ink: Ink, before: String): List<Char>

    /** 여러 번 써도 후보에 없어 이 문제만 가나 조립으로 바꾼다. */
    fun cannotWrite(from: StudyState)
    fun type(from: StudyState, text: String)
    fun dontKnow(from: StudyState)
    fun listenLater(from: StudyState)
    fun skipListening(from: StudyState)
    fun next(from: StudyState)
    fun speak(word: Word)
}

/** 카드, 문제, 답 화면. 닫기와 뒤로 가기는 묻지 않고 [onClose]를 부른다. */
@Composable
fun StudyScreen(state: StudyState, actions: StudyActions, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (state is StudyState.Step) {
                TopBar(state.header, onClose)
                // 장이 바뀌면 스크롤과 입력을 새로 시작한다.
                key(state.id) { Step(state, actions) }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
    }
}

@Composable
private fun TopBar(header: Header, onClose: () -> Unit) {
    val progress by animateFloatAsState(header.progress, label = "progress")
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ActionIcon(R.drawable.ic_close, "닫기", onClose, tint = colors.subText)
        LinearProgressIndicator(
            progress = { progress }, modifier = Modifier.weight(1f).padding(horizontal = 8.dp).height(8.dp),
            color = colors.main, trackColor = colors.line, gapSize = 0.dp, drawStopIndicator = {},
        )
        Text("${header.remaining}", Modifier.padding(start = 6.dp).semantics { contentDescription = "남은 문제 ${header.remaining}개" }, color = colors.subText, fontSize = 16.sp)
    }
}

@Composable
private fun Step(state: StudyState.Step, actions: StudyActions) {
    when (state) {
        is StudyState.CardStep -> CardBody(state, actions)
        is StudyState.AnswerStep -> AnswerBody(state, actions)
        is StudyState.QuizStep -> when (val quiz = state.quiz) {
            is ChoiceQuiz -> ChoiceBody(state, quiz, actions)
            is TypingQuiz -> TypingBody(state, actions)
            is BuildQuiz -> BuildBody(state, quiz, actions)
            is WriteQuiz -> WriteBody(state, quiz, actions)
        }
    }
}

@Composable
private fun CardBody(state: StudyState.CardStep, actions: StudyActions) = ScreenBody(
    bottom = {
        SubButton("이미 알아요", { actions.alreadyKnown(state) })
        MainButton("다음", { actions.cardSeen(state) })
    },
) {
    Text(state.title, Modifier.padding(bottom = 12.dp), color = colors.main, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    WordDetails(state.word) { actions.speak(state.word) }
}

/** 그림, 표기, 가나, 뜻, 다른 읽기, 예문. 카드, 답 화면, 단어장이 같이 쓴다. */
@Composable
fun ColumnScope.WordDetails(word: Word, onSpeak: () -> Unit) {
    WordPicture(word, Modifier.padding(bottom = 12.dp))
    WordTitle(word, onSpeak)
    Text(word.meanings.first(), color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 30.sp)
    val others = word.meanings.drop(1)
    if (others.isNotEmpty()) Text(others.joinToString(", "), Modifier.padding(top = 2.dp), color = colors.subText, fontSize = 16.sp, textAlign = TextAlign.Center)
    word.readingNote?.let { JapaneseText(it, Modifier.padding(top = 8.dp), size = 15) }
    word.example?.let { example ->
        Spacer(Modifier.height(16.dp))
        Panel {
            val text = buildAnnotatedString {
                append(example.ja)
                addStyle(SpanStyle(color = colors.main, fontWeight = FontWeight.Bold), example.start, example.start + example.length)
            }
            Text(text, color = colors.text, fontSize = 19.sp, lineHeight = 27.sp, style = TextStyle(localeList = Japanese))
            Text(example.ko, color = colors.subText, fontSize = 16.sp, lineHeight = 22.sp)
        }
    }
}

@Composable
internal fun Guide(text: String) = Text(text, Modifier.padding(bottom = 16.dp), color = colors.subText, fontSize = 16.sp, textAlign = TextAlign.Center)

/** 한국어 뜻과 그림. 그림은 늘 뜻과 함께 보인다. */
@Composable
private fun MeaningPrompt(word: Word) {
    WordPicture(word, Modifier.padding(bottom = 12.dp), size = 124)
    Text(word.meanings.first(), color = colors.text, fontSize = 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
}

@Composable
internal fun ColumnScope.DontKnow(state: StudyState, actions: StudyActions) =
    QuietButton("모르겠어요", { actions.dontKnow(state) }, Modifier.align(Alignment.CenterHorizontally))

@Composable
private fun ChoiceBody(state: StudyState.QuizStep, quiz: ChoiceQuiz, actions: StudyActions) {
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) CannotListenDialog({ actions.listenLater(state) }, { actions.skipListening(state) }) { asking = false }
    ChoiceContent(state, quiz, actions) { if (state.practice) actions.skipListening(state) else asking = true }
}

/** "지금은 못 들어요"를 눌렀을 때. */
@Composable
private fun CannotListenDialog(onLater: () -> Unit, onSkip: () -> Unit, onClose: () -> Unit) = Dialog(onClose) {
    Surface(shape = RoundedCornerShape(24.dp), color = colors.background) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("어느 쪽이든 틀린 것으로 세지 않아요", Modifier.padding(bottom = 6.dp), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Choice("나중에 할게요", "오늘 화면에 남겨 둘게요.", onLater)
            Choice("오늘은 건너뛸게요", "오늘은 듣기 대신 다른 문제가 나와요.", onSkip)
        }
    }
}

@Composable
private fun Choice(text: String, detail: String, onClick: () -> Unit) = PanelButton(onClick) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, fontSize = 17.sp, textAlign = TextAlign.Center)
        Text(detail, color = colors.subText, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceContent(state: StudyState.QuizStep, quiz: ChoiceQuiz, actions: StudyActions, onCannotListen: () -> Unit) = ScreenBody(
    bottom = {
        for (option in quiz.options) PanelButton({ actions.choose(state, option) }) {
            if (quiz.type == QuestionType.WORD_CHOICE) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    JapaneseText(option.word, size = 21, color = colors.text)
                    if (option.kana != option.word) JapaneseText(option.kana, size = 14)
                }
            } else {
                Text(option.meanings.first(), fontSize = 17.sp, textAlign = TextAlign.Center)
            }
        }
        if (quiz.type == QuestionType.LISTENING_CHOICE) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuietButton("지금은 못 들어요", onCannotListen)
                QuietButton("모르겠어요", { actions.dontKnow(state) })
            }
        } else {
            DontKnow(state, actions)
        }
    },
) {
    when (quiz.type) {
        QuestionType.LISTENING_CHOICE -> {
            Guide("소리를 듣고 뜻을 고르세요")
            FilledIconButton({ actions.speak(quiz.word) }, Modifier.size(112.dp), shape = CircleShape) {
                Icon(painterResource(R.drawable.ic_sound), "다시 듣기", Modifier.size(52.dp))
            }
        }
        QuestionType.WORD_CHOICE -> {
            Guide("일본어를 고르세요")
            MeaningPrompt(quiz.word)
        }
        else -> {
            Guide("뜻을 고르세요")
            WordTitle(quiz.word, { actions.speak(quiz.word) })
        }
    }
}

@Composable
private fun TypingBody(state: StudyState.QuizStep, actions: StudyActions) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = { if (text.isNotBlank()) actions.type(state, text) }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    // 말투나 오타는 쓴 답을 남겨 고치게 하고, 그 밖에는 비운다.
    LaunchedEffect(state.hint) { if (state.hint == TypingHint.AGAIN) text = "" }

    ScreenBody(
        bottom = {
            MainButton("확인", submit, enabled = text.isNotBlank())
            DontKnow(state, actions)
        },
    ) {
        Guide("뜻을 한국어로 쓰세요")
        WordTitle(state.word, { actions.speak(state.word) })
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus).testTag("meaning"), singleLine = true,
            textStyle = TextStyle(fontSize = 20.sp, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false, hintLocales = LocaleList("ko-KR")),
            // 완료 키로 제출해도 자판은 닫지 않는다. 한 번 더 쓸 수 있다.
            keyboardActions = KeyboardActions(onDone = { submit() }),
            shape = RoundedCornerShape(14.dp),
        )
        state.hint?.let {
            Text(it.message, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = colors.wrong, fontSize = 16.sp, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuildBody(state: StudyState.QuizStep, quiz: BuildQuiz, actions: StudyActions) {
    // 누른 타일의 자리. 같은 글자가 두 개 있을 수 있어 글자가 아니라 자리를 기억한다.
    var picked by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val length = quiz.word.kana.length
    val full = picked.size == length
    ScreenBody(
        bottom = {
            FlowRow(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quiz.tiles.forEachIndexed { i, kana ->
                    val used = i in picked
                    KanaTile(kana, enabled = !used) {
                        if (!full) {
                            picked = picked + i
                            val built = picked.joinToString("") { quiz.tiles[it].toString() }
                            if (quiz.endsEarly(built)) actions.build(state, built)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SubButton("지우기", { picked = picked.dropLast(1) }, Modifier.weight(1f), enabled = picked.isNotEmpty())
                MainButton("확인", { actions.build(state, picked.joinToString("") { quiz.tiles[it].toString() }) }, Modifier.weight(1f), enabled = full)
            }
            DontKnow(state, actions)
        },
    ) {
        KanaGuide(state.notice, "가나를 순서대로 누르세요")
        MeaningPrompt(quiz.word)
        KanaSlots(picked.joinToString("") { quiz.tiles[it].toString() }, length)
    }
}

/** 무엇을 할지. 다른 읽기나 같은 뜻의 단어로 답했으면 그 안내로 바뀐다. */
@Composable
internal fun KanaGuide(notice: String?, guide: String) = Text(
    notice ?: guide, Modifier.padding(bottom = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
    color = if (notice == null) colors.subText else colors.main, fontSize = 16.sp, fontWeight = if (notice == null) null else FontWeight.SemiBold,
    textAlign = TextAlign.Center, style = TextStyle(localeList = Japanese),
)

/** 누르는 가나 한 글자. 조립의 타일과 쓰기의 후보에 쓴다. */
@Composable
internal fun KanaTile(kana: Char, enabled: Boolean, onClick: () -> Unit) = Surface(
    onClick, Modifier.alpha(if (enabled) 1f else 0.25f), enabled, shape = RoundedCornerShape(12.dp), color = colors.panel, border = BorderStroke(1.dp, colors.line),
) { KanaCell(kana.toString()) }

/** 답이 들어가는 칸. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KanaSlots(answer: String, length: Int, space: Dp = 18.dp) = FlowRow(
    Modifier.padding(top = space).semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    repeat(length) { i -> Box(Modifier.background(colors.line, RoundedCornerShape(10.dp))) { KanaCell(answer.getOrNull(i)?.toString() ?: "") } }
}

@Composable
private fun KanaCell(text: String) = Box(Modifier.widthIn(min = 50.dp).heightIn(min = 54.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
    JapaneseText(text, size = 25, color = colors.text)
}

@Composable
private fun AnswerBody(state: StudyState.AnswerStep, actions: StudyActions) = ScreenBody(
    bottom = {
        Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = if (state.correct) colors.rightPanel else colors.wrongPanel) {
            Text(if (state.correct) "맞았어요" else "틀렸어요", color = if (state.correct) colors.right else colors.wrong, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            state.mine?.let { Text("${if (state.picked) "내가 고른 답" else "내가 쓴 답"}: $it", color = colors.text, fontSize = 16.sp, style = TextStyle(localeList = Japanese)) }
            state.explanation?.let { Text(it, color = colors.text, fontSize = 16.sp, style = TextStyle(localeList = Japanese)) }
            state.note?.let { Text(it, color = colors.subText, fontSize = 15.sp) }
        }
        MainButton("다음", { actions.next(state) })
    },
) { WordDetails(state.word) { actions.speak(state.word) } }

/** 일본어 음성이 없을 때 한 번만 보여 주는 안내. */
@Composable
fun VoiceNotice(onInstall: () -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text("일본어 음성이 없어요") },
    text = { Text("설치하면 단어 소리와 듣기 문제가 나와요. 설치하지 않아도 공부할 수 있고, 듣기 대신 뜻 문제가 나와요.") },
    confirmButton = { TextButton(onInstall) { Text("설치하기") } },
    dismissButton = { TextButton(onClose) { Text("나중에") } },
)
