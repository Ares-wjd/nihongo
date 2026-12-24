package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.backup.BackupState
import io.github.ares_wjd.nihongo.data.Release
import io.github.ares_wjd.nihongo.data.ThemeMode
import io.github.ares_wjd.nihongo.data.UpdateState
import io.github.ares_wjd.nihongo.ink.InkData
import io.github.ares_wjd.nihongo.sound.VoiceStatus
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.Panel
import io.github.ares_wjd.nihongo.ui.common.QuietButton
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.study.label
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.words.ExampleSource
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordPack
import java.io.File
import java.time.ZoneId

data class SettingsState(
    val goals: List<Int>, val goal: Int, /** 고른 목표가 내일부터 적용되는지 */ val goalWaiting: Boolean,
    val theme: ThemeMode, val slowVoice: Boolean, val voice: VoiceStatus, val ink: InkData, val backup: BackupState, val zone: ZoneId, val version: String, val update: UpdateState,
)

interface SettingsActions : BackupActions {
    fun chooseGoal(minutes: Int)
    fun chooseVoice(slow: Boolean)
    fun chooseTheme(mode: ThemeMode)
    fun testVoice()
    fun installVoice()
    fun downloadInk()
    fun deleteInk()
    fun openCredits()
    fun checkUpdate()
    fun download(release: Release)
    fun install(apk: File)
}

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) = ScreenBody(bottom = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Section("하루 목표 시간") {
            Choices(state.goals, state.goal, { "${it}분" }, actions::chooseGoal)
            Note(if (state.goalWaiting) "내일부터 ${state.goal}분으로 바뀌어요." else "바꾸면 다음 날부터 적용돼요.")
        }
        Section("화면 모드") {
            Choices(ThemeMode.entries, state.theme, { when (it) { ThemeMode.LIGHT -> "라이트"; ThemeMode.DARK -> "다크"; ThemeMode.SYSTEM -> "휴대폰 설정" } }, actions::chooseTheme)
        }
        Section("소리 속도") {
            Choices(listOf(true, false), state.slowVoice, { if (it) "느리게" else "보통" }, actions::chooseVoice)
            when (state.voice) {
                VoiceStatus.READY -> SubButton("소리 확인", actions::testVoice)
                VoiceStatus.LOADING -> Note("소리를 준비하고 있어요.")
                VoiceStatus.MISSING -> {
                    Note("일본어 음성이 없어요. 설치하면 단어 소리와 듣기 문제가 나와요.")
                    SubButton("일본어 음성 설치", actions::installVoice)
                }
            }
        }
        Section("가나 쓰기") {
            Note("인식 자료를 받으면 손가락으로 가나를 쓰는 문제가 나와요. 받은 뒤에는 인터넷이 없어도 돼요.")
            InkButton(state.ink, actions)
            Note("쓴 글씨는 저장하거나 보내지 않아요. 인식에 쓰는 구글 ML Kit는 기기 정보와 사용 통계를 구글에 보내요.")
        }
        Section("구글 드라이브 저장") { BackupSection(state.backup, state.zone, actions) }
        Section("앱 업데이트") {
            Note("지금 버전 ${state.version}")
            Update(state.update, actions)
        }
        SubButton("단어와 예문 출처", actions::openCredits)
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = Panel {
    Text(title, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    content()
}

@Composable
internal fun Note(text: String) = Text(text, color = colors.subText, fontSize = 15.sp)

/** 하나만 고르는 칸. 글자가 커서 한 줄에 들어가지 않으면 줄을 바꾸는 칩으로 바뀐다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(options: List<T>, chosen: T, name: (T) -> String, onChoose: (T) -> Unit) {
    if (LocalDensity.current.fontScale > 1.3f) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in options) TopicChip(name(option), chosen == option) { onChoose(option) }
        }
        return
    }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            // 긴 이름이 낱말 중간에서 끊기지 않게 글자 수에 맞춰 너비를 나눈다.
            SegmentedButton(
                chosen == option, { onChoose(option) }, SegmentedButtonDefaults.itemShape(i, options.size),
                Modifier.heightIn(min = 48.dp).weight(name(option).length + 2f), icon = {},
            ) {
                val selected = chosen == option
                Text(name(option), color = colors.text, fontSize = 16.sp, fontWeight = if (selected) FontWeight.Bold else null, maxLines = 1)
            }
        }
    }
}

@Composable
private fun InkButton(state: InkData, actions: SettingsActions) = when (state) {
    InkData.Checking -> Note("확인하는 중이에요.")
    InkData.Missing -> SubButton("손글씨 인식 자료 받기 (약 15MB)", actions::downloadInk)
    InkData.Downloading -> Note("받는 중이에요. 다른 화면으로 가도 계속 받아요.")
    InkData.Ready -> {
        Note("받았어요.")
        SubButton("인식 자료 지우기", actions::deleteInk)
    }
    is InkData.Failed -> {
        Note(if (state.offline) "인터넷에 연결되어 있지 않아요." else "받지 못했어요.")
        SubButton("다시 받기 (약 15MB)", actions::downloadInk)
    }
}

/** 결과는 버튼 아래 글로만 알린다. */
@Composable
private fun Update(state: UpdateState, actions: SettingsActions) {
    val busy = state is UpdateState.Checking || state is UpdateState.Downloading
    SubButton("새 버전 확인", actions::checkUpdate, enabled = !busy)
    when (state) {
        UpdateState.Idle -> Unit
        UpdateState.Checking -> Note("확인하는 중이에요.")
        UpdateState.UpToDate -> Note("최신이에요.")
        is UpdateState.Available -> SubButton("새 버전 받기 (${state.release.version})", { actions.download(state.release) })
        is UpdateState.Downloading -> Note(state.progress?.let { "내려받는 중 ${(it * 100).toInt()}%" } ?: "내려받는 중")
        is UpdateState.Ready -> SubButton("설치하기 (${state.version})", { actions.install(state.apk) })
        is UpdateState.Failed -> {
            Note(if (state.release == null) "확인하지 못했어요." else "내려받지 못했어요.")
            QuietButton("다시 시도", { state.release?.let(actions::download) ?: actions.checkUpdate() })
        }
    }
}

/** 단어와 예문의 출처. [notices]는 THIRD_PARTY_NOTICES.md의 내용. */
@Composable
fun CreditsScreen(pack: WordPack, notices: String, onOpen: (String) -> Unit) {
    val (own, borrowed) = remember(pack) { pack.readyIds.partition(pack::hasOwnExample) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Section("단어") { Note("기초 회화 단어예요. 시험용이나 공식 N5 목록이 아니에요. 사전 파일과 빈도 자료는 넣지 않았어요.") }
        }
        item {
            Section("예문") {
                Note("일본어 예문 ${borrowed.size}개는 Tatoeba에서 가져와 고치지 않고 썼어요. 라이선스는 CC BY 2.0 FR이에요.")
                Link("Tatoeba 열기", { onOpen("https://tatoeba.org") })
                Link("CC BY 2.0 FR 라이선스 열기", { onOpen("https://creativecommons.org/licenses/by/2.0/fr/") })
                Note("한국어 번역과 직접 쓴 예문 ${own.size}개는 이 앱이 만든 것이에요.")
            }
        }
        item { Heading("이 앱이 직접 쓴 예문") }
        items(own, key = { it }) { ExampleRow(pack[it]!!, "직접 씀", null) }
        item { Heading("Tatoeba 예문") }
        items(borrowed, key = { it }) { id ->
            val word = pack[id]!!
            val source = word.example!!.source as ExampleSource.Tatoeba
            ExampleRow(word, "${source.author}, 문장 번호 ${source.id}, CC BY 2.0 FR") { onOpen("https://tatoeba.org/sentences/show/${source.id}") }
        }
        item { Heading("가져다 쓴 코드") }
        item { Text(notices, color = colors.subText, fontSize = 13.sp, lineHeight = 19.sp) }
    }
}

@Composable
private fun Link(text: String, onClick: () -> Unit) = Text(
    text, Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).wrapContentHeight(),
    color = colors.main, fontSize = 16.sp, textDecoration = TextDecoration.Underline,
)

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(top = 14.dp), color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)

@Composable
private fun ExampleRow(word: Word, credit: String, onClick: (() -> Unit)?) = Column(if (onClick == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable(onClick = onClick)) {
    JapaneseText(word.example!!.ja, size = 17, color = colors.text)
    Text("${word.label()} · $credit", color = colors.subText, fontSize = 13.sp)
    HorizontalDivider(Modifier.padding(top = 8.dp), color = colors.line)
}
