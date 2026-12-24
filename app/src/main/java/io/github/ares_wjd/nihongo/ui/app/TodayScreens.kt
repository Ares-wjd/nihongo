package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.study.Extra
import io.github.ares_wjd.nihongo.study.Today
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.MainButton
import io.github.ares_wjd.nihongo.ui.common.Panel
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.study.label
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.words.Word

@Composable
fun TodayScreen(data: TodayData, onStudy: (StudyKind) -> Unit, onPractice: () -> Unit, onRecords: () -> Unit) = ScreenBody(bottom = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Panel {
            if (data.today.done) DoneToday(data.today, onStudy) else LeftToday(data.today, onStudy)
        }
        Week(data.week)
        SubButton("자유 연습", onPractice)
        SubButton("기록", onRecords)
    }
}

@Composable
private fun LeftToday(today: Today, onStudy: (StudyKind) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Count("남은 복습", "${today.reviews}", Modifier.weight(1f).alignByBaseline())
        Count("남은 새 단어", "${today.newWords}", Modifier.weight(1f).alignByBaseline())
        Count("예상 시간", "${today.minutes}분", Modifier.weight(1f).alignByBaseline())
    }
    MainButton(if (today.inProgress) "이어서 하기" else "시작", { onStudy(StudyKind.TODAY) })
    ListeningLeft(today, onStudy)
}

@Composable
private fun Count(name: String, value: String, modifier: Modifier = Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, color = colors.text, fontSize = 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
    Text(name, color = colors.subText, fontSize = 14.sp, textAlign = TextAlign.Center)
}

@Composable
private fun DoneToday(today: Today, onStudy: (StudyKind) -> Unit) {
    Text("오늘 완료", Modifier.padding(vertical = 4.dp), color = colors.right, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    ListeningLeft(today, onStudy)
    MoreToday(today, onStudy)
}

/** 완료한 뒤 더 할 수 있는 것. 더 하기가 잠겼으면 이유를 한 줄로. */
@Composable
private fun MoreToday(today: Today, onStudy: (StudyKind) -> Unit) {
    if (today.reviewsLeftOver > 0) MainButton("이어서 복습 (${today.reviewsLeftOver}개 남음)", { onStudy(StudyKind.MORE_REVIEWS) })
    val extra = today.extra
    if (extra is Extra.Available) {
        SubButton("새 단어 ${extra.words.size}개 더 하기", { onStudy(StudyKind.EXTRA) })
    } else {
        Text(lockReason(extra), color = colors.subText, fontSize = 15.sp)
    }
}

@Composable
private fun ListeningLeft(today: Today, onStudy: (StudyKind) -> Unit) {
    if (today.listeningLeft > 0) SubButton("남은 듣기 문제 ${today.listeningLeft}개", { onStudy(StudyKind.LISTENING) })
}

fun lockReason(extra: Extra): String = when (extra) {
    is Extra.Available -> ""
    Extra.TodayNotFinished -> "오늘 몫을 마치면 새 단어를 더 할 수 있어요."
    is Extra.ReviewsLeft -> "밀린 복습을 먼저 마치면 새 단어를 더 할 수 있어요."
    Extra.DailyCapReached -> "오늘은 새 단어를 충분히 했어요."
    is Extra.TooManyReviewsAhead -> "곧 하루 복습이 ${extra.reviews}개가 되는 날이 있어 새 단어를 더 하지 않아요."
    Extra.NoNewWords -> "새 단어를 모두 시작했어요."
}

@Composable
private fun Week(week: List<WeekDay>) = Panel {
    val count = week.count { it.studied }
    // 일주일에 이틀은 쉬어도 채운 것으로 본다.
    Text(if (count >= 5) "이번 주를 채웠어요 (${count}일)" else "이번 주 공부한 날 ${count}일", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for (day in week) {
            val circle = if (day.studied) Modifier.background(colors.main, CircleShape) else Modifier.border(1.dp, colors.line, CircleShape)
            Box(
                Modifier.size(38.dp).then(circle).semantics(mergeDescendants = true) { contentDescription = "${day.name}요일 ${if (day.studied) "공부함" else "공부 안 함"}" },
                contentAlignment = Alignment.Center,
            ) {
                Text(day.name, color = if (day.studied) colors.onMain else colors.subText, fontSize = 14.sp, fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

/** 오늘 완료. 공부가 끝나면 나온다. */
@Composable
fun DayDoneScreen(result: Screen.DayDone, today: Today, onStudy: (StudyKind) -> Unit, onPractice: () -> Unit, onClose: () -> Unit) = ScreenBody(
    bottom = {
        ListeningLeft(today, onStudy)
        if (today.done) MoreToday(today, onStudy)
        SubButton("자유 연습", onPractice)
        MainButton("마치기", onClose)
    },
) {
    Title("오늘 완료")
    Results(result.summary.words, result.summary.firstTryCorrect, result.summary.millis)
    // 처음에는 맞았다가 뒤 문제에서 틀린 단어도 들어간다.
    WrongWords("한 번이라도 틀린 단어", result.wrong)
}

@Composable
fun PracticeDoneScreen(result: Screen.PracticeDone, onPractice: () -> Unit, onClose: () -> Unit) = ScreenBody(
    bottom = {
        SubButton("더 연습하기", onPractice)
        MainButton("마치기", onClose)
    },
) {
    Title("자유 연습 끝")
    Results(result.words, result.correct, null)
    WrongWords("틀린 단어", result.wrong)
}

@Composable
private fun Title(text: String) = Text(text, Modifier.padding(vertical = 16.dp), color = colors.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Results(words: Int, correct: Int, millis: Long?) = Panel {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Count("푼 단어", "$words", Modifier.weight(1f).alignByBaseline())
        Count("처음에 맞힘", percent(correct, words), Modifier.weight(1f).alignByBaseline())
        millis?.let { Count("걸린 시간", duration(it), Modifier.weight(1f).alignByBaseline()) }
    }
}

fun percent(part: Int, whole: Int): String = if (whole == 0) "-" else "${Math.round(part * 100.0 / whole)}%"

/** 1분이 안 되면 초로. */
fun duration(millis: Long): String = if (millis < 60_000) "${millis / 1000}초" else "${Math.round(millis / 60_000.0)}분"

@Composable
private fun ColumnScope.WrongWords(title: String, words: List<Word>) {
    if (words.isEmpty()) return
    Text("$title ${words.size}개", Modifier.align(Alignment.Start).padding(top = 18.dp, bottom = 8.dp), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    Panel {
        for (word in words) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            JapaneseText(word.label(), Modifier.weight(1f), size = 17, color = colors.text, align = TextAlign.Start)
            Text(word.meanings.first(), Modifier.weight(1f), color = colors.subText, fontSize = 16.sp, textAlign = TextAlign.End)
        }
    }
}

@Composable
fun TopicChip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) = FilterChip(
    selected, onClick, { Text(text, Modifier.padding(vertical = 8.dp), fontSize = 16.sp) }, Modifier.heightIn(min = 48.dp), enabled,
    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.main, selectedLabelColor = colors.onMain),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeSetupScreen(topics: List<TopicCount>, onStart: (Set<String>) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(listOf<String>()) }
    val count = topics.filter { it.topic in chosen }.sumOf { it.words }
    ScreenBody(
        bottom = {
            Text("맞혀도 복습 날짜는 그대로, 틀린 단어만 내일 다시", Modifier.fillMaxWidth(), color = colors.subText, fontSize = 14.sp, textAlign = TextAlign.Center)
            Text("고른 단어 ${count}개", Modifier.fillMaxWidth(), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            MainButton("연습 시작", { onStart(chosen.toSet()) }, enabled = count > 0)
        },
    ) {
        if (topics.all { it.words == 0 }) {
            Text("연습할 단어가 없어요. 오늘 복습을 마친 단어부터 연습할 수 있어요.", Modifier.padding(vertical = 24.dp), color = colors.subText, fontSize = 16.sp, textAlign = TextAlign.Center)
        } else {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (topic in topics) TopicChip("${topic.topic} ${topic.words}", topic.topic in chosen, enabled = topic.words > 0) {
                    chosen = if (topic.topic in chosen) chosen - topic.topic else chosen + topic.topic
                }
            }
        }
    }
}
