package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.study.DayMark
import io.github.ares_wjd.nihongo.study.Extra
import io.github.ares_wjd.nihongo.study.Streak
import io.github.ares_wjd.nihongo.study.Today
import io.github.ares_wjd.nihongo.ui.common.Chip
import io.github.ares_wjd.nihongo.ui.common.Ground
import io.github.ares_wjd.nihongo.ui.common.Heading
import io.github.ares_wjd.nihongo.ui.common.Hero
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.Line
import io.github.ares_wjd.nihongo.ui.common.LinkRow
import io.github.ares_wjd.nihongo.ui.common.MainButton
import io.github.ares_wjd.nihongo.ui.common.Note
import io.github.ares_wjd.nihongo.ui.common.NumberRow
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.common.Title
import io.github.ares_wjd.nihongo.ui.common.TodayMark
import io.github.ares_wjd.nihongo.ui.common.flatPanel
import io.github.ares_wjd.nihongo.ui.study.label
import io.github.ares_wjd.nihongo.ui.theme.Heavy
import io.github.ares_wjd.nihongo.ui.theme.Regular
import io.github.ares_wjd.nihongo.ui.theme.Semi
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.ui.theme.look
import io.github.ares_wjd.nihongo.words.Word

@Composable
fun TodayScreen(data: TodayData, onStudy: (StudyKind) -> Unit, onPractice: () -> Unit, onRecords: () -> Unit) = ScreenBody(bottom = { Ground() }) {
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (data.today.done) DoneToday(data.today, onStudy) else LeftToday(data.today, onStudy)
    }
    // 색 면이 있는 테마는 면의 끝이 이미 자리를 띄운다.
    Column(Modifier.padding(top = if (colors.hero == null) 28.dp else 10.dp, bottom = 28.dp)) {
        StreakLine(data.streak)
        Week(data.week)
    }
    LinkRow("자유 연습", onPractice, icon = R.drawable.ic_practice)
    LinkRow("기록", onRecords, icon = R.drawable.ic_records)
}

@Composable
private fun LeftToday(today: Today, onStudy: (StudyKind) -> Unit) {
    Hero {
        Row {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("예상 시간", color = colors.subText, fontSize = 17.sp)
                Text(
                    buildAnnotatedString {
                        append("${today.minutes}")
                        withStyle(SpanStyle(fontSize = 40.sp, letterSpacing = 0.sp)) { append("분") }
                    },
                    color = colors.text, fontSize = 84.sp, lineHeight = 1.1.em, fontWeight = Heavy, letterSpacing = (-3).sp,
                )
            }
            TodayMark()
        }
        Column(Modifier.padding(top = 8.dp, bottom = 16.dp)) {
            NumberRow("남은 복습", "${today.reviews}")
            NumberRow("남은 새 단어", "${today.newWords}")
        }
        MainButton(if (today.inProgress) "이어서 하기" else "시작", { onStudy(StudyKind.TODAY) })
    }
    ListeningLeft(today, onStudy)
}

@Composable
private fun DoneToday(today: Today, onStudy: (StudyKind) -> Unit) {
    Hero {
        Row {
            Title("오늘 완료", Modifier.weight(1f).padding(bottom = 8.dp), color = colors.right)
            TodayMark()
        }
    }
    ListeningLeft(today, onStudy)
    MoreToday(today, onStudy)
}

/** 완료한 뒤 더 할 수 있는 것. 더 하기가 잠겼으면 이유를 한 줄로. */
@Composable
private fun MoreToday(today: Today, onStudy: (StudyKind) -> Unit) {
    if (today.reviewsLeftOver > 0) MainButton("이어서 복습 (${today.reviewsLeftOver}개 남음)", { onStudy(StudyKind.MORE_REVIEWS) })
    val extra = today.extra
    if (extra is Extra.Available) SubButton("새 단어 ${extra.words.size}개 더 하기", { onStudy(StudyKind.EXTRA) }) else Note(lockReason(extra))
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

/** 연속 학습과 남은 유지권. 끊겼으면 아무것도 보이지 않는다. */
@Composable
private fun StreakLine(streak: Streak) {
    if (streak.days == 0) return
    FlowRow(Modifier.padding(bottom = 10.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("연속 ${streak.days}일", Modifier.alignByBaseline(), color = colors.text, fontSize = 28.sp, lineHeight = 1.2.em, fontWeight = Heavy)
        Text("이번 달 유지권 ${streak.restsLeft}개", Modifier.alignByBaseline(), color = colors.subText, fontSize = 15.sp)
    }
}

/** 요일마다 오늘 몫을 끝냈는지. 색만이 아니라 모양(체크와 세모와 방패, 꽉 찬 막대와 반 막대)으로 가린다. */
@Composable
private fun Week(week: List<WeekDay>) = Column {
    val count = week.count { it.mark == DayMark.FINISHED }
    // 일주일에 이틀은 쉬어도 채운 것으로 본다.
    Text(if (count >= 5) "이번 주를 채웠어요 (${count}일)" else "이번 주 끝낸 날 ${count}일", color = colors.text, fontSize = 17.sp)
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        week.forEachIndexed { i, day -> Column(
            Modifier.semantics(mergeDescendants = true) { contentDescription = "${day.name}요일 ${day.mark.label}" }, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (look.decorated) DayCheck(day.mark, i) else DayBar(day.mark)
            val marked = day.isToday && look.markChosen
            Text(
                day.name, Modifier.padding(top = 6.dp).then(if (marked) Modifier.background(colors.accent, CircleShape).padding(horizontal = 7.dp) else Modifier),
                color = if (marked) colors.onAccent else if (day.isToday) colors.accent else colors.subText, fontSize = 15.sp, fontWeight = if (day.isToday) Heavy else Regular,
            )
        } }
    }
}

private val DayMark.label
    get() = when (this) {
        DayMark.FINISHED -> "끝냄"
        DayMark.STARTED -> "하다 멈춤"
        DayMark.RESTED -> "유지권으로 쉼"
        DayMark.NONE -> "공부 안 함"
    }

/** 끝낸 날은 꽉 찬 막대, 못 끝낸 날은 왼쪽 반만 찬 막대, 유지권으로 쉰 날은 막대 자리에 방패. */
@Composable
private fun DayBar(mark: DayMark) {
    // 방패는 막대보다 높지만 자리는 막대만큼만 차지해 다른 요일과 줄이 맞는다.
    if (mark == DayMark.RESTED) return Box(Modifier.size(36.dp, 6.dp), Alignment.Center) { Icon(painterResource(R.drawable.ic_shield), null, Modifier.requiredSize(18.dp), tint = colors.text) }
    Box(Modifier.size(36.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(colors.panel)) {
        if (mark != DayMark.NONE) Spacer(Modifier.fillMaxHeight().fillMaxWidth(if (mark == DayMark.FINISHED) 1f else 0.5f).background(colors.text))
    }
}

/** 끝낸 날은 체크한 칸, 못 끝낸 날은 빈 칸에 세모, 유지권으로 쉰 날은 방패. 보기마다 색이 있는 테마에서는 체크한 칸에 그 색을 차례로 쓴다. */
@Composable
private fun DayCheck(mark: DayMark, index: Int) {
    val own = colors.options.takeIf { it.isNotEmpty() }?.let { it[index % it.size] }
    Box(Modifier.size(34.dp).flatPanel(RoundedCornerShape(look.checkRadius), if (mark == DayMark.FINISHED) own ?: colors.accent else colors.panel), Alignment.Center) {
        when (mark) {
            DayMark.FINISHED -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = if (own != null) colors.onOption else colors.onAccent)
            DayMark.STARTED -> Icon(painterResource(R.drawable.ic_triangle), null, Modifier.size(22.dp), tint = colors.accent)
            DayMark.RESTED -> Icon(painterResource(R.drawable.ic_shield), null, Modifier.size(22.dp), tint = colors.accent)
            DayMark.NONE -> Unit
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
    Title("오늘 완료", Modifier.padding(top = 16.dp, bottom = 12.dp))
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
    Title("자유 연습 끝", Modifier.padding(top = 16.dp, bottom = 12.dp))
    Results(result.words, result.correct, null)
    WrongWords("틀린 단어", result.wrong)
}

@Composable
private fun Results(words: Int, correct: Int, millis: Long?) {
    NumberRow("푼 단어", "$words")
    NumberRow("처음에 맞힘", percent(correct, words))
    millis?.let { NumberRow("걸린 시간", duration(it)) }
}

fun percent(part: Int, whole: Int): String = if (whole == 0) "-" else "${Math.round(part * 100.0 / whole)}%"

/** 1분이 안 되면 초로. */
fun duration(millis: Long): String = if (millis < 60_000) "${millis / 1000}초" else "${Math.round(millis / 60_000.0)}분"

@Composable
private fun WrongWords(title: String, words: List<Word>) {
    if (words.isEmpty()) return
    Heading("$title ${words.size}개", Modifier.padding(top = 20.dp, bottom = 8.dp))
    for (word in words) {
        Line()
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            JapaneseText(word.label(), Modifier.weight(1f), size = 17, color = colors.text, weight = Semi)
            Text(word.meanings.first(), Modifier.weight(1f), color = colors.subText, fontSize = 17.sp, textAlign = TextAlign.End)
        }
    }
    Line()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeSetupScreen(topics: List<TopicCount>, onStart: (Set<String>) -> Unit, onMatch: (Set<String>) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(listOf<String>()) }
    var matching by rememberSaveable { mutableStateOf(false) }
    val count = topics.filter { it.topic in chosen }.sumOf { it.words }
    ScreenBody(
        bottom = {
            Note(if (matching) "복습 날짜와 기록은 바뀌지 않아요" else "맞혀도 복습 날짜는 그대로, 틀린 단어만 내일 다시")
            Text("고른 단어 ${count}개", Modifier.padding(bottom = 4.dp), color = colors.text, fontSize = 17.sp, fontWeight = Semi)
            // 단어가 하나뿐이면 맞출 짝이 없다.
            MainButton("연습 시작", { (if (matching) onMatch else onStart)(chosen.toSet()) }, enabled = count > if (matching) 1 else 0)
        },
    ) {
        if (topics.all { it.words == 0 }) {
            Text("연습할 단어가 없어요. 오늘 복습을 마친 단어부터 연습할 수 있어요.", Modifier.padding(vertical = 16.dp), color = colors.subText, fontSize = 17.sp)
        } else {
            Choices(listOf(false, true), matching, { if (it) "짝 맞추기" else "문제 풀기" }) { matching = it }
            Spacer(Modifier.height(18.dp))
            // 누르는 높이 48 안에 보이는 높이가 40이라 줄 사이는 저절로 8이 된다.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (topic in topics) Chip("${topic.topic} ${topic.words}", topic.topic in chosen, enabled = topic.words > 0, role = Role.Checkbox) {
                    chosen = if (topic.topic in chosen) chosen - topic.topic else chosen + topic.topic
                }
            }
        }
    }
}
