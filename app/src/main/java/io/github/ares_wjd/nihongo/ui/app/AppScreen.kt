package io.github.ares_wjd.nihongo.ui.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.backup.SavedRecord
import io.github.ares_wjd.nihongo.data.Release
import io.github.ares_wjd.nihongo.data.ThemeMode
import io.github.ares_wjd.nihongo.ui.common.ActionIcon
import io.github.ares_wjd.nihongo.ui.study.StudyScreen
import io.github.ares_wjd.nihongo.ui.study.VoiceNotice
import io.github.ares_wjd.nihongo.ui.theme.colors
import java.io.File

@DrawableRes
private fun Tab.icon() = when (this) {
    Tab.TODAY -> R.drawable.ic_today
    Tab.WORDS -> R.drawable.ic_words
    Tab.SETTINGS -> R.drawable.ic_settings
}

/** 열 화면이 기기에 없어도 앱이 꺼지지 않게 한다. */
private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }
}

private fun Context.openPage(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

private fun Context.installVoice() = open(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))

@Composable
fun AppScreen(model: AppModel) {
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
        Scaffold(containerColor = colors.background, bottomBar = { TabBar(screen.tab, model::select) }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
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
        }
        return
    }
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            when (screen) {
                is Screen.DayDone -> today?.let { DayDoneScreen(screen, it.today, model::startStudy, model::openPractice, model::home) }
                is Screen.PracticeDone -> PracticeDoneScreen(screen, model::openPractice, model::home)
                Screen.PracticeSetup -> {
                    TopBar("자유 연습", model)
                    val topics by model.topics.collectAsState()
                    topics?.let { PracticeSetupScreen(it, model::startPractice) }
                }
                Screen.RecordBook -> {
                    TopBar("기록", model)
                    val records by model.records.collectAsState()
                    records?.let { RecordScreen(it) }
                }
                is Screen.Detail -> {
                    TopBar("단어", model)
                    val detail by model.detail.collectAsState()
                    detail?.takeIf { it.word.id == screen.wordId }?.let { WordDetailScreen(it, { w -> model.graph.speaker.speak(w.kana) }) { text -> model.saveMemo(it.word.id, text) } }
                }
                Screen.Credits -> {
                    TopBar("단어와 예문 출처", model)
                    val notices = remember { context.assets.open("notices.md").bufferedReader().use { it.readText() }.replace("(?m)^#+ |```\n?|`".toRegex(), "").trim() }
                    CreditsScreen(model.graph.book.pack, notices, context::openPage)
                }
                is Screen.Main, Screen.Study -> Unit
            }
        }
    }
}

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) = NavigationBar(containerColor = colors.panel) {
    for (tab in Tab.entries) NavigationBarItem(
        selected == tab, { onSelect(tab) }, { Icon(painterResource(tab.icon()), null) }, label = { Text(tab.title, fontSize = 13.sp) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = colors.onMain, indicatorColor = colors.main, selectedTextColor = colors.text,
            unselectedIconColor = colors.subText, unselectedTextColor = colors.subText,
        ),
    )
}

@Composable
private fun TopBar(title: String, model: AppModel) = Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
    ActionIcon(R.drawable.ic_back, "뒤로", { model.back() }, tint = colors.text)
    Text(title, Modifier.padding(start = 4.dp), color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Settings(model: AppModel, context: Context) {
    val graph = model.graph
    val voice by graph.speaker.status.collectAsState()
    val theme by graph.settings.theme.collectAsState()
    val update by graph.update.state.collectAsState()
    val ink by graph.recognizer.data.collectAsState()
    val backup by graph.backup.state.collectAsState()
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result -> model.backup { consented(result.data) } }
    LaunchedEffect(backup.consent) {
        backup.consent?.let {
            graph.backup.consentShown()
            runCatching { consent.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
        }
    }
    // 설정을 바꾸면 다시 읽는다.
    var changes by remember { mutableIntStateOf(0) }
    val state = remember(changes, theme, voice, ink, backup, update) {
        val settings = graph.settings
        SettingsState(settings.goalOptions, settings.chosenGoal, settings.chosenGoal != settings.goalMinutes(graph.today()), theme, settings.slowVoice, voice, ink, backup, graph.zoneNow(), graph.update.installed, update)
    }
    SettingsScreen(state, object : SettingsActions {
        override fun chooseGoal(minutes: Int) { graph.settings.chooseGoal(minutes, graph.today()); changes++ }
        override fun chooseVoice(slow: Boolean) { graph.settings.slowVoice = slow; graph.speaker.setSlow(slow); changes++ }
        override fun chooseTheme(mode: ThemeMode) = graph.settings.chooseTheme(mode)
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
        override fun openCredits() = model.openCredits()
        override fun checkUpdate() = model.checkUpdate()
        override fun download(release: Release) = model.download(release)
        override fun install(apk: File) = context.open(graph.update.installIntent(apk))
    })
}
