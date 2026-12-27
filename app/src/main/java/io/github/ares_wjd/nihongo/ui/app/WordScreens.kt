package io.github.ares_wjd.nihongo.ui.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.ui.common.ActionIcon
import io.github.ares_wjd.nihongo.ui.common.Chip
import io.github.ares_wjd.nihongo.ui.common.Heading
import io.github.ares_wjd.nihongo.ui.common.InputBox
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.Line
import io.github.ares_wjd.nihongo.ui.common.Note
import io.github.ares_wjd.nihongo.ui.common.QuietButton
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.Side
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.study.ExampleActions
import io.github.ares_wjd.nihongo.ui.study.WordDetails
import io.github.ares_wjd.nihongo.ui.study.label
import io.github.ares_wjd.nihongo.ui.theme.Heavy
import io.github.ares_wjd.nihongo.ui.theme.Regular
import io.github.ares_wjd.nihongo.ui.theme.Semi
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.words.TOPICS
import io.github.ares_wjd.nihongo.words.Word

@Composable
fun WordsScreen(list: WordList?, model: AppModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(WordTab.ALL) }
    var topic by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(query, tab, topic) { model.search(query, tab, topic) }

    Column(Modifier.fillMaxSize()) {
        InputBox(
            query, { query = it }, Modifier.padding(horizontal = Side).padding(top = 12.dp, bottom = 8.dp).testTag("search"), hint = "일본어, 가나, 한국어로 찾기",
            end = if (query.isEmpty()) null else ({ ActionIcon(R.drawable.ic_close, "지우기", { query = "" }) }),
        )
        // 글자 사이 24의 절반씩을 양쪽 탭의 누르는 범위로 쓴다.
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Side - 12.dp).selectableGroup()) { for (entry in WordTab.entries) WordTabItem(entry.title, tab == entry) { tab = entry } }
        Line()
        if (tab == WordTab.ALL) Topics(topic) { topic = it }
        when {
            // 탭을 바꾼 직후에는 앞 탭의 목록이 남아 있다.
            list == null || list.tab != tab -> Unit
            tab == WordTab.TYPED -> TypedAnswers(list.typed, searching = list.query.isNotBlank()) { model.removeTyped(it.answer, query) }
            // 탭이나 주제, 찾는 말이 바뀌면 맨 위부터 보여 준다.
            else -> LazyColumn(
                Modifier.fillMaxSize(), rememberSaveable(list.tab, list.topic, list.query, saver = LazyListState.Saver) { LazyListState() }, contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                if (tab == WordTab.WRONG && list.rows.isNotEmpty()) item { WrongNoteGuide() }
                if (list.rows.isEmpty()) item { Empty(if (tab == WordTab.WRONG && query.isEmpty()) "복습에서 네 번 틀린 단어가 여기에 모여요" else "찾는 단어가 없어요") }
                items(list.rows, key = { it.id }) { row -> Row(row) { model.openWord(row.id) } }
            }
        }
    }
}

/** 고른 탭 아래에 굵은 줄. */
@Composable
private fun WordTabItem(title: String, selected: Boolean, onClick: () -> Unit) = Column(
    Modifier.width(IntrinsicSize.Max).heightIn(min = 48.dp).selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 12.dp), verticalArrangement = Arrangement.SpaceBetween,
) {
    Spacer(Modifier.height(3.dp))
    Text(title, Modifier.padding(vertical = 6.dp), color = if (selected) colors.text else colors.subText, fontSize = 18.sp, fontWeight = if (selected) Heavy else Regular, maxLines = 1, softWrap = false)
    Spacer(Modifier.fillMaxWidth().height(3.dp).background(if (selected) colors.text else Color.Transparent))
}

@Composable
private fun Empty(text: String) = Text(text, Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 28.dp), color = colors.subText, fontSize = 17.sp)

@Composable
private fun WrongNoteGuide() = Note("복습에서 네 번 이상 틀린 단어예요. 누르면 메모를 적을 수 있어요.", Modifier.padding(horizontal = Side, vertical = 14.dp))

@Composable
private fun Topics(chosen: String?, onChoose: (String?) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Side, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    for (topic in listOf(null) + TOPICS) Chip(topic ?: "모든 주제", chosen == topic) { onChoose(topic) }
}

@Composable
private fun Row(row: WordRow, onClick: () -> Unit) = Column(Modifier.clickable(onClick = onClick).padding(horizontal = Side)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 67.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            JapaneseText(row.word.word, size = 22, color = colors.text, weight = Semi)
            if (row.word.kana != row.word.word) JapaneseText(row.word.kana, size = 15)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(row.word.meanings.first(), color = colors.text, fontSize = 17.sp, textAlign = TextAlign.End)
            Text(row.next, color = colors.subText, fontSize = 14.sp)
        }
    }
    Line()
}

@Composable
private fun TypedAnswers(rows: List<TypedRow>, searching: Boolean, onRemove: (TypedRow) -> Unit) = Column(Modifier.fillMaxSize()) {
    val context = LocalContext.current
    if (rows.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(start = Side, end = Side - 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Note("목록에 없던 답이에요", Modifier.weight(1f))
        QuietButton("모두 복사", { copy(context, typedText(rows)) })
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (rows.isEmpty()) item { Empty(if (searching) "찾는 답이 없어요" else "뜻 쓰기에서 정답 목록에 없는 말을 쓰면 여기에 모여요") }
        items(rows, key = { it.answer.id }) { row ->
            Row(Modifier.fillMaxWidth().padding(start = Side, end = Side - 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    JapaneseText(row.word?.label() ?: "-", size = 19, color = colors.text, weight = Semi)
                    Text(row.answer.text, color = colors.text, fontSize = 17.sp)
                    Text("${row.date}", color = colors.subText, fontSize = 14.sp)
                }
                ActionIcon(R.drawable.ic_close, "이 답 지우기", { onRemove(row) })
            }
            Line(Modifier.padding(horizontal = Side))
        }
    }
}

/** 한 줄에 하나씩: 단어, 쓴 말, 날짜 */
fun typedText(rows: List<TypedRow>): String = rows.joinToString("\n") { "${it.word?.label() ?: "-"}\t${it.answer.text}\t${it.date}" }

private fun copy(context: Context, text: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("내가 쓴 답", text))

@Composable
fun WordDetailScreen(detail: WordDetail, examples: ExampleActions, onSpeak: (Word) -> Unit, onMemo: (String) -> Unit) = ScreenBody(bottom = {}) {
    WordDetails(detail.word, pictureHeight = 216.dp, examples, hero = false) { onSpeak(detail.word) }
    Note("다음 복습: ${detail.next}", Modifier.padding(top = 14.dp))
    detail.memo?.let { saved ->
        var memo by rememberSaveable { mutableStateOf(saved) }
        val latest by rememberUpdatedState(memo)
        val save by rememberUpdatedState(onMemo)
        // 나갈 때 저장한다. 앱이 갑자기 꺼져도 남도록 멈춘 사이에도 저장한다.
        LaunchedEffect(memo) {
            kotlinx.coroutines.delay(500)
            if (memo != saved) save(memo)
        }
        DisposableEffect(Unit) { onDispose { if (latest != saved) save(latest) } }
        Heading("메모", Modifier.padding(top = 20.dp, bottom = 8.dp))
        InputBox(memo, { memo = it }, Modifier.testTag("memo"), size = 17, lines = 3)
    }
}
