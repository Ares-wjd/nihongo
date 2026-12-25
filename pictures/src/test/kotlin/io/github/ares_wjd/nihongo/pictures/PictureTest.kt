package io.github.ares_wjd.nihongo.pictures

import io.github.ares_wjd.nihongo.words.Example
import io.github.ares_wjd.nihongo.words.ExampleSource
import io.github.ares_wjd.nihongo.words.PartOfSpeech
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.geom.PathIterator
import java.io.File

class PictureTest {
    private fun picture(vararg paths: String): Picture {
        val file = File.createTempFile("pic", ".svg").apply { deleteOnExit() }
        file.writeText("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96">${paths.joinToString("")}</svg>""")
        return Picture.read(file)
    }

    private fun square(left: Int, side: Int, color: String) = """<path d="M$left ${left}h${side}v${side}h-${side}Z" fill="$color"/>"""

    private fun assertProblem(text: String, problems: List<String>) = assertTrue("$problems", problems.any { text in it })

    @Test
    fun `크기와 위치를 맞춘다`() {
        val small = picture(square(2, 20, "#3F86D1"))
        assertProblem("크기가 다름", Canvas.problems(small))
        assertProblem("한가운데가 아님", Canvas.problems(small))
        val fitted = Canvas.fit(small)
        assertEquals(emptyList<String>(), Canvas.problems(fitted))
        assertEquals(58.0, Canvas.measure(fitted).side, 0.3)
        assertSame(fitted, Canvas.fit(fitted)) // 이미 맞으면 그대로

        // 긴 그림은 긴 변 84가 먼저 걸린다.
        val long = Canvas.fit(picture("""<path d="M10 40h60v6h-60Z" fill="#3F86D1"/>"""))
        assertEquals(84.0, Canvas.measure(long).longSide, 0.3)
        assertEquals(emptyList<String>(), Canvas.problems(long))
    }

    @Test
    fun `안쪽 전용 색이 배경에 닿으면 잡는다`() {
        assertProblem("WHITE이 배경에 닿음", Canvas.problems(picture(square(19, 58, "#FFFFFF"))))
        assertEquals(emptyList<String>(), Canvas.problems(picture(square(19, 58, "#3F86D1"), square(30, 20, "#FFFFFF"))))
        assertProblem("닿음", Canvas.problems(picture(square(19, 58, "#3F86D1"), square(19, 20, "#FFD35C"))))
    }

    @Test
    fun `정하지 않은 색과 요소, 속성을 막는다`() {
        assertThrows(IllegalArgumentException::class.java) { picture(square(19, 58, "#123456")) }
        assertThrows(IllegalArgumentException::class.java) { picture("""<circle cx="9" cy="9" r="9" fill="#3F86D1"/>""") }
        assertThrows(IllegalArgumentException::class.java) { picture("""<path d="M1 1h9v9Z" fill="#3F86D1" opacity="0.5"/>""") }
        assertThrows(IllegalArgumentException::class.java) { picture("""<path d="M1 1h9v9Z"/>""") }
    }

    @Test
    fun `바깥용 색은 두 판에서 대비가 2 대 1 이상`() {
        for (color in Palette.entries.filter { !it.inner }) for (board in listOf(Palette.LIGHT_BOARD, Palette.DARK_BOARD)) {
            val contrast = Palette.contrast(color.rgb, board)
            assertTrue("$color $contrast", contrast >= 2.0)
        }
    }

    @Test
    fun `path를 읽는다`() {
        // 원: 호 두 개
        val circle = SvgPath.parse("M10 20a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z").bounds2D
        assertEquals(10.0, circle.minX, 0.01); assertEquals(30.0, circle.maxX, 0.01)
        assertEquals(10.0, circle.minY, 0.3); assertEquals(30.0, circle.maxY, 0.3)
        // 붙여 쓴 수, 상대 좌표, H V, 이어지는 좌표
        fun ends(d: String) = buildList {
            val c = DoubleArray(6)
            val i = SvgPath.parse(d).getPathIterator(null)
            while (!i.isDone) { if (i.currentSegment(c) == PathIterator.SEG_LINETO) add(c[0] to c[1]); i.next() }
        }
        assertEquals(listOf(5.5 to 3.0, 5.5 to 7.0, 1.0 to -2.0), ends("M1 3H5.5v4L1-2"))
        assertEquals(listOf(3.0 to 4.0, 5.0 to 7.0), ends("m1 2 2 2 2 3"))
        assertThrows(IllegalArgumentException::class.java) { SvgPath.parse("M0 0 X5") }
    }

    @Test
    fun `묶음에 넣을 모양은 원본의 점과 색 그대로다`() {
        val art = WordArt.read(picture("""<path d="M10 10.04L20.06 20" stroke="#2B3338" stroke-width="2.4"/>""", """<path d="M1 2Q3 4 5 6C7 8 9 10 11 12Z" fill="#3F86D1"/>""").toArt().toBytes())
        val (line, area) = art.shapes
        assertEquals(listOf(null, 0x2B3338, 24), listOf(line.fill, line.stroke, line.strokeWidth))
        assertEquals(listOf(100, 100, 201, 200), line.points.toList())
        assertEquals(listOf(0x3F86D1, null), listOf(area.fill, area.stroke))
        assertEquals(listOf(WordArt.Step.MOVE, WordArt.Step.QUAD, WordArt.Step.CUBIC, WordArt.Step.CLOSE), area.steps)
        assertEquals((1..12).map { it * 10 }, area.points.toList())
    }

    @Test
    fun `원본 그림은 모두 바뀌고, 이전 배포의 그림은 못 읽으면 뺀다`() {
        val sources = File("../art/pictures")
        assertEquals(PictureFiles.svgsIn(sources).map { it.nameWithoutExtension }.toSet(), PictureFiles.convert(sources).onEach { WordArt.read(it.value) }.keys)
        val folder = kotlin.io.path.createTempDirectory().toFile()
        fun svg(name: String, color: String) = folder.resolve("$name.svg").writeText("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96">${square(19, 58, color)}</svg>""")
        svg("pic_a", "#3F86D1"); svg("pic_b", "#123456") // 지금은 쓰지 않는 색
        assertEquals(setOf("pic_a"), PictureFiles.convert(folder, skipBroken = true).keys)
        assertThrows(IllegalArgumentException::class.java) { PictureFiles.convert(folder) }
        folder.deleteRecursively()
    }

    @Test
    fun `나눠서 동시에 검사해도 하나도 빠뜨리지 않고 차례대로 알린다`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        fun svg(i: Int, body: String) = folder.resolve("pic_%03d.svg".format(i)).writeText("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96">$body</svg>""")
        for (i in 0 until 60) svg(i, when (i % 5) { 1 -> square(2, 20, "#3F86D1"); 2 -> square(19, 58, "#123456"); 3 -> "<text/>"; else -> square(19, 58, "#3F86D1") })
        val svgs = PictureFiles.svgsIn(folder)
        val seen = java.util.concurrent.ConcurrentLinkedQueue<File>()
        val problems = PictureFiles.pictureProblems(svgs) { seen += it; Canvas.problems(Picture.read(it)) }
        assertEquals(svgs, seen.sorted()) // 저마다 한 번씩
        // 하나씩 차례로 본 것과 같다.
        assertEquals(svgs.flatMap { PictureFiles.pictureProblems(listOf(it)) }, problems)
        assertEquals((0 until 60).filter { it % 5 in 1..3 }.map { "pic_%03d".format(it) }, problems.map { it.substringBefore(':') }.distinct())
        // 메모리가 모자라는 것 같은 오류도 통과로 치지 않는다.
        assertEquals(60, PictureFiles.pictureProblems(svgs) { throw OutOfMemoryError() }.size)
        folder.deleteRecursively()
    }

    @Test
    fun `단어와 그림의 짝`() {
        fun word(id: Int, kana: String, image: String?) = Word(
            id, id, "語$id", kana, listOf("뜻$id"), pos = PartOfSpeech.NOUN, topic = "생활", importance = 3, example = Example("語", "뜻", 0, 1, ExampleSource.Own), image = image,
        )
        val words = listOf(word(1, "はし", "pic_hashi"), word(2, "はし", "pic_bridge_2"), word(3, "いぬ", null))
        val names = listOf("pic_hashi", "pic_bridge_2") // 이름은 읽는 법과 달라도 된다.
        assertEquals(emptyList<String>(), PictureFiles.pairProblems(words, names))
        assertEquals(emptyList<String>(), PictureFiles.pairProblems(words + word(4, "ぼく", "pic_hashi"), names)) // 같은 그림을 써도 된다.
        assertProblem("원본 그림이 없음", PictureFiles.pairProblems(words, names.take(1)))
        assertProblem("단어 파일에 없음", PictureFiles.pairProblems(words, names + "pic_inu"))
        assertProblem("이름이 겹침", PictureFiles.pairProblems(words, names + "pic_Hashi"))
        for (name in listOf("inu", "pic_犬", "pic_Inu", "pic_i nu")) assertProblem("이름은 pic_와", PictureFiles.pairProblems(words + word(5, "いぬ", name), names + name))
    }
}
