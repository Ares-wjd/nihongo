package io.github.ares_wjd.nihongo

import android.app.UiModeManager
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.data.ThemeMode
import io.github.ares_wjd.nihongo.data.UpdateState
import io.github.ares_wjd.nihongo.remind.Reminder
import io.github.ares_wjd.nihongo.ui.app.AppModel
import io.github.ares_wjd.nihongo.ui.app.AppScreen
import io.github.ares_wjd.nihongo.ui.theme.NihongoTheme
import io.github.ares_wjd.nihongo.ui.theme.look
import kotlinx.coroutines.launch

class AppActivity : ComponentActivity() {
    private val model: AppModel by viewModels {
        viewModelFactory { initializer { AppModel((application as NihongoApp).graph) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model.graph.icons.settle()
        val theme = model.graph.settings.theme
        useSystemTheme(theme.value)
        setContent {
            val mode by theme.collectAsState()
            val look by model.graph.settings.look.collectAsState()
            val dark = when (mode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(mode) { useSystemTheme(mode) }
            LaunchedEffect(look) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) splashScreen.setSplashScreenTheme(look.splash) }
            DisposableEffect(dark, look) {
                matchBars(dark, look)
                onDispose { }
            }
            NihongoTheme(look, dark) { AppScreen(model) }
        }
        openInstallerWhenDownloaded()
        // 화면을 돌려 다시 만들 때는 처음 들어온 까닭을 또 따르지 않는다.
        if (savedInstanceState == null) follow(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    private fun follow(intent: Intent) {
        if (intent.getBooleanExtra(Reminder.OPEN_TODAY, false)) model.openFromReminder()
    }

    /**
     * 앱을 여는 순간의 배경은 앱이 켜지기 전에 휴대폰이 그리므로 고른 모드를 휴대폰에 알려 둔다.
     * 안드로이드 12부터 되고, 그 전에는 여는 순간만 휴대폰 설정을 따른다.
     */
    private fun useSystemTheme(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (mode) {
                ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
                ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            },
        )
    }

    /** 내비게이션 바의 글자 색과 화면 뒤의 배경. 상태 표시줄의 글자 색은 그 아래에 무엇이 그려지는지에 따라 Backdrop이 다시 맞춘다. */
    private fun matchBars(dark: Boolean, theme: AppTheme) {
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(clear, clear) { dark },
            navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
        )
        window.setBackgroundDrawable(ColorDrawable(theme.look.colors(dark).background.toArgb()))
    }

    /** 다 받으면 설치 화면을 연다. 화면을 돌리거나 다시 열었을 때 또 열지 않도록 내려받던 것이 끝났을 때만. */
    private fun openInstallerWhenDownloaded() = lifecycleScope.launch {
        val update = model.graph.update
        var downloading = false
        update.state.collect { state ->
            if (downloading && state is UpdateState.Ready) runCatching { startActivity(update.installIntent(state.apk)) }
            downloading = state is UpdateState.Downloading
        }
    }

    override fun onStart() {
        super.onStart()
        model.onForeground()
    }

    override fun onStop() {
        super.onStop()
        model.onBackground()
    }

    private val AppTheme.splash: Int
        get() = when (this) {
            AppTheme.PLAIN -> R.style.Theme_Nihongo_Plain
            AppTheme.SKY -> R.style.Theme_Nihongo_Sky
            AppTheme.PAPER -> R.style.Theme_Nihongo_Paper
            AppTheme.JELLY -> R.style.Theme_Nihongo_Jelly
        }

    private companion object {
        // 버튼 세 개짜리 내비게이션 바 뒤에 까는 옅은 막. androidx.activity의 기본값과 같다.
        const val LIGHT_SCRIM = 0xE6FFFFFF.toInt()
        const val DARK_SCRIM = 0x801B1B1B.toInt()
    }
}
