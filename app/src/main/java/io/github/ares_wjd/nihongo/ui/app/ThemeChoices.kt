package io.github.ares_wjd.nihongo.ui.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.data.AppIcon
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.ui.common.MainButton
import io.github.ares_wjd.nihongo.ui.common.Note
import io.github.ares_wjd.nihongo.ui.common.NoticeDialog
import io.github.ares_wjd.nihongo.ui.common.SubButton
import io.github.ares_wjd.nihongo.ui.common.Text
import io.github.ares_wjd.nihongo.ui.theme.AppColors
import io.github.ares_wjd.nihongo.ui.theme.Heavy
import io.github.ares_wjd.nihongo.ui.theme.Look
import io.github.ares_wjd.nihongo.ui.theme.Regular
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.ui.theme.look

/** 테마마다 작은 견본 하나. 지금 화면 모드의 색으로 보여 준다. */
@Composable
internal fun ThemeChoices(chosen: AppTheme, onChoose: (AppTheme) -> Unit) = Samples(AppTheme.entries, chosen, { it.title }, "테마", onChoose) { Sample(it.look, it == chosen) }

/** 앱 아이콘. 앱이 닫힐 수 있으므로 바꾸기 전에 묻는다. */
@Composable
internal fun IconChoices(chosen: AppIcon, onChoose: (AppIcon) -> Unit) {
    var asked by rememberSaveable { mutableStateOf<AppIcon?>(null) }
    Samples(AppIcon.entries, chosen, { it.title }, "아이콘", { if (it != chosen) asked = it }) { IconSample(it, it == chosen) }
    asked?.let { icon ->
        NoticeDialog("${icon.title} 아이콘으로 바꿀까요?", { asked = null }) {
            Note("앱이 닫히거나, 홈 화면에 둔 아이콘을 다시 놓아야 할 수 있어요.")
            MainButton("바꾸기", { asked = null; onChoose(icon) }, Modifier.padding(top = 8.dp))
            SubButton("그대로 두기", { asked = null })
        }
    }
}

/** 견본을 한 줄에 놓고 하나를 고른다. 이름이 같은 것이 있어 화면 읽기에는 [kind]를 붙여 알린다. */
@Composable
private fun <T> Samples(options: List<T>, chosen: T, title: (T) -> String, kind: String, onChoose: (T) -> Unit, sample: @Composable (T) -> Unit) = Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // 글자가 크면 이름이 들어가도록 한 줄에 둘씩.
    for (row in options.chunked(if (LocalDensity.current.fontScale > 1.3f) 2 else 4)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        for (option in row) Column(
            Modifier.weight(1f).selectable(option == chosen, role = Role.RadioButton) { onChoose(option) }.semantics { contentDescription = "${title(option)} $kind" }, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            sample(option)
            Text(title(option), Modifier.padding(top = 6.dp, bottom = 4.dp), color = if (option == chosen) colors.accent else colors.text, fontSize = 15.sp, fontWeight = if (option == chosen) Heavy else Regular)
        }
    }
}

/** 휴대폰처럼 108 가운데 72만 보이게 자른 아이콘. */
@Composable
private fun IconSample(icon: AppIcon, chosen: Boolean) {
    val outer = RoundedCornerShape(19.dp)
    Box(Modifier.size(68.dp).then(if (chosen) Modifier.border(3.dp, colors.accent, outer) else Modifier).padding(5.dp).clip(RoundedCornerShape(15.dp)).border(1.dp, colors.line, RoundedCornerShape(15.dp)), Alignment.Center) {
        for (layer in listOf(icon.background, icon.foreground)) Image(painterResource(layer), null, Modifier.requiredSize(87.dp))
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
