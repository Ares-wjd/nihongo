package io.github.ares_wjd.nihongo.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.ares_wjd.nihongo.R

/** 굵기는 세 가지만 쓴다. 글꼴에 굵기가 모자라면 가까운 것을 여러 굵기에 쓴다(가짜로 굵게 그리지 않는다). */
val Regular = FontWeight.W400
val Semi = FontWeight.W600
val Heavy = FontWeight.W800

// 모두 tools/build-font.py가 쓸 글자만 남긴 것. 없는 글자는 휴대폰 글꼴로 나온다.
private fun family(regular: Int, semi: Int = regular, heavy: Int = semi) = FontFamily(Font(regular, Regular), Font(semi, Semi), Font(heavy, Heavy))

/** Pretendard JP를 줄인 글꼴. 한글과 일본어가 모두 있다. */
val NihongoSans = family(R.font.nihongo_sans_regular, R.font.nihongo_sans_semibold, R.font.nihongo_sans_extrabold)
internal val ZenMaru = family(R.font.zen_maru_gothic_medium, R.font.zen_maru_gothic_bold)
internal val KleeOne = family(R.font.klee_one_semibold)
internal val GowunBatang = family(R.font.gowun_batang_regular, R.font.gowun_batang_bold)
internal val Jua = family(R.font.jua_regular)

/** [japanese]가 있으면 일본어 글자만 그것으로, [missing]은 [base]에 없는 글자라 기본 글꼴로 쓴다. */
@Immutable
data class AppFonts(val base: FontFamily, val japanese: FontFamily? = null, val missing: String = "")

/** 일본어 글꼴이 맡는 글자. tools/build-font.py와 같아야 한다. */
internal fun isJapanese(c: Char) = c in '\u3001'..'\u30FF' || c in '\u31F0'..'\u31FF' || c in '\u3400'..'\u9FFF' || c in '\uFF01'..'\uFF60'

/** 글자마다 맡은 글꼴을 붙인다. 붙일 것이 없으면 그대로. */
internal fun AppFonts.dress(text: AnnotatedString): AnnotatedString {
    if (japanese == null) return text
    fun fontOf(c: Char) = if (isJapanese(c)) japanese else if (c in missing) NihongoSans else null
    if (text.text.none { fontOf(it) != null }) return text
    return AnnotatedString.Builder(text).apply {
        var start = 0
        while (start < text.length) {
            val font = fontOf(text[start])
            var end = start + 1
            while (end < text.length && fontOf(text[end]) === font) end++
            if (font != null) addStyle(SpanStyle(fontFamily = font), start, end)
            start = end
        }
    }.toAnnotatedString()
}
