package io.github.ares_wjd.nihongo.pictures

import java.awt.geom.AffineTransform
import java.awt.geom.Arc2D
import java.awt.geom.Path2D
import java.awt.geom.PathIterator
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** SVG path의 d를 읽는다. 호는 곡선으로 바꾼다. */
object SvgPath {
    private val TOKEN = "[A-Za-z]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?".toRegex()
    private val COUNT = mapOf('M' to 2, 'L' to 2, 'H' to 1, 'V' to 1, 'C' to 6, 'S' to 4, 'Q' to 4, 'T' to 2, 'A' to 7, 'Z' to 0)

    fun parse(data: String): Path2D.Double {
        val path = Path2D.Double()
        val tokens = TOKEN.findAll(data).map { it.value }.toList()
        var at = 0
        var command = ' '
        var x = 0.0; var y = 0.0
        var startX = 0.0; var startY = 0.0
        // 바로 앞 곡선의 조절점(S, T용)
        var cubicX = 0.0; var cubicY = 0.0
        var quadX = 0.0; var quadY = 0.0
        var previous = ' '

        while (at < tokens.size) {
            if (tokens[at][0].isLetter()) command = tokens[at++][0]
            val type = command.uppercaseChar()
            val count = requireNotNull(COUNT[type]) { "모르는 path 명령 $command" }
            val v = DoubleArray(count) { tokens[at + it].toDouble() }
            at += count
            val relative = command.isLowerCase()
            fun px(i: Int) = v[i] + if (relative) x else 0.0
            fun py(i: Int) = v[i] + if (relative) y else 0.0

            when (type) {
                'M' -> { x = px(0).also { nx -> y = py(1); startX = nx; startY = y }; path.moveTo(x, y); command = if (relative) 'l' else 'L' }
                'L' -> { val nx = px(0); y = py(1); x = nx; path.lineTo(x, y) }
                'H' -> { x = px(0); path.lineTo(x, y) }
                'V' -> { y = py(0); path.lineTo(x, y) }
                'C', 'S' -> {
                    val c = if (type == 'C') doubleArrayOf(px(0), py(1), px(2), py(3), px(4), py(5)) else {
                        val smooth = previous == 'C' || previous == 'S'
                        doubleArrayOf(if (smooth) 2 * x - cubicX else x, if (smooth) 2 * y - cubicY else y, px(0), py(1), px(2), py(3))
                    }
                    path.curveTo(c[0], c[1], c[2], c[3], c[4], c[5])
                    cubicX = c[2]; cubicY = c[3]; x = c[4]; y = c[5]
                }
                'Q', 'T' -> {
                    val smooth = previous == 'Q' || previous == 'T'
                    val qx = if (type == 'Q') px(0) else if (smooth) 2 * x - quadX else x
                    val qy = if (type == 'Q') py(1) else if (smooth) 2 * y - quadY else y
                    val nx = if (type == 'Q') px(2) else px(0)
                    val ny = if (type == 'Q') py(3) else py(1)
                    path.quadTo(qx, qy, nx, ny)
                    quadX = qx; quadY = qy; x = nx; y = ny
                }
                'A' -> {
                    val nx = px(5); val ny = py(6)
                    arc(path, x, y, abs(v[0]), abs(v[1]), Math.toRadians(v[2]), v[3] != 0.0, v[4] != 0.0, nx, ny)
                    x = nx; y = ny
                }
                'Z' -> { path.closePath(); x = startX; y = startY }
            }
            previous = type
        }
        return path
    }

    /** SVG 규격 부록 F.6의 끝점 → 중심 변환. */
    private fun arc(path: Path2D, x0: Double, y0: Double, rx0: Double, ry0: Double, angle: Double, large: Boolean, sweep: Boolean, x1: Double, y1: Double) {
        if (x0 == x1 && y0 == y1) return
        if (rx0 == 0.0 || ry0 == 0.0) { path.lineTo(x1, y1); return }
        val mx = cos(angle) * (x0 - x1) / 2 + sin(angle) * (y0 - y1) / 2
        val my = -sin(angle) * (x0 - x1) / 2 + cos(angle) * (y0 - y1) / 2
        val grow = sqrt(max(1.0, mx * mx / (rx0 * rx0) + my * my / (ry0 * ry0)))
        val rx = rx0 * grow; val ry = ry0 * grow
        val top = rx * rx * ry * ry - rx * rx * my * my - ry * ry * mx * mx
        val k = (if (large == sweep) -1 else 1) * sqrt(max(0.0, top / (rx * rx * my * my + ry * ry * mx * mx)))
        val cxp = k * rx * my / ry; val cyp = -k * ry * mx / rx
        val cx = cos(angle) * cxp - sin(angle) * cyp + (x0 + x1) / 2
        val cy = sin(angle) * cxp + cos(angle) * cyp + (y0 + y1) / 2

        fun turn(ux: Double, uy: Double, vx: Double, vy: Double): Double {
            val cosine = ((ux * vx + uy * vy) / sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy))).coerceIn(-1.0, 1.0)
            return Math.toDegrees(acos(cosine)) * if (ux * vy - uy * vx < 0) -1 else 1
        }
        val ux = (mx - cxp) / rx; val uy = (my - cyp) / ry
        val start = turn(1.0, 0.0, ux, uy)
        var extent = turn(ux, uy, (-mx - cxp) / rx, (-my - cyp) / ry)
        if (!sweep && extent > 0) extent -= 360
        if (sweep && extent < 0) extent += 360

        val arc = Arc2D.Double(-rx, -ry, 2 * rx, 2 * ry, -start, -extent, Arc2D.OPEN)
        val place = AffineTransform.getTranslateInstance(cx, cy).apply { rotate(angle) }
        val c = DoubleArray(6)
        val iterator = arc.getPathIterator(place)
        while (!iterator.isDone) {
            // 첫 점은 지금 위치와 같으므로 곡선만 옮긴다.
            if (iterator.currentSegment(c) == PathIterator.SEG_CUBICTO) path.curveTo(c[0], c[1], c[2], c[3], c[4], c[5])
            iterator.next()
        }
    }
}
