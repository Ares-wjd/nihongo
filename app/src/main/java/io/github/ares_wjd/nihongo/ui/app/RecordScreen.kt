package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.study.Records
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.ui.common.Panel
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.theme.colors
import java.time.LocalDate

@Composable
fun RecordScreen(records: Records) = ScreenBody(bottom = {}) {
    Section("앞으로 7일 복습 예정") {
        val most = records.upcoming.maxOf { it.second }
        records.upcoming.forEach { (day, count) -> Bar(shortDate(day), count, most, "${count}개") }
    }
    Section("시기별 단어 수") {
        val rows = listOf("안 배움" to records.notStarted) + records.stages.map { (stage, count) -> stageName(stage) to count }
        val most = rows.maxOf { it.second }
        rows.forEach { (name, count) -> Bar(name, count, most, "${count}개") }
    }
    Section("날짜별 푼 단어와 처음에 맞힌 비율") {
        // 공부하지 않은 날은 막대 없이 -로 보여 준다.
        val most = records.days.maxOf { it.words }
        records.days.forEach { Bar(shortDate(it.day), it.words, most, if (it.words == 0) "-" else "${it.words}개, ${percent(it.firstTryCorrect, it.words)}") }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
    Text(title, Modifier.padding(bottom = 8.dp), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    Panel { content() }
}

/** 이름, 막대, 값. 값을 늘 글로 적어 막대만으로 읽지 않게 한다. */
@Composable
private fun Bar(name: String, value: Int, most: Int, label: String) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.widthIn(min = 92.dp), color = colors.subText, fontSize = 14.sp)
    Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
        if (value > 0) Box(Modifier.fillMaxWidth(value.toFloat() / most).height(12.dp).background(colors.main, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
    }
    Text(label, Modifier.widthIn(min = 72.dp), color = colors.text, fontSize = 14.sp, textAlign = TextAlign.End)
}

fun shortDate(day: Long): String = LocalDate.ofEpochDay(day).let { "${it.monthValue}/${it.dayOfMonth} (${"월화수목금토일"[it.dayOfWeek.value - 1]})" }

/** 단어 상태의 시기는 다음에 풀 때의 시기다. */
private fun stageName(stage: Stage) = when (stage) {
    Stage.FIRST_DAY -> "첫날"
    Stage.REVIEW_1 -> "첫 복습"
    Stage.REVIEW_2 -> "두 번째 복습"
    Stage.REVIEW_3 -> "세 번째 복습"
    Stage.REVIEW_4 -> "네 번째 복습"
    Stage.REVIEW_5_PLUS -> "다섯 번째부터"
}
