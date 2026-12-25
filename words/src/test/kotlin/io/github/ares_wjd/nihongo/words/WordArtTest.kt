package io.github.ares_wjd.nihongo.words

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 단어 묶음에 든 그림. */
class WordArtTest {
    /** [seed]마다 다른 그림 */
    private fun art(seed: Int) = WordArt(
        listOf(
            WordArt.Shape(0x3F86D1, 0x2B3338, 24, listOf(WordArt.Step.MOVE, WordArt.Step.LINE, WordArt.Step.CUBIC, WordArt.Step.CLOSE), intArrayOf(100 + seed, 100, 900, 5, -12, 300, 0, 960, 480, 481)),
            WordArt.Shape(null, 0xFFFFFF, 41, listOf(WordArt.Step.MOVE, WordArt.Step.QUAD), intArrayOf(1, 2, 3, 4, 5, seed)),
        ),
    ).toBytes()

    private val pictures = mapOf("pic_a" to art(1), "pic_b" to art(2), "pic_unused" to art(3))
    private fun file(vararg images: String?, version: Int = 4) = WordFile(Edition.TRIAL, images.mapIndexed { i, image -> word(i + 1, TOPICS[i % TOPICS.size]).copy(image = image) }, version, "2027-01-02")

    @Test
    fun `적은 대로 읽는다`() {
        val shapes = WordArt.read(art(7)).shapes
        assertEquals(2, shapes.size)
        assertEquals(listOf<Int?>(0x3F86D1, 0x2B3338, 24), shapes[0].run { listOf(fill, stroke, strokeWidth) })
        assertEquals(listOf(107, 100, 900, 5, -12, 300, 0, 960, 480, 481), shapes[0].points.toList())
        assertEquals(listOf(null, 0xFFFFFF, 41), shapes[1].run { listOf(fill, stroke, strokeWidth) })
        assertEquals(listOf(WordArt.Step.MOVE, WordArt.Step.QUAD), shapes[1].steps)
        // 넓은 좌표도 그대로
        val wide = WordArt(listOf(WordArt.Shape(1, null, 0, listOf(WordArt.Step.MOVE, WordArt.Step.LINE), intArrayOf(-10_000, 10_000, 10_000, -10_000))))
        assertEquals(listOf(-10_000, 10_000, 10_000, -10_000), WordArt.read(wide.toBytes()).shapes.single().points.toList())
    }

    @Test
    fun `망가진 그림은 멈추거나 끝없이 읽지 않고 예외가 된다`() {
        val good = art(1)
        for (length in 0 until good.size) assertThrows(Exception::class.java) { WordArt.read(good.copyOf(length)) }
        assertThrows(Exception::class.java) { WordArt.read(good + 0) }
        assertThrows(Exception::class.java) { WordArt.read(byteArrayOf(0)) }
        assertThrows(Exception::class.java) { WordArt.read(ByteArray(40) { -1 }) }
        // 한 바이트씩 바꿔도 그림이 되거나 예외가 될 뿐이다.
        for (at in good.indices) for (value in listOf(0, 1, 3, 127, -128, -1)) runCatching { WordArt.read(good.copyOf().also { it[at] = value.toByte() }) }.exceptionOrNull()?.let { assertTrue("$it", it !is Error) }
    }

    @Test
    fun `같은 그림을 쓰는 단어가 여럿이어도 한 번만 담고, 쓰지 않는 그림은 담지 않는다`() {
        val file = file("pic_a", null, "pic_b", "pic_a")
        val files = WordPack.build(file, emptyList(), pictures)
        assertEquals(pictures.getValue("pic_a").size + pictures.getValue("pic_b").size, files.getValue(WordPack.PICTURES).size)
        val pack = WordBundle.open(WordBundle.write(file, emptyList(), pictures))
        assertEquals(2, pack.pictureCount)
        assertArrayEquals(pictures["pic_a"], pack.pictureBytes(1))
        assertArrayEquals(pictures["pic_a"], pack.pictureBytes(4))
        assertArrayEquals(pictures["pic_b"], pack.pictureBytes(3))
        assertNull(pack.pictureBytes(2))
        assertNull(pack.picture(99))
        assertEquals(file.words, pack.words)
    }

    @Test
    fun `열 때는 그림 파일을 읽지 않고, 볼 때 그 그림만 읽는다`() {
        val files = WordPack.build(file("pic_a", "pic_b"), emptyList(), pictures)
        val asked = mutableListOf<String>()
        val pack = WordPack(object : WordFiles {
            override fun read(name: String) = files.getValue(name).also { asked += name }
            override fun read(name: String, from: Int, length: Int) = files.getValue(name).inputStream().readPart(from, length).also { asked += "$name $from $length" }
        })
        pack.warmUp()
        pack.words.forEach { it.word }
        assertTrue("$asked", asked.none { it.startsWith(WordPack.PICTURES) })
        assertNotNull(pack.picture(2))
        assertEquals("${WordPack.PICTURES} ${pictures.getValue("pic_a").size} ${pictures.getValue("pic_b").size}", asked.last())
    }

    @Test
    fun `파일로 열어도 같고, 그림이 망가졌으면 그 그림만 없다`() {
        val path = File.createTempFile("words", ".zip")
        path.writeBytes(WordBundle.write(file("pic_a", "pic_b"), emptyList(), pictures))
        WordBundle.open(path).use { opened ->
            assertArrayEquals(pictures["pic_a"], opened.pack.pictureBytes(1))
            assertArrayEquals(pictures["pic_b"], opened.pack.pictureBytes(2))
            assertEquals("語2", opened.pack[2]!!.word.takeLast(2))
        }
        val broken = pictures + ("pic_a" to ByteArray(30) { 9 })
        path.writeBytes(WordBundle.write(file("pic_a", "pic_b"), emptyList(), broken))
        WordBundle.open(path).use { opened ->
            assertNull(opened.pack.picture(1))
            assertNotNull(opened.pack.picture(2))
            assertEquals(2, opened.pack.words.count { it.word.isNotEmpty() })
            // 이런 묶음은 받지 않는다.
            assertThrows(Exception::class.java) { WordBundle.problem(WordPack.of(file(null, null).words), opened.pack) }
        }
        path.writeBytes(ByteArray(100))
        assertThrows(Exception::class.java) { WordBundle.open(path) }
        path.delete()
    }

    @Test
    fun `그림만 더하거나 바꿔도 번호를 올려야 하고, 정정은 필요 없다`() {
        fun check(now: WordFile, before: WordFile, art: Map<String, ByteArray> = pictures, beforeArt: Map<String, ByteArray>? = pictures) =
            WordCheck.check(now, emptyList(), before, art, beforeArt).filter { "번호(dataVersion" in it || "정정" in it }
        val before = file("pic_a", null)
        assertEquals(emptyList<String>(), check(before, before))
        assertEquals(1, check(file("pic_a", "pic_b"), before).size) // 그림을 더함
        assertEquals(emptyList<String>(), check(file("pic_a", "pic_b", version = 5), before))
        // 이름은 그대로 두고 그림만 고침
        val redrawn = pictures + ("pic_a" to art(9))
        assertTrue(check(before, before, art = redrawn).single().contains("그림이 바뀌었는데"))
        assertEquals(emptyList<String>(), check(before.copy(dataVersion = 5), before, art = redrawn))
        // 이미 내보낸 단어와도 비교한다.
        val published = WordBundle.open(WordBundle.write(before, emptyList(), pictures))
        fun published(now: WordFile, art: Map<String, ByteArray>) = WordCheck.checkAgainstPublished(WordBundle.toFile(published), now, art, WordBundle.artOf(published))
        assertEquals(emptyList<String>(), published(before, pictures))
        assertTrue(published(before, redrawn).single().contains("그림이 바뀌었는데"))
        assertEquals(emptyList<String>(), published(before.copy(dataVersion = 5), redrawn))
        // 올려 둔 파일이 같은 번호인데 그림이 다르면
        val bytes = WordBundle.write(before, emptyList(), pictures)
        val text = WordManifest.write(WordManifest.of(bytes))
        assertEquals(emptyList<String>(), WordCheck.checkPublished(before, emptyList(), text, pictures) { bytes })
        assertEquals(1, WordCheck.checkPublished(before, emptyList(), text, redrawn) { bytes }.size)
    }

    @Test
    fun `그림이 없던 형식으로 내보낸 단어와도 비교할 수 있다`() {
        val old = WordBundle.open(File("../app/src/test/resources/released/words-0.5.2.zip").readBytes())
        assertEquals(listOf(1, 2, 200, 0), listOf(old.format, old.dataVersion, old.size, old.pictureCount))
        val trial = WordBundle.toFile(old)
        val next = trial.copy(dataVersion = 3)
        assertEquals(emptyList<String>(), WordCheck.checkAgainstPublished(trial, next))
        assertTrue(WordCheck.checkAgainstPublished(trial, next.copy(words = next.words.drop(1))).any { "없음" in it })
        // 정식판은 번호를 새로 매겼으므로 시험판과 견주지 않는다.
        assertEquals(emptyList<String>(), WordCheck.checkAgainstPublished(trial, WordJson.readWords(File("data/words.json").readText())))
    }
}
