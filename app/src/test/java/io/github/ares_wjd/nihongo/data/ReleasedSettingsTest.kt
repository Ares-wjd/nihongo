package io.github.ares_wjd.nihongo.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 배포한 0.3.1에서 고른 설정이 그대로 남는지. 여기 적은 이름과 값은 0.3.1이 저장하던 것이라 고치지 않는다. */
@RunWith(RobolectricTestRunner::class)
class ReleasedSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `0_3_1의 설정을 그대로 읽고 새 설정은 처음 값이다`() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putInt("goal", 10).putInt("goalNext", 20).putLong("goalNextFrom", 101).putString("theme", "DARK").putBoolean("slowVoice", true).putBoolean("voiceNoticeShown", true).commit()
        val settings = Settings(context)
        assertEquals(20, settings.chosenGoal)
        assertEquals(10, settings.goalMinutes(100))
        assertEquals(20, settings.goalMinutes(101))
        assertEquals(ThemeMode.DARK, settings.theme.value)
        assertTrue(settings.slowVoice)
        assertTrue(settings.voiceNoticeShown)

        assertEquals(AppTheme.SKY, settings.look.value) // 이미 쓰던 사람도 하늘로 시작
        assertFalse(settings.reminderOn)
        assertTrue(settings.effects)
        assertEquals(null, settings.ratios.load())
    }
}
