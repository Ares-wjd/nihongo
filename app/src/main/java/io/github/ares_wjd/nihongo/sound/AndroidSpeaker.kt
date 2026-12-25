package io.github.ares_wjd.nihongo.sound

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** 기기의 TextToSpeech로 읽는다. 앱과 수명을 같이한다. */
class AndroidSpeaker(context: Context) : Speaker {
    private val context = context.applicationContext
    private val mutableStatus = MutableStateFlow(VoiceStatus.LOADING)
    override val status = mutableStatus.asStateFlow()
    private var tts: TextToSpeech = connect()
    private var slow = false

    private fun connect(): TextToSpeech = TextToSpeech(context) { result ->
        mutableStatus.value = if (result == TextToSpeech.SUCCESS && useJapanese()) VoiceStatus.READY else VoiceStatus.MISSING
    }

    /** 인터넷 없이 되는 음성이 있으면 그것을 고른다. */
    private fun useJapanese(): Boolean = runCatching {
        if (tts.setLanguage(Locale.JAPAN) < TextToSpeech.LANG_AVAILABLE) return false
        val installed = tts.voices.orEmpty().filter {
            it.locale.language == Locale.JAPANESE.language && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
        }
        if (tts.voice?.isNetworkConnectionRequired != false) {
            installed.filter { !it.isNetworkConnectionRequired }.maxByOrNull { it.quality }?.let { tts.voice = it }
        }
        true
    }.getOrDefault(false)

    override fun speak(text: String) {
        if (status.value != VoiceStatus.READY) return
        runCatching {
            tts.setSpeechRate(if (slow) SLOW_RATE else 1f)
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "word")
        }
    }

    override fun setSlow(slow: Boolean) {
        this.slow = slow
    }

    override fun stop() {
        runCatching { tts.stop() }
    }

    override fun recheck() {
        if (status.value != VoiceStatus.MISSING) return
        mutableStatus.value = VoiceStatus.LOADING
        runCatching { tts.shutdown() }
        tts = connect()
    }

    private companion object {
        const val SLOW_RATE = 0.7f
    }
}
