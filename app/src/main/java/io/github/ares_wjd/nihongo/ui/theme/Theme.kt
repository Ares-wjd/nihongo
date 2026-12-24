package io.github.ares_wjd.nihongo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 앱의 색. 기기 배경색을 따르지 않고 고정한다. 밝음과 어두움은 설정의 화면 모드를 따른다. */
@Immutable
data class AppColors(
    val background: Color,
    val panel: Color,
    val text: Color,
    val subText: Color,
    val line: Color,
    val main: Color,
    val onMain: Color,
    val right: Color,
    val rightPanel: Color,
    val wrong: Color,
    val wrongPanel: Color,
    /** 단어 그림의 판 */
    val picture: Color,
)

internal val LightColors = AppColors(
    background = Color(0xFFF7F9FA), panel = Color(0xFFFFFFFF), text = Color(0xFF1E262B), subText = Color(0xFF5C6A73), line = Color(0xFFDCE2E6),
    main = Color(0xFF2F6DB0), onMain = Color(0xFFFFFFFF),
    right = Color(0xFF24704F), rightPanel = Color(0xFFE2F2EA), wrong = Color(0xFFB0341F), wrongPanel = Color(0xFFFBE9E5),
    picture = Color(0xFFF1F4F6),
)

internal val DarkColors = AppColors(
    background = Color(0xFF14181B), panel = Color(0xFF1D2226), text = Color(0xFFECEFF1), subText = Color(0xFFA3B0B8), line = Color(0xFF333B41),
    main = Color(0xFF8FC1F2), onMain = Color(0xFF0F2438),
    right = Color(0xFF8AD9B2), rightPanel = Color(0xFF1C3A2D), wrong = Color(0xFFFFAE9C), wrongPanel = Color(0xFF43241E),
    picture = Color(0xFF262C31),
)

private val LocalColors = staticCompositionLocalOf { LightColors }

val colors: AppColors
    @Composable @ReadOnlyComposable get() = LocalColors.current

@Composable
fun NihongoTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkColors else LightColors
    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    // 기본 부품(입력칸, 대화 상자 등)도 같은 색을 쓰게 한다.
    val scheme = base.copy(
        primary = c.main, onPrimary = c.onMain, secondary = c.main, onSecondary = c.onMain,
        primaryContainer = c.main, onPrimaryContainer = c.onMain, secondaryContainer = c.line, onSecondaryContainer = c.text,
        background = c.background, onBackground = c.text, surface = c.background, onSurface = c.text,
        surfaceVariant = c.panel, onSurfaceVariant = c.subText, outline = c.subText, outlineVariant = c.line,
        error = c.wrong, errorContainer = c.wrongPanel, onErrorContainer = c.wrong,
        surfaceContainerLowest = c.panel, surfaceContainerLow = c.panel, surfaceContainer = c.panel,
        surfaceContainerHigh = c.panel, surfaceContainerHighest = c.line, surfaceTint = c.main,
    )
    CompositionLocalProvider(LocalColors provides c) { MaterialTheme(colorScheme = scheme, content = content) }
}
