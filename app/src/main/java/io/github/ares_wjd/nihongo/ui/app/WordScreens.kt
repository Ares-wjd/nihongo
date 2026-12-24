package io.github.ares_wjd.nihongo.ui.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.ui.common.ActionIcon
import io.github.ares_wjd.nihongo.ui.common.Japanese
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.QuietButton
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.study.WordDetails
import io.github.ares_wjd.nihongo.ui.study.label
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
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).testTag("search"), singleLine = true,
            placeholder = { Text("일본어, 가나, 한국어로 찾기", color = colors.subText) }, shape = RoundedCornerShape(14.dp),
            trailingIcon = if (query.isEmpty()) null else ({ ActionIcon(R.drawable.ic_close, "지우기", { query = "" }, tint = colors.subText) }),
        )
        TabRow(tab.ordinal, containerColor = colors.background) {
            for (entry in WordTab.entries) Tab(tab == entry, { tab = entry }, Modifier.heightIn(min = 48.dp), selectedContentColor = colors.main, unselectedContentColor = colors.subText) {
                Text(entry.title, Modifier.padding(vertical = 12.dp), fontSize = 16.sp)
            }
        }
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

@Composable
private fun Empty(text: String) = Text(text, Modifier.fillMaxWidth().padding(32.dp), color = colors.subText, fontSize = 16.sp, textAlign = TextAlign.Center)

@Composable
private fun WrongNoteGuide() =
    Text("복습에서 네 번 이상 틀린 단어예요. 누르면 메모를 적을 수 있어요.", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = colors.subText, fontSize = 15.sp)

@Composable
private fun Topics(chosen: String?, onChoose: (String?) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    for (topic in listOf(null) + TOPICS) TopicChip(topic ?: "모든 주제", chosen == topic) { onChoose(topic) }
}

@Composable
private fun Row(row: WordRow, onClick: () -> Unit) = Column(Modifier.clickable(onClick = onClick)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            JapaneseText(row.word.word, size = 20, color = colors.text, align = TextAlign.Start)
            if (row.word.kana != row.word.word) JapaneseText(row.word.kana, size = 14, align = TextAlign.Start)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(row.word.meanings.first(), color = colors.text, fontSize = 16.sp, textAlign = TextAlign.End)
            Text(row.next, color = colors.subText, fontSize = 14.sp)
        }
    }
    HorizontalDivider(color = colors.line)
}

@Composable
private fun TypedAnswers(rows: List<TypedRow>, searching: Boolean, onRemove: (TypedRow) -> Unit) = Column(Modifier.fillMaxSize()) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (rows.isNotEmpty()) Text("목록에 없던 답이에요", Modifier.weight(1f), color = colors.subText, fontSize = 15.sp)
        if (rows.isNotEmpty()) QuietButton("모두 복사", { copy(context, typedText(rows)) })
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (rows.isEmpty()) item { Empty(if (searching) "찾는 답이 없어요" else "뜻 쓰기에서 정답 목록에 없는 말을 쓰면 여기에 모여요") }
        items(rows, key = { it.answer.id }) { row ->
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    JapaneseText(row.word?.label() ?: "-", size = 17, color = colors.text, align = TextAlign.Start)
                    Text(row.answer.text, color = colors.text, fontSize = 16.sp)
                    Text("${row.date}", color = colors.subText, fontSize = 13.sp)
                }
                ActionIcon(R.drawable.ic_close, "이 답 지우기", { onRemove(row) }, tint = colors.subText)
            }
            HorizontalDivider(color = colors.line)
        }
    }
}

/** 한 줄에 하나씩: 단어, 쓴 말, 날짜 */
fun typedText(rows: List<TypedRow>): String = rows.joinToString("\n") { "${it.word?.label() ?: "-"}\t${it.answer.text}\t${it.date}" }

private fun copy(context: Context, text: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("내가 쓴 답", text))

@Composable
fun WordDetailScreen(detail: WordDetail, onSpeak: (Word) -> Unit, onMemo: (String) -> Unit) = ScreenBody(bottom = {}) {
    WordDetails(detail.word) { onSpeak(detail.word) }
    Text("다음 복습: ${detail.next}", Modifier.padding(top = 14.dp), color = colors.subText, fontSize = 15.sp)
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
        Spacer(Modifier.height(16.dp))
        Text("메모", Modifier.align(Alignment.Start).padding(bottom = 6.dp), color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            memo, { memo = it }, Modifier.fillMaxWidth().testTag("memo"), minLines = 3, shape = RoundedCornerShape(14.dp),
            textStyle = TextStyle(fontSize = 16.sp, localeList = Japanese),
        )
    }
}
