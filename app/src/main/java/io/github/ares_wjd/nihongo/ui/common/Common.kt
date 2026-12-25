package io.github.ares_wjd.nihongo.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.ui.theme.BaseText
import io.github.ares_wjd.nihongo.ui.theme.Heavy
import io.github.ares_wjd.nihongo.ui.theme.Regular
import io.github.ares_wjd.nihongo.ui.theme.Semi
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.words.Word

/** 글꼴에 없는 한자도 일본식 모양으로 나오게 한다. */
val Japanese = LocaleList("ja-JP")

/** 화면 양옆의 여백 */
val Side = 24.dp

/** 버튼, 보기, 입력칸 */
val ButtonShape = RoundedCornerShape(16.dp)

/** 고르는 칸, 주제, 가나 한 글자 */
val ChipShape = RoundedCornerShape(12.dp)

/** 그림 판, 창 */
val PanelShape = RoundedCornerShape(20.dp)

/**
 * 위에 내용, 아래에 버튼. 다 들어가지 않으면(큰 글자, 작은 화면, 자판) 통째로 스크롤된다.
 * [bottomColor]가 있으면 아래쪽은 화면 폭을 다 채우는 바탕이 되고, 그때는 [bottomInset]만큼 안쪽을 비운다.
 */
@Composable
fun ScreenBody(
    modifier: Modifier = Modifier, bottomColor: Color? = null, bottomInset: Dp = 0.dp,
    bottom: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = if (bottomColor == null) 560.dp else Dp.Unspecified).fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Side).padding(top = 8.dp, bottom = 16.dp), content = content)
            Column(
                if (bottomColor == null) Modifier.fillMaxWidth().padding(horizontal = Side).padding(bottom = 16.dp)
                else Modifier.fillMaxWidth().background(bottomColor).padding(horizontal = Side).padding(top = 20.dp, bottom = 16.dp + bottomInset),
                verticalArrangement = Arrangement.spacedBy(8.dp), content = bottom,
            )
        }
    }
}

/** 큰 제목. */
@Composable
fun Title(text: String, modifier: Modifier = Modifier, color: Color = colors.text) = Text(text, modifier, color = color, fontSize = 26.sp, fontWeight = Heavy)

/** 화면 안의 작은 제목. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = colors.text, fontSize = 18.sp, fontWeight = Heavy)

/** 설명. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = colors.subText, fontSize = 15.sp)

/** 가는 줄. */
@Composable
fun Line(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(1.dp).background(colors.line))

@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) = Pressable(
    onClick, modifier.fillMaxWidth(), if (enabled) colors.button else colors.gray, enabled, minHeight = 58.dp,
) { Text(text, color = if (enabled) colors.onButton else colors.subText, fontSize = 18.sp, fontWeight = Semi, textAlign = TextAlign.Center) }

@Composable
fun SubButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, minHeight: Dp = 58.dp) = Pressable(
    onClick, modifier.fillMaxWidth(), colors.gray, enabled, minHeight,
) { Text(text, color = if (enabled) colors.text else colors.subText, fontSize = 18.sp, fontWeight = Semi, textAlign = TextAlign.Center) }

@Composable
private fun Pressable(onClick: () -> Unit, modifier: Modifier, color: Color, enabled: Boolean, minHeight: Dp, content: @Composable BoxScope.() -> Unit) = Box(
    modifier.heightIn(min = minHeight).clip(ButtonShape).background(color).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center, content = content,
)

/** 고르는 보기 한 줄. 왼쪽 맞춤. */
@Composable
fun OptionButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable BoxScope.() -> Unit) = Box(
    modifier.fillMaxWidth().heightIn(min = 62.dp).clip(ButtonShape).background(colors.gray).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
    contentAlignment = Alignment.CenterStart, content = content,
)

/** 글자만 있는 버튼. 누르는 높이는 48dp 이상. */
@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.heightIn(min = 48.dp).clip(ChipShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center,
) { Text(text, color = colors.subText, fontSize = 17.sp, textAlign = TextAlign.Center) }

/** 다른 화면으로 가는 줄. 위에 가는 줄이 있다. */
@Composable
fun LinkRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Column(modifier) {
    Line()
    Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.CenterStart) {
        Text(text, color = colors.text, fontSize = 18.sp, fontWeight = Semi)
    }
}

/** 이름과 숫자 한 줄. */
@Composable
fun NumberRow(name: String, value: String, color: Color = colors.text) = Row(
    Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Text(name, Modifier.weight(1f), color = colors.text, fontSize = 17.sp)
    Text(value, color = color, fontSize = 22.sp, fontWeight = Heavy)
}

/** 주제나 설정을 고르는 칸. 보이는 높이는 [height]이고 누르는 높이는 48dp다. 고른 상태는 화면 읽기 도구에도 알려진다. */
@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, height: Dp = 40.dp, role: Role = Role.RadioButton, onClick: () -> Unit) = Box(
    // 보이는 칸의 위아래를 늘 비워, 글자가 커져도 줄 사이가 붙지 않는다.
    modifier.heightIn(min = 48.dp).selectable(selected, enabled = enabled, role = role, onClick = onClick).padding(vertical = (48.dp - height) / 2), contentAlignment = Alignment.Center, propagateMinConstraints = false,
) {
    Box(
        (if (modifier == Modifier) Modifier else Modifier.fillMaxWidth()).heightIn(min = height).clip(ChipShape).background(if (selected) colors.accent else colors.gray).padding(horizontal = if (modifier == Modifier) 20.dp else 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        val color = when { selected -> colors.onAccent; enabled -> colors.text; else -> colors.subText.copy(alpha = 0.6f) }
        Text(text, color = color, fontSize = 16.sp, fontWeight = if (selected) Semi else Regular, textAlign = TextAlign.Center)
    }
}

@Composable
fun ActionIcon(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = colors.subText) = Box(
    modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description }, contentAlignment = Alignment.Center,
) { Icon(painterResource(icon), null, tint = tint) }

@Composable
fun SoundButton(onClick: () -> Unit, modifier: Modifier = Modifier, description: String = "소리 듣기", size: Dp = 48.dp) = Box(
    modifier.size(size).clip(CircleShape).background(colors.gray).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description }, contentAlignment = Alignment.Center,
) { Icon(painterResource(R.drawable.ic_sound), null, Modifier.size(size / 2), tint = colors.accent) }

/** 일본어 한 줄. 길면 화면 폭에 맞게 줄인다: min([size], 쓸 수 있는 폭 / 글자 수). */
@Composable
fun FitJapanese(text: String, size: Int, modifier: Modifier = Modifier, weight: FontWeight = Semi, color: Color = colors.text) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val fitted = with(LocalDensity.current) { minOf(size.sp.toPx(), constraints.maxWidth.toFloat() / text.length * 0.99f).toSp() }
    Text(text, color = color, fontSize = fitted, lineHeight = 1.25.em, fontWeight = weight, maxLines = 1, softWrap = false, style = BaseText.copy(localeList = Japanese))
}

@Composable
fun JapaneseText(text: String, modifier: Modifier = Modifier, size: Int = 20, color: Color = colors.subText, weight: FontWeight = Regular, align: TextAlign = TextAlign.Start) =
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = weight, textAlign = align, style = BaseText.copy(localeList = Japanese))

/** 표기, 그 아래 가나와 소리 버튼 한 줄. 가나 단어는 한 번만 쓴다. */
@Composable
fun WordTitle(word: Word, size: Int, kanaSize: Int, onSpeak: () -> Unit) = Column {
    FitJapanese(word.word, size)
    if (word.kana == word.word) {
        SoundButton(onSpeak, Modifier.padding(top = 2.dp))
    } else BoxWithConstraints {
        // 소리 버튼은 가나 바로 뒤에 붙고, 가나가 길면 버튼 자리를 남기고 줄인다.
        val fitted = with(LocalDensity.current) { minOf(kanaSize.sp.toPx(), (maxWidth - 60.dp).toPx() / word.kana.length * 0.99f).toSp() }
        Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(word.kana, color = colors.subText, fontSize = fitted, maxLines = 1, softWrap = false, style = BaseText.copy(localeList = Japanese))
            SoundButton(onSpeak)
        }
    }
}

/** 단어 그림과 판. 그림이 없으면 아무것도 차지하지 않는다. */
@Composable
fun WordPicture(word: Word, modifier: Modifier) {
    val name = word.image ?: return
    val context = LocalContext.current
    // 그림 이름은 단어 파일에 있어 미리 R로 쓸 수 없다. 짝은 테스트로 확인한다.
    val id = remember(name) { context.resources.getIdentifier(name, "drawable", context.packageName) }
    if (id == 0) return
    BoxWithConstraints(modifier.clip(PanelShape).background(colors.picture).testTag("picture"), contentAlignment = Alignment.Center) {
        Image(painterResource(id), contentDescription = null, Modifier.size(minOf(maxWidth, maxHeight) * 0.86f))
    }
}

/** 회색 입력칸. 비었을 때 [hint]를 보여 준다. */
@Composable
fun InputBox(
    value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, hint: String = "", size: Int = 18, lines: Int = 1, minHeight: Dp = 56.dp,
    options: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, end: (@Composable () -> Unit)? = null,
) = BasicTextField(
    value, onChange, modifier.fillMaxWidth(), singleLine = lines == 1, minLines = lines, keyboardOptions = options, keyboardActions = actions,
    textStyle = BaseText.merge(TextStyle(color = colors.text, fontSize = size.sp, localeList = Japanese)), cursorBrush = SolidColor(colors.accent),
    decorationBox = { field ->
        Row(Modifier.heightIn(min = minHeight).clip(ButtonShape).background(colors.gray).padding(start = 20.dp, end = if (end == null) 20.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                if (value.isEmpty() && hint.isNotEmpty()) Text(hint, color = colors.subText, fontSize = size.sp)
                field()
            }
            end?.invoke()
        }
    },
)

/** 안내 창. 제목과 내용은 왼쪽 맞춤. 어두울 때 뒤 화면과 구분되도록 창에만 가는 테두리를 둔다. */
@Composable
fun NoticeDialog(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
    Column(
        Modifier.padding(horizontal = Side).widthIn(max = 440.dp).fillMaxWidth().clip(PanelShape).background(colors.background).border(1.dp, colors.line, PanelShape).verticalScroll(rememberScrollState()).padding(Side),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.padding(bottom = 8.dp), color = colors.text, fontSize = 20.sp, fontWeight = Heavy)
        content()
    }
}

/** 나란히 놓는 버튼. 글자가 커서 한쪽만 두 줄이 되어도 높이가 같다. 안의 버튼에는 weight와 fillMaxHeight를 준다. */
@Composable
fun ButtonRow(content: @Composable RowScope.() -> Unit) = Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp), content = content)
