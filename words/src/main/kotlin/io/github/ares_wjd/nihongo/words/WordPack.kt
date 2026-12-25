package io.github.ares_wjd.nihongo.words

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.time.LocalDate

/** 묶음의 파일을 읽는 방법. */
fun interface WordFiles {
    fun read(name: String): ByteArray

    /** 일부만 읽는다. 그림처럼 큰 파일은 통째로 읽지 않도록 따로 만든다. */
    fun read(name: String, from: Int, length: Int): ByteArray = read(name).inputStream().readPart(from, length)
}

/** [from]부터 [length]바이트. 모자라면 예외. */
fun java.io.InputStream.readPart(from: Int, length: Int): ByteArray {
    var left = from.toLong()
    while (left > 0) left -= skip(left).also { if (it <= 0) throw java.io.EOFException() }
    return ByteArray(length).also { java.io.DataInputStream(this).readFully(it) }
}

/**
 * 앱에 넣는 단어 묶음. 빌드할 때 words/data의 JSON으로 만든다.
 *
 * 단어가 수만 개여도 바로 열리도록, 열 때는 번호와 품사 같은 짧은 목록([INDEX])만 읽는다.
 * 단어 내용과 그림은 쓸 때 한 개씩, 뜻으로 단어를 찾는 글과 검색용 글은 처음 찾을 때 읽는다.
 */
class WordPack(private val files: WordFiles) {
    /** 묶음의 형식 번호 */
    val format: Int
    val edition: Edition

    /** 단어 자료 번호와 만든 날. */
    val dataVersion: Int
    val date: LocalDate
    private val ids: IntArray
    private val orders: IntArray
    private val flags: ByteArray
    private val kanaLengths: ByteArray
    private val positions: ByteArray
    private val topics: ByteArray
    private val lineStarts: IntArray

    /** 단어마다 그림의 번호. 없으면 -1. 여러 단어가 같은 그림을 쓸 수 있다. */
    private val pictures: IntArray
    private val pictureStarts: IntArray
    private val corrections = HashMap<Int, List<Correction>>()
    val groups: List<ConfusableGroup>

    /** 고유 번호 → 목록의 자리. 없으면 -1 */
    private val places: IntArray

    init {
        val index = ByteBuffer.wrap(files.read(INDEX))
        format = index.getInt()
        // 그림이 없던 1번 형식은 이미 내보낸 단어와 비교하는 데 쓴다.
        require(format in 1..FORMAT) { "모르는 단어 형식: $format" }
        dataVersion = index.getInt()
        date = LocalDate.ofEpochDay(index.getInt().toLong())
        edition = Edition.entries[index.get().toInt()]
        val size = index.getInt()
        ids = IntArray(size)
        orders = IntArray(size)
        flags = ByteArray(size)
        kanaLengths = ByteArray(size)
        positions = ByteArray(size)
        topics = ByteArray(size)
        lineStarts = IntArray(size + 1)
        pictures = IntArray(size) { -1 }
        for (i in 0 until size) {
            ids[i] = index.getInt()
            orders[i] = index.getInt()
            flags[i] = index.get()
            kanaLengths[i] = index.get()
            positions[i] = index.get()
            topics[i] = index.get()
            lineStarts[i + 1] = lineStarts[i] + index.getInt()
            if (format >= 2) pictures[i] = index.getInt()
            val count = index.get().toInt()
            if (count > 0) corrections[ids[i]] = List(count) {
                val number = index.getInt()
                val kinds = index.get().toInt()
                Correction(number, CorrectionKind.entries.filter { kind -> kinds and (1 shl kind.ordinal) != 0 })
            }
        }
        groups = List(index.getInt()) { ConfusableGroup(index.getInt(), List(index.getInt()) { index.getInt() }) }
        pictureStarts = IntArray((if (format >= 2) index.getInt() else 0) + 1)
        for (i in 1 until pictureStarts.size) pictureStarts[i] = pictureStarts[i - 1] + index.getInt()
        places = IntArray((ids.maxOrNull() ?: 0) + 1) { -1 }
        ids.forEachIndexed { i, id -> places[id] = i }
    }

    /** 숨기지 않은 단어를 순서 번호대로. */
    val shownIds: IntArray = ids.indices.filter { !has(it, HIDDEN) }
        .sortedBy { if (orders[it] == 0) Int.MAX_VALUE else orders[it] }.map { ids[it] }.toIntArray()

    /** 새 단어로 낼 수 있는 단어를 순서 번호대로. */
    val readyIds: List<Int> = shownIds.filter { has(places[it], READY) }

    /** 정정이 있는 단어. */
    val correctedIds: Set<Int> get() = corrections.keys

    /** 숨긴 단어까지 모두 센 수. */
    val size: Int get() = ids.size

    /** 고유 번호대로. 꺼낼 때마다 읽으므로 전부 훑는 일은 피한다. */
    val words: List<Word> = object : AbstractList<Word>() {
        override val size get() = ids.size
        override fun get(index: Int) = get(id = ids[index])!!
    }

    private fun has(place: Int, flag: Int) = flags[place].toInt() and flag != 0
    private fun placeOf(id: Int) = places.getOrElse(id) { -1 }

    /** 있고 숨기지 않은 단어인지. */
    operator fun contains(id: Int): Boolean = placeOf(id).let { it >= 0 && !has(it, HIDDEN) }
    fun kanaLength(id: Int): Int = kanaLengths[places[id]].toInt()
    fun position(id: Int): PartOfSpeech = PartOfSpeech.entries[positions[places[id]].toInt()]
    fun topic(id: Int): String? = TOPICS.getOrNull(topics[places[id]].toInt())
    fun corrections(id: Int): List<Correction> = corrections[id].orEmpty()

    /** 직접 쓴 예문을 쓰는 단어인지. 아니면 Tatoeba 예문이다. */
    fun hasOwnExample(id: Int): Boolean = has(places[id], OWN_EXAMPLE)

    /** 숨긴 단어도 찾을 수 있다. */
    operator fun get(id: Int): Word? = placeOf(id).takeIf { it >= 0 }?.let { entry(id).word }

    /** 묶음에 든 서로 다른 그림의 수. */
    val pictureCount: Int get() = pictureStarts.size - 1

    /** 그림의 내용. 없는 단어면 null. 볼 때마다 그 그림만 읽는다. */
    fun pictureBytes(id: Int): ByteArray? = placeOf(id).takeIf { it >= 0 }?.let { pictures[it] }?.takeIf { it >= 0 }?.let(::pictureAt)

    private fun pictureAt(number: Int) = files.read(PICTURES, pictureStarts[number], pictureStarts[number + 1] - pictureStarts[number])

    /** 그림. 없거나 그릴 수 없으면 null이고, 화면은 글자만 보여 준다. */
    fun picture(id: Int): WordArt? = runCatching { pictureBytes(id)?.let(WordArt::read) }.getOrNull()

    /** 모든 그림을 하나씩 읽어 본다. 읽을 수 없는 것이 있으면 예외. */
    internal fun readAllPictures() {
        require(pictures.all { it in -1 until pictureCount }) { "없는 그림 번호" }
        for (number in 0 until pictureCount) WordArt.read(pictureAt(number))
    }

    internal fun forms(id: Int): WordForms? = entry(id).forms

    /** 뜻 쓰기에서 정답인 말(비교용 글자). */
    internal fun answers(id: Int): Set<String> = entry(id).answers

    private val lines: ByteArray by lazy { files.read(WORDS) }

    private class Entry(val word: Word) {
        val forms: WordForms? by lazy { FormBuilder.build(word) }
        val answers: Set<String> by lazy { answersOf(word, forms) }
    }

    private val recent = object : LinkedHashMap<Int, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Entry>?) = size > KEPT_WORDS
    }

    private fun entry(id: Int): Entry = synchronized(recent) {
        recent.getOrPut(id) {
            val place = places[id]
            Entry(WordJson.readWord(String(lines, lineStarts[place], lineStarts[place + 1] - lineStarts[place], Charsets.UTF_8)))
        }
    }

    private val answerLines by lazy { Lines(files.read(ANSWERS)) }
    private val searchLines by lazy { Lines(files.read(SEARCH)) }

    /** 이 말이 정답인 단어. 순서 번호대로. [text]는 비교용 글자. */
    internal fun idsByAnswer(text: String): List<Int> = answerLines.find("\t$text\t").map { shownIds[it] }

    /**
     * 한국어 뜻([id]의 보여 주는 뜻)만 보고 떠올릴 수 있는 다른 단어. 순서 번호대로.
     * はい(네)와 四(네 개의 네)처럼 말만 같은 것은 품사로 가려 뺀다.
     */
    fun sameMeaning(id: Int): List<Word> {
        val word = get(id)!!
        return idsByAnswer(MeaningText.normalize(word.meanings.first())).filter { it != id && position(it).family == word.pos.family }.map { get(it)!! }.filter { it.kana != word.kana }
    }

    /** 표기, 가나, 뜻에 [query]가 든 단어. 순서 번호대로. 비어 있으면 전부. */
    fun search(query: String): List<Int> {
        val key = searchKey(query)
        return if (key.isEmpty()) readyIds else searchLines.find(key).map { shownIds[it] }.filter { has(places[it], READY) }
    }

    /** 첫 문제와 검색이 기다리지 않도록 미리 읽어 둔다. 그림은 읽지 않는다. */
    fun warmUp() {
        lines
        answerLines
        searchLines
    }

    /** 한 줄에 단어 하나씩 [shownIds] 순서로 적은 글. */
    private class Lines(bytes: ByteArray) {
        private val text = String(bytes, Charsets.UTF_8)

        /** [part]가 든 줄의 번호. */
        fun find(part: String): List<Int> = buildList {
            var line = 0
            var lineStart = 0
            var at = text.indexOf(part)
            while (at >= 0) {
                while (true) {
                    val end = text.indexOf('\n', lineStart)
                    if (at < end) break
                    line++
                    lineStart = end + 1
                }
                add(line)
                at = text.indexOf(part, text.indexOf('\n', at))
            }
        }
    }

    companion object {
        /** 묶음의 형식 번호. 파일의 모양이나 단어 항목의 뜻이 바뀌어 옛 앱이 읽을 수 없게 되면 올린다. */
        const val FORMAT = 2
        const val INDEX = "index.bin"
        private const val WORDS = "words.txt"
        private const val ANSWERS = "answers.txt"
        private const val SEARCH = "search.txt"

        /** 그림을 이어 붙인 파일. 필요한 그림만 바로 읽을 수 있게 압축하지 않고 넣는다. 앱에 넣을 때는 app/build.gradle.kts의 noCompress. */
        const val PICTURES = "pictures.pak"
        val FILES = listOf(INDEX, WORDS, ANSWERS, SEARCH, PICTURES)

        /** [format]번 형식의 묶음에 든 파일. */
        internal fun filesOf(format: Int) = if (format == 1) FILES - PICTURES else FILES
        private const val HIDDEN = 1
        private const val READY = 2
        private const val OWN_EXAMPLE = 4
        private const val KEPT_WORDS = 400

        /** 앱에 넣을 파일의 이름과 내용. [art]는 그림 이름마다의 [WordArt.toBytes]. 단어가 쓰는 그림만 한 번씩 넣는다. 없는 그림을 쓰는 단어는 그림 없는 단어가 된다. */
        fun build(file: WordFile, groups: List<ConfusableGroup>, art: Map<String, ByteArray> = emptyMap()): Map<String, ByteArray> {
            val words = file.words.sortedBy { it.id }
            val pictures = words.mapNotNull { it.image }.distinct().filter { it in art }
            val numbers = pictures.withIndex().associate { (i, name) -> name to i }
            val index = ByteArrayOutputStream()
            val lines = ByteArrayOutputStream()
            DataOutputStream(index).run {
                writeInt(FORMAT)
                writeInt(file.dataVersion)
                writeInt(LocalDate.parse(file.date).toEpochDay().toInt())
                writeByte(file.edition.ordinal)
                writeInt(words.size)
                for (word in words) {
                    val line = WordJson.write(word).toByteArray()
                    lines.write(line)
                    writeInt(word.id)
                    writeInt(word.order ?: 0)
                    writeByte((if (word.hidden) HIDDEN else 0) + (if (word.isReady) READY else 0) + if (word.example?.source is ExampleSource.Tatoeba) 0 else OWN_EXAMPLE)
                    writeByte(word.kana.length)
                    writeByte(word.pos.ordinal)
                    writeByte(TOPICS.indexOf(word.topic))
                    writeInt(line.size)
                    writeInt(numbers[word.image] ?: -1)
                    writeByte(word.corrections.size)
                    for (correction in word.corrections) {
                        writeInt(correction.number)
                        writeByte(correction.kinds.toSet().sumOf { 1 shl it.ordinal })
                    }
                }
                writeInt(groups.size)
                for (group in groups) {
                    writeInt(group.distance)
                    writeInt(group.ids.size)
                    group.ids.forEach(::writeInt)
                }
                writeInt(pictures.size)
                pictures.forEach { writeInt(art.getValue(it).size) }
            }
            val shown = words.filter { !it.hidden }.sortedBy { it.order ?: Int.MAX_VALUE }
            fun text(line: (Word) -> String) = shown.joinToString("") { line(it) + "\n" }.toByteArray()
            return mapOf(
                INDEX to index.toByteArray(),
                WORDS to lines.toByteArray(),
                ANSWERS to text { word -> answersOf(word, FormBuilder.build(word)).joinToString("\t", "\t", "\t") },
                SEARCH to text { word -> (listOf(word.word, word.kana) + word.meanings).joinToString("\t", transform = ::searchKey) },
                PICTURES to ByteArrayOutputStream().also { out -> pictures.forEach { out.write(art.getValue(it)) } }.toByteArray(),
            )
        }

        /** 파일 없이 바로 만든다. 시험용. */
        fun of(words: List<Word>, groups: List<ConfusableGroup> = emptyList(), edition: Edition = Edition.TRIAL, dataVersion: Int = 1, date: String = "2026-01-01", art: Map<String, ByteArray> = emptyMap()): WordPack =
            WordPack(build(WordFile(edition, words, dataVersion, date), groups, art)::getValue)

        private fun answersOf(word: Word, forms: WordForms?): Set<String> =
            (word.accepted + forms?.same.orEmpty()).map(MeaningText::normalize).toSet()

        /** 띄어쓰기와 히라가나·가타카나, 대소문자를 가리지 않고 찾기 위한 글자. */
        fun searchKey(text: String): String = buildString {
            for (c in text) if (!c.isWhitespace()) append(if (c in 'ァ'..'ヶ') c - 0x60 else c.lowercaseChar())
        }
    }
}
