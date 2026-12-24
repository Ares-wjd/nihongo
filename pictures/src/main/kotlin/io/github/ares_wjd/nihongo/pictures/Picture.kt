package io.github.ares_wjd.nihongo.pictures

import java.awt.geom.AffineTransform
import java.awt.geom.Path2D
import java.awt.geom.PathIterator
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** 면 또는 끝이 둥근 선 하나. */
data class Shape(val path: Path2D.Double, val fill: Palette?, val stroke: Palette?, val strokeWidth: Double)

/** 96x96 칸의 그림. path만 쓴다. */
class Picture(val shapes: List<Shape>) {

    fun transformed(scale: Double, dx: Double, dy: Double): Picture {
        val transform = AffineTransform(scale, 0.0, 0.0, scale, dx, dy)
        return Picture(shapes.map { it.copy(path = Path2D.Double(it.path, transform), strokeWidth = it.strokeWidth * scale) })
    }

    fun toSvg(): String = buildString {
        append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 96 96\" fill=\"none\" stroke-linecap=\"round\" stroke-linejoin=\"round\">\n")
        for (shape in shapes) {
            append("<path d=\"${pathData(shape.path)}\"")
            shape.fill?.let { append(" fill=\"#${it.hex}\"") }
            shape.stroke?.let { append(" stroke=\"#${it.hex}\" stroke-width=\"${number(shape.strokeWidth)}\"") }
            append("/>\n")
        }
        append("</svg>\n")
    }

    /** 안드로이드 VectorDrawable. 색은 앱의 색 이름으로 쓴다. */
    fun toVectorDrawable(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        append("<!-- art/pictures의 원본에서 만든 파일. 직접 고치지 말고 ./gradlew :pictures:buildPictures 실행. -->\n")
        append("<vector xmlns:android=\"http://schemas.android.com/apk/res/android\"\n")
        append("    android:width=\"96dp\"\n    android:height=\"96dp\"\n    android:viewportWidth=\"96\"\n    android:viewportHeight=\"96\">\n")
        for (shape in shapes) {
            append("    <path")
            shape.fill?.let { append("\n        android:fillColor=\"@color/${it.resource}\"") }
            shape.stroke?.let {
                append("\n        android:strokeColor=\"@color/${it.resource}\"")
                append("\n        android:strokeWidth=\"${number(shape.strokeWidth)}\"")
                append("\n        android:strokeLineCap=\"round\"\n        android:strokeLineJoin=\"round\"")
            }
            append("\n        android:pathData=\"${pathData(shape.path)}\" />\n")
        }
        append("</vector>\n")
    }

    companion object {
        private val ALLOWED = setOf("d", "fill", "stroke", "stroke-width")

        /** 약속하지 않은 요소, 속성, 색이 있으면 예외. */
        fun read(file: File): Picture {
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
            require(root.getAttribute("viewBox") == "0 0 96 96") { "칸이 96x96이 아님" }
            val shapes = (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }.map { element ->
                require(element.tagName == "path") { "path가 아닌 요소 ${element.tagName}" }
                val names = (0 until element.attributes.length).map { element.attributes.item(it).nodeName }
                require(ALLOWED.containsAll(names)) { "쓸 수 없는 속성 ${names - ALLOWED}" }
                fun color(name: String) = element.getAttribute(name).takeIf { it.isNotEmpty() }
                    ?.let { requireNotNull(Palette.of(it)) { "정하지 않은 색 $it" } }
                Shape(SvgPath.parse(element.getAttribute("d")), color("fill"), color("stroke"), element.getAttribute("stroke-width").toDoubleOrNull() ?: 0.0)
            }
            require(shapes.isNotEmpty()) { "빈 그림" }
            require(shapes.all { it.fill != null || (it.stroke != null && it.strokeWidth > 0) }) { "색이 없는 path" }
            return Picture(shapes)
        }

        private fun number(value: Double): String =
            String.format(Locale.ROOT, "%.1f", value).removeSuffix(".0").let { if (it == "-0") "0" else it }

        private fun pathData(path: Path2D): String = buildString {
            val c = DoubleArray(6)
            val iterator = path.getPathIterator(null)
            while (!iterator.isDone) {
                val (letter, count) = when (iterator.currentSegment(c)) {
                    PathIterator.SEG_MOVETO -> "M" to 2
                    PathIterator.SEG_LINETO -> "L" to 2
                    PathIterator.SEG_QUADTO -> "Q" to 4
                    PathIterator.SEG_CUBICTO -> "C" to 6
                    else -> "Z" to 0
                }
                append(letter).append(c.take(count).joinToString(" ", transform = ::number))
                iterator.next()
            }
        }
    }
}
