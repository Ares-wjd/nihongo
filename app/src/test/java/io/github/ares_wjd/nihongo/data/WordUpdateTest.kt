package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.backup.nobody
import io.github.ares_wjd.nihongo.words.Edition
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.ChunkKind
import io.github.ares_wjd.nihongo.words.WordBundle
import io.github.ares_wjd.nihongo.words.WordFile
import io.github.ares_wjd.nihongo.words.WordManifest
import io.github.ares_wjd.nihongo.words.WordPack
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** 단어만 따로 받기. 실패하면 언제나 쓰던 단어 그대로여야 한다. */
class WordUpdateTest {
    @get:Rule
    val temporary = TemporaryFolder()
    private val server = WordServer()
    private val folder by lazy { File(temporary.root, "words") }
    private val base = WordServer.FILE.dataVersion
    private var own: WordFile = WordServer.FILE

    @After
    fun stop() = server.close()

    private fun store() = WordStore({ WordPack.of(own.words, WordServer.GROUPS, own.edition, own.dataVersion, own.date, WordServer.ART) }, folder)
    private fun file(version: Int, edition: Edition = Edition.RELEASE, change: (List<Word>) -> List<Word> = { it }) = WordServer.FILE.copy(dataVersion = version, edition = edition, words = change(WordServer.FILE.words))
    private val added: (List<Word>) -> List<Word> = { words -> words + words.single { it.word == "食べる" }.copy(id = words.size + 1, order = words.size + 1, word = "新しい語", kana = "あたらしいご") }

    /** 앱에 든 것에 없어 받아야 하는 조각의 이름. */
    private fun fresh(manifest: WordManifest) = manifest.chunks.map { it.file } - WordPack.build(own, WordServer.GROUPS, WordServer.ART).keys

    private fun check(address: String = server.address): WordUpdateState {
        val store = store()
        return WordUpdate(store, address).let { runBlocking { it.check { store.open() } }; it.state.value }
    }

    /** 앱을 다시 열었을 때 쓰는 단어. 쓰던 것을 가리키면 파일도 남지 않아야 한다. */
    private fun opened() = store().open()
    private fun assertUnchanged(name: String = "") {
        assertEquals(name, base, opened().dataVersion)
        assertEquals(name, emptyList<String>(), folder.list().orEmpty().toList())
    }

    @Test
    fun `번호가 클 때만 받고 다시 열면 새 단어를 쓴다`() {
        for (version in listOf(base, base + 1)) { // 앱에 든 것이 더 새롭거나 같다.
            own = file(base + 1)
            server.publish(file(version, change = added))
            assertEquals(WordUpdateState.UpToDate, check())
        }
        own = WordServer.FILE
        assertEquals(setOf(WordManifest.NAME), server.asked.toSet()) // 단어 조각은 받지 않았다.
        assertUnchanged()

        server.publish(file(base + 1, change = added))
        assertEquals(WordUpdateState.Waiting, check())
        val pack = opened()
        assertEquals(base + 1 to WordServer.FILE.words.size + 1, pack.dataVersion to pack.size)
        assertEquals("新しい語", pack[pack.size]!!.word)
        assertEquals(2, folder.list()!!.size) // 안내표와 바뀐 단어 조각
        assertEquals(WordUpdateState.UpToDate, check())

        val next = server.publish(file(base + 3) { words -> added(words).map { if (it.id == 7) it.copy(synonyms = listOf("새 말")) else it } }) // 또 받으면 앞의 것은 지운다.
        assertEquals(WordUpdateState.Waiting, check())
        assertEquals(base + 3, opened().dataVersion)
        assertEquals(1 + fresh(next).size, folder.list()!!.size)
    }

    @Test
    fun `지금 단어에서 하나를 고치면 그 조각만, 뒤에 붙이면 마지막 조각만 받는다`() {
        val count = WordServer.FILE.words.size
        val firsts = (1..count step WordPack.CHUNK_WORDS).toList()
        for ((i, first) in firsts.withIndex()) {
            val id = minOf(first + 100, count)
            val edited = file(base + 1 + i) { words -> words.map { if (it.id == id) it.copy(synonyms = it.synonyms + "더한 말") else it } }
            server.publish(edited)
            server.asked.clear()
            assertEquals(WordUpdateState.Waiting, check())
            assertEquals(listOf("words-%05d".format(first)), server.chunks.map { it.substringBeforeLast('-') })
            val pack = opened()
            assertEquals(edited.words, pack.words)
            for (word in edited.words) assertArrayEquals(word.word, word.image?.let(WordServer.ART::getValue), pack.pictureBytes(word.id))
        }
        server.publish(file(base + 100, change = added))
        server.asked.clear()
        assertEquals(WordUpdateState.Waiting, check())
        assertTrue("${server.chunks}", server.chunks.first().startsWith("words-%05d".format(count / WordPack.CHUNK_WORDS * WordPack.CHUNK_WORDS + 1)))
        assertTrue("${server.chunks}", server.chunks.count { it.startsWith("words-") } == 1 && server.chunks.size <= 2) // 붙인 단어의 그림이 있으면 그림 조각도
        assertEquals(count + 1, opened().size)
    }

    @Test
    fun `해시나 크기, 내용이 안내표와 다르면 쓰던 단어 그대로다`() {
        fun chunk(change: (io.github.ares_wjd.nihongo.words.WordChunk) -> io.github.ares_wjd.nihongo.words.WordChunk): (WordManifest) -> WordManifest = { m -> m.of(ChunkKind.WORDS).last().let { last -> m.copy(chunks = m.chunks.map { if (it == last) change(it) else it }) } }
        val wrong = mapOf<String, (WordManifest) -> WordManifest>(
            "해시" to chunk { it.copy(sha256 = "0".repeat(64)) },
            "크기" to chunk { it.copy(size = it.size + 1) },
            "작은 크기" to chunk { it.copy(size = it.size - 1) },
            "구간" to chunk { it.copy(first = 2) },
            "단어 수" to { it.copy(words = it.words - 1) },
            "없는 단어 조각" to { m -> m.copy(chunks = m.chunks.filter { it.kind != ChunkKind.WORDS }) },
            "없는 그림 조각" to { m -> m.copy(chunks = m.chunks.filter { it.kind != ChunkKind.PICTURES }) },
            "없는 묶음 조각" to { m -> m.copy(chunks = m.chunks.filter { it.kind != ChunkKind.GROUPS }) },
        )
        for ((name, change) in wrong) {
            val manifest = server.publish(file(base + 1, change = added), change = change)
            if (name == "구간") server.files[manifest.of(ChunkKind.WORDS).last().file] = server.files.entries.filter { it.key.startsWith("words-") }.maxBy { it.key }.value
            assertEquals(name, WordUpdateState.Failed, check())
            assertUnchanged(name)
        }
        // 이름은 안내표와 같은데 내용이 다른 것.
        val contents = mapOf<String, (ByteArray) -> ByteArray>(
            "단어가 아닌 것" to { bytes -> ByteArray(bytes.size) { it.toByte() } },
            "한 바이트" to { bytes -> bytes.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() } },
            "다른 내용" to { bytes -> WordBundle.pack(ByteArray(bytes.size - 11)).copyOf(bytes.size) },
        )
        for ((name, change) in contents) {
            server.publish(file(base + 1, change = added))
            server.damage(ChunkKind.WORDS, change)
            assertEquals(name, WordUpdateState.Failed, check())
            assertUnchanged(name)
        }
    }

    @Test
    fun `번호나 표기가 바뀌었거나 정정이 줄었으면 바꾸지 않는다`() {
        val wrong = mapOf<String, (List<Word>) -> List<Word>>(
            "없어진 번호" to { it.dropLast(1) },
            "바뀐 표기" to { words -> words.map { if (it.id == 7) it.copy(word = "別") else it } },
        )
        for ((name, change) in wrong) {
            server.publish(file(base + 1, change = change))
            assertEquals(name, WordUpdateState.Failed, check())
            assertUnchanged(name)
        }
        val corrected = { words: List<Word> -> words.map { if (it.id == 7) it.copy(corrections = listOf(io.github.ares_wjd.nihongo.words.Correction(1, listOf(io.github.ares_wjd.nihongo.words.CorrectionKind.MEANING)))) else it } }
        own = file(base, change = corrected)
        server.publish(file(base + 1))
        assertEquals(WordUpdateState.Failed, check())
        server.publish(file(base + 2, change = corrected))
        assertEquals(WordUpdateState.Waiting, check())
    }

    @Test
    fun `받다가 끊기거나 인터넷이 없으면 그대로고, 다시 하면 된다`() {
        val manifest = server.publish(file(base + 1, change = added))
        val chunk = manifest.of(ChunkKind.WORDS).last()
        for (at in listOf(0, 1, chunk.size / 2, chunk.size - 1)) {
            server.cutAt = 1 to at
            assertEquals("$at", WordUpdateState.Failed, check())
            assertUnchanged("$at")
        }
        assertEquals(WordUpdateState.Failed, check(nobody()))
        server.cutAt = null
        server.files.remove(chunk.file)
        assertEquals(WordUpdateState.Failed, check())
        for (bad in listOf("", "<html>", "[]", "{}", "{\"dataVersion\": \"x\"}")) {
            server.files[WordManifest.NAME] = bad.toByteArray()
            assertEquals(bad, WordUpdateState.Failed, check())
        }
        assertUnchanged()
        server.publish(file(base + 1))
        assertEquals(WordUpdateState.Waiting, check())
    }

    @Test
    fun `모르는 형식이면 앱 업데이트를 안내하고 받지 않는다`() {
        val manifest = server.publish(file(base + 1, change = added)).copy(format = WordPack.FORMAT + 1)
        server.files[WordManifest.NAME] = WordManifest.write(manifest).toByteArray()
        assertEquals(WordUpdateState.NeedsApp, check())
        // 다음 형식의 안내표는 다른 항목이 없을 수도 있다.
        server.files[WordManifest.NAME] = """{"format": 9, "dataVersion": ${base + 1}}""".toByteArray()
        assertEquals(WordUpdateState.NeedsApp, check())
        own = file(base, Edition.TRIAL) // 시험판 앱에 정식판 단어
        server.publish(file(base + 1))
        assertEquals(WordUpdateState.NeedsApp, check())
        assertTrue(server.asked.all { it == WordManifest.NAME })
        assertUnchanged()
    }

    @Test
    fun `정식판 앱은 아직 올라가 있는 옛 형식이나 시험판의 단어를 새것으로 보지 않는다`() {
        // 1.0.0을 배포하고 words/dist를 새로 올리기 전. 번호는 0보다 크다.
        server.files[WordManifest.NAME] = """{"format": ${WordPack.FORMAT - 1}, "dataVersion": ${base + 2}, "edition": "trial"}""".toByteArray()
        assertEquals(WordUpdateState.UpToDate, check())
        server.publish(file(base + 2, Edition.TRIAL))
        assertEquals(WordUpdateState.UpToDate, check())
        assertTrue(server.asked.all { it == WordManifest.NAME })
        assertUnchanged()
    }

    private fun place(file: WordFile, name: (String) -> String = { it }): File = placeWords(folder, file, name = name)

    /** 받아 둔 조각 가운데 [id]번 단어가 든 것. */
    private fun chunk(id: Int) = folder.listFiles()!!.filter { it.name.startsWith("words-") && it.name.split("-")[1].toInt() <= id }.maxBy { it.name }

    @Test
    fun `앱을 업데이트해 앱에 든 단어가 같거나 새로우면 받은 파일을 지운다`() {
        place(file(base + 1, change = added))
        assertEquals(base + 1, opened().dataVersion)
        own = file(base + 1)
        assertEquals(base + 1, opened().dataVersion)
        assertEquals(0, folder.list()!!.size)
        place(file(base + 1, change = added))
        own = file(base + 5)
        assertEquals(base + 5, opened().dataVersion)
        assertEquals(0, folder.list()!!.size)
    }

    private fun pictured(id: Int, image: String): (List<Word>) -> List<Word> = { words -> words.map { if (it.id == id) it.copy(image = image) else it } }

    @Test
    fun `새 그림을 받고, 한 그림을 두 단어가 쓸 수 있다`() {
        val plain = WordServer.FILE.words.first { it.image == null }.id
        assertNull(opened().picture(plain))
        server.publish(file(base + 1, change = pictured(plain, "pic_neko")))
        assertEquals(WordUpdateState.Waiting, check())
        val pack = opened() // 인터넷 없이 받아 둔 파일에서 읽는다.
        val cat = pack.words.first { it.word == "猫" }
        assertArrayEquals(WordServer.ART["pic_neko"], pack.pictureBytes(plain))
        assertArrayEquals(pack.pictureBytes(plain), pack.pictureBytes(cat.id))
        assertEquals(WordServer.PICTURES, pack.pictureCount)
        for (word in pack.words) assertEquals(word.word, word.image != null, pack.picture(word.id) != null)
        assertEquals(cat, opened()[cat.id]) // 다시 열어도 같다.
    }

    @Test
    fun `그림이 망가진 묶음은 받지 않고 쓰던 단어 그대로다`() {
        val good = WordServer.ART.getValue("pic_neko")
        for ((name, bytes) in mapOf("짧음" to good.copyOf(good.size - 3), "빈 그림" to ByteArray(0), "다른 내용" to ByteArray(200) { 77 }, "덧붙음" to good + 1)) {
            server.publish(file(base + 1), art = WordServer.ART + ("pic_neko" to bytes))
            assertEquals(name, WordUpdateState.Failed, check())
            assertUnchanged(name)
            assertNotNull(opened().run { picture(words.first { it.word == "猫" }.id) })
        }
    }

    @Test
    fun `0_5_2에서 받아 둔 옛 형식의 파일은 지우고 앱에 든 단어를 쓴다`() {
        val old = javaClass.getResource("/released/words-0.5.2.zip")!!.readBytes()
        folder.mkdirs()
        File(folder, "2-${WordBundle.sha256(old)}.zip").writeBytes(old)
        assertEquals(WordServer.PICTURES, opened().pictureCount)
        assertUnchanged()
    }

    @Test
    fun `받은 파일이 깨졌거나 판이 다르면 앱에 든 단어를 쓴다`() {
        val damage = mapOf<String, (File) -> Unit>(
            "빈 파일" to { it.writeBytes(ByteArray(0)) },
            "잘린 파일" to { it.writeBytes(it.readBytes().let { bytes -> bytes.copyOf(bytes.size / 3) }) },
            "한 바이트" to { file -> file.writeBytes(file.readBytes().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }) },
            "없는 파일" to { it.delete() },
        )
        for ((name, harm) in damage) {
            place(file(base + 1, change = added))
            harm(chunk(WordServer.FILE.words.size + 1))
            assertEquals(name, base, opened().dataVersion)
            assertEquals(name, listOf("json"), folder.listFiles()!!.map { it.extension }) // 깨진 조각만 지운다.
            folder.deleteRecursively()
        }
        for (harm in damage.values - damage.getValue("한 바이트") - damage.getValue("없는 파일")) { // 안내표가 깨지면 모두 지운다.
            harm(place(file(base + 1, change = added)))
            assertUnchanged("안내표")
        }
        place(file(base + 1, Edition.TRIAL))
        assertUnchanged("시험판")
        place(file(base + 1, change = added)) { "download.tmp" } // 이름을 바꾸기 전에 꺼졌다.
        assertUnchanged("임시 파일")
        place(file(base + 1, change = added)) { "${base + 9}-${"0".repeat(64)}.json" }
        assertUnchanged("이름이 다른 파일")
        // 깨진 것과 온전한 것이 함께 있으면 온전한 것.
        place(file(base + 2) { words -> added(words).map { if (it.id == 7) it.copy(synonyms = listOf("새 말")) else it } })
        damage.getValue("한 바이트")(chunk(7))
        place(file(base + 1, change = added))
        assertEquals(base + 1, opened().dataVersion)
        assertEquals(2, folder.list()!!.size)
    }

    @Test
    fun `저장 공간이 없어 쓰지 못하면 그대로고 쓰다 만 파일도 남지 않는다`() {
        server.publish(file(base + 1, change = added))
        folder.writeText("폴더 자리에 있는 파일") // 이 아래에는 쓸 수 없다.
        assertEquals(WordUpdateState.Failed, check())
        assertEquals(base, opened().dataVersion)
        folder.delete()
        assertEquals(WordUpdateState.Waiting, check())
        assertTrue(folder.list()!!.none { it.endsWith(".tmp") })
    }

    @Test
    fun `받는 중에 화면을 닫아도 끝까지 하고, 두 번 누르면 한 번만 한다`() = runBlocking {
        server.publish(file(base + 1, change = added))
        val store = store()
        val update = WordUpdate(store, server.address)
        val job = launch(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { update.check { store.open() } }
        update.check { store.open() }
        job.cancelAndJoin()
        assertEquals(WordUpdateState.Waiting, update.state.value)
        update.check { store.open() }
        assertEquals(1, server.chunks.size)
    }

    @Test
    fun `앱에 든 단어와 저장소에 올려 둔 단어는 같은 원본에서 나오고, 앱은 안내표만 보고 최신으로 안다`() {
        val dist = File("../words/dist")
        val store = WordStore({ WordPack { File("../words/build/pack/words/$it").inputStream() } }, folder)
        val app = store.open()
        val published = WordPack { File(dist, it).inputStream() }
        assertEquals(app.edition, published.edition)
        assertTrue(published.dataVersion <= app.dataVersion)
        if (published.dataVersion == app.dataVersion) assertEquals(app.manifest.chunks.map { it.file }, published.manifest.chunks.map { it.file })

        for (file in dist.listFiles()!!) server.files[file.name] = file.readBytes()
        val update = WordUpdate(store, server.address)
        runBlocking { update.check { app } }
        assertEquals(WordUpdateState.UpToDate, update.state.value)
        assertEquals(listOf(WordManifest.NAME), server.asked.toList())
        assertEquals(emptyList<String>(), folder.list().orEmpty().toList())
        assertEquals("https://raw.githubusercontent.com/Ares-wjd/nihongo/main/words/dist", WordUpdate.ADDRESS)
    }
}
