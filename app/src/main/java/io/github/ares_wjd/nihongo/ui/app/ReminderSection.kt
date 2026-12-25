package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.remind.ReminderState
import io.github.ares_wjd.nihongo.ui.common.Chip
import io.github.ares_wjd.nihongo.ui.common.MainButton
import io.github.ares_wjd.nihongo.ui.common.Note
import io.github.ares_wjd.nihongo.ui.common.NoticeDialog
import io.github.ares_wjd.nihongo.ui.common.QuietButton
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.theme.Heavy
import io.github.ares_wjd.nihongo.ui.theme.colors
import java.time.LocalTime

interface ReminderActions {
    /** 켤 때 알림 권한이 없으면 묻는다. */
    fun chooseReminder(on: Boolean)
    fun chooseReminderTime(time: LocalTime)
    fun openNotificationSettings()
}

/** [denied]는 켜려다 권한을 거절했는지. */
@Composable
internal fun ReminderSection(state: ReminderState, denied: Boolean, actions: ReminderActions) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Choices(listOf(false, true), state.on, { if (it) "켜기" else "끄기" }, actions::chooseReminder)
    if (state.on) SubButton(timeText(state.time), { picking = true })
    if (if (state.on) !state.allowed else denied) {
        Note("휴대폰 설정에서 이 앱의 알림을 허용해야 알릴 수 있어요.")
        QuietButton("휴대폰 설정 열기", actions::openNotificationSettings)
    } else {
        Note("그날 공부를 마쳤으면 알리지 않아요.")
    }
    if (picking) TimeDialog(state.time, { picking = false; actions.chooseReminderTime(it) }) { picking = false }
}

internal fun timeText(time: LocalTime) = "${if (time.hour < 12) "오전" else "오후"} ${(time.hour + 11) % 12 + 1}:${"%02d".format(time.minute)}"

/** 몇 분 늦을 수 있는 알림이라 분은 10분 단위로 고른다. */
@Composable
private fun TimeDialog(now: LocalTime, onChoose: (LocalTime) -> Unit, onClose: () -> Unit) = NoticeDialog("몇 시에 알릴까요?", onClose) {
    var afternoon by rememberSaveable { mutableStateOf(now.hour >= 12) }
    var hour by rememberSaveable { mutableIntStateOf(now.hour % 12) }
    var minute by rememberSaveable { mutableIntStateOf(now.minute) }
    val chosen = LocalTime.of(hour + if (afternoon) 12 else 0, minute)
    Text(timeText(chosen), Modifier.padding(bottom = 4.dp), color = colors.accent, fontSize = 26.sp, fontWeight = Heavy)
    Pick(listOf(false, true), afternoon, { if (it) "오후" else "오전" }) { afternoon = it }
    Pick((1..12).toList(), if (hour == 0) 12 else hour, { "${it}시" }) { hour = it % 12 }
    Pick((0..50 step 10).toList(), minute, { "${it}분" }) { minute = it }
    MainButton("이 시각으로", { onChoose(chosen) }, Modifier.padding(top = 8.dp))
}

/** 너비가 같은 칸을 줄지어 놓는다. 글자가 크면 한 줄에 둘씩. */
@Composable
private fun <T> Pick(options: List<T>, chosen: T, name: (T) -> String, onChoose: (T) -> Unit) = Column(Modifier.fillMaxWidth().selectableGroup()) {
    val columns = if (options.size == 2 || LocalDensity.current.fontScale > 1.3f) 2 else if (options.size == 6) 3 else 4
    for (row in options.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in row) Chip(name(option), option == chosen, Modifier.weight(1f)) { onChoose(option) }
    }
}
