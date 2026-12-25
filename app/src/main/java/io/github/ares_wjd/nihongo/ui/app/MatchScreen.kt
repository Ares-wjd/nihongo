package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.study.MatchBoard
import io.github.ares_wjd.nihongo.study.MatchPick
import io.github.ares_wjd.nihongo.study.MatchSide
import io.github.ares_wjd.nihongo.ui.common.ButtonShape
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.MainButton
import io.github.ares_wjd.nihongo.ui.common.NumberRow
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.common.panel
import io.github.ares_wjd.nihongo.ui.theme.Semi
import io.github.ares_wjd.nihongo.ui.theme.colors
import kotlinx.coroutines.delay

/** 틀린 표시를 보여 주는 시간. 그 전에 다른 것을 눌러도 된다. */
private const val WRONG_MILLIS = 900L

/** 짝 맞추기 한 판. 왼쪽 일본어와 오른쪽 뜻을 하나씩 눌러 잇는다. */
@Composable
fun MatchScreen(view: MatchView, onPick: (MatchPick) -> Unit, onClearWrong: (MatchBoard) -> Unit, onNext: () -> Unit, onClose: () -> Unit) {
    val board = view.board
    LaunchedEffect(board) {
        if (board.wrong != null) {
            delay(WRONG_MILLIS)
            onClearWrong(board)
        }
    }
    ScreenBody(
        bottom = {
            if (board.done) {
                SubButton("한 판 더", onNext)
                MainButton("마치기", onClose)
            }
        },
    ) {
        val (guide, color) = when {
            board.done -> "다 이었어요" to colors.right
            board.wrong != null -> "짝이 아니에요. 다시 골라 보세요" to colors.wrong
            else -> "일본어와 뜻을 하나씩 눌러 이으세요" to colors.subText
        }
        Text(guide, Modifier.padding(bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = color, fontSize = 17.sp, fontWeight = if (color == colors.subText) null else Semi)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((left, right) in board.words.zip(board.meanings)) Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                val word = view.words.getValue(left)
                Cell(board, MatchPick(MatchSide.WORD, left), onPick, Modifier.weight(1f).fillMaxHeight()) { ink ->
                    JapaneseText(word.word, size = 19, color = ink, weight = Semi)
                    if (word.kana != word.word) JapaneseText(word.kana, size = 15, color = if (ink == colors.text) colors.subText else ink)
                }
                Cell(board, MatchPick(MatchSide.MEANING, right), onPick, Modifier.weight(1f).fillMaxHeight()) { ink ->
                    Text(view.words.getValue(right).meanings.first(), color = ink, fontSize = 17.sp)
                }
            }
        }
        if (board.done) Column(Modifier.padding(top = 16.dp)) { NumberRow("틀린 횟수", "${board.misses}번") }
    }
}

/** 누르는 칸 하나. 고른 것은 강조색, 틀린 둘은 틀림 색, 이은 쌍은 흐리게. */
@Composable
private fun Cell(board: MatchBoard, pick: MatchPick, onPick: (MatchPick) -> Unit, modifier: Modifier, content: @Composable (ink: Color) -> Unit) {
    val matched = pick.wordId in board.matched
    val picked = board.picked == pick
    val wrong = board.wrong?.toList().orEmpty().contains(pick)
    val (back, ink) = when {
        picked -> colors.accent to colors.onAccent
        wrong -> colors.wrongPanel to colors.wrong
        else -> colors.panel to colors.text
    }
    Column(
        modifier.alpha(if (matched) 0.35f else 1f).heightIn(min = 62.dp).clip(ButtonShape)
            .selectable(picked, enabled = !matched, role = Role.Button) { onPick(pick) }.semantics { if (matched) stateDescription = "이음" else if (wrong) stateDescription = "짝이 아님" }
            .then(if (picked || wrong) Modifier.panel(color = back, border = 0.dp) else Modifier.panel())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) { content(ink) }
}
