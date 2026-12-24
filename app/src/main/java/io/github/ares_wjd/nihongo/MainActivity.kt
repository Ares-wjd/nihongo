package io.github.ares_wjd.nihongo

import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.ares_wjd.nihongo.ui.study.StudyScreen
import io.github.ares_wjd.nihongo.ui.study.StudyState
import io.github.ares_wjd.nihongo.ui.study.StudyViewModel
import io.github.ares_wjd.nihongo.ui.study.VoiceNotice
import io.github.ares_wjd.nihongo.ui.theme.NihongoTheme

class MainActivity : ComponentActivity() {
    private val graph get() = (application as NihongoApp).graph
    private val study: StudyViewModel by viewModels {
        viewModelFactory { initializer { StudyViewModel(graph) { day, capabilities -> engine().startSession(day, random, capabilities) } } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NihongoTheme {
                val state by study.state.collectAsState()
                val notice by study.voiceNotice.collectAsState()
                LaunchedEffect(state) { if (state == StudyState.Finished) finish() }
                StudyScreen(state, study, onClose = ::finish)
                if (notice) VoiceNotice(onInstall = { study.closeVoiceNotice(); installVoice() }, onClose = study::closeVoiceNotice)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        study.onForeground()
    }

    override fun onStop() {
        super.onStop()
        study.onBackground()
    }

    /** 음성 설치 화면이 없는 기기도 있다. */
    private fun installVoice() {
        runCatching { startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
    }
}
