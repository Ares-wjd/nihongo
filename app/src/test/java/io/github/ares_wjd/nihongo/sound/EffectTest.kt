package io.github.ares_wjd.nihongo.sound

import android.content.Context
import android.content.ContextWrapper
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.ui.FakeEffects
import io.github.ares_wjd.nihongo.ui.FakeSpeaker
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** 효과음 파일과, 효과음과 단어 소리의 차례. */
@RunWith(RobolectricTestRunner::class)
class EffectTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val heard = mutableListOf<String>()
    private val voice = FakeSpeaker(heard = heard)
    private val effects = FakeEffects(heard).apply { endsAtOnce = false }
    private var on = true
    private val speaker = EffectSpeaker(voice, effects) { on }

    @Test
    fun `파일의 길이와 크기가 맞고 끝이 조용하다`() {
        for (effect in Effect.entries) {
            val bytes = context.resources.openRawResource(effect.file).use { it.readBytes() }
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals("$effect 모노", 1, data.getShort(22).toInt())
            assertEquals("$effect 16비트", 16, data.getShort(34).toInt())
            val rate = data.getInt(24)
            val samples = (44 until bytes.size step 2).map { data.getShort(it) / 32_768f }
            assertEquals("$effect 길이", effect.millis, Math.round(samples.size * 1000.0 / rate))
            assertEquals("$effect 가장 큰 값", 0.4f, samples.maxOf(::abs), 0.001f)
            assertTrue("$effect 시작", abs(samples.first()) < 0.01f)
            assertTrue("$effect 끝", samples.takeLast(rate / 200).all { abs(it) < 0.01f })
        }
    }

    @Test
    fun `읽던 소리를 멈추고 효과음이 끝난 뒤에 단어를 읽는다`() {
        speaker.play(Effect.RIGHT, "ねこ")
        assertEquals(1, voice.stops)
        assertEquals(listOf("RIGHT"), heard)
        effects.end()
        assertEquals(listOf("RIGHT", "ねこ"), heard)
        speaker.play(Effect.DONE)
        effects.end()
        assertEquals(listOf("RIGHT", "ねこ", "DONE"), heard)
    }

    @Test
    fun `껐으면 효과음 없이 바로 읽는다`() {
        on = false
        speaker.play(Effect.WRONG, "ねこ")
        speaker.play(Effect.DONE)
        assertEquals(listOf("ねこ"), heard)
    }

    @Test
    fun `효과음 사이에 다른 것을 읽거나 멈추거나 넘기면 앞의 단어는 읽지 않는다`() {
        speaker.play(Effect.RIGHT, "ねこ")
        speaker.speak("いぬ")
        assertFalse(effects.sounding)
        speaker.play(Effect.RIGHT, "ねこ")
        speaker.stop()
        assertFalse(effects.sounding)
        speaker.play(Effect.RIGHT, "ねこ")
        speaker.forgetNext()
        effects.end() // 나던 효과음은 끝까지 난다.
        assertEquals(listOf("RIGHT", "いぬ", "RIGHT", "RIGHT"), heard)
    }

    @Test
    fun `일본어 음성이 없어도 효과음은 난다`() {
        voice.status.value = VoiceStatus.MISSING
        speaker.play(Effect.WRONG, "ねこ")
        effects.end()
        assertEquals(listOf("WRONG"), heard)
    }

    private fun pass(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    @Test
    fun `효과음의 길이만큼 지난 뒤에 끝났다고 알리고, 멈추면 알리지 않는다`() {
        val real = AndroidEffects(context)
        var ended = 0
        for (effect in Effect.entries) {
            ended = 0
            real.play(effect) { ended++ }
            pass(effect.millis)
            assertEquals("$effect", 0, ended)
            pass(100)
            assertEquals("$effect", 1, ended)
        }
        real.play(Effect.DONE) { ended++ }
        real.stop()
        pass(2_000)
        assertEquals(1, ended)
    }

    @Test
    fun `기기에서 효과음을 낼 수 없으면 바로 끝난 것으로 알린다`() {
        val broken = AndroidEffects(object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = error("소리를 읽을 수 없음")
        })
        var ended = 0
        broken.play(Effect.RIGHT) { ended++ }
        assertEquals(1, ended)
        broken.stop()
        pass(2_000)
        assertEquals(1, ended)
    }
}
