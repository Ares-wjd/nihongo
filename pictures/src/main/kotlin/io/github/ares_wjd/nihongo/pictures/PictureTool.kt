package io.github.ares_wjd.nihongo.pictures

import io.github.ares_wjd.nihongo.words.ArtFile
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordJson
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

/** 저장소의 그림 파일들. */
class PictureFiles(root: File) {
    val sources = root.resolve("art/pictures")
    val sheet = root.resolve("docs/pictures.png")
    private val wordFile = root.resolve("words/data/words.json")

    fun words(): List<Word> = WordJson.readWords(wordFile.readText()).words
    fun svgs(): List<File> = svgsIn(sources)

    /** 크기를 맞춘다. */
    fun fit() {
        for (svg in svgs()) {
            val before = Picture.read(svg)
            val after = Canvas.fit(before)
            if (after !== before) svg.writeText(after.toSvg())
        }
    }

    fun problems(): List<String> = svgs().let { svgs -> pictureProblems(svgs) + pairProblems(words(), svgs.map { it.nameWithoutExtension }) }

    /** 뜻과 함께 밝은 판과 어두운 판에 모은다. */
    fun drawSheet() {
        // 그림 하나를 여러 단어가 쓰면 한 번만 그리고 이름을 나란히 적는다.
        val entries = words().filter { it.image != null }.sortedBy { it.id }.groupBy { it.image!! }.toList()
        val columns = 6
        val cell = 150
        val rows = (entries.size + columns - 1) / columns
        val width = columns * cell
        val height = rows * (cell + 14)
        val image = BufferedImage(width * 2, height, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        for ((side, board) in listOf(Palette.LIGHT_BOARD, Palette.DARK_BOARD).withIndex()) {
            g.color = Color(board)
            g.fillRect(side * width, 0, width, height)
            entries.forEachIndexed { i, (image, words) ->
                val x = side * width + i % columns * cell
                val y = i / columns * (cell + 14)
                val saved = g.transform
                g.translate(x + 15.0, y + 8.0)
                g.scale(1.25, 1.25)
                g.draw(Picture.read(sources.resolve("$image.svg")))
                g.transform = saved
                g.color = if (side == 0) Color(0x2B3338) else Color(0xE6EBEE)
                g.font = Font(Font.SANS_SERIF, Font.PLAIN, 14)
                val label = words.joinToString(", ") { "${it.word} ${it.meanings.first().substringBefore('(')}" }
                // 한 그림을 함께 쓰는 단어들은 이름이 길어 칸을 넘으면 글자를 줄인다.
                val font = g.font
                val wide = g.fontMetrics.stringWidth(label)
                if (wide > cell) g.font = font.deriveFont(font.size2D * cell / wide)
                g.drawString(label, x + (cell - g.fontMetrics.stringWidth(label)) / 2, y + cell - 4)
            }
        }
        g.dispose()
        ImageIO.write(image, "png", sheet)
    }

    companion object {
        private val NAME = "pic_[a-z0-9_]+".toRegex()

        fun svgsIn(folder: File): List<File> = folder.listFiles().orEmpty().filter { it.extension == "svg" }.sortedBy { it.name }

        /** 그림을 코어 수만큼 나눠 동시에 하나씩 모두 본다. 결과는 [svgs]의 순서대로다. [check]에서 난 예외도 그 그림의 문제로 적어 빠뜨리지 않는다. */
        fun pictureProblems(svgs: List<File>, check: (File) -> List<String> = { Canvas.problems(Picture.read(it)) }): List<String> {
            val results = svgs.parallelStream().map { svg -> runCatching { check(svg) }.getOrElse { listOf("${it.message ?: it}") }.map { "${svg.nameWithoutExtension}: $it" } }.toList()
            kotlin.check(results.size == svgs.size) { "그림 ${svgs.size}개 중 ${results.size}개만 검사함" }
            return results.flatten()
        }

        /** 단어 묶음에 넣을 모양으로 바꾼다. [skipBroken]이면 읽을 수 없는 그림은 뺀다(지금은 쓰지 않는 색이 든 이전 배포의 그림). */
        fun convert(folder: File, skipBroken: Boolean = false): Map<String, ByteArray> = svgsIn(folder).mapNotNull { svg ->
            val art = runCatching { Picture.read(svg).toArt().toBytes() }.getOrElse { if (skipBroken) null else throw IllegalArgumentException("${svg.name}: ${it.message}", it) }
            art?.let { svg.nameWithoutExtension to it }
        }.toMap()

        /** 단어 파일의 그림 이름과 그림 파일이 서로 빠짐없이 짝인지. 여러 단어가 같은 그림을 써도 된다. */
        fun pairProblems(words: List<Word>, svgs: List<String>): List<String> = buildList {
            val names = words.mapNotNull { it.image }.distinct()
            svgs.filterNot(NAME::matches).forEach { add("$it: 이름은 pic_와 영문 소문자, 숫자, _만 씀") }
            svgs.groupBy { it.lowercase() }.values.filter { it.size > 1 }.forEach { add("${it.joinToString()}: 이름이 겹침") }
            (names - svgs.toSet()).forEach { add("$it: 단어 파일에 있지만 원본 그림이 없음") }
            (svgs - names.toSet()).forEach { add("$it: 원본 그림이 있지만 단어 파일에 없음") }
        }
    }
}

/** 사용법: fit | check | sheet <저장소 폴더>, convert | convertPrevious <그림 폴더> <결과 파일> */
fun main(args: Array<String>) {
    val folder = File(args[1])
    when (args[0]) {
        "fit" -> PictureFiles(folder).fit()
        "sheet" -> PictureFiles(folder).drawSheet()
        "convert", "convertPrevious" -> File(args[2]).run {
            parentFile.mkdirs()
            writeBytes(ArtFile.write(PictureFiles.convert(folder, skipBroken = args[0] == "convertPrevious")))
        }
        "check" -> {
            val files = PictureFiles(folder)
            val problems = files.problems()
            problems.forEach { System.err.println("틀림: $it") }
            if (problems.isNotEmpty()) exitProcess(1)
            println("그림 ${files.svgs().size}개 검사 통과")
        }
        else -> error("모르는 명령: ${args[0]}")
    }
}
