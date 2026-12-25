package io.github.ares_wjd.nihongo.ui.study

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.ink.Ink
import io.github.ares_wjd.nihongo.ink.InkPoint
import io.github.ares_wjd.nihongo.study.WriteQuiz
import io.github.ares_wjd.nihongo.study.endsEarly
import io.github.ares_wjd.nihongo.ui.common.ButtonRow
import io.github.ares_wjd.nihongo.ui.common.Hero
import io.github.ares_wjd.nihongo.ui.common.MainButton
import io.github.ares_wjd.nihongo.ui.common.QuietButton
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.common.WordPicture
import io.github.ares_wjd.nihongo.ui.common.flatPanel
import io.github.ares_wjd.nihongo.ui.common.pictureOf
import io.github.ares_wjd.nihongo.ui.theme.Semi
import io.github.ares_wjd.nihongo.ui.theme.colors
import kotlinx.coroutines.delay

/** 손을 뗀 뒤 후보를 찾기까지 기다리는 시간. 획이 여러 개인 글자를 쓰는 중간에 찾지 않게 한다. */
private const val PAUSE_MILLIS = 700L

/** 한 글자를 다시 써 볼 수 있는 횟수. 그래도 안 되면 가나 조립으로 바꾼다. */
private const val REWRITES = 2

/** 쓰는 칸을 뺀 나머지의 높이(보통 글자 크기, 뜻 한 줄) */
private val OTHERS_HEIGHT = 416.dp

/** 다른 읽기나 단어의 안내가 두 줄이 될 때를 위한 자리 */
private val NOTICE_LINE = 26.dp

/** 색 면이 있는 테마에서 면의 끝이 차지하는 자리 */
private val HERO_ROOM = 28.dp
private val MIN_PAD = 150.dp
private val MAX_PAD = 270.dp

/** 가나 쓰기. 한 글자씩 쓰고 후보에서 고른다. 쓴 획은 화면에만 있고 어디에도 저장하지 않는다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WriteBody(state: StudyState.QuizStep, quiz: WriteQuiz, actions: StudyActions) {
    var written by rememberSaveable { mutableStateOf("") }
    var rewrites by rememberSaveable { mutableIntStateOf(0) }
    var strokes by remember { mutableStateOf(listOf<List<InkPoint>>()) }
    var writing by remember { mutableStateOf(false) }
    /** 찾기 전에는 null */
    var candidates by remember { mutableStateOf<List<Char>?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val full = written.length == quiz.word.kana.length

    fun clear() {
        strokes = emptyList()
        candidates = null
    }

    LaunchedEffect(strokes, writing) {
        if (writing || strokes.isEmpty()) return@LaunchedEffect
        delay(PAUSE_MILLIS)
        candidates = actions.kanaCandidates(quiz.word, Ink(strokes, size.width.toFloat(), size.height.toFloat()), written)
    }

    /** 고른 글자를 넣는다. 정답보다 짧은 다른 읽기를 다 썼으면 칸이 남았어도 바로 낸다. */
    fun pick(kana: Char) {
        written += kana
        rewrites = 0
        clear()
        if (quiz.endsEarly(written)) actions.build(state, written)
    }

    BoxWithConstraints {
        // 쓰는 칸은 남는 만큼 키운다. 작은 화면에서도 스크롤 없이 확인까지 보이게 하기 위해서다.
        val others = OTHERS_HEIGHT + (if (state.notice == null) 0.dp else NOTICE_LINE) + if (colors.hero == null) 0.dp else HERO_ROOM
        val padHeight = (maxHeight - others).coerceIn(MIN_PAD, MAX_PAD)
        ScreenBody(
            bottom = {
                Candidates(candidates, ::pick)
                InkPad(strokes, padHeight, enabled = !full, onSize = { size = it }, onDown = { writing = true }) {
                    strokes = strokes + listOf(it)
                    writing = false
                }
                ButtonRow {
                    SubButton("지우기", ::clear, Modifier.weight(110f).fillMaxHeight(), enabled = strokes.isNotEmpty(), minHeight = 48.dp)
                    SubButton("한 글자 되돌리기", { written = written.dropLast(1); rewrites = 0; clear() }, Modifier.weight(190f).fillMaxHeight(), enabled = written.isNotEmpty(), minHeight = 48.dp)
                }
                MainButton("확인", { actions.build(state, written) }, enabled = full)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 후보가 나온 뒤에만 보이지만, 나타날 때 옆 버튼이 밀리지 않게 자리를 둔다.
                    Box(Modifier.weight(1f), Alignment.Center) {
                        val lastTry = rewrites >= REWRITES
                        if (candidates != null) QuietButton(if (lastTry) "가나 조립으로 풀게요" else "다시 쓸게요", { if (lastTry) actions.cannotWrite(state) else { rewrites++; clear() } })
                    }
                    Box(Modifier.weight(1f), Alignment.Center) { QuietButton("모르겠어요", { actions.dontKnow(state) }) }
                }
            },
        ) {
            Hero {
                KanaGuide(state.notice, "한 글자씩 쓰고 나온 글자를 누르세요")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    pictureOf(quiz.word)?.let { WordPicture(it, Modifier.padding(end = 14.dp).size(60.dp)) }
                    Text(quiz.word.meanings.first(), color = colors.text, fontSize = 26.sp, lineHeight = 1.25.em, fontWeight = Semi)
                }
            }
            KanaSlots(written, quiz.word.kana.length, space = 4.dp)
        }
    }
}

/** 후보. 나올 때 아래 칸이 밀리지 않도록 자리를 늘 비워 둔다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Candidates(candidates: List<Char>?, onPick: (Char) -> Unit) =
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), Alignment.CenterStart) {
        when {
            candidates == null -> Unit
            candidates.isEmpty() -> Text("알아보지 못했어요", color = colors.subText, fontSize = 17.sp)
            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (kana in candidates) KanaTile(kana, enabled = true) { onPick(kana) }
            }
        }
    }

@Composable
private fun InkPad(strokes: List<List<InkPoint>>, height: Dp, enabled: Boolean, onSize: (IntSize) -> Unit, onDown: () -> Unit, onStroke: (List<InkPoint>) -> Unit) {
    var current by remember { mutableStateOf(listOf<InkPoint>()) }
    val down by rememberUpdatedState(onDown)
    val done by rememberUpdatedState(onStroke)
    val ink = colors.text
    val line = colors.subText.copy(alpha = 0.35f)
    Box(
        Modifier.fillMaxWidth().height(height).flatPanel()
            .testTag("ink").semantics { contentDescription = "손가락으로 쓰는 칸" }.onSizeChanged(onSize)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false)
                    first.consume()
                    down()
                    val points = mutableListOf(InkPoint(first.position.x, first.position.y, first.uptimeMillis))
                    current = points.toList()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                        change.historical.forEach { points += InkPoint(it.position.x, it.position.y, it.uptimeMillis) }
                        points += InkPoint(change.position.x, change.position.y, change.uptimeMillis)
                        current = points.toList()
                        // 쓰는 동안 화면이 스크롤되지 않게 한다.
                        change.consume()
                        if (!change.pressed) break
                    }
                    current = emptyList()
                    done(points)
                }
            },
    ) {
        Canvas(Modifier.matchParentSize()) {
            if (enabled) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
                drawLine(line, Offset(this.size.width / 2, 0f), Offset(this.size.width / 2, this.size.height), 1.dp.toPx(), pathEffect = dash)
                drawLine(line, Offset(0f, this.size.height / 2), Offset(this.size.width, this.size.height / 2), 1.dp.toPx(), pathEffect = dash)
            }
            for (stroke in strokes + listOf(current)) {
                if (stroke.isEmpty()) continue
                val path = Path().apply {
                    moveTo(stroke[0].x, stroke[0].y)
                    // 점만 찍어도 보이게 같은 자리로도 선을 긋는다.
                    stroke.forEach { lineTo(it.x, it.y) }
                }
                drawPath(path, ink, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
