package io.github.ares_wjd.nihongo

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.WindowCompat
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.data.Settings
import io.github.ares_wjd.nihongo.data.ThemeMode
import io.github.ares_wjd.nihongo.ui.theme.look
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 화면 모드. 실제 앱 화면(AppActivity)을 연다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeModeTest {
    @get:Rule
    val rule = createAndroidComposeRule<AppActivity>()

    /** 지금 테마의 색 면(하늘의 오늘 화면)이 상태 표시줄 아래에 있으면 밝을 때도 흰 글자다. */
    private fun check(dark: Boolean, theme: AppTheme = AppTheme.SKY, hero: Boolean = false) {
        rule.waitForIdle()
        val window = rule.activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        assertEquals("상태 표시줄", !dark && !hero, bars.isAppearanceLightStatusBars)
        assertEquals("내비게이션 바", !dark, bars.isAppearanceLightNavigationBars)
        assertEquals("배경", theme.look.colors(dark).background.toArgb(), (window.decorView.background as ColorDrawable).color)
    }

    private fun choose(name: String) = rule.onNodeWithText(name).performScrollTo().performClick()

    private fun `고르면 바로 바뀐다`(phoneIsDark: Boolean) {
        rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.hasText("시작")).fetchSemanticsNodes().isNotEmpty() }
        check(phoneIsDark, hero = true) // 처음에는 휴대폰 설정, 테마는 하늘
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
        // 테마는 화면 모드와 따로 고르고, 다시 열어도 남는다.
        for (theme in AppTheme.entries.reversed()) {
            rule.onNodeWithContentDescription("${theme.title} 테마").performScrollTo().performClick()
            check(phoneIsDark, theme)
            assertEquals(theme, Settings(rule.activity).look.value)
            // 앱을 여는 순간의 배경도 같은 색
            val name = "background_${theme.name.lowercase()}"
            assertEquals(name, theme.look.colors(phoneIsDark).background.toArgb(), rule.activity.getColor(rule.activity.resources.getIdentifier(name, "color", rule.activity.packageName)))
            assertEquals(ThemeMode.SYSTEM, Settings(rule.activity).theme.value)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-notnight")
    fun `밝은 휴대폰`() = `고르면 바로 바뀐다`(phoneIsDark = false)

    @Test
    @Config(qualifiers = "w360dp-h740dp-night")
    fun `어두운 휴대폰`() = `고르면 바로 바뀐다`(phoneIsDark = true)
}
