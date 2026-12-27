package io.github.ares_wjd.nihongo.ui.study

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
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
import io.github.ares_wjd.nihongo.ui.common.Backdrop
import io.github.ares_wjd.nihongo.ui.common.ButtonRow
import io.github.ares_wjd.nihongo.ui.common.ChipShape
import io.github.ares_wjd.nihongo.ui.common.Hero
import io.github.ares_wjd.nihongo.ui.common.HeroBar
import io.github.ares_wjd.nihongo.ui.common.HeroEnd
import io.github.ares_wjd.nihongo.ui.common.InputBox
import io.github.ares_wjd.nihongo.ui.common.Japanese
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.Line
import io.github.ares_wjd.nihongo.ui.common.MainButton
import io.github.ares_wjd.nihongo.ui.common.NoticeDialog
import io.github.ares_wjd.nihongo.ui.common.OptionButton
import io.github.ares_wjd.nihongo.ui.common.PanelShape
import io.github.ares_wjd.nihongo.ui.common.QuietButton
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.Side
import io.github.ares_wjd.nihongo.ui.common.SoundButton
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.common.WordPicture
import io.github.ares_wjd.nihongo.ui.common.WordTitle
import io.github.ares_wjd.nihongo.ui.common.flatPanel
import io.github.ares_wjd.nihongo.ui.common.pictureOf
import io.github.ares_wjd.nihongo.ui.theme.AppColors
import io.github.ares_wjd.nihongo.ui.theme.BaseText
import io.github.ares_wjd.nihongo.ui.theme.Heavy
import io.github.ares_wjd.nihongo.ui.theme.Regular
import io.github.ares_wjd.nihongo.ui.theme.Semi
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.ui.theme.look
import io.github.ares_wjd.nihongo.words.Word

/** 화면에서 누를 수 있는 것. */
interface StudyActions : ExampleActions {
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
    Backdrop {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            if (state is StudyState.Step) {
                HeroBar { TopBar(state.header, onClose) }
                // 장이 바뀌면 스크롤과 입력을 새로 시작한다.
                key(state.id) {
                    // 답 화면의 바탕색은 내비게이션 바 뒤까지 이어지므로 아래 여백을 안에서 준다.
                    if (state is StudyState.AnswerStep) AnswerBody(state, actions)
                    else Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) { Step(state, actions) }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = colors.accent) }
            }
        }
    }
}

/** 진행 막대와 닫기, 남은 수. 막대는 테마에 따라 화면 폭 전체이거나 닫기와 남은 수 사이에 있다. */
@Composable
private fun TopBar(header: Header, onClose: () -> Unit) {
    if (!look.decorated) Progress(header.progress, Modifier.height(4.dp))
    // 닫기 그림의 왼쪽 끝이 화면 여백에 맞게 누르는 칸만 왼쪽으로 뺀다.
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = Side - 17.dp, end = Side), verticalAlignment = Alignment.CenterVertically) {
        ActionIcon(R.drawable.ic_close, "닫기", onClose)
        if (look.decorated) Progress(header.progress, Modifier.weight(1f).padding(start = 2.dp, end = 14.dp).height(10.dp).clip(CircleShape)) else Spacer(Modifier.weight(1f))
        Text("${header.remaining}", Modifier.semantics { contentDescription = "남은 문제 ${header.remaining}개" }, color = colors.subText, fontSize = 17.sp)
    }
}

@Composable
private fun Progress(value: Float, modifier: Modifier) {
    val shown by animateFloatAsState(value, label = "progress")
    Box(modifier.fillMaxWidth().background(colors.progressTrack).semantics { progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f) }) {
        Spacer(Modifier.fillMaxWidth(shown).fillMaxHeight().background(colors.progress, if (look.decorated) CircleShape else RectangleShape))
    }
}

@Composable
private fun Step(state: StudyState.Step, actions: StudyActions) {
    when (state) {
        is StudyState.CardStep -> CardBody(state, actions)
        is StudyState.AnswerStep -> Unit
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
        ButtonRow {
            SubButton("이미 알아요", { actions.alreadyKnown(state) }, Modifier.weight(140f).fillMaxHeight())
            MainButton("다음", { actions.cardSeen(state) }, Modifier.weight(160f).fillMaxHeight())
        }
    },
) {
    WordDetails(state.word, pictureHeight = 216.dp, actions, head = { Text(state.title, Modifier.padding(bottom = 8.dp), color = colors.accent, fontSize = 17.sp, fontWeight = Semi) }) { actions.speak(state.word) }
}

/**
 * 그림, 표기, 가나, 뜻, 다른 읽기, 예문. 카드, 답 화면, 단어장이 같이 쓴다.
 * 테마의 색 면은 그림 판 뒤까지, 그림이 없는 단어는 가나 줄까지다. [hero]가 false면(단어장) 면을 쓰지 않는다.
 */
@Composable
fun WordDetails(word: Word, pictureHeight: Dp, actions: ExampleActions, hero: Boolean = true, head: @Composable () -> Unit = {}, onSpeak: () -> Unit) {
    val title = @Composable { WordTitle(word, size = 54, kanaSize = 20, onSpeak) }
    val art = pictureOf(word)
    if (art != null) {
        val picture = @Composable { WordPicture(art, Modifier.padding(bottom = 12.dp).fillMaxWidth().height(pictureHeight)) }
        if (hero) Hero(behind = 64.dp) { head(); picture() } else picture()
        title()
    } else if (hero) Hero { head(); title() } else title()
    Text(word.meanings.first(), Modifier.padding(top = 2.dp), color = colors.text, fontSize = 26.sp, fontWeight = Semi)
    val others = word.meanings.drop(1)
    if (others.isNotEmpty()) Text(others.joinToString(", "), color = colors.subText, fontSize = 17.sp)
    word.readingNote?.let { JapaneseText(it, Modifier.padding(top = 4.dp), size = 15) }
    ExampleSection(word, actions)
}

@Composable
internal fun Guide(text: String) = Text(text, Modifier.padding(bottom = 8.dp), color = colors.subText, fontSize = 17.sp)

/**
 * [guide]와 한국어 뜻, 그림. 그림은 늘 뜻과 함께 보인다.
 * 그림이 있으면 자리가 모자라므로 색 면을 카드처럼 그림 판 뒤에서 끝내고, 없으면 뜻까지 덮는다.
 */
@Composable
private fun MeaningPrompt(word: Word, end: HeroEnd, guide: @Composable () -> Unit) {
    val art = pictureOf(word)
    // 그림이 있는데 뜻이 길어 두 줄이 되면("어머니(내 어머니를 남에게 말할 때)") 작은 화면에서 넘치므로 가나 쓰기와 같은 크기로 줄인다.
    val small = art != null && word.meanings.first().length > 12
    val meaning = @Composable { Text(word.meanings.first(), color = colors.text, fontSize = if (small) 26.sp else 34.sp, lineHeight = if (small) 1.25.em else 1.3.em, fontWeight = Semi) }
    if (art == null) Hero(end = end) { guide(); meaning() } else {
        Hero(behind = 48.dp) {
            guide()
            WordPicture(art, Modifier.padding(bottom = 12.dp).fillMaxWidth().height(150.dp))
        }
        meaning()
    }
}

/** 다른 것이 왼쪽 맞춤이어도 "모르겠어요"만은 가운데. */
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
private fun CannotListenDialog(onLater: () -> Unit, onSkip: () -> Unit, onClose: () -> Unit) = NoticeDialog("어느 쪽이든 틀린 것으로 세지 않아요", onClose) {
    Choice("나중에 할게요", "오늘 화면에 남겨 둘게요.", onLater)
    Choice("오늘은 건너뛸게요", "오늘은 듣기 대신 다른 문제가 나와요.", onSkip)
}

@Composable
private fun Choice(text: String, detail: String, onClick: () -> Unit) = OptionButton(onClick) {
    Column {
        Text(text, color = colors.text, fontSize = 19.sp, fontWeight = Semi)
        Text(detail, color = colors.subText, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceContent(state: StudyState.QuizStep, quiz: ChoiceQuiz, actions: StudyActions, onCannotListen: () -> Unit) = ScreenBody(
    bottom = {
        quiz.options.forEachIndexed { i, option -> OptionButton({ actions.choose(state, option) }, index = i) {
            if (quiz.type == QuestionType.WORD_CHOICE) {
                // 길면 가나가 다음 줄로 간다.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    JapaneseText(option.word, Modifier.alignByBaseline(), size = 19, color = colors.text, weight = Semi)
                    if (option.kana != option.word) JapaneseText(option.kana, Modifier.alignByBaseline(), size = 15)
                }
            } else {
                Text(option.meanings.first(), color = colors.text, fontSize = 19.sp, fontWeight = Semi)
            }
        } }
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
        QuestionType.LISTENING_CHOICE -> Hero(end = HeroEnd.HILLS) {
            Guide("소리를 듣고 뜻을 고르세요")
            // 이 문제에서는 소리가 곧 문제이므로 표기가 들어갈 자리만큼 크게 둔다.
            SoundButton({ actions.speak(quiz.word) }, Modifier.padding(top = 8.dp), "다시 듣기", size = 112.dp)
        }
        QuestionType.WORD_CHOICE -> MeaningPrompt(quiz.word, HeroEnd.HILLS) { Guide("일본어를 고르세요") }
        else -> Hero(end = HeroEnd.HILLS) {
            Guide("뜻을 고르세요")
            WordTitle(quiz.word, size = 80, kanaSize = 24, { actions.speak(quiz.word) })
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
        Hero(end = HeroEnd.HILLS) {
            Guide("뜻을 한국어로 쓰세요")
            WordTitle(state.word, size = 80, kanaSize = 24, { actions.speak(state.word) })
        }
        InputBox(
            text, { text = it }, Modifier.padding(top = 16.dp).focusRequester(focus).testTag("meaning"), size = 20,
            options = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false, hintLocales = LocaleList("ko-KR")),
            // 완료 키로 제출해도 자판은 닫지 않는다. 한 번 더 쓸 수 있다.
            actions = KeyboardActions(onDone = { submit() }),
        )
        state.hint?.let {
            Text(it.message, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = colors.wrong, fontSize = 17.sp)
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
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            ButtonRow {
                SubButton("지우기", { picked = picked.dropLast(1) }, Modifier.weight(140f).fillMaxHeight(), enabled = picked.isNotEmpty())
                MainButton("확인", { actions.build(state, picked.joinToString("") { quiz.tiles[it].toString() }) }, Modifier.weight(160f).fillMaxHeight(), enabled = full)
            }
            DontKnow(state, actions)
        },
    ) {
        MeaningPrompt(quiz.word, HeroEnd.CLOUDS) { KanaGuide(state.notice, "가나를 순서대로 누르세요") }
        KanaSlots(picked.joinToString("") { quiz.tiles[it].toString() }, length)
    }
}

/** 무엇을 할지. 다른 읽기나 같은 뜻의 단어로 답했으면 그 안내로 바뀐다. */
@Composable
internal fun KanaGuide(notice: String?, guide: String) = Text(
    notice ?: guide, Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
    color = if (notice == null) colors.subText else colors.accent, fontSize = 17.sp, fontWeight = if (notice == null) Regular else Semi, style = BaseText.copy(localeList = Japanese),
)

/** 누르는 가나 한 글자. 조립의 타일과 쓰기의 후보에 쓴다. */
@Composable
internal fun KanaTile(kana: Char, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.alpha(if (enabled) 1f else 0.3f).widthIn(min = 48.dp).heightIn(min = 48.dp).flatPanel(ChipShape).clickable(enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { JapaneseText(kana.toString(), size = 24, color = colors.text, weight = Semi) }

/** 답이 들어가는 칸. 밑줄만 긋는다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KanaSlots(answer: String, length: Int, space: Dp = 16.dp) = FlowRow(
    Modifier.padding(top = space).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    repeat(length) { i ->
        val filled = i < answer.length
        Column(Modifier.widthIn(min = 40.dp).width(IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.heightIn(min = 46.dp), contentAlignment = Alignment.Center) { JapaneseText(answer.getOrNull(i)?.toString() ?: " ", size = 28, color = colors.text, weight = Semi) }
            Spacer(Modifier.fillMaxWidth().height(2.dp).background(if (filled) colors.text else colors.subText.copy(alpha = 0.5f)))
        }
    }
}

/**
 * 답 화면 맨 위의 맞음과 틀림. 스크롤하지 않아도 바로 보이게 한다.
 * 화면 읽기는 아래 판에서 한 번만 읽으므로 여기서는 뺀다. 색 면 위에서도 아래 판과 같은 색을 쓰도록 [plain]을 받는다.
 */
@Composable
private fun ResultMark(correct: Boolean, plain: AppColors) = Row(
    Modifier.padding(bottom = 12.dp).fillMaxWidth().flatPanel(PanelShape, if (correct) plain.rightPanel else plain.wrongPanel, plain.edge).padding(horizontal = 8.dp, vertical = 6.dp)
        .clearAndSetSemantics { testTag = if (correct) "right" else "wrong" },
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    val color = if (correct) plain.right else plain.wrong
    // 그림도 글자와 함께 커진다.
    Icon(painterResource(if (correct) R.drawable.ic_check else R.drawable.ic_close), null, Modifier.size(with(LocalDensity.current) { 28.sp.toDp() }), tint = color)
    Text(if (correct) "맞았어요" else "틀렸어요", color = color, fontSize = 24.sp, fontWeight = Heavy)
}

@Composable
private fun AnswerBody(state: StudyState.AnswerStep, actions: StudyActions) = BoxWithConstraints {
    val inset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    // 작은 화면에서는 맨 위 표시가 차지한 만큼 그림을 줄여 "다음"이 밀려나지 않게 한다. 590은 그림을 뺀 나머지의 높이.
    val pictureHeight = (maxHeight - inset - 590.dp).coerceIn(92.dp, 150.dp)
    ScreenBody(
        bottomColor = if (state.correct) colors.rightPanel else colors.wrongPanel,
        bottomInset = inset,
        bottom = {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (state.correct) "맞았어요" else "틀렸어요", color = if (state.correct) colors.right else colors.wrong, fontSize = 24.sp, fontWeight = Heavy)
                state.mine?.let { JapaneseText("${if (state.picked) "내가 고른 답" else "내가 쓴 답"}: $it", size = 17, color = colors.text) }
                state.explanation?.let { JapaneseText(it, size = 17, color = colors.text) }
                state.note?.let { Text(it, color = if (state.correct) colors.right else colors.wrong, fontSize = 15.sp) }
            }
            MainButton("다음", { actions.next(state) }, Modifier.padding(top = 8.dp))
        },
    ) {
        val plain = colors
        WordDetails(state.word, pictureHeight, actions, head = { ResultMark(state.correct, plain) }) { actions.speak(state.word) }
    }
}

/** 일본어 음성이 없을 때 한 번만 보여 주는 안내. */
@Composable
fun VoiceNotice(onInstall: () -> Unit, onClose: () -> Unit) = NoticeDialog("일본어 음성이 없어요", onClose) {
    Text(
        "설치하면 단어 소리와 듣기 문제가 나와요. 설치하지 않아도 공부할 수 있고, 듣기 대신 뜻 문제가 나와요.",
        Modifier.padding(bottom = 12.dp), color = colors.subText, fontSize = 17.sp,
    )
    MainButton("설치하기", onInstall)
    SubButton("나중에", onClose)
}
