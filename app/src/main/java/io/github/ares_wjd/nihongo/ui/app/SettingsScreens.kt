package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.backup.BackupState
import io.github.ares_wjd.nihongo.data.AppIcon
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.data.Release
import io.github.ares_wjd.nihongo.data.ThemeMode
import io.github.ares_wjd.nihongo.data.UpdateState
import io.github.ares_wjd.nihongo.data.WordUpdateState
import io.github.ares_wjd.nihongo.ink.InkData
import io.github.ares_wjd.nihongo.remind.ReminderState
import io.github.ares_wjd.nihongo.sound.VoiceStatus
import io.github.ares_wjd.nihongo.ui.common.Chip
import io.github.ares_wjd.nihongo.ui.common.Heading
import io.github.ares_wjd.nihongo.ui.common.JapaneseText
import io.github.ares_wjd.nihongo.ui.common.Line
import io.github.ares_wjd.nihongo.ui.common.LinkRow
import io.github.ares_wjd.nihongo.ui.common.Note
import io.github.ares_wjd.nihongo.ui.common.QuietButton
import io.github.ares_wjd.nihongo.ui.common.ScreenBody
import io.github.ares_wjd.nihongo.ui.common.Side
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.study.label
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.words.ExampleSource
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordPack
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

data class SettingsState(
    val goals: List<Int>, val goal: Int, /** 고른 목표가 내일부터 적용되는지 */ val goalWaiting: Boolean,
    val look: AppTheme, val icon: AppIcon, val theme: ThemeMode, val slowVoice: Boolean, val effects: Boolean, val voice: VoiceStatus, val ink: InkData, val backup: BackupState, val zone: ZoneId, val reminder: ReminderState, val reminderDenied: Boolean, val version: String, val update: UpdateState, val words: WordsInfo?, val wordUpdate: WordUpdateState,
)

/** 지금 쓰는 단어 자료를 만든 날과 단어 수. */
data class WordsInfo(val date: LocalDate, val count: Int)

interface SettingsActions : BackupActions, ReminderActions {
    fun chooseGoal(minutes: Int)
    fun chooseVoice(slow: Boolean)
    fun chooseEffects(on: Boolean)
    fun chooseLook(theme: AppTheme)
    fun chooseIcon(icon: AppIcon)
    fun chooseTheme(mode: ThemeMode)
    fun testVoice()
    fun installVoice()
    fun downloadInk()
    fun deleteInk()
    fun openRules()
    fun openCredits()
    fun checkUpdate()
    fun download(release: Release)
    fun install(apk: File)
}

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) = ScreenBody(bottom = {}) {
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(26.dp)) {
        Section("하루 목표 시간") {
            Choices(state.goals, state.goal, { "${it}분" }, actions::chooseGoal)
            Note(if (state.goalWaiting) "내일부터 ${state.goal}분으로 바뀌어요." else "바꾸면 다음 날부터 적용돼요.")
        }
        Section("매일 알림") { ReminderSection(state.reminder, state.reminderDenied, actions) }
        Section("테마") { ThemeChoices(state.look, actions::chooseLook) }
        Section("앱 아이콘") { IconChoices(state.icon, actions::chooseIcon) }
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
        Section("효과음") {
            Choices(listOf(true, false), state.effects, { if (it) "켜기" else "끄기" }, actions::chooseEffects)
            Note("맞았을 때, 틀렸을 때, 오늘 몫을 마쳤을 때 나요.")
        }
        Section("가나 쓰기") {
            Note("인식 자료를 받으면 손가락으로 가나를 쓰는 문제가 나와요. 받은 뒤에는 인터넷이 없어도 돼요.")
            InkButton(state.ink, actions)
            Note("쓴 글씨는 저장하거나 보내지 않아요. 인식에 쓰는 구글 ML Kit는 기기 정보와 사용 통계를 구글에 보내요.")
        }
        Section("구글 드라이브 저장") { BackupSection(state.backup, state.zone, actions) }
        Section("업데이트") {
            Note("앱 버전 ${state.version}")
            state.words?.run { Note("단어 자료 ${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일, ${count}개") }
            Update(state.update, state.wordUpdate, actions)
        }
        Column {
            LinkRow("복습 규칙", actions::openRules)
            LinkRow("단어와 예문 출처", actions::openCredits)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Heading(title, Modifier.padding(bottom = 4.dp))
    content()
}

/** 하나만 고르는 칸. 글자가 커서 한 줄에 들어가지 않으면 줄을 바꾼다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Choices(options: List<T>, chosen: T, name: (T) -> String, onChoose: (T) -> Unit) {
    if (LocalDensity.current.fontScale > 1.3f) {
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in options) Chip(name(option), chosen == option, height = 48.dp) { onChoose(option) }
        }
    } else {
        // 긴 이름이 낱말 중간에서 끊기지 않게 글자 수에 맞춰 너비를 나눈다.
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in options) Chip(name(option), chosen == option, Modifier.weight(name(option).length + 3f), height = 48.dp) { onChoose(option) }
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

/** 버튼 하나가 앱과 단어를 함께 확인한다. 결과는 버튼 아래 글로만 알린다. */
@Composable
private fun Update(app: UpdateState, words: WordUpdateState, actions: SettingsActions) {
    val checking = app is UpdateState.Checking || words == WordUpdateState.Checking
    SubButton("업데이트 확인", actions::checkUpdate, enabled = !checking && app !is UpdateState.Downloading && words !is WordUpdateState.Downloading)
    when {
        checking -> Note("확인하는 중이에요.")
        app is UpdateState.Available -> SubButton("새 버전 받기 (${app.release.version})", { actions.download(app.release) })
        app is UpdateState.Downloading -> Note(app.progress?.let { "내려받는 중 ${percent(it)}" } ?: "내려받는 중")
        app is UpdateState.Ready -> SubButton("설치하기 (${app.version})", { actions.install(app.apk) })
        app is UpdateState.Failed && app.release != null -> {
            Note("내려받지 못했어요.")
            QuietButton("다시 시도", { actions.download(app.release) })
        }
        // 여기부터는 앱이 최신이거나 앱만 확인하지 못한 때다.
        else -> {
            if (app is UpdateState.Failed && words != WordUpdateState.Failed) Note("앱의 새 버전은 확인하지 못했어요.")
            when (words) {
                WordUpdateState.Idle, WordUpdateState.Checking -> Unit
                WordUpdateState.UpToDate -> Note(if (app is UpdateState.Failed) "단어는 최신이에요." else "최신이에요.")
                is WordUpdateState.Downloading -> Note("새 단어를 받는 중 ${percent(words.progress)}")
                WordUpdateState.Waiting -> Note("새 단어를 받았어요. 하던 공부가 끝나면 바뀌어요.")
                is WordUpdateState.Changed -> Note("새 단어로 바꿨어요. 이제 ${words.words}개예요.")
                WordUpdateState.NeedsApp -> Note("새 단어를 쓰려면 앱을 먼저 업데이트해야 해요.")
                WordUpdateState.Failed -> {
                    Note(if (app is UpdateState.Failed) "확인하지 못했어요." else "단어를 받지 못했어요. 쓰던 단어는 그대로예요.")
                    QuietButton("다시 시도", actions::checkUpdate)
                }
            }
        }
    }
}

private fun percent(progress: Float) = "${(progress * 100).toInt()}%"

/** 단어와 예문의 출처. [sources]는 words/data/sources.txt, [notices]는 THIRD_PARTY_NOTICES.md의 내용. */
@Composable
fun CreditsScreen(pack: WordPack, sources: String, notices: String, onOpen: (String) -> Unit) {
    val (own, borrowed) = remember(pack) { pack.readyIds.partition(pack::hasOwnExample) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Side, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Section("단어") {
                Note("기초 회화 단어 ${pack.readyIds.size}개예요. 시험용이나 공식 N5 목록이 아니에요.")
                Note("단어 자료의 라이선스는 CC BY-SA 4.0이에요. 출처를 밝히고 같은 라이선스로 나누면 누구나 쓸 수 있어요.")
                Link("CC BY-SA 4.0 라이선스 열기", { onOpen("https://creativecommons.org/licenses/by-sa/4.0/deed.ko") })
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Section("단어 자료의 출처") {
                for ((text, address) in remember(sources) { sourceLines(sources) }) {
                    Note(text)
                    if (address != null) Link(address, { onOpen(address) })
                }
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Section("예문") {
                Note("일본어 예문 ${borrowed.size}개는 Tatoeba에서 가져와 고치지 않고 썼어요. 라이선스는 CC BY 2.0 FR이에요.")
                Link("Tatoeba 열기", { onOpen("https://tatoeba.org") })
                Link("CC BY 2.0 FR 라이선스 열기", { onOpen("https://creativecommons.org/licenses/by/2.0/fr/") })
                Note("한국어 번역, 읽는 법, 뜻 풀이와 직접 쓴 예문 ${own.size}개는 이 앱이 만든 것이에요.")
            }
        }
        item { Heading("이 앱이 직접 쓴 예문", Modifier.padding(top = 14.dp)) }
        items(own, key = { it }) { ExampleRow(pack[it]!!, "직접 씀", null) }
        item { Heading("Tatoeba 예문", Modifier.padding(top = 14.dp)) }
        items(borrowed, key = { it }) { id ->
            val word = pack[id]!!
            val source = word.example!!.source as ExampleSource.Tatoeba
            ExampleRow(word, "${source.author}, 문장 번호 ${source.id}, CC BY 2.0 FR") { onOpen("https://tatoeba.org/sentences/show/${source.id}") }
        }
        item { Heading("가져다 쓴 코드", Modifier.padding(top = 14.dp)) }
        item { Text(notices, color = colors.subText, fontSize = 14.sp) }
    }
}

/** 한 줄에 자료가 둘이면(" / ") 나누고, 자료마다 설명과 주소를 따로 돌려준다. */
internal fun sourceLines(text: String): List<Pair<String, String?>> = text.lines().filter { it.isNotBlank() }.flatMap { it.removePrefix("- ").split(" / ") }.map { part ->
    val address = "https?://\\S+".toRegex().find(part)?.value
    (if (address == null) part else part.replace(address, "").replace("  ", " ")).trim() to address
}

@Composable
private fun Link(text: String, onClick: () -> Unit) = Text(
    text, Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).wrapContentHeight(),
    color = colors.accent, fontSize = 17.sp, textDecoration = TextDecoration.Underline,
)

@Composable
private fun ExampleRow(word: Word, credit: String, onClick: (() -> Unit)?) = Column(if (onClick == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable(onClick = onClick)) {
    JapaneseText(word.example!!.ja, size = 17, color = colors.text)
    JapaneseText("${word.label()} · $credit", size = 14)
    Line(Modifier.padding(top = 12.dp))
}
