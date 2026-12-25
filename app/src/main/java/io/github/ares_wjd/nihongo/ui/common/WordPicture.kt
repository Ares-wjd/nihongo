package io.github.ares_wjd.nihongo.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordArt
import io.github.ares_wjd.nihongo.words.WordPack

/** 지금 쓰는 단어 묶음. 그림은 여기서 하나씩 읽는다. */
val LocalWordPack = staticCompositionLocalOf<WordPack?> { null }

/** 단어의 그림. 없거나 그릴 수 없으면 null이고, 화면은 글자만 보여 준다. */
@Composable
fun pictureOf(word: Word): ImageVector? {
    val pack = LocalWordPack.current
    return remember(pack, word) { if (word.image == null) null else runCatching { pack?.picture(word.id)?.toImageVector() }.getOrNull() }
}

/** 단어 그림과 판. */
@Composable
fun WordPicture(picture: ImageVector, modifier: Modifier) =
    BoxWithConstraints(modifier.clip(PanelShape).background(colors.picture).testTag("picture"), contentAlignment = Alignment.Center) {
        Image(rememberVectorPainter(picture), contentDescription = null, Modifier.size(minOf(maxWidth, maxHeight) * 0.86f))
    }

private fun WordArt.toImageVector(): ImageVector {
    val size = WordArt.SIZE
    val vector = ImageVector.Builder(defaultWidth = size.dp, defaultHeight = size.dp, viewportWidth = size.toFloat(), viewportHeight = size.toFloat())
    for (shape in shapes) {
        var at = 0
        fun next() = shape.points[at++] / 10f
        vector.addPath(
            pathData = PathData {
                for (step in shape.steps) when (step) {
                    WordArt.Step.MOVE -> moveTo(next(), next())
                    WordArt.Step.LINE -> lineTo(next(), next())
                    WordArt.Step.QUAD -> quadTo(next(), next(), next(), next())
                    WordArt.Step.CUBIC -> curveTo(next(), next(), next(), next(), next(), next())
                    WordArt.Step.CLOSE -> close()
                }
            },
            fill = shape.fill?.let(::solid), stroke = shape.stroke?.let(::solid), strokeLineWidth = shape.strokeWidth / 10f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }
    return vector.build()
}

private fun solid(rgb: Int) = SolidColor(Color(0xFF000000 or rgb.toLong()))
