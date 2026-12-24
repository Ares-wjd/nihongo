package io.github.ares_wjd.nihongo.pictures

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
    val drawables = root.resolve("app/src/main/res/drawable")
    val colors = root.resolve("app/src/main/res/values/picture_colors.xml")
    val sheet = root.resolve("docs/pictures.png")
    private val wordFile = root.resolve("app/src/main/assets/words/words.json")

    fun words(): List<Word> = WordJson.readWords(wordFile.readText()).words
    fun svgs(): List<File> = pictures(sources, "svg")
    fun xmls(): List<File> = pictures(drawables, "xml")

    private fun pictures(folder: File, extension: String) =
        folder.listFiles().orEmpty().filter { it.name.startsWith("pic_") && it.extension == extension }.sortedBy { it.name }

    fun colorsXml() = Palette.entries.joinToString(
        separator = "\n",
        prefix = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!-- 단어 그림에 쓰는 색. pictures 모듈의 Palette에서 만든다. -->\n<resources>\n",
        postfix = "\n</resources>\n",
    ) { "    <color name=\"${it.resource}\">#${it.hex}</color>" }

    /** 크기를 맞추고 앱에 넣을 파일로 바꾼다. */
    fun build() {
        drawables.mkdirs()
        colors.writeText(colorsXml())
        for (svg in svgs()) {
            val before = Picture.read(svg)
            val after = Canvas.fit(before)
            if (after !== before) svg.writeText(after.toSvg())
            drawables.resolve("${svg.nameWithoutExtension}.xml").writeText(Picture.read(svg).toVectorDrawable())
        }
    }

    fun problems(): List<String> = buildList {
        for (svg in svgs()) {
            val name = svg.nameWithoutExtension
            val picture = runCatching { Picture.read(svg) }.getOrElse { add("$name: ${it.message}"); null } ?: continue
            Canvas.problems(picture).forEach { add("$name: $it") }
            val xml = drawables.resolve("$name.xml")
            if (!xml.exists() || xml.readText() != picture.toVectorDrawable()) add("$name: 앱에 넣을 파일이 원본과 다름. ./gradlew :pictures:buildPictures 를 실행할 것")
        }
        if (!colors.exists() || colors.readText() != colorsXml()) add("색 파일이 다름. ./gradlew :pictures:buildPictures 를 실행할 것")
        addAll(pairProblems(words(), svgs().map { it.nameWithoutExtension }, xmls().map { it.nameWithoutExtension }))
    }

    /** 뜻과 함께 밝은 판과 어두운 판에 모은다. */
    fun drawSheet() {
        val entries = words().filter { it.image != null }.sortedBy { it.id }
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
            entries.forEachIndexed { i, word ->
                val x = side * width + i % columns * cell
                val y = i / columns * (cell + 14)
                val saved = g.transform
                g.translate(x + 15.0, y + 8.0)
                g.scale(1.25, 1.25)
                g.draw(Picture.read(sources.resolve("${word.image}.svg")))
                g.transform = saved
                g.color = if (side == 0) Color(0x2B3338) else Color(0xE6EBEE)
                g.font = Font(Font.SANS_SERIF, Font.PLAIN, 14)
                val label = "${word.word} ${word.meanings.first().substringBefore('(')}"
                g.drawString(label, x + (cell - g.fontMetrics.stringWidth(label)) / 2, y + cell - 4)
            }
        }
        g.dispose()
        ImageIO.write(image, "png", sheet)
    }

    companion object {
        /** 단어 파일의 그림 이름과 그림 파일이 서로 빠짐없이 짝인지, 이름이 읽는 법의 로마자인지. */
        fun pairProblems(words: List<Word>, svgs: List<String>, xmls: List<String>): List<String> = buildList {
            val named = words.filter { it.image != null }
            val names = named.map { it.image!! }
            names.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { add("$it: 두 단어가 같은 그림을 씀") }
            (names - svgs.toSet()).forEach { add("$it: 단어 파일에 있지만 원본 그림이 없음") }
            (svgs - names.toSet()).forEach { add("$it: 원본 그림이 있지만 단어 파일에 없음") }
            (names - xmls.toSet()).forEach { add("$it: 앱에 넣을 그림이 없음") }
            (xmls - names.toSet()).forEach { add("$it: 앱에 그림이 있지만 단어 파일에 없음") }
            for (word in named) {
                val base = "pic_${Romaji.of(word.kana)}"
                if (!Regex("$base(_[2-9])?").matches(word.image!!)) add("${word.image}: ${word.word}의 이름은 $base 여야 함")
            }
        }
    }
}

/** 사용법: build | check | sheet <저장소 폴더> */
fun main(args: Array<String>) {
    val files = PictureFiles(File(args[1]))
    when (args[0]) {
        "build" -> files.build()
        "sheet" -> files.drawSheet()
        "check" -> {
            val problems = files.problems()
            problems.forEach { System.err.println("틀림: $it") }
            if (problems.isNotEmpty()) exitProcess(1)
            println("그림 ${files.svgs().size}개 검사 통과")
        }
        else -> error("모르는 명령: ${args[0]}")
    }
}
