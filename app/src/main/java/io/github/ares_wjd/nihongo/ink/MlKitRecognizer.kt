package io.github.ares_wjd.nihongo.ink

import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKit
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import com.google.mlkit.vision.digitalink.recognition.Ink as MlKitInk

/**
 * 구글 ML Kit의 일본어 손글씨 인식. 자료를 받은 뒤에는 기기 안에서만 인식한다.
 *
 * ML Kit는 사용 통계를 구글에 보내고 이를 끄는 공식 방법이 없다. 그래서 앱을 열 때 저절로 켜지는 부분을 매니페스트에서 빼고,
 * 자료 받기를 누른 적이 있을 때만 켠다.
 */
class MlKitRecognizer(private val context: Context) : KanaRecognizer {
    private val prefs = context.getSharedPreferences("ink", Context.MODE_PRIVATE)
    private var wanted: Boolean
        get() = prefs.getBoolean("wanted", false)
        set(value) = prefs.edit().putBoolean("wanted", value).apply()

    private val mutableData = MutableStateFlow(if (wanted) InkData.Checking else InkData.Missing)
    override val data = mutableData.asStateFlow()

    private val main = Handler(Looper.getMainLooper())
    private val giveUp = Runnable { if (data.value == InkData.Downloading) mutableData.value = InkData.Failed(offline = false) }

    private val model: DigitalInkRecognitionModel by lazy {
        MlKit.initialize(context)
        DigitalInkRecognitionModel.builder(DigitalInkRecognitionModelIdentifier.JA).build()
    }
    private val manager get() = RemoteModelManager.getInstance()
    private var client: DigitalInkRecognizer? = null

    init {
        // 받다가 앱이 꺼졌으면 없는 것으로 보고 다시 받게 한다.
        if (wanted) attempt(InkData.Missing) {
            val target = model
            manager.isModelDownloaded(target)
                .addOnSuccessListener { mutableData.value = if (it) InkData.Ready else InkData.Missing }
                .addOnFailureListener { mutableData.value = InkData.Missing }
        }
    }

    override fun download() {
        if (data.value == InkData.Downloading || data.value == InkData.Ready) return
        if (context.getSystemService(ConnectivityManager::class.java).activeNetwork == null) {
            mutableData.value = InkData.Failed(offline = true)
            return
        }
        mutableData.value = InkData.Downloading
        attempt(InkData.Failed(offline = false)) {
            val target = model
            wanted = true
            // 연결이 끊기면 끝나지 않고 기다리기만 하므로 시간을 정해 실패로 알린다. 뒤늦게 끝나면 받은 것으로 바뀐다.
            main.postDelayed(giveUp, GIVE_UP_MILLIS)
            manager.download(target, DownloadConditions.Builder().build())
                .addOnSuccessListener { finish(InkData.Ready) }
                .addOnFailureListener { finish(InkData.Failed(offline = false)) }
        }
    }

    private fun finish(result: InkData) {
        main.removeCallbacks(giveUp)
        mutableData.value = result
    }

    override fun delete() = attempt(InkData.Missing) {
        client?.close()
        client = null
        manager.deleteDownloadedModel(model).addOnCompleteListener {
            wanted = false
            mutableData.value = InkData.Missing
        }
    }

    override suspend fun recognize(ink: Ink, before: String): List<String> {
        if (data.value != InkData.Ready || ink.strokes.isEmpty()) return emptyList()
        return runCatching {
            val recognizer = client ?: DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).setMaxResultCount(RESULTS).build()).also { client = it }
            val area = RecognitionContext.builder().setPreContext(before).setWritingArea(WritingArea(ink.width, ink.height)).build()
            recognizer.recognize(convert(ink), area).await()?.candidates.orEmpty().map { it.text }
        }.getOrDefault(emptyList())
    }

    private fun convert(ink: Ink) = MlKitInk.builder().apply {
        for (stroke in ink.strokes) {
            val builder = MlKitInk.Stroke.builder()
            stroke.forEach { builder.addPoint(MlKitInk.Point.create(it.x, it.y, it.time)) }
            addStroke(builder.build())
        }
    }.build()

    /** 구글 서비스가 없는 기기처럼 켜지지 않아도 앱은 그대로 쓴다. */
    private fun attempt(failed: InkData, block: () -> Unit) {
        runCatching(block).onFailure { finish(failed) }
    }

    private suspend fun <T> Task<T>.await(): T? = suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { continuation.resume(if (it.isSuccessful) it.result else null) }
    }

    private companion object {
        const val GIVE_UP_MILLIS = 5 * 60_000L

        /** 한자와 기호를 뺀 뒤에도 가나가 남도록 넉넉히 받는다. */
        const val RESULTS = 20
    }
}
