package io.github.ares_wjd.nihongo.words

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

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
        for (size in listOf(1, 2, 500)) {
            val files = WordPack.build(file, emptyList(), pictures, size)
            val pack = WordPack(WordFiles.of(files))
            val drawn = pack.manifest.of(ChunkKind.PICTURES).sumOf { WordBundle.unpack(files.getValue(it.file).inputStream()).readBytes().size - 4 }
            assertEquals(pictures.getValue("pic_a").size + pictures.getValue("pic_b").size + 2 * 8, drawn)
            assertEquals(2, pack.pictureCount)
            assertArrayEquals(pictures["pic_a"], pack.pictureBytes(1))
            assertArrayEquals(pictures["pic_a"], pack.pictureBytes(4))
            assertArrayEquals(pictures["pic_b"], pack.pictureBytes(3))
            assertNull(pack.pictureBytes(2))
            assertNull(pack.picture(99))
            assertEquals(file.words, pack.words)
        }
    }

    @Test
    fun `열 때는 그림을 읽지 않고, 볼 때 그 조각만 읽는다`() {
        val files = WordPack.build(file("pic_a", null, "pic_b"), emptyList(), pictures, 2)
        val asked = mutableListOf<String>()
        val pack = WordPack { name -> files.getValue(name).inputStream().also { asked += name.substringBeforeLast('-') } }
        assertEquals(listOf(WordManifest.NAME, "words-00001", "words-00003", "groups-00001"), asked)
        asked.clear()
        pack[3]
        assertEquals(listOf("words-00003"), asked) // 단어도 그 조각만 읽는다.
        pack.warmUp()
        pack.words.forEach { it.word }
        assertEquals(listOf("words-00003", "words-00001"), asked)
        asked.clear()
        repeat(3) { assertNotNull(pack.picture(3)) }
        assertEquals(listOf("pictures-00003"), asked)
    }

    @Test
    fun `그림이 망가졌으면 그 그림만 없고, 이런 묶음은 받지 않는다`() {
        val pack = WordPack.of(file("pic_a", "pic_b").words, art = pictures + ("pic_a" to ByteArray(30) { 9 }))
        assertNull(pack.picture(1))
        assertNotNull(pack.picture(2))
        assertEquals(2, pack.words.count { it.word.isNotEmpty() })
        assertThrows(Exception::class.java) { WordBundle.problem(WordPack.of(file(null, null).words), pack) }
        // 단어가 가리키는 그림이 조각에 없는 것
        val files = WordPack.build(file("pic_a", "pic_b"), emptyList(), pictures, 1)
        val manifest = WordPack(WordFiles.of(files)).manifest
        val less = WordPack(WordFiles.of(files + (WordManifest.NAME to WordManifest.write(manifest.copy(chunks = manifest.chunks.filter { it.kind != ChunkKind.PICTURES || it.first != 2 })).toByteArray())))
        assertNotNull(less.picture(1))
        assertNull(less.picture(2))
        assertThrows(Exception::class.java) { WordBundle.problem(less, less) }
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
        val published = WordPack.of(before.words, dataVersion = before.dataVersion, date = before.date, art = pictures)
        fun published(now: WordFile, art: Map<String, ByteArray>) = WordCheck.checkAgainstPublished(WordBundle.toFile(published), now, art, WordBundle.artOf(published))
        assertEquals(emptyList<String>(), published(before, pictures))
        assertTrue(published(before, redrawn).single().contains("그림이 바뀌었는데"))
        assertEquals(emptyList<String>(), published(before.copy(dataVersion = 5), redrawn))
        // 올려 둔 파일이 같은 번호인데 그림이 다르면
        val files = WordPack.build(before, emptyList(), pictures)
        val text = files.getValue(WordManifest.NAME).decodeToString()
        assertEquals(emptyList<String>(), WordCheck.checkPublished(before, emptyList(), text, pictures, files::get))
        assertEquals(1, WordCheck.checkPublished(before, emptyList(), text, redrawn, files::get).size)
    }
}
