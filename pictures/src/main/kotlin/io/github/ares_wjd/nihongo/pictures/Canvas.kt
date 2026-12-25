package io.github.ares_wjd.nihongo.pictures

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** 칠한 자리의 크기와 위치(칸 단위). */
data class Extent(val side: Double, val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val longSide get() = max(right - left, bottom - top)
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2
}

fun Graphics2D.draw(picture: Picture) {
    for (shape in picture.shapes) {
        shape.fill?.let { color = Color(it.rgb); fill(shape.path) }
        shape.stroke?.let {
            color = Color(it.rgb)
            stroke = BasicStroke(shape.strokeWidth.toFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            draw(shape.path)
        }
    }
}

object Canvas {
    const val TARGET_SIDE = 58.0
    const val MAX_LONG_SIDE = 84.0
    private const val SCALE = 8
    private const val PAD = 96 * SCALE // 칸을 벗어난 그림도 잰다.

    /** 색이 섞이지 않도록 부드럽게 처리하지 않고 그린다. */
    private fun render(picture: Picture): BufferedImage {
        val size = 96 * SCALE + 2 * PAD
        return BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB).also { image ->
            image.createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
                translate(PAD, PAD)
                scale(SCALE.toDouble(), SCALE.toDouble())
                draw(picture)
                dispose()
            }
        }
    }

    /** 왼쪽 위부터 한 줄씩의 점. 하나씩 getRGB로 읽는 것과 같지만 훨씬 빠르다. */
    private fun BufferedImage.pixels(): IntArray = (raster.dataBuffer as DataBufferInt).data

    fun measure(picture: Picture): Extent = measure(render(picture))

    private fun measure(image: BufferedImage): Extent {
        val pixels = image.pixels()
        val width = image.width
        var count = 0L
        var left = image.width; var right = -1; var top = image.height; var bottom = -1
        for (y in 0 until image.height) for (x in 0 until width) if (pixels[y * width + x] != 0) {
            count++
            left = min(left, x); right = max(right, x); top = min(top, y); bottom = max(bottom, y)
        }
        fun unit(pixel: Int) = (pixel - PAD) / SCALE.toDouble()
        return Extent(sqrt(count.toDouble()) / SCALE, unit(left), unit(top), unit(right + 1), unit(bottom + 1))
    }

    /** 칠한 넓이의 제곱근을 58로(긴 변이 84를 넘으면 84에 맞춤), 칸 한가운데로. 이미 맞으면 그대로. */
    fun fit(picture: Picture): Picture {
        if (sizeProblems(measure(picture)).isEmpty()) return picture
        val before = measure(picture)
        val scale = min(TARGET_SIDE / before.side, MAX_LONG_SIDE / before.longSide)
        return picture.transformed(scale, 48 - before.centerX * scale, 48 - before.centerY * scale)
    }

    fun problems(picture: Picture): List<String> {
        val image = render(picture)
        return sizeProblems(measure(image)) + innerColorsTouchingBackground(image).map { (color, length) ->
            "안쪽 전용 색 ${color.name}이 배경에 닿음(약 %.1f칸)".format(length)
        }
    }

    private fun sizeProblems(e: Extent): List<String> = buildList {
        val fits = abs(e.side - TARGET_SIDE) <= 0.8 || (e.side < TARGET_SIDE && abs(e.longSide - MAX_LONG_SIDE) <= 0.6)
        if (!fits || e.longSide > MAX_LONG_SIDE + 0.6) add("크기가 다름(넓이의 제곱근 %.1f, 긴 변 %.1f)".format(e.side, e.longSide))
        if (abs(e.centerX - 48) > 0.6 || abs(e.centerY - 48) > 0.6) add("한가운데가 아님(%.1f, %.1f)".format(e.centerX, e.centerY))
    }

    private fun innerColorsTouchingBackground(image: BufferedImage): Map<Palette, Double> {
        val inner = Palette.entries.filter { it.inner }.associateBy { it.rgb }
        val touching = HashMap<Palette, Int>()
        val pixels = image.pixels()
        val width = image.width
        for (y in 1 until image.height - 1) for (x in 1 until width - 1) {
            val at = y * width + x
            val argb = pixels[at]
            if (argb == 0) continue
            val color = inner[argb and 0xFFFFFF] ?: continue
            if (pixels[at - 1] == 0 || pixels[at + 1] == 0 || pixels[at - width] == 0 || pixels[at + width] == 0) {
                touching.merge(color, 1, Int::plus)
            }
        }
        return touching.mapValues { it.value / SCALE.toDouble() }
    }
}
