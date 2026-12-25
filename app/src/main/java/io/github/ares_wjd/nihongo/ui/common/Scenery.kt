package io.github.ares_wjd.nihongo.ui.common

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.ui.theme.AppColors
import io.github.ares_wjd.nihongo.ui.theme.Heavy
import io.github.ares_wjd.nihongo.ui.theme.HeroColors
import io.github.ares_wjd.nihongo.ui.theme.OnHero
import io.github.ares_wjd.nihongo.ui.theme.Scenery
import io.github.ares_wjd.nihongo.ui.theme.colors
import io.github.ares_wjd.nihongo.ui.theme.look
import kotlin.math.PI
import kotlin.math.sin

/** 색 면의 아래 끝. */
enum class HeroEnd { CLOUDS, HILLS }

/** 화면 맨 뒤의 그림이 앞의 배치를 따라가기 위한 값. 그릴 때만 읽으므로 스크롤해도 화면을 다시 짜지 않는다. */
@Stable
private class Scene {
    var origin = 0f
    var heroes by mutableIntStateOf(0)
    var heroBottom by mutableFloatStateOf(0f)

    /** 스크롤해도 색 면이 덮고 있는 높이. 상태 표시줄과 공부 화면의 머리줄은 늘 색 면 위에 있다. */
    var barBottom by mutableFloatStateOf(0f)
    var heroEnd by mutableStateOf(HeroEnd.CLOUDS)
    var groundTop by mutableFloatStateOf(Float.NaN)
}

private val LocalScene = staticCompositionLocalOf { Scene() }

/** 한 화면의 바탕. 바탕색과 배경 그림을 맨 뒤에 그린다. */
@Composable
fun Backdrop(content: @Composable BoxScope.() -> Unit) {
    val scene = remember { Scene() }
    val c = colors
    val scenery = look.scenery
    val lightIcons = c.background.isDark() || (c.hero != null && scene.heroes > 0)
    val view = LocalView.current
    val status = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    SideEffect { scene.barBottom = maxOf(scene.barBottom, status) }
    DisposableEffect(lightIcons) {
        (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !lightIcons }
        onDispose { }
    }
    Box(Modifier.fillMaxSize().background(c.background).onGloballyPositioned { scene.origin = it.positionInRoot().y }) {
        // 배경 그림은 따로 한 장으로 그려 둔다. 앞에서 글씨를 쓰거나 스크롤해도 그림이 달라질 때만 다시 그린다.
        val layer = Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        when (scenery) {
            Scenery.WAVES -> Spacer(layer.drawWithCache { val waves = waves(size); onDrawBehind { drawPath(waves, c.scenery[0], style = Stroke(1.5.dp.toPx())) } })
            Scenery.JELLY -> Spacer(layer.drawWithCache { val drop = drop(size); onDrawBehind { drawPath(drop, c.scenery[0]); dots(c.options) } })
            Scenery.SKY -> Spacer(layer.drawBehind { sky(c, scene) })
            Scenery.NONE -> Unit
        }
        CompositionLocalProvider(LocalScene provides scene) { content() }
    }
}

private fun Color.isDark() = red + green + blue < 1.5f

/**
 * 테마에 위쪽 색 면이 있으면 [content]의 아래 끝까지 칠하고 글자색도 맞춘다. 없으면 배치만 한다.
 * [behind]만큼은 내용보다 위에서 면이 끝난다(그림 판 뒤에서 끝나게).
 */
@Composable
fun Hero(modifier: Modifier = Modifier, end: HeroEnd = HeroEnd.CLOUDS, behind: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    if (colors.hero == null) return Column(modifier.fillMaxWidth(), content = content)
    val scene = LocalScene.current
    DisposableEffect(end) {
        scene.heroes++
        scene.heroEnd = end
        onDispose { scene.heroes-- }
    }
    val up = with(LocalDensity.current) { behind.toPx() }
    Column(modifier.fillMaxWidth().onGloballyPositioned { scene.heroBottom = it.positionInRoot().y - scene.origin + it.size.height - up }) {
        OnHero { Column(content = content) }
        if (behind == 0.dp) Spacer(Modifier.height(if (end == HeroEnd.HILLS) HILL_ROOM else CLOUD_ROOM))
    }
}

/** 스크롤되지 않는 머리줄. 색 면이 있는 테마에서는 늘 그 위에 놓인다. */
@Composable
fun HeroBar(content: @Composable () -> Unit) {
    val scene = LocalScene.current
    Column(Modifier.onGloballyPositioned { scene.barBottom = it.positionInRoot().y - scene.origin + it.size.height }) { OnHero(content) }
}

private val HILL_ROOM = 46.dp
private val CLOUD_ROOM = 28.dp

/** 오늘 화면 맨 아래의 땅. 스크롤되는 내용의 끝에 자리를 차지해 글자와 겹치지 않는다. */
@Composable
fun Ground() {
    if (look.scenery != Scenery.SKY) return
    val scene = LocalScene.current
    DisposableEffect(Unit) { onDispose { scene.groundTop = Float.NaN } }
    Spacer(Modifier.fillMaxWidth().height(74.dp).onGloballyPositioned { scene.groundTop = it.positionInRoot().y - scene.origin }.clearAndSetSemantics { })
}

/** 오늘 화면 오른쪽 위의 그림. 꾸밈이라 화면 읽기에는 없다. */
@Composable
fun TodayMark() {
    val c = colors
    val mark = Modifier.size(112.dp).clearAndSetSemantics { }
    when (look.scenery) {
        Scenery.NONE -> Unit
        Scenery.SKY -> Canvas(mark) { if (c.background.isDark()) moon(c) else sun(c) }
        Scenery.WAVES -> Box(mark.background(c.accent, CircleShape), Alignment.Center) { Text("今日", color = c.background, fontSize = with(LocalDensity.current) { 38.dp.toSp() }, fontWeight = Heavy) }
        Scenery.JELLY -> Image(painterResource(R.drawable.pic_neko), null, mark)
    }
}

// ---- 하늘

private fun DrawScope.sky(c: AppColors, scene: Scene) {
    val hero = c.hero
    if (hero != null && scene.heroes > 0) {
        if (scene.heroBottom > 0f) heroArea(c, hero, scene.heroBottom, scene.heroEnd)
        drawRect(hero.brush(maxOf(scene.heroBottom, scene.barBottom)), size = Size(size.width, scene.barBottom))
    }
    if (!scene.groundTop.isNaN()) hills(c, scene.groundTop + 24.dp.toPx(), size.height, houses = 4)
}

private fun HeroColors.brush(end: Float) = Brush.verticalGradient(listOf(top, bottom), 0f, maxOf(end, 1f))

private fun DrawScope.heroArea(c: AppColors, hero: HeroColors, bottom: Float, end: HeroEnd) {
    drawRect(hero.brush(bottom), size = Size(size.width, bottom))
    if (end == HeroEnd.HILLS) {
        // 언덕은 면 안에 서고, 그 아래는 바탕색이다.
        val ground = bottom - 10.dp.toPx()
        hills(c, ground - 14.dp.toPx(), bottom, houses = 2)
        return
    }
    // 바탕색의 둥근 구름이 아래에서 올라온 모양.
    var x = -8.dp.toPx()
    var i = 0
    while (x < size.width + 30.dp.toPx()) {
        val r = CLOUD_SIZES[i++ % CLOUD_SIZES.size].dp.toPx()
        drawCircle(c.background, r, Offset(x + r * 0.7f, bottom + r * 0.42f))
        x += r * 1.35f
    }
}

private val CLOUD_SIZES = listOf(24, 17, 28, 20, 15, 26)

/** 두 겹 언덕과 작은 집. [top]은 앞 언덕의 높은 곳. */
private fun DrawScope.hills(c: AppColors, top: Float, bottom: Float, houses: Int) {
    val (_, _, back, front, wall, roof, window) = SceneryColors(c.scenery)
    val w = size.width
    fun height(base: Float, swell: Float, phase: Float, x: Float) = base + swell * sin(x / w * 2.2f * PI.toFloat() + phase)
    fun hill(base: Float, swell: Float, phase: Float) = Path().apply {
        moveTo(0f, bottom)
        for (step in 0..24) lineTo(w * step / 24, height(base, swell, phase, w * step / 24))
        lineTo(w, bottom)
        close()
    }
    val swell = 7.dp.toPx()
    drawPath(hill(top - 10.dp.toPx(), swell, 0.4f), back)
    val unit = 1.dp.toPx()
    for (n in 0 until houses) {
        // 집은 앞 언덕의 능선에 서고 앞 언덕이 발치만 가린다.
        val x = w * HOUSE_PLACES[n * HOUSE_PLACES.size / houses]
        val (hw, hh) = 17 * unit to 13 * unit
        val foot = minOf(height(top + 4 * unit, swell, FRONT_PHASE, x), height(top + 4 * unit, swell, FRONT_PHASE, x + hw)) + unit
        drawRect(wall, Offset(x, foot - hh), Size(hw, hh + 10 * unit))
        drawPath(Path().apply { moveTo(x - 3 * unit, foot - hh); lineTo(x + hw / 2, foot - hh - 9 * unit); lineTo(x + hw + 3 * unit, foot - hh); close() }, roof)
        drawRect(window, Offset(x + 6 * unit, foot - hh + 3.5f * unit), Size(5 * unit, 5 * unit))
    }
    drawPath(hill(top + 4 * unit, swell, FRONT_PHASE), front)
    if (bottom - top < 60.dp.toPx()) return
    drawRect(front, Offset(0f, top + 20.dp.toPx()), Size(w, maxOf(0f, bottom - top - 20.dp.toPx())))
}

private const val FRONT_PHASE = 2.6f
private val HOUSE_PLACES = listOf(0.12f, 0.34f, 0.62f, 0.84f)

/** 배경 그림의 색을 이름으로. */
private class SceneryColors(private val list: List<Color>) {
    operator fun component1() = list[0]
    operator fun component2() = list[1]
    operator fun component3() = list[2]
    operator fun component4() = list[3]
    operator fun component5() = list[4]
    operator fun component6() = list[5]
    operator fun component7() = list[6]
}

private fun DrawScope.sun(c: AppColors) {
    val (sun, cloud) = SceneryColors(c.scenery)
    val u = size.width / 112
    drawCircle(sun.copy(alpha = 0.25f), 38 * u, Offset(66 * u, 40 * u))
    drawCircle(sun, 28 * u, Offset(66 * u, 40 * u))
    cloud(cloud, Offset(20 * u, 74 * u), u)
}

private fun DrawScope.cloud(color: Color, at: Offset, u: Float) {
    for ((x, y, r) in listOf(Triple(12, 0, 13), Triple(32, -8, 18), Triple(54, 0, 14))) drawCircle(color, r * u, at + Offset(x * u, y * u))
    drawRoundRect(color, at + Offset(-1 * u, -2 * u), Size(69 * u, 16 * u), CornerRadius(8 * u))
}

private fun DrawScope.moon(c: AppColors) {
    val moon = c.scenery[0]
    val u = size.width / 112
    val full = Path().apply { addOval(Rect(Offset(68 * u, 42 * u), 27 * u)) }
    val bite = Path().apply { addOval(Rect(Offset(80 * u, 34 * u), 24 * u)) }
    drawPath(Path.combine(PathOperation.Difference, full, bite), moon)
    for ((x, y, r) in listOf(Triple(18f, 22f, 2.4f), Triple(32f, 58f, 1.6f), Triple(98f, 74f, 2.2f), Triple(12f, 84f, 1.8f), Triple(52f, 92f, 1.4f))) drawCircle(moon, r * u, Offset(x * u, y * u))
}

// ---- 종이

/** 아래쪽의 겹친 동심원 물결(청해파 무늬). */
private fun CacheDrawScope.waves(size: Size) = Path().apply {
    val r = 30.dp.toPx()
    var row = 0
    var y = size.height
    while (y > size.height - 190.dp.toPx()) {
        var x = if (row % 2 == 0) 0f else r
        while (x < size.width + r) {
            for (ring in listOf(1f, 0.68f, 0.36f)) addArc(Rect(Offset(x, y), r * ring), 180f, 180f)
            x += 2 * r
        }
        y -= r * 0.5f
        row++
    }
}

// ---- 젤리

/** 위쪽에서 흘러내린 물방울. */
private fun CacheDrawScope.drop(size: Size) = Path().apply {
    val w = size.width
    val u = 1.dp.toPx()
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo(w, 96 * u)
    cubicTo(w * 0.93f, 178 * u, w * 0.72f, 168 * u, w * 0.62f, 118 * u)
    cubicTo(w * 0.55f, 82 * u, w * 0.42f, 86 * u, w * 0.34f, 112 * u)
    cubicTo(w * 0.24f, 148 * u, w * 0.08f, 146 * u, 0f, 104 * u)
    close()
}

/** 글자가 놓이지 않는 양옆 여백에만 찍는다. 옆으로 미는 줄(단어장)에서만 잠깐 글자 뒤에 놓일 수 있다. */
private fun DrawScope.dots(colors: List<Color>) {
    val u = 1.dp.toPx()
    for ((i, dot) in listOf(Triple(11f, 176f, 5f), Triple(-12f, 214f, 4.5f), Triple(-9f, 190f, 2.8f), Triple(8f, 204f, 2.6f)).withIndex()) {
        val (x, y, r) = dot
        drawCircle(colors[i % colors.size], r * u, Offset(if (x < 0) size.width + x * u else x * u, y * u))
    }
}
