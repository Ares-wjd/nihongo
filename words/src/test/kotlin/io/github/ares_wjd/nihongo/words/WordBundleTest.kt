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
    private val file = WordFile(Edition.TRIAL, (1..12).map { word(it, TOPICS[it % TOPICS.size]) }, dataVersion = 4, date = "2027-01-02")
    private fun build(file: WordFile, art: Map<String, ByteArray> = emptyMap(), chunkWords: Int = 5) = WordPack.build(file, emptyList(), art, chunkWords)
    private fun pack(file: WordFile) = WordPack(WordFiles.of(build(file)))
    private fun manifest(files: Map<String, ByteArray>) = files.getValue(WordManifest.NAME).decodeToString()

    /** 조각의 이름에서 해시를 뺀 것 → 이름 */
    private fun chunks(file: WordFile, art: Map<String, ByteArray> = emptyMap()) = (build(file, art).keys - WordManifest.NAME).associateBy { it.substringBeforeLast('-') }
    private fun changed(id: Int, change: (Word) -> Word) = file.copy(words = file.words.map { if (it.id == id) change(it) else it })

    @Test
    fun `언제 만들어도 같은 파일이고, 적은 대로 읽힌다`() {
        val files = build(file)
        val again = build(file.copy(words = file.words.shuffled(kotlin.random.Random(3))))
        assertEquals(files.keys, again.keys)
        for ((name, content) in files) assertArrayEquals(name, content, again[name])
        assertEquals(listOf("groups-00001", "words-00001", "words-00006", "words-00011"), chunks(file).keys.toList())
        val pack = pack(file)
        assertEquals(file.words, pack.words)
        assertEquals(listOf(4, LocalDate.of(2027, 1, 2), 12), listOf(pack.dataVersion, pack.date, pack.size))
        val manifest = WordManifest.read(manifest(files))
        assertEquals(manifest, WordManifest.read(WordManifest.write(manifest)))
        for (chunk in manifest.chunks) assertNull(WordBundle.problem(chunk, files.getValue(chunk.file)))
        // 조각이 나뉜 곳과 상관없이 찾아진다.
        for (size in listOf(1, 5, 12, 500)) {
            val other = WordPack(WordFiles.of(build(file, chunkWords = size)))
            assertEquals(file.words, other.words)
            for (word in file.words) assertEquals(pack.search(word.word), other.search(word.word))
            for (word in file.words) assertEquals(listOf(word.id), other.idsByAnswer(MeaningText.normalize(word.meanings.first())))
        }
    }

    @Test
    fun `조각의 해시는 압축한 모양이 아니라 내용으로 정한다`() {
        val files = build(file)
        val chunk = WordManifest.read(manifest(files)).of(ChunkKind.WORDS).first()
        val content = WordBundle.unpack(files.getValue(chunk.file).inputStream()).readBytes()
        assertEquals(WordBundle.sha256(content), chunk.sha256)
        // 압축 프로그램이 다르면 바이트가 달라도 같은 조각이다.
        val loose = java.io.ByteArrayOutputStream().also { out -> java.util.zip.DeflaterOutputStream(out, java.util.zip.Deflater(1)).use { it.write(content) } }.toByteArray()
        assertTrue(!loose.contentEquals(files.getValue(chunk.file)))
        assertNull(WordBundle.problem(chunk.copy(size = loose.size), loose))
        assertEquals("크기가 다름", WordBundle.problem(chunk, loose))
        val other = WordBundle.pack(content + 1)
        assertEquals("해시가 다름", WordBundle.problem(chunk.copy(size = other.size), other))
    }

    @Test
    fun `뒤에 단어를 붙이면 앞 조각은 그대로고, 하나를 고치면 그 조각만 바뀐다`() {
        fun picture(seed: Int) = WordArt(listOf(WordArt.Shape(1, null, 0, listOf(WordArt.Step.MOVE, WordArt.Step.LINE), intArrayOf(seed, 2, 3, 4)))).toBytes()
        val art = (1..20).associate { "pic_$it" to picture(it) }
        // 11번은 2번의 그림을 함께 쓴다. 7번은 그림이 없다.
        fun draw(word: Word) = word.copy(image = when (word.id) { 7 -> null; 11 -> "pic_2"; else -> "pic_${word.id}" })
        val now = file.copy(words = file.words.take(10).map(::draw))
        val before = chunks(now, art)
        fun changes(next: WordFile, nextArt: Map<String, ByteArray> = art) = chunks(next, nextArt).filter { before[it.key] != it.value }.keys
        assertEquals(listOf("groups-00001", "words-00001", "words-00006", "pictures-00001", "pictures-00006"), before.keys.toList())
        assertEquals(setOf("words-00011", "pictures-00011"), changes(now.copy(words = now.words + listOf(word(11), word(12)).map(::draw))))
        assertEquals(emptySet<String>(), changes(now.copy(dataVersion = 9, date = "2028-01-01"))) // 번호와 날짜는 안내표에만 있다.
        fun edit(id: Int, change: (Word) -> Word) = now.copy(words = now.words.map { if (it.id == id) change(it) else it })
        assertEquals(setOf("words-00006"), changes(edit(8) { it.copy(synonyms = listOf("비슷한 말")) }))
        assertEquals(setOf("pictures-00001"), changes(now, art + ("pic_3" to picture(99))))
        // 앞 단어에 그림이 새로 생겨도 뒤 조각은 그대로다.
        val bare = chunks(edit(1) { it.copy(image = null) }, art)
        assertEquals(setOf("words-00001", "pictures-00001"), before.filter { bare[it.key] != it.value }.keys)
        assertEquals(setOf("words-00006", "pictures-00006"), changes(edit(7) { it.copy(image = "pic_7") }))
        // 숨기면 그 조각만 바뀐다.
        assertEquals(setOf("words-00006"), changes(edit(9) { it.copy(hidden = true, order = null) }))
    }

    @Test
    fun `숨긴 단어는 찾기에 나오지 않고 다른 단어의 자리를 밀지 않는다`() {
        val pack = pack(changed(4) { it.copy(hidden = true, order = null) })
        assertEquals((1..12) - 4, pack.search(""))
        for (word in file.words) assertEquals(if (word.id == 4) emptyList() else listOf(word.id), pack.search(word.word).filter { file.words[it - 1].word == word.word })
        assertEquals(emptyList<Int>(), pack.idsByAnswer(MeaningText.normalize(file.words[3].meanings.first())))
        assertEquals(file.words[3].word, pack[4]!!.word)
    }

    @Test
    fun `전체 단어 수여도 0_5_2까지의 앱이 안내표를 읽을 수 있다`() {
        // 그 앱은 20,000바이트까지만 읽고, 형식 번호와 자료 번호만 본 뒤 앱 업데이트를 안내한다.
        val chunks = (1..23_015 step WordPack.CHUNK_WORDS).flatMap { first -> listOf(ChunkKind.WORDS, ChunkKind.PICTURES).map { WordChunk(it, first, 999_999, "f".repeat(64)) } } + WordChunk(ChunkKind.GROUPS, 1, 99_999, "f".repeat(64))
        val text = WordManifest.write(WordManifest(WordPack.FORMAT, 100, Edition.RELEASE, 23_015, "2027-01-01", chunks))
        assertTrue("${text.length}", text.toByteArray().size < WordManifest.OLD_APP_LIMIT)
        assertTrue(text.startsWith("{\"format\":3,\"dataVersion\":100,"))
    }

    @Test
    fun `깨진 조각과 이상한 안내표는 읽지 않는다`() {
        val files = build(file)
        val good = manifest(files)
        val chunk = WordManifest.read(good).of(ChunkKind.WORDS).first()
        val bytes = files.getValue(chunk.file)
        for (bad in listOf(ByteArray(0), "<html>".toByteArray(), bytes.copyOf(bytes.size / 2), bytes.copyOf().also { it[bytes.size / 2] = (it[bytes.size / 2] + 1).toByte() }, bytes + 0)) {
            assertTrue(WordBundle.problem(chunk, bad) != null)
        }
        // 풀면 끝없이 커지는 것
        val huge = WordBundle.pack(ByteArray(WordBundle.LARGEST + 1))
        assertEquals("풀 수 없음", WordBundle.problem(chunk.copy(size = huge.size), huge))

        assertEquals(4, WordManifest.read(good.replaceFirst("{", "{\"나중에 생긴 항목\": [1],")).dataVersion)
        for ((from, to) in listOf(
            "\"format\":${WordPack.FORMAT}" to "\"format\":9", "\"dataVersion\":4" to "\"dataVersion\":-1", "\"words\":12" to "\"words\":-1", "\"words\":12" to "\"words\":2000000000", "2027-01-02" to "어제",
            chunk.sha256 to "abc", "\"size\":${chunk.size}" to "\"size\":2000000000", "\"first\":6" to "\"first\":1", "\"kind\":\"groups\"" to "\"kind\":\"words\"", "\"first\":6" to "\"first\":0",
        )) {
            assertTrue(from, from in good)
            assertThrows("$from → $to", Exception::class.java) { WordManifest.read(good.replace(from, to)) }
        }
        for (bad in listOf("", "[]", "{}")) assertThrows(Exception::class.java) { WordManifest.read(bad) }
        // 안내표의 단어 수나 구간이 조각과 다르면 열리지 않는다.
        for ((from, to) in listOf("\"words\":12" to "\"words\":11", "\"words\":12" to "\"words\":13", "\"first\":6" to "\"first\":7")) {
            val changed = WordManifest.read(good.replace(from, to))
            val renamed = files.mapKeys { (name, _) -> name.replace("words-00006", "words-${"${changed.of(ChunkKind.WORDS)[1].first}".padStart(5, '0')}") }
            assertThrows("$from → $to", Exception::class.java) { WordPack(WordFiles.of(renamed + (WordManifest.NAME to WordManifest.write(changed).toByteArray()))) }
        }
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
    fun `올려 둔 조각과 안내표를 확인한다`() {
        val files = WordPack.build(file, emptyList())
        val text = manifest(files)
        val chunk = WordManifest.read(text).of(ChunkKind.WORDS).single()
        fun check(now: WordFile, manifest: String = text, change: Map<String, ByteArray?> = emptyMap()) = WordCheck.checkPublished(now, emptyList(), manifest) { (files + change)[it] }
        assertEquals(emptyList<String>(), check(file))
        val next = changed(5) { it.copy(synonyms = listOf("비슷한 말")) }
        assertEquals(emptyList<String>(), check(next.copy(dataVersion = 5))) // 아직 올리지 않은 새 자료
        assertTrue(check(next).single().startsWith("올려 둔 단어가"))
        assertTrue(check(file.copy(dataVersion = 3)).single().startsWith("올려 둔 단어 번호"))
        assertTrue(check(file, change = mapOf(chunk.file to null)).single().startsWith("안내표의 조각이 없음"))
        assertTrue(check(file, change = mapOf(chunk.file to files.getValue(chunk.file).copyOf(50))).single().startsWith("안내표가 조각과 다름"))
        assertTrue(check(file, manifest = text.replace("\"words\":12", "\"words\":13")).single().startsWith("받을 단어를 열 수 없음"))
        assertTrue(check(file, manifest = "{}").single().startsWith("안내표를 읽을 수 없음"))
        // 압축 프로그램이 달라 크기만 다른 것은 같은 단어다.
        val loose = java.io.ByteArrayOutputStream().also { out -> java.util.zip.DeflaterOutputStream(out, java.util.zip.Deflater(1)).use { it.write(WordBundle.unpack(files.getValue(chunk.file).inputStream()).readBytes()) } }.toByteArray()
        assertEquals(emptyList<String>(), check(file, manifest = text.replace("\"size\":${chunk.size}", "\"size\":${loose.size}"), change = mapOf(chunk.file to loose)))
    }

    @Test
    fun `시험판의 옛 형식이 올라가 있는 동안에는 그것이 온전한지만 본다`() {
        val bytes = File("../app/src/test/resources/released/words-0.5.2.zip").readBytes()
        val text = """{ "format": 1, "dataVersion": 2, "edition": "trial", "size": ${bytes.size}, "sha256": "${WordBundle.sha256(bytes)}", "words": 200, "date": "2026-12-25" }"""
        val now = file.copy(edition = Edition.RELEASE, dataVersion = 0)
        fun check(now: WordFile, content: ByteArray?) = WordCheck.checkPublished(now, emptyList(), text) { if (it == "words-2.zip") content else null }
        assertEquals(emptyList<String>(), check(now, bytes))
        assertTrue(check(now, bytes.copyOf(50)).single().startsWith("안내표가"))
        assertTrue(check(now, null).single().startsWith("안내표의 단어 파일이 없음"))
        // 견주어야 하는데 읽을 수 없으면 그냥 넘어가지 않는다.
        assertTrue(check(file, bytes).single().contains("비교할 수 없음"))
    }

    @Test
    fun `내보낼 때 바뀌지 않은 조각은 그대로 두고, 바로 앞의 조각만 남긴다`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        fun publish(file: WordFile) = WordDist.publish(folder, build(file))
        fun names() = folder.list()!!.toSet()
        fun check(file: WordFile) = assertEquals(file.words, WordPack { folder.resolve(it).inputStream() }.words)
        folder.resolve("words-2.zip").writeText("옛 형식")
        folder.resolve(WordManifest.NAME).writeText("""{"format": 1, "dataVersion": 2, "edition": "trial"}""")
        val first = file.copy(edition = Edition.RELEASE, dataVersion = 0)
        assertEquals(4, publish(first).added)
        assertTrue("words-2.zip" in names())
        check(first)
        // 다른 컴퓨터에서 압축한 것처럼 바이트를 바꿔 두어도 내용이 같으면 다시 쓰지 않는다.
        val kept = folder.listFiles()!!.single { it.name.startsWith("words-00001") }
        val loose = java.io.ByteArrayOutputStream().also { out -> java.util.zip.DeflaterOutputStream(out, java.util.zip.Deflater(1)).use { it.write(WordBundle.unpack(kept.inputStream()).readBytes()) } }.toByteArray()
        kept.writeBytes(loose)
        fun edit(version: Int, text: String) = first.copy(dataVersion = version, words = first.words.map { if (it.id == 8) it.copy(synonyms = listOf(text)) else it })
        val before = names()
        assertEquals(1, publish(edit(1, "하나")).added)
        assertArrayEquals(loose, kept.readBytes())
        assertEquals(emptyList<String>(), WordCheck.checkPublished(edit(1, "하나"), emptyList(), folder.resolve(WordManifest.NAME).readText()) { folder.resolve(it).takeIf(File::exists)?.readBytes() }.filter { "같은 번호의" !in it })
        assertTrue(names().containsAll(before - "words-2.zip") && "words-2.zip" !in names())
        // 같은 번호로 다시 만들면 앞의 것을 지우지 않는다.
        val second = names()
        assertEquals(1, publish(edit(1, "둘")).added)
        assertTrue(names().containsAll(second))
        assertEquals(1, publish(edit(2, "셋")).added)
        assertEquals(4 + 1 + 1, names().size) // 새 조각 넷, 앞 번호의 조각 하나, 안내표
        check(edit(2, "셋"))
        // 깨진 조각은 다시 쓴다.
        kept.writeBytes(ByteArray(9))
        assertEquals(1, publish(edit(2, "셋")).added)
        check(edit(2, "셋"))
        folder.deleteRecursively()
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
                "형식 3", "id order word kana meanings synonyms pos topic importance example readingNote otherReadings polite cognate image hidden corrections",
                "ja ko start length source chunks", "start length kana ko base", "word kana ko", "number kinds", "ja kana ko",
                "NOUN PRONOUN NUMERAL VERB_GODAN VERB_ICHIDAN VERB_IRREGULAR ADJECTIVE_I ADJECTIVE_NA ADVERB PRENOUN EXPRESSION",
            ),
            listOf("형식 ${WordPack.FORMAT}") + listOf(Word.serializer(), Example.serializer(), ExamplePart.serializer(), BaseForm.serializer(), Correction.serializer(), WordForm.serializer(), PartOfSpeech.serializer()).map { names(it.descriptor) },
        )
        assertEquals(11, TOPICS.size)
    }

    @Test
    fun `저장소에 올려 둔 것이 온전하다`() {
        val dist = File("dist")
        val file = WordJson.readWords(File("data/words.json").readText())
        val problems = WordCheck.checkPublished(file, WordJson.readGroups(File("data/groups.json").readText()), dist.resolve(WordManifest.NAME).readText()) { dist.resolve(it).takeIf(File::exists)?.readBytes() }
        assertEquals(emptyList<String>(), problems.filter { "같은 번호의" !in it }) // 그림까지 견주는 것은 checkWords가 한다.
    }
}
