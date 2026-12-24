package io.github.ares_wjd.nihongo.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.words.Word

/** 한국어 기기에서도 한자가 일본식 모양으로 나오게 한다. */
val Japanese = LocaleList("ja-JP")

val ButtonHeight = 54.dp
private val Rounded = RoundedCornerShape(14.dp)

/** 위에 내용, 아래에 버튼. 다 들어가지 않으면(큰 글자, 작은 화면, 자판) 통째로 스크롤된다. */
@Composable
fun ScreenBody(modifier: Modifier = Modifier, bottom: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)
            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = bottom)
        }
    }
}

@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick, modifier.fillMaxWidth().heightIn(min = ButtonHeight), enabled = enabled, shape = Rounded,
        colors = ButtonDefaults.buttonColors(disabledContainerColor = colors.line, disabledContentColor = colors.subText),
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
}

@Composable
fun SubButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    PanelButton(onClick, modifier, enabled) { Text(text, fontSize = 17.sp, textAlign = TextAlign.Center) }
}

/** 판 모양의 누르는 칸. 보기와 보조 버튼에 쓴다. */
@Composable
fun PanelButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    OutlinedButton(
        onClick, modifier.fillMaxWidth().heightIn(min = ButtonHeight), enabled = enabled, shape = Rounded, border = BorderStroke(1.dp, colors.line),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.panel, contentColor = colors.text, disabledContentColor = colors.subText),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) { content() }
}

/** 글자만 있는 버튼. 누르는 높이는 48dp 이상. */
@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick, modifier.heightIn(min = 48.dp)) { Text(text, color = colors.subText, fontSize = 16.sp, textAlign = TextAlign.Center) }
}

@Composable
fun ActionIcon(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = colors.main) {
    IconButton(onClick, modifier.size(48.dp)) { Icon(painterResource(icon), description, tint = tint) }
}

/** 표기 46sp. 여섯 글자가 넘으면 한 줄에 들어가게 줄인다. */
@Composable
fun BigJapanese(text: String, modifier: Modifier = Modifier) {
    val size = if (text.length <= 6) 46f else 46f * 6 / text.length
    Text(text, modifier, color = colors.text, fontSize = size.sp, lineHeight = (size * 1.25f).sp, textAlign = TextAlign.Center, style = TextStyle(localeList = Japanese))
}

@Composable
fun JapaneseText(text: String, modifier: Modifier = Modifier, size: Int = 20, color: Color = colors.subText, align: TextAlign = TextAlign.Center) {
    Text(text, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.4f).sp, textAlign = align, style = TextStyle(localeList = Japanese))
}

/** 표기, 그 아래 가나와 소리 버튼. 가나 단어는 한 번만 쓴다. */
@Composable
fun WordTitle(word: Word, onSpeak: () -> Unit, showKana: Boolean = true) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BigJapanese(word.word)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showKana && word.kana != word.word) JapaneseText(word.kana, Modifier.weight(1f, fill = false))
            ActionIcon(R.drawable.ic_sound, "소리 듣기", onSpeak)
        }
    }
}

/** 단어 그림과 판. 그림이 없으면 아무것도 차지하지 않는다. */
@Composable
fun WordPicture(word: Word, modifier: Modifier = Modifier, size: Int = 148) {
    val name = word.image ?: return
    val context = LocalContext.current
    // 그림 이름은 단어 파일에 있어 미리 R로 쓸 수 없다. 짝은 테스트로 확인한다.
    val id = remember(name) { context.resources.getIdentifier(name, "drawable", context.packageName) }
    if (id == 0) return
    Box(modifier.size(size.dp).clip(RoundedCornerShape(24.dp)).background(colors.picture).testTag("picture"), contentAlignment = Alignment.Center) {
        Image(painterResource(id), contentDescription = null, Modifier.size((size * 0.86f).dp))
    }
}

/** 설명이나 안내를 담는 판. */
@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = colors.panel, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(Rounded).background(color).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content,
    )
}
