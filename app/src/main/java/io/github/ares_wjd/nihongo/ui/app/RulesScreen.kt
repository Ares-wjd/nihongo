package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.ReviewRules
import io.github.ares_wjd.nihongo.ui.common.Heading
import io.github.ares_wjd.nihongo.ui.common.Line
import io.github.ares_wjd.nihongo.ui.common.Note
import io.github.ares_wjd.nihongo.ui.common.NumberRow
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.theme.BaseText
import io.github.ares_wjd.nihongo.ui.theme.Semi
import io.github.ares_wjd.nihongo.ui.theme.colors
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 복습 규칙. 앱의 규칙에서 나온 숫자는 모두 [rules]에서 온다. */
@Composable
fun RulesScreen(rules: ReviewRules) = ScreenBody(bottom = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(32.dp)) {
        Part("1. 잊을 때쯤 다시 나와요") {
            Timeline(rules.intervals)
            Body("계속 맞히면 다음 복습까지 쉬는 날이 이렇게 길어져요. 단어마다 조금씩 다르고, 길어도 ${span(rules.maxIntervalDays)} 안에는 다시 나와요.")
        }
        Part("2. 문제가 조금씩 어려워져요") {
            Steps(rules.steps)
            Body("시기마다 새로 늘어나는 문제예요. 앞에서 나온 문제도 계속 섞여 나와요. 가나 쓰기는 설정에서 인식 자료를 받으면 짧은 단어에 나와요.")
            Body("${every(rules.ratioAdjustDays)}, 많이 틀리는 유형은 줄이고 더 쉬운 유형을 늘려요. 거의 다 맞히는 유형은 줄이고 더 어려운 유형을 늘려요.")
        }
        Part("3. 틀리면 금방 다시 만나요") {
            Body("정답을 본 뒤 다른 문제를 몇 개 풀면 다시 나와요. 다음 날에도 한 번 더 나와요. 하루에 ${times(rules.maxWrongPerDay)} 틀리면 그날은 그만하고 다음 날 다시 만나요.")
        }
        Part("4. 하루 양은 앱이 맞춰요") {
            Body("복습에 걸릴 시간을 빼고, 남는 시간만큼 새 단어가 나와요.")
            Column {
                Line()
                NumberRow("새 단어 하루", "${rules.newWords.first}~${rules.newWords.last}개", colors.accent)
                Line()
                NumberRow("복습 하루", "${rules.dailyReviews}개까지", colors.accent)
                Line()
            }
            Body("복습이 오래 밀리면 새 단어를 ${rules.minNewWordsWhenBusy}개까지 줄여요.")
        }
        Part("5. 며칠 쉬어도 괜찮아요") {
            Body("밀린 복습은 한꺼번에 나오지 않고 여러 날에 나눠서 나와요.")
        }
        Part("6. 더 하고 싶은 날에는") {
            Named("더 하기", "오늘 몫을 끝내면 새 단어를 ${rules.extraBatchSize}개씩 더 배워요. 하루 ${rules.maxNewWordsWithExtra}개까지이고, 복습이 밀렸거나 곧 몰릴 것 같으면 잠겨요.")
            Named("자유 연습", "배운 단어를 마음껏 풀어요. 복습 날짜는 그대로이고, 틀린 단어만 내일 다시 나와요. 오늘 복습할 단어는 빼고 나와요.")
        }
        Part("7. 맞힌 단어가 왜 또 나와요?") {
            Body("한 실험에서 맞힌 뒤에도 계속 문제로 푼 단어는 일주일 뒤 약 80%를 기억했고, 문제에서 뺀 단어는 36%만 기억했어요.")
        }
        Column {
            Studies()
            Line()
            Note("개수, 시간, 문제 비율은 연구에서 그대로 가져온 값이 아니라 이 앱이 정한 값이에요.", Modifier.padding(top = 14.dp))
        }
    }
}

@Composable
private fun Part(title: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Heading(title)
    content()
}

@Composable
private fun Body(text: String) = Text(text, color = colors.text, fontSize = 17.sp)

@Composable
private fun Named(name: String, text: String) = Text(
    buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = Semi)) { append("$name: ") }
        append(text)
    },
    color = colors.text, fontSize = 17.sp,
)

/** 줄 위의 점. 간격이 길수록 점 사이가 멀다. 글자가 커서 이름이 겹치면 하나 걸러 줄 위로 올린다. */
@Composable
private fun Timeline(days: List<Int>) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val measurer = rememberTextMeasurer()
    val names = days.map { "${it}일" }
    val labels = names.map { measurer.measure(it, BaseText.merge(TextStyle(color = colors.text, fontSize = 15.sp, fontWeight = Semi))) }
    val (dot, line) = colors.accent to paleAccent(0.4f)
    with(LocalDensity.current) {
        val width = constraints.maxWidth.toFloat()
        val radius = 6.dp.toPx()
        // 실제 비율로 벌리면 앞의 점이 붙어 버려 제곱근으로 줄인다.
        val gaps = days.drop(1).map { sqrt(it.toFloat()) }
        val xs = gaps.runningFold(0f, Float::plus).map { radius + it / gaps.sum() * (width - 2 * radius) }
        val lefts = labels.mapIndexed { i, label -> (xs[i] - label.size.width / 2f).coerceIn(0f, width - label.size.width) }
        val overlap = (1 until labels.size).any { lefts[it - 1] + labels[it - 1].size.width + 6.dp.toPx() > lefts[it] }
        val text = labels.maxOf { it.size.height }
        val space = 6.dp.toPx()
        val y = radius + if (overlap) text + space else 0f
        Canvas(Modifier.fillMaxWidth().height((y + radius + space + text).toDp()).semantics { contentDescription = names.joinToString(", ") }) {
            drawLine(line, Offset(xs.first(), y), Offset(xs.last(), y), 2.dp.toPx())
            labels.forEachIndexed { i, label ->
                drawCircle(dot, radius, Offset(xs[i], y))
                drawText(label, topLeft = Offset(lefts[i], if (overlap && i % 2 == 0) 0f else y + radius + space))
            }
        }
    }
}

/** 시기와 문제 네 칸. 막대가 계단처럼 높아지고 진해져 갈수록 어려워지는 것을 보인다. 글자가 크면 한 줄에 하나씩. */
@Composable
private fun Steps(steps: List<ReviewRules.Step>) {
    if (LocalDensity.current.fontScale > 1.3f) {
        Column {
            Line()
            for (step in steps) {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 4.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text(later(step.afterDays), Modifier.weight(1f), color = colors.subText, fontSize = 15.sp)
                    Text(name(step.type), color = colors.text, fontSize = 16.sp, fontWeight = Semi)
                }
                Line()
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
            steps.forEachIndexed { i, step -> Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Spacer(Modifier.fillMaxWidth().height(8.dp * (i + 1)).background(paleAccent(STEP_COLORS[i]), RoundedCornerShape(3.dp)))
                Text(later(step.afterDays), Modifier.padding(top = 8.dp), color = colors.subText, fontSize = 15.sp)
                Text(name(step.type), color = colors.text, fontSize = 16.sp, fontWeight = Semi)
            } }
        }
    }
}

/** 접는 칸. 처음에는 접혀 있다. */
@Composable
private fun Studies() {
    var open by rememberSaveable { mutableStateOf(false) }
    Line()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClickLabel = if (open) "접기" else "펼치기", role = Role.Button) { open = !open }
            .semantics { stateDescription = if (open) "펼쳐짐" else "접힘" },
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Text("참고한 연구", Modifier.weight(1f), color = colors.text, fontSize = 18.sp, fontWeight = Semi)
        // 그림 안쪽의 빈 곳만큼 밀어 화면 여백에 맞춘다.
        Icon(painterResource(R.drawable.ic_back), null, Modifier.offset(x = 4.dp).rotate(if (open) 90f else -90f), tint = colors.subText)
    }
    if (open) Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((topic, source) in STUDIES) Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(topic, color = colors.text, fontSize = 15.sp, fontWeight = Semi)
            for (line in source) Note(line)
        }
    }
}

private val STUDIES = listOf(
    "간격" to listOf("Kim & Webb (2022), Language Learning", "Cepeda 외 (2008), Psychological Science"),
    "떠올리기" to listOf("Karpicke & Roediger (2008), Science", "Rowland (2014), Psychological Bulletin"),
    "쉬운 것부터" to listOf("Serfaty (2025), JEP: Learning, Memory, and Cognition"),
    "정답 보여 주기" to listOf("Pashler 외 (2005), 같은 학술지"),
    "간격 계산" to listOf("FSRS"),
)

private fun name(type: QuestionType) = when (type) {
    QuestionType.MEANING_CHOICE, QuestionType.WORD_CHOICE, QuestionType.LISTENING_CHOICE -> "고르기"
    QuestionType.MEANING_TYPING -> "뜻 쓰기"
    QuestionType.KANA_BUILD -> "가나 조립"
    QuestionType.KANA_WRITE -> "가나 쓰기"
}

/** 며칠 뒤인지를 짧게. */
private fun later(days: Int) = when {
    days == 0 -> "첫날"
    days == 1 -> "다음 날"
    days < 7 -> "${days}일 뒤"
    days < 28 -> "${(days / 7f).roundToInt()}주 뒤"
    else -> "${(days / 30f).roundToInt()}개월 뒤"
}

/** 틀린 횟수를 말로. */
private fun times(count: Int) = (listOf("한", "두", "세", "네", "다섯", "여섯", "일곱", "여덟", "아홉", "열").getOrNull(count - 1) ?: "$count") + " 번"

/** 바탕에 강조색을 섞은 정도. 밝음과 어두움 모두에서 이웃한 칸의 밝기가 1.5배쯤 차이 난다. */
private val STEP_COLORS = listOf(0.3f, 0.53f, 0.77f, 1f)

@Composable
private fun paleAccent(amount: Float) = lerp(colors.background, colors.accent, amount)

private fun every(days: Int) = if (days == 7) "일주일에 한 번" else "${days}일에 한 번"

private fun span(days: Int) = if (days % 365 == 0) "${days / 365}년" else "${days}일"
