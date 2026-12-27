package io.github.ares_wjd.nihongo.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper

/** 미리 읽어 둔 효과음을 단어 소리와 같은 미디어 음량으로 낸다. 앱과 수명을 같이한다. */
class AndroidEffects(context: Context) : EffectPlayer {
    private val main = Handler(Looper.getMainLooper())
    private var playing = 0
    private var pool: SoundPool? = null
    private val sounds = mutableMapOf<Effect, Int>()

    init {
        runCatching {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val opened = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attributes).build().also { pool = it }
            Effect.entries.forEach { sounds[it] = opened.load(context.applicationContext, it.file, 1) }
        }
    }

    override fun play(effect: Effect, onEnd: () -> Unit) {
        stop()
        // 아직 읽지 못했거나 낼 수 없으면 0이다.
        playing = runCatching { pool?.play(sounds.getValue(effect), 1f, 1f, 1, 0, 1f) }.getOrNull() ?: 0
        if (playing == 0) onEnd() else main.postDelayed(onEnd, effect.millis + GAP_MILLIS)
    }

    override fun stop() {
        main.removeCallbacksAndMessages(null)
        if (playing != 0) runCatching { pool?.stop(playing) }
        playing = 0
    }

    private companion object {
        /** SoundPool은 끝난 것을 알려 주지 않으므로 길이에 조금 더해 기다린다. */
        const val GAP_MILLIS = 30L
    }
}
