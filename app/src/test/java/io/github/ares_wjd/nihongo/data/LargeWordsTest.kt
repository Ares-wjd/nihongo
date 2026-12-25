package io.github.ares_wjd.nihongo.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.study.AnswerLog
import io.github.ares_wjd.nihongo.study.AnswerSource
import io.github.ares_wjd.nihongo.study.DAY0
import io.github.ares_wjd.nihongo.study.Question
import io.github.ares_wjd.nihongo.study.QuestionType
import io.github.ares_wjd.nihongo.study.QuizMaker
import io.github.ares_wjd.nihongo.study.Rating
import io.github.ares_wjd.nihongo.study.Stage
import io.github.ares_wjd.nihongo.study.StudyEngine
import io.github.ares_wjd.nihongo.study.applyCorrections
import io.github.ares_wjd.nihongo.study.wordState
import io.github.ares_wjd.nihongo.words.WordFiles
import io.github.ares_wjd.nihongo.words.WordManifest
import io.github.ares_wjd.nihongo.words.WordPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/** 단어가 24,000개여도 빠른지. 숫자는 출력으로 보고, 시험은 한 자릿수 넘게 느려졌을 때만 실패하도록 넉넉히 잡는다. */
@RunWith(RobolectricTestRunner::class)
class LargeWordsTest {
    private val count = 24_000

    private fun usedMemory(): Long {
        repeat(3) { System.gc(); Thread.sleep(30) }
        return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } / 1024
    }

    private fun <T> time(name: String, limitMillis: Int, repeat: Int = 1, block: (Int) -> T): T {
        val start = System.nanoTime()
        val results = (0 until repeat).map(block)
        val millis = (System.nanoTime() - start) / 1e6 / repeat
        println("[24000] %s: %.1fms".format(name, millis))
        assertTrue("$name ${millis}ms", millis < limitMillis)
        return results.last()
    }

    @Test
    fun `24,000개에서 열기, 검색, 문제 만들기, 오늘 화면`() {
        val file = LargeWords.make(count)
        val groups = LargeWords.groups(count)
        val files = WordPack.build(file, groups)
        println("[24000] 묶음 ${files.values.sumOf { it.size } / 1024}KB, 안내표 ${files.getValue(WordManifest.NAME).size}바이트")

        // 받은 단어: 앱을 열 때마다 해시를 보고 압축을 푼다.
        // 앱에 든 것과 겹치는 조각이 없게 모든 단어를 고친 자료를 받는다.
        val next = WordPack.build(file.copy(dataVersion = 9, words = file.words.map { it.copy(synonyms = it.synonyms + "더한 말") }), groups)
        val manifest = WordPack(WordFiles.of(next)).manifest
        println("[24000] 받을 조각 ${manifest.chunks.size}개 ${manifest.chunks.sumOf { it.size } / 1024}KB")
        val folder = java.io.File(ApplicationProvider.getApplicationContext<Context>().filesDir, "words")
        val store = WordStore({ WordPack(WordFiles.of(files)) }, folder)
        val now = WordPack(WordFiles.of(files))
        time("받은 단어 확인하고 넣기", 10_000) { store.install(next.getValue(WordManifest.NAME).decodeToString(), manifest, now) { chunk, _ -> next.getValue(chunk.file) } }
        assertEquals(9, time("받은 단어가 있을 때 앱을 열 때 읽기", 3_000) { store.open() }.dataVersion)

        val before = usedMemory()
        val book = time("앱을 열 때 읽기", 1_000) { WordBook(WordPack(WordFiles.of(files))) }
        println("[24000] 연 직후 메모리 ${usedMemory() - before}KB")
        time("미리 읽기", 2_000) { book.pack.warmUp() }
        println("[24000] 모두 읽은 뒤 메모리 ${usedMemory() - before}KB")

        val maker = QuizMaker(book.pack, book.judge)
        val learned = (1..8_000).toSet()
        for (type in QuestionType.entries - QuestionType.KANA_WRITE) time("문제 $type", 200, repeat = 40) {
            maker.make(Question(100 + it * 7, type, if (it % 2 == 0) Stage.FIRST_DAY else Stage.REVIEW_3), learned::contains, Random(it))
        }
        time("뜻 쓰기 채점", 200, repeat = 40) { book.judge.judge(100 + it, "없는 말 $it") }

        for (query in listOf("たべる", "먹다", "가", "없는말없는말")) {
            val key = WordPack.searchKey(query)
            val expected = file.words.filter { w -> (listOf(w.word, w.kana) + w.meanings).any { key in WordPack.searchKey(it) } }.map { it.id }
            assertEquals(expected, time("검색 '$query'(${expected.size}개)", 300) { book.pack.search(query) })
        }
        for (word in file.words.shuffled(Random(1)).take(200)) {
            assertEquals(word, book[word.id])
            assertTrue(book.judge.judge(word.id % count + 1, word.meanings.last()).let { it == io.github.ares_wjd.nihongo.words.Verdict.Correct || it is io.github.ares_wjd.nihongo.words.Verdict.OtherWord })
        }

        // 모두 배운 뒤 석 달 공부한 기록
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), StudyDatabase::class.java).allowMainThreadQueries().build()
        val records = RoomStudyStore(db)
        db.runInTransaction {
            for (id in 1..count - 50) records.saveState(wordState(id, DAY0 + id % 365))
            for (i in 0 until 9_000) records.addAnswer(AnswerLog(0, 0, DAY0 - 1 - i / 100, i + 1, QuestionType.MEANING_TYPING, Stage.REVIEW_3, Rating.GOOD, 5_000, 0, AnswerSource.STUDY, true))
        }
        val engine = StudyEngine(records, book, 10)
        time("정정 확인", 300) { applyCorrections(records, book, DAY0) }
        time("오늘 화면", 2_000) { engine.today(DAY0) }
        time("기록 화면", 2_000) { engine.records(DAY0) }
        time("공부 시작", 2_000) { engine.startSession(DAY0, Random(1)).next() }
        db.close()
    }
}
