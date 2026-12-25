package io.github.ares_wjd.nihongo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import io.github.ares_wjd.nihongo.data.AppTheme

private val LocalLook = staticCompositionLocalOf { AppTheme.SKY.look }
private val LocalColors = staticCompositionLocalOf { AppTheme.SKY.look.light }

/** 판 위에서 쓰는 색. 색 면 위에 놓인 판 안에서도 본래 색을 쓴다. */
private val LocalPanelColors = staticCompositionLocalOf { AppTheme.SKY.look.light }

/** 지금 테마의 모양 값. */
val look: Look
    @Composable @ReadOnlyComposable get() = LocalLook.current

val colors: AppColors
    @Composable @ReadOnlyComposable get() = LocalColors.current

/** 위쪽 색 면에 놓이는 것. */
@Composable
fun OnHero(content: @Composable () -> Unit) = CompositionLocalProvider(LocalColors provides LocalPanelColors.current.onHero(), content = content)

/** 판에 놓이는 것. */
@Composable
fun OnPanel(content: @Composable () -> Unit) = CompositionLocalProvider(LocalColors provides LocalPanelColors.current, content = content)

/** 모든 글의 기본 모양. 줄 간격은 글자 크기에 맞춰 늘고, 되는 기기에서는 낱말 가운데에서 줄을 바꾸지 않는다. */
val BaseText: TextStyle
    @Composable @ReadOnlyComposable get() = LocalTextStyle.current

private fun baseText(fonts: AppFonts) = TextStyle(
    fontFamily = fonts.base, fontWeight = Regular, fontSynthesis = FontSynthesis.None, localeList = LocaleList("ko-KR"), lineHeight = 1.4.em,
    platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase),
)

@Composable
fun NihongoTheme(theme: AppTheme, darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val look = theme.look
    val c = look.colors(darkTheme)
    // 화면은 직접 그리고, 누를 때의 물결과 글자 고르기 표시만 이 색을 쓴다.
    val scheme = (if (darkTheme) darkColorScheme() else lightColorScheme()).copy(
        primary = c.accent, onPrimary = c.onAccent, background = c.background, onBackground = c.text, surface = c.background, onSurface = c.text,
    )
    val text = remember(look) { baseText(look.fonts) }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalLook provides look, LocalColors provides c, LocalPanelColors provides c, LocalTextStyle provides text, content = content)
    }
}
