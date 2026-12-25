package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.words.WordBundle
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

    @Test
    fun `그림 300장과 23,000장`() {
        val words = LargeWords.make(24_000).copy(dataVersion = 9)
        val groups = LargeWords.groups(24_000)
        for (pictures in listOf(300, 23_000)) {
            val (file, art) = LargeWords.draw(words, pictures)
            val files = WordPack.build(file, groups, art)
            val own = WordPack.build(words.copy(dataVersion = 1), groups)
            // 앱에 든 것처럼 폴더의 파일에서 읽는다.
            val folder = File(temporary.root, "words-$pictures")
            WordServer().use { server ->
                val manifest = server.publish(file, art = art)
                fun store() = WordStore({ WordPack(own::getValue) }, folder)
                val update = WordUpdate(store(), server.address)
                val memory = peak { runBlocking { update.check { WordPack(own::getValue) } } }
                assertEquals(WordUpdateState.Waiting, update.state.value)
                // 메모리를 재면 느려지므로 시간은 따로 잰다.
                val bytes = server.files.getValue(manifest.file)
                val install = time { WordStore({ WordPack(own::getValue) }, File(temporary.root, "again-$pictures")).install(bytes, manifest, WordPack(own::getValue)) }.second
                store().open()
                val (pack, open) = time { store().open() }
                val kept = live().let { before -> val again = store().open(); (live() - before).also { again.size } }
                val ids = file.words.filter { it.image != null }.map { it.id }.shuffled(kotlin.random.Random(1)).take(200)
                val look = time { ids.forEach { pack.picture(it)!! } }.second / ids.size
                for (id in ids.take(20)) assertArrayEquals(art["pic_${id - 1}"], pack.pictureBytes(id))
                println(
                    "[그림 $pictures] 받을 파일 ${manifest.size / 1024}KB(그림 ${files.getValue(WordPack.PICTURES).size / 1024}KB), 받아서 넣는 동안 메모리 최대 +${memory / 1024}MB, 확인하고 넣기 %.0fms, 받은 것으로 열기 %.0fms, 연 뒤 메모리 +${kept / 1024}MB, 그림 하나 읽기 %.2fms"
                        .format(install, open, look),
                )
                assertEquals(pictures, pack.pictureCount)
                assertTrue(manifest.size < WordBundle.LARGEST)
                assertTrue("$open $look", open < 5_000 && look < 100)
            }
        }
    }
}
