package io.github.ares_wjd.nihongo.words

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class WordBundleTest {
    private val file = WordFile(Edition.TRIAL, WordOrder(emptyList()).renumber((1..12).map { word(it, TOPICS[it % TOPICS.size]) }), dataVersion = 4, date = "2027-01-02")
    private fun pack(file: WordFile) = WordBundle.open(WordBundle.write(file, emptyList()))
    private fun changed(id: Int, change: (Word) -> Word) = file.copy(words = file.words.map { if (it.id == id) change(it) else it })

    @Test
    fun `앱에 넣는 묶음과 내용이 같고 언제 만들어도 같은 파일이다`() {
        val bytes = WordBundle.write(file, emptyList())
        assertArrayEquals(bytes, WordBundle.write(file, emptyList()))
        val files = WordBundle.unpack(bytes)
        assertEquals(WordPack.FILES.toSet(), files.keys)
        for ((name, content) in WordPack.build(file, emptyList())) assertArrayEquals(name, content, files[name])
        val pack = WordBundle.open(bytes)
        assertEquals(file.words, pack.words)
        assertEquals(listOf(4, LocalDate.of(2027, 1, 2), 12), listOf(pack.dataVersion, pack.date, pack.size))
        val manifest = WordManifest.of(bytes)
        assertEquals(manifest, WordManifest.read(WordManifest.write(manifest)))
        assertEquals("words-4.zip", manifest.file)
    }

    @Test
    fun `깨진 파일과 이상한 안내표는 읽지 않는다`() {
        val bytes = WordBundle.write(file, emptyList())
        for (bad in listOf(ByteArray(0), "<html>".toByteArray(), bytes.copyOf(bytes.size / 2), bytes.copyOf().also { it[bytes.size / 2] = (it[bytes.size / 2] + 1).toByte() })) {
            assertThrows(Exception::class.java) { WordBundle.open(bad).words.forEach { it.word } }
        }
        val good = WordManifest.write(WordManifest.of(bytes))
        assertEquals(4, WordManifest.read(good.replace("{", "{\"나중에 생긴 항목\": [1],")).dataVersion)
        for (bad in listOf("", "[]", "{}", good.replace("\"dataVersion\": 4", "\"dataVersion\": -1"), good.replace("\"words\": 12", "\"words\": -1"), good.replace("2027-01-02", "어제"),
            good.replace(Regex("[0-9a-f]{64}"), "abc"), good.replace(Regex("\"size\": \\d+"), "\"size\": 2000000000"))) assertThrows(bad, Exception::class.java) { WordManifest.read(bad) }
        val unknown = WordPack.build(file, emptyList()).toMutableMap().also { it[WordPack.INDEX] = it.getValue(WordPack.INDEX).copyOf().also { index -> index[3] = 9 } }
        assertThrows(IllegalArgumentException::class.java) { WordPack(unknown::getValue) }
    }

    @Test
    fun `있던 번호와 표기, 정정 수가 그대로여야 바꾼다`() {
        val now = pack(changed(3) { it.copy(corrections = listOf(Correction(1, listOf(CorrectionKind.MEANING)))) })
        val base = changed(3) { it.copy(corrections = listOf(Correction(1, listOf(CorrectionKind.MEANING)))) }
        fun problem(words: List<Word>, edition: Edition = Edition.TRIAL) = WordBundle.problem(now, pack(file.copy(edition = edition, words = words, dataVersion = 5)))
        assertNull(problem(base.words))
        assertNull(problem(base.words + word(13)))
        assertNull(problem(base.words.map { if (it.id == 5) it.copy(meanings = listOf("고친 뜻"), corrections = listOf(Correction(1, listOf(CorrectionKind.MEANING)))) else it }))
        assertEquals("12번이 없음", problem(base.words.dropLast(1)))
        assertEquals("5번의 표기가 다름", problem(base.words.map { if (it.id == 5) it.copy(word = "別") else it }))
        assertEquals("3번의 정정이 줄어듦", problem(file.words))
        assertEquals("시험판과 정식판은 섞지 않음", problem(base.words, Edition.RELEASE))
    }

    @Test
    fun `단어가 바뀌면 번호를 올려야 한다`() {
        fun check(now: WordFile, before: WordFile) = WordCheck.check(now, emptyList(), before).filter { "번호(dataVersion" in it }.size
        assertEquals(0, check(file, file))
        val words = changed(5) { it.copy(synonyms = listOf("비슷한 말")) }
        assertEquals(1, check(words, file))
        assertEquals(1, check(words.copy(dataVersion = 3), file))
        assertEquals(0, check(words.copy(dataVersion = 5), file))
        assertTrue(WordCheck.check(file.copy(date = "어제"), emptyList()).any { "날짜가 이상함" in it })
    }

    @Test
    fun `올려 둔 파일과 안내표를 확인한다`() {
        val bytes = WordBundle.write(file, emptyList())
        val text = WordManifest.write(WordManifest.of(bytes))
        fun check(now: WordFile, manifest: String = text, content: ByteArray? = bytes) = WordCheck.checkPublished(now, emptyList(), manifest) { if (it == "words-4.zip") content else null }
        assertEquals(emptyList<String>(), check(file))
        val next = changed(5) { it.copy(synonyms = listOf("비슷한 말")) }
        assertEquals(emptyList<String>(), check(next.copy(dataVersion = 5))) // 아직 올리지 않은 새 자료
        assertTrue(check(next).single().startsWith("올려 둔 단어가"))
        assertTrue(check(file.copy(dataVersion = 3)).single().startsWith("올려 둔 단어 번호"))
        assertTrue(check(file, content = null).single().startsWith("안내표의 단어 파일이 없음"))
        assertTrue(check(file, content = bytes.copyOf(50)).single().startsWith("받을 단어 파일을 열 수 없음"))
        assertTrue(check(file, manifest = text.replace("\"words\": 12", "\"words\": 13")).single().startsWith("안내표가"))
        assertTrue(check(file, manifest = "{}").single().startsWith("안내표를 읽을 수 없음"))
        // 형식을 올리고 아직 내보내지 않았을 때는 옛 형식의 파일이 온전한지만 본다.
        val old = text.replace("\"format\": ${WordPack.FORMAT}", "\"format\": ${WordPack.FORMAT + 7}")
        assertEquals(emptyList<String>(), check(next, manifest = old))
        assertEquals(1, check(next, manifest = old, content = bytes.copyOf(50)).size)
    }

    @Test
    fun `릴리스 없이 내보낸 단어와도 번호, 표기, 정정을 비교한다`() {
        fun fix(count: Int) = List(count) { Correction(it + 1, listOf(CorrectionKind.MEANING)) }
        // 3번: 7번 단어를 한 번 정정하고 13번을 더해 내보냈다. 태그에는 없다.
        val published = WordBundle.toFile(pack(WordFile(Edition.TRIAL, changed(7) { it.copy(meanings = listOf("고친 뜻"), corrections = fix(1)) }.words + word(13), 3, "2027-02-01")))
        fun check(version: Int = 4, change: (List<Word>) -> List<Word>) = WordCheck.checkAgainstPublished(published, published.copy(dataVersion = version, words = change(published.words)))
        assertEquals(emptyList<String>(), check(3) { it })
        assertEquals(emptyList<String>(), check { it + word(14) })
        assertTrue(check(3) { it + word(14) }.single().contains("번호(dataVersion 3)"))
        // 또 고치면서 정정을 더하지 않음 → 3번으로 다시 배운 사람에게 닿지 않는다.
        assertTrue(check { words -> words.map { if (it.id == 7) it.copy(meanings = listOf("또 고친 뜻")) else it } }.single().contains("뜻 정정이 없음"))
        assertEquals(emptyList<String>(), check { words -> words.map { if (it.id == 7) it.copy(meanings = listOf("또 고친 뜻"), corrections = fix(2)) else it } })
        assertTrue(check { words -> words.map { if (it.id == 7) it.copy(corrections = emptyList()) else it } }.any { "정정 목록이 바뀜" in it })
        // 내보낸 번호를 다른 단어로 바꾸거나 빼면 기록이 엉뚱한 단어에 붙는다. 시험판이어도 안 된다.
        assertTrue(check { words -> words.map { if (it.id == 13) it.copy(word = "別") else it } }.any { "으로 바뀜" in it })
        assertTrue(check { it.dropLast(1) }.any { "없음" in it })
        // 정식판은 번호를 새로 매기고 자료 번호도 0부터 다시 센다.
        assertEquals(emptyList<String>(), WordCheck.checkAgainstPublished(published, file.copy(edition = Edition.RELEASE, dataVersion = 0)))
        assertTrue(WordCheck.check(file.copy(edition = Edition.RELEASE, dataVersion = 0), emptyList(), published).none { "dataVersion" in it || "번호나 날짜" in it })
    }

    @Test
    fun `단어 항목이 바뀌면 형식 번호를 올려야 한다`() {
        // 옛 앱은 모르는 항목이 있는 단어를 읽지 못한다. 아래가 달라졌으면 WordPack.FORMAT을 올리고 목록을 고친다.
        fun names(descriptor: kotlinx.serialization.descriptors.SerialDescriptor) = (0 until descriptor.elementsCount).joinToString(" ") { descriptor.getElementName(it) }
        assertEquals(
            listOf(
                "형식 2", "id order word kana meanings synonyms pos topic importance example readingNote otherReadings polite cognate image hidden corrections",
                "ja ko start length source chunks", "start length kana ko base", "word kana ko", "number kinds", "ja kana ko",
                "NOUN PRONOUN NUMERAL VERB_GODAN VERB_ICHIDAN VERB_IRREGULAR ADJECTIVE_I ADJECTIVE_NA ADVERB PRENOUN EXPRESSION",
            ),
            listOf("형식 ${WordPack.FORMAT}") + listOf(Word.serializer(), Example.serializer(), ExamplePart.serializer(), BaseForm.serializer(), Correction.serializer(), WordForm.serializer(), PartOfSpeech.serializer()).map { names(it.descriptor) },
        )
        assertEquals(11, TOPICS.size)
    }

    @Test
    fun `저장소에 올려 둔 단어를 열 수 있다`() {
        val dist = File("dist")
        val manifest = WordManifest.read(dist.resolve(WordManifest.NAME).readText())
        assertEquals(manifest.words, WordBundle.open(dist.resolve(manifest.file).readBytes()).size)
    }
}
