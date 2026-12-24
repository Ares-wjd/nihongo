package io.github.ares_wjd.nihongo

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.WindowCompat
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.data.Settings
import io.github.ares_wjd.nihongo.data.ThemeMode
import io.github.ares_wjd.nihongo.ui.theme.DarkColors
import io.github.ares_wjd.nihongo.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 화면 모드. 실제 앱 화면(MainActivity)을 연다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeModeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun check(dark: Boolean) {
        rule.waitForIdle()
        val window = rule.activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        assertEquals("상태 표시줄", !dark, bars.isAppearanceLightStatusBars)
        assertEquals("내비게이션 바", !dark, bars.isAppearanceLightNavigationBars)
        assertEquals("배경", (if (dark) DarkColors else LightColors).background.toArgb(), (window.decorView.background as ColorDrawable).color)
    }

    private fun choose(name: String) = rule.onNodeWithText(name).performScrollTo().performClick()

    private fun `고르면 바로 바뀐다`(phoneIsDark: Boolean) {
        check(phoneIsDark) // 처음에는 휴대폰 설정
        rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.hasText("설정")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("설정").performClick()
        rule.waitForIdle()
        choose("다크")
        check(dark = true)
        assertEquals(ThemeMode.DARK, Settings(rule.activity).theme.value) // 다시 열어도 남는다.
        choose("라이트")
        check(dark = false)
        choose("휴대폰 설정")
        check(phoneIsDark)
        assertEquals(ThemeMode.SYSTEM, Settings(rule.activity).theme.value)
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-notnight")
    fun `밝은 휴대폰`() = `고르면 바로 바뀐다`(phoneIsDark = false)

    @Test
    @Config(qualifiers = "w360dp-h740dp-night")
    fun `어두운 휴대폰`() = `고르면 바로 바뀐다`(phoneIsDark = true)
}
