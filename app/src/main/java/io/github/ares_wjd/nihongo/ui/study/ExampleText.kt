package io.github.ares_wjd.nihongo.ui.study

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.ui.common.Japanese
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.Line
import io.github.ares_wjd.nihongo.ui.common.Note
import io.github.ares_wjd.nihongo.ui.common.SoundButton
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.theme.BaseText
import io.github.ares_wjd.nihongo.ui.theme.Semi
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.words.Example
import io.github.ares_wjd.nihongo.words.ExamplePart
import io.github.ares_wjd.nihongo.words.Word
import kotlin.math.max
import kotlin.math.roundToInt

/** 예문에서 할 수 있는 것. 학습 기록은 건드리지 않는다. */
interface ExampleActions {
    fun speakExample(example: Example)

    /** 눌러 보라는 안내를 이번에 보여 줄지. 부를 때마다 한 번 보여 준 것으로 센다. */
    fun takeExampleHint(): Boolean

    /** 눌러 봤으므로 안내는 더 필요 없다. */
    fun exampleOpened()
}

/** 예문, 가나, 번역. 문장에서 모르는 곳을 누르면 그 덩어리의 말과 뜻이 번역 아래에 나온다. */
@Composable
internal fun ExampleSection(word: Word, actions: ExampleActions) {
    val example = word.example
    if (example != null) key(word.id) { ExampleBlock(example, actions) }
}

@Composable
private fun ExampleBlock(example: Example, actions: ExampleActions) {
    var opened by rememberSaveable { mutableStateOf<Int?>(null) }
    var hint by rememberSaveable { mutableStateOf(example.chunks.isNotEmpty() && actions.takeExampleHint()) }

    Column {
        Line(Modifier.padding(top = 14.dp, bottom = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Sentence(example, opened, Modifier.weight(1f, fill = false)) {
                opened = if (opened == it) null else it
                if (hint) hint = false
                actions.exampleOpened()
            }
            SoundButton({ actions.speakExample(example) }, description = "예문 듣기")
        }
        example.reading?.let { JapaneseText(it, size = 15) }
        Text(example.ko, Modifier.padding(top = 2.dp), color = colors.subText, fontSize = 16.sp)
        opened?.let { example.chunks.getOrNull(it) }?.let { Meanings(example, it) }
        if (hint) Note("문장에서 모르는 곳을 눌러 보세요", Modifier.padding(top = 8.dp))
    }
}

/** 한 줄로 이어진 문장. 나눈 자리는 보이지 않고, 누른 덩어리에만 밑줄이 생긴다. */
@Composable
private fun Sentence(example: Example, opened: Int?, modifier: Modifier, onTap: (Int) -> Unit) {
    val ranges = remember(example) { example.chunks.map { it.first().start until it.last().run { start + length } } }
    val text = buildAnnotatedString {
        append(example.ja)
        addStyle(SpanStyle(color = colors.accent, fontWeight = Semi), example.start, example.start + example.length)
        opened?.let(ranges::getOrNull)?.let { addStyle(SpanStyle(textDecoration = TextDecoration.Underline), it.first, it.last + 1) }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val tap by rememberUpdatedState(onTap)
    val space = with(LocalDensity.current) { TAP_SPACE.toPx() }
    Box(
        // 덩어리의 자리가 겹쳐도 화면 읽기는 문장 전체, 첫 덩어리부터 차례로 간다.
        modifier.semantics { isTraversalGroup = true }.pointerInput(ranges) {
            detectTapGestures { at -> layout?.let { chunkAt(it, ranges, at - Offset(0f, space), 24.dp.toPx()) }?.let { tap(it) } }
        },
    ) {
        Text(text, Modifier.semantics { traversalIndex = -1f }.padding(vertical = TAP_SPACE), color = colors.text, fontSize = 19.sp, onTextLayout = { layout = it }, style = BaseText.copy(localeList = Japanese))
        // 손으로 누르는 것은 위에서 받는다. 여기는 화면 읽기 도구가 덩어리마다 고르고 누를 수 있게 하는 자리다.
        layout?.let { result ->
            ranges.forEachIndexed { i, range ->
                val box = boxes(result, range).first()
                val size = with(LocalDensity.current) { DpSize(box.width.toDp(), (box.height + 2 * space).toDp()) }
                Spacer(
                    Modifier.offset { IntOffset(box.left.roundToInt(), box.top.roundToInt()) }.size(size).testTag("chunk").semantics {
                        this.text = buildAnnotatedString { withStyle(SpanStyle(localeList = Japanese)) { append(example.ja.substring(range)) } }
                        role = Role.Button
                        traversalIndex = i.toFloat()
                        stateDescription = if (opened == i) "뜻이 펼쳐짐" else "뜻이 접힘"
                        onClick(if (opened == i) "뜻 닫기" else "뜻 보기") { tap(i); true }
                    },
                )
            }
        }
    }
}

/** 글자 위아래로 더 눌리는 자리. 한 줄의 누르는 높이가 48dp가 되게 한다. */
private val TAP_SPACE = 11.dp

/** 덩어리가 놓인 자리. 줄이 바뀌면 줄마다 하나씩. */
private fun boxes(layout: TextLayoutResult, range: IntRange): List<Rect> =
    range.filter { it < layout.layoutInput.text.length }.groupBy(layout::getLineForOffset).values.map { line ->
        line.map(layout::getBoundingBox).reduce { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
    }

/** 누른 자리의 덩어리. 문장 부호나 글자 바로 옆이면 [slop] 안에서 가장 가까운 것. */
private fun chunkAt(layout: TextLayoutResult, ranges: List<IntRange>, at: Offset, slop: Float): Int? {
    val line = layout.getLineForVerticalPosition(at.y)
    return ranges.indices.mapNotNull { i ->
        boxes(layout, ranges[i]).find { layout.getLineForVerticalPosition(it.center.y) == line }?.let { i to max(0f, max(it.left - at.x, at.x - it.right)) }
    }.filter { it.second <= slop }.minByOrNull { it.second }?.first
}

/** 덩어리 안의 말을 한 줄씩. 활용한 말은 다음 줄에 사전형도. 화면 아래로 숨으면 보이는 데까지 올린다. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Meanings(example: Example, chunk: List<ExamplePart>) {
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(chunk) { view.bringIntoView() }
    Column(
        Modifier.bringIntoViewRequester(view).padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("meanings"), verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (part in chunk) {
            Entry(example.textOf(part), part.kana, part.ko)
            part.base?.let { Entry(it.word, it.kana, it.ko) }
        }
    }
}

@Composable
private fun Entry(word: String, kana: String?, ko: String) = Text(
    buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = Semi, localeList = Japanese)) { append(word) }
        if (kana != null) withStyle(SpanStyle(color = colors.subText, fontSize = 15.sp, localeList = Japanese)) { append(" ($kana)") }
        append(" $ko")
    },
    color = colors.text, fontSize = 17.sp,
)
