package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.backup.nobody
import io.github.ares_wjd.nihongo.words.Edition
import io.github.ares_wjd.nihongo.words.Word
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
        for (version in listOf(base - 1, base)) {
            server.publish(file(version))
            assertEquals(WordUpdateState.UpToDate, check())
        }
        assertEquals(setOf(WordManifest.NAME), server.asked.toSet()) // 단어 파일은 받지 않았다.
        assertUnchanged()

        server.publish(file(base + 1, change = added))
        assertEquals(WordUpdateState.Waiting, check())
        val pack = opened()
        assertEquals(base + 1 to WordServer.FILE.words.size + 1, pack.dataVersion to pack.size)
        assertEquals("新しい語", pack[pack.size]!!.word)
        assertEquals(1, folder.list()!!.size)
        assertEquals(WordUpdateState.UpToDate, check())

        server.publish(file(base + 3, change = added)) // 또 받으면 앞의 것은 지운다.
        assertEquals(WordUpdateState.Waiting, check())
        assertEquals(base + 3, opened().dataVersion)
        assertEquals(1, folder.list()!!.size)
    }

    @Test
    fun `해시나 크기, 내용이 안내표와 다르면 쓰던 단어 그대로다`() {
        val wrong = mapOf<String, (WordManifest) -> WordManifest>(
            "해시" to { it.copy(sha256 = "0".repeat(64)) },
            "크기" to { it.copy(size = it.size + 1) },
            "작은 크기" to { it.copy(size = it.size - 1) },
            "단어 수" to { it.copy(words = it.words - 1) },
            "번호" to { it.copy(dataVersion = it.dataVersion + 1) },
        )
        for ((name, change) in wrong) {
            server.publish(file(base + 1), change = change)
            assertEquals(name, WordUpdateState.Failed, check())
            assertUnchanged(name)
        }
        // 안내표와는 맞지만 단어 파일이 아닌 것.
        val junk = ByteArray(5_000) { it.toByte() }
        val manifest = server.publish(file(base + 1)).copy(size = junk.size, sha256 = WordBundle.sha256(junk))
        server.files[manifest.file] = junk
        server.files[WordManifest.NAME] = WordManifest.write(manifest).toByteArray()
        assertEquals(WordUpdateState.Failed, check())
        assertUnchanged()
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
        val manifest = server.publish(file(base + 1))
        for (at in listOf(0, 1, manifest.size / 2, manifest.size - 1)) {
            server.cutAt = at
            assertEquals("$at", WordUpdateState.Failed, check())
            assertUnchanged("$at")
        }
        assertEquals(WordUpdateState.Failed, check(nobody()))
        server.files.remove(manifest.file)
        server.cutAt = null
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
        val manifest = server.publish(file(base + 1)).copy(format = WordPack.FORMAT + 1)
        server.files[WordManifest.NAME] = WordManifest.write(manifest).toByteArray()
        assertEquals(WordUpdateState.NeedsApp, check())
        // 다음 형식의 안내표는 다른 항목이 없을 수도 있다.
        server.files[WordManifest.NAME] = """{"format": 9, "dataVersion": ${base + 1}}""".toByteArray()
        assertEquals(WordUpdateState.NeedsApp, check())
        own = file(base, Edition.TRIAL) // 시험판 앱에 정식판 단어
        server.publish(file(base + 1))
        assertEquals(WordUpdateState.NeedsApp, check())
        assertTrue(server.asked.none { it.endsWith(".zip") })
        assertUnchanged()
    }

    @Test
    fun `정식판 앱은 아직 올라가 있는 옛 형식이나 시험판의 단어를 새것으로 보지 않는다`() {
        // 1.0.0을 배포하고 words/dist를 새로 올리기 전. 번호는 0보다 크다.
        server.files[WordManifest.NAME] = """{"format": ${WordPack.FORMAT - 1}, "dataVersion": ${base + 2}, "edition": "trial"}""".toByteArray()
        assertEquals(WordUpdateState.UpToDate, check())
        server.publish(file(base + 2, Edition.TRIAL))
        assertEquals(WordUpdateState.UpToDate, check())
        assertTrue(server.asked.none { it.endsWith(".zip") })
        assertUnchanged()
    }

    /** 확인을 거치지 않고 받은 파일을 놓는다. */
    private fun place(file: WordFile, name: String? = null, art: Map<String, ByteArray> = WordServer.ART): File {
        val bytes = WordBundle.write(file, WordServer.GROUPS, art)
        folder.mkdirs()
        return File(folder, name ?: "${file.dataVersion}-${WordBundle.sha256(bytes)}.zip").apply { writeBytes(bytes) }
    }

    @Test
    fun `앱을 업데이트해 앱에 든 단어가 같거나 새로우면 받은 파일을 지운다`() {
        place(file(base + 1))
        assertEquals(base + 1, opened().dataVersion)
        own = file(base + 1)
        assertEquals(base + 1, opened().dataVersion)
        assertEquals(0, folder.list()!!.size)
        place(file(base + 1))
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
        assertEquals(143, pack.pictureCount)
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
        assertEquals(143, opened().pictureCount)
        assertUnchanged()
    }

    @Test
    fun `받은 파일이 깨졌거나 판이 다르면 앱에 든 단어를 쓴다`() {
        val damage = mapOf<String, (File) -> Unit>(
            "빈 파일" to { it.writeBytes(ByteArray(0)) },
            "잘린 파일" to { it.writeBytes(it.readBytes().copyOf(3_000)) },
            "한 바이트" to { file -> file.writeBytes(file.readBytes().also { it[9_000] = (it[9_000] + 1).toByte() }) },
        )
        for ((name, harm) in damage) {
            harm(place(file(base + 1)))
            assertUnchanged(name)
        }
        place(file(base + 1, Edition.TRIAL))
        assertUnchanged("시험판")
        place(file(base + 1), name = "download.tmp") // 이름을 바꾸기 전에 꺼졌다.
        assertUnchanged("임시 파일")
        place(file(base + 1), name = "${base + 9}-${"0".repeat(64)}.zip")
        assertUnchanged("이름이 다른 파일")
        // 깨진 것과 온전한 것이 함께 있으면 온전한 것.
        place(file(base + 2)).writeBytes(ByteArray(10))
        place(file(base + 1))
        assertEquals(base + 1, opened().dataVersion)
        assertEquals(1, folder.list()!!.size)
    }

    @Test
    fun `저장 공간이 없어 쓰지 못하면 그대로고 쓰다 만 파일도 남지 않는다`() {
        server.publish(file(base + 1))
        folder.writeText("폴더 자리에 있는 파일") // 이 아래에는 쓸 수 없다.
        assertEquals(WordUpdateState.Failed, check())
        assertEquals(base, opened().dataVersion)
        folder.delete()
        assertEquals(WordUpdateState.Waiting, check())
        assertTrue(folder.list()!!.none { it.endsWith(".tmp") })
    }

    @Test
    fun `받는 중에 화면을 닫아도 끝까지 하고, 두 번 누르면 한 번만 한다`() = runBlocking {
        server.publish(file(base + 1))
        val store = store()
        val update = WordUpdate(store, server.address)
        val job = launch(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { update.check { store.open() } }
        update.check { store.open() }
        job.cancelAndJoin()
        assertEquals(WordUpdateState.Waiting, update.state.value)
        update.check { store.open() }
        assertEquals(1, server.asked.count { it.endsWith(".zip") })
    }

    @Test
    fun `앱에 든 단어와 저장소에 올려 둔 단어는 같은 원본에서 나온다`() {
        val dist = File("../words/dist")
        val manifest = WordManifest.read(File(dist, WordManifest.NAME).readText())
        val published = WordBundle.open(File(dist, manifest.file).readBytes())
        val app = WordPack { File("../words/build/pack/words/$it").readBytes() }
        // 정식판은 번호를 0부터 다시 세므로, 시험판의 단어가 올라가 있는 동안에는 번호를 견줄 수 없다.
        if (published.edition == app.edition) assertTrue(published.dataVersion <= app.dataVersion)
        if (published.edition == app.edition && published.dataVersion == app.dataVersion) assertEquals(app.words, published.words)
        assertEquals("https://raw.githubusercontent.com/Ares-wjd/nihongo/main/words/dist", WordUpdate.ADDRESS)
    }
}
