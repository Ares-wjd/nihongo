package io.github.ares_wjd.nihongo.ui.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.backup.SavedRecord
import io.github.ares_wjd.nihongo.data.AppIcon
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.data.Release
import io.github.ares_wjd.nihongo.data.ThemeMode
import io.github.ares_wjd.nihongo.ui.common.ActionIcon
import io.github.ares_wjd.nihongo.ui.common.Backdrop
import io.github.ares_wjd.nihongo.ui.common.Line
import io.github.ares_wjd.nihongo.ui.common.LocalWordPack
import io.github.ares_wjd.nihongo.ui.common.Side
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.common.Title
import io.github.ares_wjd.nihongo.ui.study.GraphExamples
import io.github.ares_wjd.nihongo.ui.study.StudyScreen
import io.github.ares_wjd.nihongo.ui.study.VoiceNotice
import io.github.ares_wjd.nihongo.ui.theme.Heavy
import io.github.ares_wjd.nihongo.ui.theme.Regular
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.ui.theme.look
import java.io.File
import java.time.LocalTime

/** 열 화면이 기기에 없어도 앱이 꺼지지 않게 한다. */
private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }
}

private fun Context.openPage(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

private fun Context.installVoice() = open(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))

@Composable
fun AppScreen(model: AppModel) {
    val pack by model.graph.pack.collectAsState()
    CompositionLocalProvider(LocalWordPack provides pack) { CurrentScreen(model) }
}

@Composable
private fun CurrentScreen(model: AppModel) {
    val context = LocalContext.current
    val screens by model.screens.collectAsState()
    val today by model.today.collectAsState()
    val screen = screens.last()
    val study = model.study
    val kept = rememberSaveableStateHolder()

    // 첫 화면(오늘)에서만 기기가 앱을 닫게 둔다.
    BackHandler(screens != listOf(Screen.Main(Tab.TODAY))) { model.back() }

    if (screen == Screen.Study && study != null) {
        val state by study.state.collectAsState()
        val notice by study.voiceNotice.collectAsState()
        StudyScreen(state, study, onClose = { model.back() })
        if (notice) VoiceNotice(onInstall = { study.closeVoiceNotice(); context.installVoice() }, onClose = study::closeVoiceNotice)
        return
    }
    if (screen is Screen.Main) {
        // 자판이 열려 있으면 메뉴를 숨기고 그만큼을 목록에 쓴다.
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        Backdrop { Column(Modifier.fillMaxSize().then(if (typing) Modifier.imePadding() else Modifier)) {
            Column(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                when (screen.tab) {
                    Tab.TODAY -> today?.let { TodayScreen(it, model::startStudy, model::openPractice, model::openRecords) }
                    // 단어를 보고 돌아와도 찾던 말과 탭, 자리가 남는다.
                    Tab.WORDS -> kept.SaveableStateProvider(Tab.WORDS.name) {
                        val words by model.words.collectAsState()
                        WordsScreen(words, model)
                    }
                    Tab.SETTINGS -> Settings(model, context)
                }
            }
            if (!typing) TabBar(screen.tab, model::select)
        } }
        return
    }
    Backdrop {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            when (screen) {
                is Screen.DayDone -> today?.let { DayDoneScreen(screen, it.today, model::startStudy, model::openPractice, model::home) }
                is Screen.PracticeDone -> PracticeDoneScreen(screen, model::openPractice, model::home)
                Screen.PracticeSetup -> {
                    TopBar("자유 연습", model)
                    val topics by model.topics.collectAsState()
                    topics?.let { PracticeSetupScreen(it, model::startPractice, model::startMatch) }
                }
                Screen.Match -> {
                    TopBar("짝 맞추기", model)
                    val match by model.match.collectAsState()
                    match?.let { MatchScreen(it, model::pickMatch, model::clearWrong, model::nextMatch, model::home) }
                }
                Screen.RecordBook -> {
                    TopBar("기록", model)
                    val records by model.records.collectAsState()
                    records?.let { RecordScreen(it) }
                }
                is Screen.Detail -> {
                    TopBar("단어", model)
                    val detail by model.detail.collectAsState()
                    detail?.takeIf { it.word.id == screen.wordId }?.let { WordDetailScreen(it, remember { GraphExamples(model.graph) }, { w -> model.graph.speaker.speak(w.kana) }) { text -> model.saveMemo(it.word.id, text) } }
                }
                Screen.Rules -> {
                    TopBar("이렇게 복습해요", model)
                    RulesScreen(remember { model.graph.reviewRules() })
                }
                Screen.Credits -> {
                    TopBar("단어와 예문 출처", model)
                    val notices = remember { context.assets.open("notices.md").bufferedReader().use { it.readText() }.replace("(?m)^#+ |```\n?|`".toRegex(), "").trim() }
                    val sources = remember { context.assets.open("sources.txt").bufferedReader().use { it.readText() } }
                    CreditsScreen(model.graph.book.pack, sources, notices, context::openPage)
                }
                is Screen.Main, Screen.Study -> Unit
            }
        }
    }
}

/** 아래 메뉴. 고른 것은 굵은 글자로, 그리고 위쪽 막대나 아이콘 색으로 알린다. */
@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) = Column(Modifier.background(colors.menu).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) {
    Line()
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        for (tab in Tab.entries) Box(Modifier.weight(1f).heightIn(min = 58.dp).selectable(selected == tab, role = Role.Tab) { onSelect(tab) }) {
            val weight = if (selected == tab) Heavy else Regular
            if (look.decorated) Column(Modifier.align(Alignment.Center).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val color = if (selected == tab) colors.accent else colors.subText
                val marked = selected == tab && look.markChosen
                Box(if (marked) Modifier.background(colors.accent, CircleShape).padding(horizontal = 12.dp) else Modifier) { Icon(painterResource(tab.icon), null, tint = if (marked) colors.onAccent else color) }
                Text(tab.title, color = color, fontSize = 14.sp, fontWeight = weight)
            } else {
                if (selected == tab) Spacer(Modifier.align(Alignment.TopCenter).size(22.dp, 4.dp).background(colors.text))
                Text(tab.title, Modifier.align(Alignment.Center).padding(vertical = 12.dp), color = if (selected == tab) colors.text else colors.subText, fontSize = 17.sp, fontWeight = weight)
            }
        }
    }
}

private val Tab.icon: Int
    get() = when (this) {
        Tab.TODAY -> R.drawable.ic_today
        Tab.WORDS -> R.drawable.ic_words
        Tab.SETTINGS -> R.drawable.ic_settings
    }

@Composable
private fun TopBar(title: String, model: AppModel) = Column(Modifier.fillMaxWidth()) {
    // 뒤로 그림의 왼쪽 끝을 화면 여백에 맞춘다.
    ActionIcon(R.drawable.ic_back, "뒤로", { model.back() }, Modifier.padding(start = Side - 19.dp), tint = colors.text)
    Title(title, Modifier.padding(horizontal = Side).padding(bottom = 8.dp))
}

@Composable
private fun Settings(model: AppModel, context: Context) {
    val graph = model.graph
    val voice by graph.speaker.status.collectAsState()
    val theme by graph.settings.theme.collectAsState()
    val look by graph.settings.look.collectAsState()
    val icon by graph.icons.chosen.collectAsState()
    val update by graph.update.state.collectAsState()
    val info by model.wordsInfo.collectAsState()
    val wordUpdate by graph.wordUpdate.state.collectAsState()
    val ink by graph.recognizer.data.collectAsState()
    val backup by graph.backup.state.collectAsState()
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result -> model.backup { consented(result.data) } }
    LaunchedEffect(backup.consent) {
        backup.consent?.let {
            graph.backup.consentShown()
            runCatching { consent.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
        }
    }
    val reminder by graph.reminder.state.collectAsState()
    var denied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) graph.reminder.choose(on = true)
    }
    // 거절한 뒤 휴대폰 설정에서 허용하고 돌아오면 켜려던 대로 켠다.
    LaunchedEffect(reminder.allowed) {
        if (denied && reminder.allowed) {
            denied = false
            graph.reminder.choose(on = true)
        }
    }
    // 설정을 바꾸면 다시 읽는다.
    var changes by remember { mutableIntStateOf(0) }
    val state = remember(changes, theme, look, icon, voice, ink, backup, update, info, wordUpdate, reminder, denied) {
        val settings = graph.settings
        SettingsState(settings.goalOptions, settings.chosenGoal, settings.chosenGoal != settings.goalMinutes(graph.today()), look, icon, theme, settings.slowVoice, settings.effects, voice, ink, backup, graph.zoneNow(), reminder, denied && !reminder.allowed, graph.update.installed, update, info, wordUpdate)
    }
    SettingsScreen(state, object : SettingsActions {
        override fun chooseGoal(minutes: Int) { graph.settings.chooseGoal(minutes, graph.today()); changes++ }
        override fun chooseVoice(slow: Boolean) { graph.settings.slowVoice = slow; graph.speaker.setSlow(slow); changes++ }
        override fun chooseEffects(on: Boolean) { graph.settings.effects = on; changes++ }
        override fun chooseLook(theme: AppTheme) = graph.settings.chooseLook(theme)
        override fun chooseIcon(icon: AppIcon) = graph.icons.choose(icon)
        override fun chooseTheme(mode: ThemeMode) = graph.settings.chooseTheme(mode)
        override fun chooseReminder(on: Boolean) = when {
            !on -> { denied = false; graph.reminder.choose(on = false) }
            // 안드로이드 13부터 묻는다. 그 전에는 처음부터 허용돼 있고, 껐으면 설정에서만 켤 수 있다.
            reminder.allowed -> graph.reminder.choose(on = true)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> denied = true
        }
        override fun chooseReminderTime(time: LocalTime) = graph.reminder.choose(on = true, time)
        override fun openNotificationSettings() = context.open(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
        override fun testVoice() = graph.speaker.speak("こんにちは")
        override fun installVoice() = context.installVoice()
        override fun downloadInk() = graph.recognizer.download()
        override fun deleteInk() = graph.recognizer.delete()
        override fun connect() = model.backup { connect() }
        override fun saveNow() = model.backup { saveNow() }
        override fun loadChoices() = model.backup { loadChoices() }
        override fun closeChoices() = graph.backup.closeChoices()
        override fun restore(saved: SavedRecord) = model.backup { restore(saved) }
        override fun keepPhone() = model.backup { keepPhone() }
        override fun disconnect() = model.backup { disconnect() }
        override fun openRules() = model.openRules()
        override fun openCredits() = model.openCredits()
        override fun checkUpdate() = model.checkUpdate()
        override fun download(release: Release) = model.download(release)
        override fun install(apk: File) = context.open(graph.update.installIntent(apk))
    })
}
