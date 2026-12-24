package io.github.ares_wjd.nihongo.ink

import kotlinx.coroutines.flow.StateFlow

/** 손끝이 지나간 점. 단위는 화면 픽셀과 밀리초 */
data class InkPoint(val x: Float, val y: Float, val time: Long)

/** 한 글자를 쓴 획들과 쓰는 칸의 크기. 메모리에만 있고 저장하거나 보내지 않는다. */
data class Ink(val strokes: List<List<InkPoint>>, val width: Float, val height: Float)

/** 손글씨 인식 자료의 상태. */
sealed interface InkData {
    data object Checking : InkData
    data object Missing : InkData
    data object Downloading : InkData
    data object Ready : InkData

    /** 받지 못했다. [offline]은 인터넷에 연결되지 않은 때 */
    data class Failed(val offline: Boolean) : InkData
}

/** 가나 손글씨 인식. 자료가 없거나 실패해도 학습은 계속되어야 하므로 예외를 던지지 않는다. */
interface KanaRecognizer {
    val data: StateFlow<InkData>

    /** 설정에서 누를 때만 부른다. */
    fun download()
    fun delete()

    /** 비슷한 순서대로의 글자. [before]는 앞에 이미 쓴 글자. 알아보지 못하면 빈 목록. */
    suspend fun recognize(ink: Ink, before: String): List<String>
}
