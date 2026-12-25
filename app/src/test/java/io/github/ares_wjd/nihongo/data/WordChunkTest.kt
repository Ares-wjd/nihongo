package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.words.ChunkKind
import io.github.ares_wjd.nihongo.words.ConfusableGroup
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordArt
import io.github.ares_wjd.nihongo.words.WordFile
import io.github.ares_wjd.nihongo.words.WordFiles
import io.github.ares_wjd.nihongo.words.WordManifest
import io.github.ares_wjd.nihongo.words.WordPack
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** 바뀐 조각만 받는지. 단어 1,000개(조각 둘씩)에서 시작한다. */
class WordChunkTest {
    @get:Rule
    val temporary = TemporaryFolder()
    private val server = WordServer()
    private val folder by lazy { File(temporary.root, "words") }

    /** 이 휴대폰의 앱에 든 묶음. */
    private var own = build(FIRST)

    @After
    fun stop() = server.close()

    private fun build(file: WordFile, art: Map<String, ByteArray> = ART) = WordPack.build(file, GROUPS, art)
    private fun store() = WordStore({ WordPack(WordFiles.of(own)) }, folder)
    private fun opened() = store().open()
    private fun publish(file: WordFile, art: Map<String, ByteArray> = ART) = server.publish(file, art = art, groups = GROUPS).also { server.asked.clear() }

    private fun check(): WordUpdateState {
        val store = store()
        return WordUpdate(store, server.address).let { runBlocking { it.check { store.open() } }; it.state.value }
    }

    /** 받아 간 조각의 종류와 첫 번호. */
    private fun asked() = server.chunks.map { it.substringBeforeLast('-') }

    private fun assertWords(file: WordFile, art: Map<String, ByteArray> = ART) {
        val pack = opened()
        assertEquals(file.dataVersion, pack.dataVersion)
        assertEquals(file.words, pack.words)
        for (word in file.words) if (word.image != null) assertArrayEquals(word.word, art[word.image], pack.pictureBytes(word.id))
    }

    private fun changed(version: Int, id: Int, change: (Word) -> Word) = FIRST.copy(dataVersion = version, words = FIRST.words.map { if (it.id == id) change(it) else it })

    @Test
    fun `단어 500개를 뒤에 붙이면 새 조각만 받는다`() {
        publish(ADDED)
        assertEquals(WordUpdateState.Waiting, check())
        assertEquals(listOf("words-01001", "pictures-01001"), asked())
        assertWords(ADDED)
        assertEquals(3, folder.list()!!.size)
        // 조각의 가운데까지 붙이면 그 조각은 다음에 또 바뀌고, 앞의 것은 그대로다.
        publish(LargeWords.draw(LargeWords.make(1_700), 1_700).first.copy(dataVersion = 3), LargeWords.draw(LargeWords.make(1_700), 1_700).second)
        assertEquals(WordUpdateState.Waiting, check())
        assertEquals(listOf("words-01501", "pictures-01501"), asked()) // 앞에 받은 조각도 다시 받지 않는다.
        assertEquals(1_700, opened().size)
    }

    @Test
    fun `단어 하나만 고치면 그 단어 조각만, 그림 하나만 고치면 그 그림 조각만 받는다`() {
        val word = changed(2, 700) { it.copy(synonyms = it.synonyms + "더한 말") }
        publish(word)
        assertEquals(WordUpdateState.Waiting, check())
        assertEquals(listOf("words-00501"), asked())
        assertWords(word)

        val redrawn = ART + ("pic_2" to WordArt(WordArt.read(ART.getValue("pic_2")).shapes.reversed()).toBytes())
        publish(word.copy(dataVersion = 3), redrawn)
        assertEquals(WordUpdateState.Waiting, check())
        assertEquals(listOf("pictures-00001"), asked())
        assertWords(word.copy(dataVersion = 3), redrawn)

        // 처음 내용으로 되돌리면 앱에 든 조각을 쓰므로 받을 것이 없다.
        publish(FIRST.copy(dataVersion = 4))
        assertEquals(WordUpdateState.Waiting, check())
        assertEquals(emptyList<String>(), asked())
        assertWords(FIRST.copy(dataVersion = 4))
        assertEquals(1, folder.list()!!.size)
    }

    @Test
    fun `어느 조각에서 끊겨도 쓰던 단어 그대로고 받던 것도 남지 않는다`() {
        val first = changed(2, 700) { it.copy(synonyms = it.synonyms + "더한 말") }
        publish(first)
        assertEquals(WordUpdateState.Waiting, check())
        assertWords(first)
        val before = folder.list()!!.toSet()
        val next = ADDED.copy(dataVersion = 3, words = ADDED.words.map { if (it.id == 3) it.copy(synonyms = listOf("새 말")) else it })
        publish(next) // 바뀐 조각은 셋
        for (nth in 1..3) {
            server.cutAt = nth to 5_000
            assertEquals("$nth", WordUpdateState.Failed, check())
            assertWords(first)
            assertEquals("$nth", before, folder.list()!!.toSet())
        }
        server.cutAt = null
        assertEquals(WordUpdateState.Waiting, check())
        assertWords(next)
    }

    @Test
    fun `마지막 조각의 해시가 틀려도 앞에 받은 조각까지 모두 버린다`() {
        publish(ADDED)
        for (kind in listOf(ChunkKind.WORDS, ChunkKind.PICTURES)) {
            publish(ADDED)
            server.damage(kind) { bytes -> bytes.copyOf().also { it[bytes.size / 3] = (it[bytes.size / 3] + 1).toByte() } }
            assertEquals("$kind", WordUpdateState.Failed, check())
            assertWords(FIRST)
            assertEquals("$kind", 0, folder.list()!!.size)
        }
    }

    @Test
    fun `안내표와 조각이 어긋난 동안에는 옛 조각을 새것으로 받지 않는다`() {
        val old = publish(ADDED)
        val oldFiles = HashMap(server.files)
        val next = ADDED.copy(dataVersion = 3, words = ADDED.words.map { if (it.id == 1_200) it.copy(synonyms = listOf("새 말")) else it })
        val new = publish(next)
        // 새 안내표가 먼저 보이고 조각은 아직 옛것뿐이다.
        val newFiles = HashMap(server.files)
        server.files.clear()
        server.files += oldFiles + (WordManifest.NAME to newFiles.getValue(WordManifest.NAME))
        assertEquals(WordUpdateState.Failed, check())
        assertWords(FIRST)
        // 옛 안내표가 아직 보이면 옛 단어를 온전히 받는다. 앞의 조각을 한 번은 남겨 두기 때문이다.
        server.files += newFiles + (WordManifest.NAME to oldFiles.getValue(WordManifest.NAME))
        assertEquals(WordUpdateState.Waiting, check())
        assertWords(ADDED)
        assertTrue(old.chunks.map { it.file } != new.chunks.map { it.file })
        server.files += newFiles
        assertEquals(WordUpdateState.Waiting, check())
        assertWords(next)
    }

    @Test
    fun `받은 조각이 나중에 깨지면 앱에 든 단어를 쓰고, 다시 받을 때 그 조각만 받는다`() {
        publish(ADDED)
        assertEquals(WordUpdateState.Waiting, check())
        assertWords(ADDED)
        val picture = folder.listFiles()!!.single { it.name.startsWith("pictures-") }
        picture.writeBytes(picture.readBytes().also { it[1_000] = (it[1_000] + 1).toByte() })
        assertWords(FIRST)
        assertWords(FIRST) // 또 열어도 같다.
        server.asked.clear()
        assertEquals(WordUpdateState.Waiting, check())
        assertEquals(listOf("pictures-01001"), asked())
        assertWords(ADDED)
    }

    @Test
    fun `쓰는 동안 파일이 지워지거나 새 단어로 바뀌어도 열어 둔 단어는 끝까지 읽힌다`() {
        publish(ADDED)
        check()
        val using = opened() // 아직 단어 내용은 읽지 않았다.
        val next = changed(3, 1) { it.copy(synonyms = listOf("새 말")) }.let { it.copy(words = it.words + ADDED.words.drop(1_000).map { w -> w.copy(synonyms = listOf("새 말")) }) }
        publish(next)
        assertEquals(WordUpdateState.Waiting, check())
        assertWords(next)
        folder.deleteRecursively()
        assertEquals(ADDED.words, using.words)
        assertArrayEquals(ART["pic_1200"], using.pictureBytes(1_201))
    }

    @Test
    fun `받은 뒤 단어가 더 새로운 앱을 설치하면 앱에 든 것을 쓰고 받은 것은 지운다`() {
        publish(ADDED)
        check()
        assertWords(ADDED)
        val newer = ADDED.copy(dataVersion = 5, words = ADDED.words.map { if (it.id == 3) it.copy(synonyms = listOf("새 말")) else it })
        own = build(newer)
        assertWords(newer)
        assertEquals(0, folder.list()!!.size)
    }

    @Test
    fun `받은 단어보다 덜 새롭고 조각이 다른 앱을 설치해도 섞이지 않는다`() {
        // 받은 단어는 앱에 있던 조각을 함께 쓴다. 새 앱에 그 조각이 없으면 받은 것을 온전히 만들 수 없다.
        publish(ADDED.copy(dataVersion = 5))
        check()
        assertEquals(5, opened().dataVersion)
        val middle = changed(3, 3) { it.copy(synonyms = listOf("새 말")) }
        own = build(middle)
        assertWords(middle)
        // 모자란 조각만 받으면 다시 쓸 수 있다.
        server.asked.clear()
        assertEquals(WordUpdateState.Waiting, check())
        assertEquals(listOf("words-00001"), asked())
        assertWords(ADDED.copy(dataVersion = 5))
    }

    private companion object {
        /** 그림이 저마다 다른 1,500개와 그 앞의 1,000개. */
        val DRAWN by lazy { LargeWords.draw(LargeWords.make(1_500), 1_500) }
        val ART get() = DRAWN.second
        val ADDED: WordFile by lazy { DRAWN.first.copy(dataVersion = 2) }
        val FIRST: WordFile by lazy { ADDED.copy(dataVersion = 1, words = ADDED.words.take(1_000)) }
        val GROUPS: List<ConfusableGroup> by lazy { LargeWords.groups(900) }
    }
}
