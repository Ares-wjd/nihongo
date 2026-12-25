package io.github.ares_wjd.nihongo.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import io.github.ares_wjd.nihongo.R

/** 앱의 색. 기기 배경색을 따르지 않고 고정한다. 밝음과 어두움은 설정의 화면 모드를 따른다. */
@Immutable
data class AppColors(
    val background: Color,
    val text: Color,
    val subText: Color,
    /** 나누는 가는 줄 */
    val line: Color,
    /** 보조 버튼, 보기, 입력칸, 안 고른 칸 */
    val gray: Color,
    /** 주 버튼 */
    val button: Color,
    val onButton: Color,
    /** 고른 칸, 진행 막대, 소리, 예문 속 단어, 오늘 요일 */
    val accent: Color,
    val onAccent: Color,
    /** 단어 그림의 판 */
    val picture: Color,
    val wrong: Color,
    val wrongPanel: Color,
    val right: Color,
    val rightPanel: Color,
)

internal val LightColors = AppColors(
    background = Color(0xFFFFFFFF), text = Color(0xFF121518), subText = Color(0xFF5E666D), line = Color(0xFFE4E7E9), gray = Color(0xFFECEFF2),
    button = Color(0xFF121518), onButton = Color(0xFFFFFFFF), accent = Color(0xFF1F5FBF), onAccent = Color(0xFFFFFFFF), picture = Color(0xFFF1F4F6),
    wrong = Color(0xFFB0341F), wrongPanel = Color(0xFFFCEBE7), right = Color(0xFF1B6B49), rightPanel = Color(0xFFE3F3EB),
)

internal val DarkColors = AppColors(
    background = Color(0xFF0F1113), text = Color(0xFFF3F5F6), subText = Color(0xFFA2ABB2), line = Color(0xFF2A2F33), gray = Color(0xFF23282C),
    button = Color(0xFFF3F5F6), onButton = Color(0xFF121518), accent = Color(0xFF8FC1F2), onAccent = Color(0xFF10253A), picture = Color(0xFF262C31),
    wrong = Color(0xFFFFAE9C), wrongPanel = Color(0xFF3A211C), right = Color(0xFF8AD9B2), rightPanel = Color(0xFF183126),
)

private val LocalColors = staticCompositionLocalOf { LightColors }

val colors: AppColors
    @Composable @ReadOnlyComposable get() = LocalColors.current

/** 굵기는 세 가지만 쓴다. */
val Regular = FontWeight.W400
val Semi = FontWeight.W600
val Heavy = FontWeight.W800

/** Pretendard JP를 줄인 글꼴(tools/build-font.py). 없는 글자는 휴대폰 글꼴로 나온다. */
val NihongoSans = FontFamily(
    Font(R.font.nihongo_sans_regular, Regular), Font(R.font.nihongo_sans_semibold, Semi), Font(R.font.nihongo_sans_extrabold, Heavy),
)

/** 모든 글의 기본 모양. 줄 간격은 글자 크기에 맞춰 늘고, 되는 기기에서는 낱말 가운데에서 줄을 바꾸지 않는다. */
val BaseText = TextStyle(
    fontFamily = NihongoSans, fontWeight = Regular, localeList = LocaleList("ko-KR"), lineHeight = 1.4.em, platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase),
)

@Composable
fun NihongoTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkColors else LightColors
    // 화면은 직접 그리고, 누를 때의 물결과 글자 고르기 표시만 이 색을 쓴다.
    val scheme = (if (darkTheme) darkColorScheme() else lightColorScheme()).copy(
        primary = c.accent, onPrimary = c.onAccent, background = c.background, onBackground = c.text, surface = c.background, onSurface = c.text,
    )
    MaterialTheme(colorScheme = scheme) { CompositionLocalProvider(LocalColors provides c, LocalTextStyle provides BaseText, content = content) }
}
