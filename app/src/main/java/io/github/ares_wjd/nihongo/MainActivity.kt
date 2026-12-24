package io.github.ares_wjd.nihongo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.ares_wjd.nihongo.data.UpdateState
import io.github.ares_wjd.nihongo.ui.app.AppModel
import io.github.ares_wjd.nihongo.ui.app.AppScreen
import io.github.ares_wjd.nihongo.ui.theme.NihongoTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels {
        viewModelFactory { initializer { AppModel((application as NihongoApp).graph) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { NihongoTheme { AppScreen(model) } }
        openInstallerWhenDownloaded()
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
}
