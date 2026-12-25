package io.github.ares_wjd.nihongo.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import io.github.ares_wjd.nihongo.ui.theme.BaseText
import io.github.ares_wjd.nihongo.ui.theme.dress
import io.github.ares_wjd.nihongo.ui.theme.look

/** 앱의 모든 글. 테마에 일본어 글꼴이 따로 있으면 일본어 글자에만 붙인다. material3의 Text를 바로 쓰지 않는다. */
@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null, textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified,
    softWrap: Boolean = true, maxLines: Int = Int.MAX_VALUE, style: TextStyle = BaseText,
) = Text(remember(text) { AnnotatedString(text) }, modifier, color, fontSize, fontWeight, letterSpacing, textDecoration, textAlign, lineHeight, softWrap, maxLines, {}, style)

@Composable
fun Text(
    text: AnnotatedString, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null, textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified,
    softWrap: Boolean = true, maxLines: Int = Int.MAX_VALUE, onTextLayout: (TextLayoutResult) -> Unit = {}, style: TextStyle = BaseText,
) {
    val fonts = look.fonts
    androidx.compose.material3.Text(
        remember(text, fonts) { fonts.dress(text) }, modifier, color, fontSize, fontWeight = fontWeight, letterSpacing = letterSpacing, textDecoration = textDecoration,
        textAlign = textAlign, lineHeight = lineHeight, softWrap = softWrap, maxLines = maxLines, onTextLayout = onTextLayout, style = style,
    )
}
