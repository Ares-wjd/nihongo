package io.github.ares_wjd.nihongo.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.ui.theme.dress
import io.github.ares_wjd.nihongo.ui.theme.look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 네 테마에서 글자와 바탕의 대비가 4.5:1 이상인지, 그림으로만 쓰는 것은 3:1 이상인지. */
class ThemeContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `글자와 바탕의 대비`() {
        val low = mutableListOf<String>()
        for (theme in AppTheme.entries) for (dark in listOf(false, true)) {
            val c = theme.look.colors(dark)
            fun check(name: String, front: Color, back: Color, atLeast: Float = 4.5f) {
                if (contrast(front, back) < atLeast) low += "${theme.title} ${if (dark) "어두움" else "밝음"} $name ${contrast(front, back)}"
            }
            // 배경 그림 가운데 글자 뒤에 놓일 수 있는 것: 물결무늬와 물방울. 하늘의 언덕은 글자가 없는 자리에만 그린다.
            val behind = listOf(c.background) + if (c.hero == null) c.scenery else emptyList()
            for ((i, back) in (behind + c.panel).withIndex()) {
                check("글자 $i", c.text, back)
                check("보조 $i", c.subText, back)
                check("강조 $i", c.accent, back)
                check("맞음 $i", c.right, back)
                check("틀림 $i", c.wrong, back)
            }
            check("메뉴", c.subText, c.menu); check("고른 메뉴", c.accent, c.menu)
            check("주 버튼", c.onButton, c.button); check("강조 위", c.onAccent, c.accent)
            for (panel in listOf(c.rightPanel, c.wrongPanel)) check("답 판", c.text, panel)
            check("맞음 판", c.right, c.rightPanel); check("틀림 판", c.wrong, c.wrongPanel)
            check("今日", c.background, c.accent)
            for (option in c.options) check("체크", c.onOption, option, 3f)
            check("진행 막대", c.progress, c.progressTrack, 3f)
            c.hero?.let { for (back in listOf(it.top, it.bottom)) { check("면 글자", it.text, back); check("면 보조", it.subText, back); check("면 막대", it.progress, back, 3f) }; check("면 소리", c.accent, it.panel) }
        }
        assertEquals(emptyList<String>(), low)
    }

    @Test
    fun `일본어 글자에만 일본어 글꼴을 붙인다`() {
        val fonts = AppTheme.JELLY.look.fonts
        val text = fonts.dress(AnnotatedString("장소·이동 食べる? 네、ー"))
        val spans = text.spanStyles.map { text.text.substring(it.start, it.end) to (it.item.fontFamily === fonts.japanese) }
        assertEquals(listOf("·" to false, "食べる" to true, "、ー" to true), spans)
        val plain = AnnotatedString("食べる")
        assertTrue(AppTheme.PLAIN.look.fonts.dress(plain) === plain)
    }
}
