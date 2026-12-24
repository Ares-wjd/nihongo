package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.ares_wjd.nihongo.backup.BackupState
import io.github.ares_wjd.nihongo.backup.PhoneRecord
import io.github.ares_wjd.nihongo.backup.Problem
import io.github.ares_wjd.nihongo.backup.SavedRecord
import io.github.ares_wjd.nihongo.backup.Work
import io.github.ares_wjd.nihongo.ui.common.MainButton
import io.github.ares_wjd.nihongo.ui.common.PanelButton
import io.github.ares_wjd.nihongo.ui.common.QuietButton
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.theme.colors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

interface BackupActions {
    fun connect()
    fun saveNow()
    fun loadChoices()
    fun closeChoices()
    fun restore(saved: SavedRecord)
    fun keepPhone()
    fun disconnect()
}

/** 설정의 구글 드라이브 칸. */
@Composable
internal fun ColumnScope.BackupSection(state: BackupState, zone: ZoneId, actions: BackupActions) {
    val working = state.work?.let(::workText)
    if (!state.connected) {
        Note("연결하면 휴대폰을 바꿔도 학습 기록이 이어져요. 연결하지 않아도 공부는 그대로 할 수 있어요.")
        SubButton("구글 드라이브 연결", actions::connect, enabled = working == null)
        (working ?: state.problem?.let(::problemText))?.let { Note(it) }
        return
    }

    val question = state.question
    if (question != null) {
        Text("드라이브에 다른 휴대폰의 기록이 있어요", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Compare(question.saved, question.phone, zone)
        if (question.saved.status == SavedRecord.Status.NEEDS_UPDATE) {
            Note(NEEDS_UPDATE)
        } else {
            MainButton("드라이브 기록으로 이어서 할게요", { actions.restore(question.saved) }, enabled = working == null)
            if (question.phone.words > 0) SubButton("이 휴대폰의 기록을 쓸게요", actions::keepPhone, enabled = working == null)
            Note("고르기 전에는 저장하지 않아요. 고르지 않은 기록도 남겨 두고, 드라이브에는 최근 3개까지 남아요.")
        }
    } else {
        Note(state.lastSaved?.let { "마지막 저장: ${timeText(it, zone)}" } ?: "아직 저장하지 않았어요.")
        SubButton("지금 저장", actions::saveNow, enabled = working == null)
        SubButton("되돌리기", actions::loadChoices, enabled = working == null)
    }
    val message = working ?: state.problem?.let(::problemText) ?: if (state.restored) "되돌렸어요. 전에 있던 기록은 이 휴대폰에 하나 남겨 두었어요." else null
    message?.let { Note(it) }
    if (state.problem == Problem.LOGIN_EXPIRED) SubButton("다시 연결", actions::connect, enabled = working == null)
    QuietButton("연결 끊기", actions::disconnect, Modifier.align(Alignment.CenterHorizontally))

    state.choices?.let { (saved, phone) -> ChoiceDialog(saved, phone, zone, actions) }
}

/** 저장된 기록을 고르고, 지금 기록과 견주어 본 뒤 되돌린다. */
@Composable
private fun ChoiceDialog(saved: List<SavedRecord>, phone: PhoneRecord, zone: ZoneId, actions: BackupActions) {
    var chosen by remember { mutableStateOf<SavedRecord?>(null) }
    Dialog(actions::closeChoices) {
        Surface(shape = RoundedCornerShape(24.dp), color = colors.background) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val picked = chosen
                Text(if (picked == null) "어느 기록으로 되돌릴까요?" else "이 기록으로 바꿀까요?", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (picked != null) {
                    Compare(picked, phone, zone)
                    if (phone.words > 0) Note("지금 기록은 이 휴대폰에 하나 남겨 둬요.")
                    MainButton("이어서 할게요", { actions.restore(picked) })
                } else {
                    if (saved.isEmpty()) Note("저장된 기록이 없어요.")
                    for (record in saved) PanelButton({ chosen = record }, enabled = record.status == SavedRecord.Status.USABLE) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${timeText(record.savedAt, zone)}, 배운 단어 ${record.words}개", fontSize = 16.sp, textAlign = TextAlign.Center)
                            val detail = when (record.status) {
                                SavedRecord.Status.USABLE -> if (record.id == null) "되돌리기 전에 이 휴대폰에 남겨 둔 기록" else null
                                SavedRecord.Status.NEEDS_UPDATE -> "앱을 업데이트해야 쓸 수 있어요"
                                SavedRecord.Status.OTHER_EDITION -> "시험판의 기록이라 쓸 수 없어요"
                            }
                            detail?.let { Text(it, color = colors.subText, fontSize = 14.sp, textAlign = TextAlign.Center) }
                        }
                    }
                }
                QuietButton("그만두기", actions::closeChoices, Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun Compare(saved: SavedRecord, phone: PhoneRecord, zone: ZoneId) {
    Note("${if (saved.id == null) "남겨 둔 기록" else "드라이브"}: ${timeText(saved.savedAt, zone)}\n배운 단어 ${saved.words}개")
    Note(if (phone.words == 0) "이 휴대폰: 아직 기록이 없어요" else "이 휴대폰: ${phone.lastStudied?.let { timeText(it, zone) } ?: "-"}\n배운 단어 ${phone.words}개")
}

private const val NEEDS_UPDATE = "더 새로운 앱에서 저장한 기록이에요. 앱을 업데이트하면 이어서 할 수 있어요."

private fun workText(work: Work) = when (work) {
    Work.CONNECTING -> "연결하는 중이에요."
    Work.SAVING -> "저장하는 중이에요."
    Work.LOADING -> "찾는 중이에요."
    Work.RESTORING -> "되돌리는 중이에요."
}

private fun problemText(problem: Problem) = when (problem) {
    Problem.CANNOT_CONNECT -> "연결하지 못했어요. 공부는 그대로 할 수 있어요."
    Problem.LOGIN_EXPIRED -> "로그인이 풀려서 저장하지 못했어요."
    Problem.OFFLINE -> "드라이브에 연결하지 못했어요. 다음에 앱을 열 때 다시 할게요."
    Problem.DAMAGED -> "망가진 기록이라 쓸 수 없어요. 이 휴대폰의 기록은 그대로예요."
    Problem.NOTHING_TO_SAVE -> "아직 저장할 기록이 없어요."
    Problem.OTHER -> "잘되지 않았어요. 이 휴대폰의 기록은 그대로예요."
}

private val TIME = DateTimeFormatter.ofPattern("M월 d일 a h:mm", Locale.KOREAN)

private fun timeText(time: Instant, zone: ZoneId): String = TIME.format(time.atZone(zone))
