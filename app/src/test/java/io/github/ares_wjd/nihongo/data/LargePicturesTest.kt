package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.words.ConfusableGroup
import io.github.ares_wjd.nihongo.words.WordFile
import io.github.ares_wjd.nihongo.words.WordFiles
import io.github.ares_wjd.nihongo.words.WordManifest
import io.github.ares_wjd.nihongo.words.WordPack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.concurrent.thread

/** 그림이 많아도 앱을 여는 시간과 메모리가 늘지 않는지. 숫자는 출력으로 보고, 시험은 크게 나빠졌을 때만 실패한다. */
class LargePicturesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun live(): Long {
        System.gc()
        return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } / 1024
    }

    /** [block]을 하는 동안 살아 있던 메모리가 가장 많이 늘었을 때(KB). */
    private fun peak(block: () -> Unit): Long {
        repeat(3) { live(); Thread.sleep(20) }
        val before = live()
        var most = before
        val watcher = thread(isDaemon = true) { runCatching { while (true) { most = maxOf(most, live()); Thread.sleep(3) } } }
        try { block() } finally { watcher.interrupt(); watcher.join() }
        return most - before
    }

    private fun <T> time(block: () -> T): Pair<T, Double> {
        val start = System.nanoTime()
        return block() to (System.nanoTime() - start) / 1e6
    }

    /** [file]을 [own]이 든 앱에서 받는다. 받은 크기와 그동안의 메모리를 적는다. */
    private fun receive(name: String, own: Map<String, ByteArray>, folder: File, file: WordFile, groups: List<ConfusableGroup>, art: Map<String, ByteArray>): Int = WordServer().use { server ->
        server.publish(file, art = art, groups = groups)
        fun store() = WordStore({ WordPack(WordFiles.of(own)) }, folder)
        val update = WordUpdate(store(), server.address)
        val memory = peak { runBlocking { update.check { store().open() } } }
        assertEquals(WordUpdateState.Waiting, update.state.value)
        // 메모리를 재면 느려지므로 시간은 따로 잰다.
        val again = File(temporary.root, "again").apply { deleteRecursively() }
        val text = server.files.getValue(WordManifest.NAME)
        val manifest = WordManifest.read(text.decodeToString())
        val install = time { WordStore({ WordPack(WordFiles.of(own)) }, again).install(text.decodeToString(), manifest, WordPack(WordFiles.of(own))) { chunk, _ -> server.files.getValue(chunk.file) } }.second
        println("[$name] 받은 조각 ${server.chunks.size}개 ${server.sent / 1024}KB(안내표 ${text.size}바이트), 받아서 넣는 동안 메모리 최대 +${memory / 1024}MB, 확인하고 넣기 %.0fms".format(install))
        // 0.5.2까지의 앱은 안내표를 이만큼까지만 읽는다. 넘으면 앱 업데이트를 안내하지 못한다.
        assertTrue("${text.size}", text.size < WordManifest.OLD_APP_LIMIT)
        server.sent
    }

    /** 여는 시간과 연 뒤의 메모리, 그림을 읽는 시간. */
    private fun look(name: String, file: WordFile, art: Map<String, ByteArray>, open: () -> WordPack) {
        open()
        val (pack, millis) = time(open)
        val kept = live().let { before -> val again = open(); (live() - before).also { again.size } }
        val ids = file.words.filter { it.image != null }.map { it.id }.shuffled(kotlin.random.Random(1)).take(200)
        val read = time { ids.forEach { pack.picture(it)!! } }.second / ids.size
        for (id in ids.take(20)) assertArrayEquals(art["pic_${id - 1}"], pack.pictureBytes(id))
        println("[$name] 열기 %.0fms, 연 뒤 메모리 +${kept / 1024}MB, 그림 하나 읽기 %.2fms".format(millis, read))
        assertTrue("$millis $read", millis < 5_000 && read < 100)
    }

    /** 전체 23,015개에 모두 그림이 있을 때. */
    @Test
    fun `500개를 붙일 때, 하나를 고칠 때, 모두 받을 때`() {
        val count = 23_015
        val (all, art) = LargeWords.draw(LargeWords.make(count), count)
        val groups = LargeWords.groups(count)
        val file = all.copy(dataVersion = 1)
        fun folder(name: String) = File(temporary.root, name)

        val own = WordPack.build(file, groups, art)
        println("[23015] 앱에 넣는 묶음 ${own.values.sumOf { it.size } / 1024}KB, " + WordPack(WordFiles.of(own)).manifest.chunks.groupBy { it.kind }.map { (kind, chunks) -> "$kind ${chunks.size}개 ${chunks.sumOf { it.size } / 1024}KB" })
        look("앱에 든 23015", file, art) { WordPack(WordFiles.of(own)) }

        val some = file.copy(words = file.words.take(22_500))
        val someGroups = groups.filter { group -> group.ids.all { it <= 22_500 } }
        val before = WordPack.build(file.copy(words = file.words.take(22_000)), groups.filter { group -> group.ids.all { it <= 22_000 } }, art)
        val added = receive("500개 붙임", before, folder("added"), some.copy(dataVersion = 2), someGroups, art)
        val oneWord = receive("단어 하나", own, folder("word"), file.copy(dataVersion = 2, words = file.words.map { if (it.id == 9_000) it.copy(synonyms = listOf("새 말")) else it }), groups, art)
        val onePicture = receive("그림 하나", own, folder("picture"), file.copy(dataVersion = 2), groups, art + ("pic_9000" to art.getValue("pic_9001")))
        assertTrue("$added $oneWord $onePicture", added < 1_000_000 && oneWord < 200_000 && onePicture < 400_000)

        // 앱에는 조금만 들었고 나머지를 모두 받는다.
        val few = WordPack.build(file.copy(words = file.words.take(1)), emptyList(), art)
        receive("모두 받음", few, folder("all"), file.copy(dataVersion = 2), groups, art)
        look("받은 23015", file, art) { WordStore({ WordPack(WordFiles.of(few)) }, folder("all")).open() }
    }
}
