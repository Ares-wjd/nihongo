package io.github.ares_wjd.nihongo.words

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * 단어 그림 하나. 96x96 칸 위의 면과 끝이 둥근 선을 뒤에서 앞으로.
 * 모양과 색을 함께 담으므로 그림이나 색을 더해도 앱을 고치지 않는다. 원본은 art/pictures의 SVG이고 pictures 모듈이 바꾼다.
 */
class WordArt(val shapes: List<Shape>) {
    /** [points]의 좌표와 [strokeWidth]는 10배한 정수. 색은 RGB. */
    class Shape(val fill: Int?, val stroke: Int?, val strokeWidth: Int, val steps: List<Step>, val points: IntArray)

    /** 길을 잇는 방법. [numbers]는 쓰는 좌표의 수. */
    enum class Step(val numbers: Int) { MOVE(2), LINE(2), QUAD(4), CUBIC(6), CLOSE(0) }

    /** 좌표는 바로 앞 점과의 차이로 적는다. 대부분 한 바이트에 든다. */
    fun toBytes(): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).run {
            number(shapes.size)
            for (shape in shapes) {
                writeByte((if (shape.fill != null) FILL else 0) + if (shape.stroke != null) STROKE else 0)
                shape.fill?.let { color(it) }
                shape.stroke?.let { color(it); number(shape.strokeWidth) }
                number(shape.steps.size)
                shape.steps.forEach { writeByte(it.ordinal) }
                for (i in shape.points.indices) (shape.points[i] - if (i < 2) 0 else shape.points[i - 2]).let { number((it shl 1) xor (it shr 31)) }
            }
        }
    }.toByteArray()

    companion object {
        const val SIZE = 96
        private const val FILL = 1
        private const val STROKE = 2

        /** 이만큼 벗어난 좌표나 이보다 많은 조각은 그림이 아니다. */
        private const val FARTHEST = 10_000
        private const val MOST = 10_000

        /** 온전하지 않으면 예외. */
        fun read(bytes: ByteArray): WordArt = DataInputStream(bytes.inputStream()).run {
            val shapes = List(count(MOST)) {
                val kinds = readUnsignedByte()
                require(kinds in FILL..FILL + STROKE) { "색이 없음" }
                val fill = if (kinds and FILL != 0) color() else null
                val stroke = if (kinds and STROKE != 0) color() else null
                val width = if (stroke == null) 0 else count(FARTHEST)
                val steps = List(count(MOST)) { requireNotNull(Step.entries.getOrNull(readUnsignedByte())) { "모르는 모양" } }
                require(steps.firstOrNull() == Step.MOVE) { "시작점이 없음" }
                val points = IntArray(steps.sumOf { it.numbers })
                for (i in points.indices) {
                    points[i] = number().let { (it ushr 1) xor -(it and 1) } + if (i < 2) 0 else points[i - 2]
                    require(points[i] in -FARTHEST..FARTHEST) { "칸을 벗어남" }
                }
                Shape(fill, stroke, width, steps, points)
            }
            require(shapes.isNotEmpty() && read() < 0) { "길이가 다름" }
            WordArt(shapes)
        }

        private fun DataOutputStream.color(rgb: Int) { writeByte(rgb shr 16); writeByte(rgb shr 8); writeByte(rgb) }
        private fun DataInputStream.color() = (readUnsignedByte() shl 16) or (readUnsignedByte() shl 8) or readUnsignedByte()

        /** 7비트씩. 작은 수는 한 바이트다. */
        private fun DataOutputStream.number(value: Int) {
            var left = value
            while (left and 0x7F.inv() != 0) { writeByte((left and 0x7F) or 0x80); left = left ushr 7 }
            writeByte(left)
        }

        private fun DataInputStream.number(): Int {
            var value = 0
            for (shift in 0..28 step 7) {
                val part = readUnsignedByte()
                value = value or ((part and 0x7F) shl shift)
                if (part and 0x80 == 0) return value
            }
            throw IllegalArgumentException("너무 큰 수")
        }

        private fun DataInputStream.count(most: Int) = number().also { require(it in 0..most) { "너무 많음" } }
    }
}

/** 그림 이름 → [WordArt.toBytes]. pictures 모듈이 art/pictures를 바꿔 파일 하나로 넘겨준다(:pictures:convertPictures). */
object ArtFile {
    fun write(pictures: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).run {
            writeInt(pictures.size)
            for ((name, art) in pictures.toSortedMap()) { writeUTF(name); writeInt(art.size); write(art) }
        }
    }.toByteArray()

    fun read(bytes: ByteArray): Map<String, ByteArray> = DataInputStream(bytes.inputStream()).run { (0 until readInt()).associate { readUTF() to ByteArray(readInt()).also(::readFully) } }
}
