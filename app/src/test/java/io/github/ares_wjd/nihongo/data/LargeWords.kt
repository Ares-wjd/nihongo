package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.words.ConfusableGroup
import io.github.ares_wjd.nihongo.words.Edition
import io.github.ares_wjd.nihongo.words.ExampleSource
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordArt
import io.github.ares_wjd.nihongo.words.WordFile
import io.github.ares_wjd.nihongo.words.WordJson
import java.io.File
import kotlin.random.Random

/** 시험용으로만 만드는 큰 단어 파일. 실제 단어 앞에 글자를 붙여 서로 다른 단어로 늘린다. 앱에는 넣지 않는다. */
object LargeWords {
    private const val KANA = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわ"
    private const val HANGUL = "가나다라마바사아자차카타파하거너더러머버서어저처커터퍼허고노도로모보소오조초코토포호"

    private val source = File("../words/data")
    private val base by lazy { WordJson.readWords(source.resolve("words.json").readText()).words }

    fun make(count: Int) = WordFile(Edition.RELEASE, (0 until count).map { i -> grow(base[i % base.size], i / base.size, i + 1) })

    /** [make]한 단어 앞에서부터 [pictures]개가 저마다 다른 그림을 갖게 한다. 실제 그림의 점을 조금씩 옮겨 만든다. */
    fun draw(file: WordFile, pictures: Int): Pair<WordFile, Map<String, ByteArray>> {
        val real = WordServer.ART.toSortedMap().values.map(WordArt::read)
        val art = (0 until pictures).associate { i ->
            val random = Random(i)
            val shapes = real[i % real.size].shapes.map { WordArt.Shape(it.fill, it.stroke, it.strokeWidth, it.steps, IntArray(it.points.size) { n -> it.points[n] + random.nextInt(-9, 10) }) }
            "pic_$i" to WordArt(shapes).toBytes()
        }
        return file.copy(words = file.words.mapIndexed { i, word -> word.copy(image = if (i < pictures) "pic_$i" else null) }) to art
    }

    fun groups(count: Int): List<ConfusableGroup> = WordJson.readGroups(source.resolve("groups.json").readText()).let { groups ->
        (0 until count / base.size).flatMap { round -> groups.map { ConfusableGroup(it.distance, it.ids.map { id -> id + round * base.size }) } }
    }

    private fun grow(word: Word, round: Int, id: Int): Word {
        if (round == 0) return word.copy(id = id, order = id)
        val kana = "${KANA[round % KANA.length]}${KANA[round / KANA.length % KANA.length]}"
        val korean = "${HANGUL[round % HANGUL.length]}${HANGUL[round / HANGUL.length % HANGUL.length]}"
        fun ko(text: String) = "$korean $text"
        return word.copy(
            id = id, order = id,
            // 来る는 앞에 글자를 붙이면 활용을 정할 수 없어 する로 바꾼다.
            word = kana + if (word.word == "来る") "する" else word.word, kana = kana + if (word.word == "来る") "する" else word.kana,
            meanings = word.meanings.map(::ko), synonyms = word.synonyms.map(::ko).ifEmpty { listOf(ko("비슷한 ${word.meanings.first()}")) },
            example = word.example!!.copy(
                ja = kana + word.example!!.ja, length = word.example!!.length + 2,
                source = ExampleSource.Tatoeba(1_000_000L + id, "author_${id % 700}"),
            ),
            image = null,
        )
    }
}
