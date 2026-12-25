package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.theme.AppColors
import io.github.ares_wjd.nihongo.ui.theme.Heavy
import io.github.ares_wjd.nihongo.ui.theme.Look
import io.github.ares_wjd.nihongo.ui.theme.Regular
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.ui.theme.look

/** 테마마다 작은 견본 하나. 지금 화면 모드의 색으로 보여 준다. */
@Composable
internal fun ThemeChoices(chosen: AppTheme, onChoose: (AppTheme) -> Unit) = Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // 글자가 크면 이름이 들어가도록 한 줄에 둘씩.
    for (row in AppTheme.entries.chunked(if (LocalDensity.current.fontScale > 1.3f) 2 else 4)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        for (theme in row) Column(Modifier.weight(1f).selectable(theme == chosen, role = Role.RadioButton) { onChoose(theme) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Sample(theme.look, theme == chosen)
            Text(theme.title, Modifier.padding(top = 6.dp, bottom = 4.dp), color = if (theme == chosen) colors.accent else colors.text, fontSize = 15.sp, fontWeight = if (theme == chosen) Heavy else Regular)
        }
    }
}

@Composable
private fun Sample(sample: Look, chosen: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    val c = sample.colors(dark = colors === look.dark)
    Canvas(Modifier.fillMaxWidth().height(84.dp).border(if (chosen) 3.dp else 1.dp, if (chosen) colors.accent else colors.line, shape).padding(if (chosen) 3.dp else 1.dp).clip(RoundedCornerShape(9.dp))) { draw(sample, c) }
}

/** 바탕, 위쪽 면, 글 두 줄, 판, 주 버튼. */
private fun DrawScope.draw(sample: Look, c: AppColors) {
    val u = 1.dp.toPx()
    fun bar(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) = drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u))
    val w = size.width / u
    drawRect(c.background)
    c.hero?.let { drawRect(it.top, size = Size(size.width, 34 * u)) } ?: c.options.firstOrNull()?.let { drawCircle(c.scenery[0], 26 * u, Offset(size.width * 0.75f, 0f)) }
    val ink = c.hero?.text ?: c.text
    bar(ink, 8f, 10f, w * 0.34f, 6f, 3f)
    bar(ink.copy(alpha = 0.6f), 8f, 20f, w * 0.52f, 4f, 2f)
    val radius = minOf(sample.buttonRadius.value * 0.45f, 8f)
    val ledge = sample.ledge.value * 0.6f
    for ((y, face, under) in listOf(Triple(40f, c.panel, c.ledge), Triple(61f, c.button, c.buttonLedge))) {
        if (ledge > 0) bar(under, 8f, y, w - 16, 15f + ledge, radius)
        if (sample.border.value > 0 && face == c.panel) bar(c.edge, 7f, y - 1, w - 14, 17f, radius + 1)
        bar(face, 8f, y, w - 16, 15f, radius)
    }
}
