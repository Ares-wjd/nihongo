package io.github.ares_wjd.nihongo.sound

import androidx.annotation.RawRes
import io.github.ares_wjd.nihongo.R

/** 효과음. 소리 파일은 tools/build-sounds.py가 만든다. [millis]는 파일의 길이. */
enum class Effect(@RawRes val file: Int, val millis: Long) {
    RIGHT(R.raw.right, 310),
    WRONG(R.raw.wrong, 360),

    /** 오늘 완료 */
    DONE(R.raw.done, 1_100),
}

/** 효과음을 내는 것. */
interface EffectPlayer {
    /** 끝나면 [onEnd]를 한 번 부른다. 소리를 낼 수 없으면 바로 부른다. [stop]으로 멈췄으면 부르지 않는다. */
    fun play(effect: Effect, onEnd: () -> Unit)
    fun stop()
}

/**
 * 단어 소리([voice])와 효과음이 겹치지 않게 차례로 낸다.
 * 다른 말을 읽거나 멈추면 울리던 효과음과 그 뒤에 읽으려던 단어도 없던 것이 된다.
 */
class EffectSpeaker(private val voice: Speaker, private val effects: EffectPlayer, /** 설정에서 켜 두었는지 */ private val on: () -> Boolean) : Speaker by voice {
    /** 지금 소리의 번호. 끝났다는 알림이 늦게 와도 지난 단어를 읽지 않게 한다. */
    private var turn = 0

    /** 읽던 소리를 멈추고 [effect]를 낸 뒤 [then]을 읽는다. 효과음을 껐거나 낼 수 없으면 바로 읽는다. */
    @Synchronized
    fun play(effect: Effect, then: String? = null) {
        stop()
        val mine = turn
        if (on()) effects.play(effect) { readAfter(mine, then) } else readAfter(mine, then)
    }

    @Synchronized
    private fun readAfter(mine: Int, then: String?) {
        if (mine == turn && then != null) voice.speak(then)
    }

    /** 효과음 뒤에 읽으려던 단어를 읽지 않는다. 이미 나는 소리는 그대로 둔다. */
    @Synchronized
    fun forgetNext() {
        turn++
    }

    @Synchronized
    override fun speak(text: String) {
        turn++
        effects.stop()
        voice.speak(text)
    }

    @Synchronized
    override fun stop() {
        turn++
        effects.stop()
        voice.stop()
    }
}
