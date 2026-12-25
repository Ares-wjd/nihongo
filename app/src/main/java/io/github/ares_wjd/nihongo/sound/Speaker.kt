package io.github.ares_wjd.nihongo.sound

import kotlinx.coroutines.flow.StateFlow

enum class VoiceStatus {
    LOADING, READY,

    /** 일본어 음성이 설치돼 있지 않음 */
    MISSING,
}

/** 일본어 소리. 소리가 안 나와도 학습은 계속되어야 하므로 실패를 알리지 않는다. */
interface Speaker {
    val status: StateFlow<VoiceStatus>

    /** 읽던 것을 멈추고 [text]를 읽는다. 단어는 가나, 예문은 표기 그대로 넘긴다. */
    fun speak(text: String)
    fun stop()
    fun setSlow(slow: Boolean)

    /** 음성을 설치하고 돌아왔을 때 다시 확인한다. */
    fun recheck()
}
