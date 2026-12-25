package io.github.ares_wjd.nihongo.words

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.time.LocalDate

/** 묶음의 파일([WordManifest.NAME]과 조각들)을 읽는 방법. */
fun interface WordFiles {
    fun open(name: String): InputStream

    companion object {
        fun of(files: Map<String, ByteArray>) = WordFiles { files.getValue(it).inputStream() }
    }
}

/** [from]바이트를 건너뛰고 [length]바이트. 모자라면 예외. */
private fun InputStream.readPart(from: Int, length: Int): ByteArray {
    var left = from.toLong()
    while (left > 0) left -= skip(left).also { if (it <= 0) throw EOFException() }
    return ByteArray(length).also { DataInputStream(this).readFully(it) }
}

/**
 * 단어 묶음. words/data의 JSON으로 만들며, 앱에 넣는 것과 받는 것이 같은 모양이다.
 *
 * 단어가 수만 개여도 바로 열리도록, 열 때는 안내표와 조각마다의 머리(번호와 품사 같은 짧은 목록)만 읽는다.
 * 단어 내용과 찾기용 글은 그 조각을 처음 쓸 때 읽는다. 그림은 볼 때 그 조각만 풀어 최근 몇 조각만 들고 있는다.
 */
class WordPack(val files: WordFiles) {
    val manifest: WordManifest = WordManifest.read(files.open(WordManifest.NAME).use { it.readBytes() }.decodeToString())
    val edition: Edition get() = manifest.edition

    /** 단어 자료 번호와 만든 날. */
    val dataVersion: Int get() = manifest.dataVersion
    val date: LocalDate = LocalDate.parse(manifest.date)
    private val wordChunks = manifest.of(ChunkKind.WORDS)

    /** 숨긴 단어까지 모든 고유 번호. 작은 것부터. */
    internal val ids = IntArray(manifest.words)
    private val orders = IntArray(manifest.words)
    private val flags = ByteArray(manifest.words)
    private val kanaLengths = ByteArray(manifest.words)
    private val positions = ByteArray(manifest.words)
    private val topics = ByteArray(manifest.words)

    /** 단어 내용이 조각의 글 안에서 시작하는 곳과 길이. */
    private val lineStarts = IntArray(manifest.words)
    private val lineLengths = IntArray(manifest.words)

    /** 단어마다 그림의 주인(그 그림을 쓰는 단어 중 가장 앞 번호). 없으면 0. 그림에 차례를 매기지 않아 앞에 그림이 늘어도 뒤 조각이 그대로다. */
    private val pictures = IntArray(manifest.words)
    private val corrections = HashMap<Int, List<Correction>>()

    /** 조각마다 첫 단어의 자리. 끝에 전체 수를 더한다. */
    private val chunkStarts = IntArray(wordChunks.size + 1)
    private val bodies: List<Lazy<Body>>
    val groups: List<ConfusableGroup>

    /** 고유 번호 → 목록의 자리. 없으면 -1 */
    private val places: IntArray

    init {
        var i = 0
        bodies = wordChunks.mapIndexed { number, chunk ->
            val head = open(chunk).use { input -> ByteBuffer.wrap(input.readPart(0, headLength(input))) }
            val count = head.getInt()
            require(count >= 1 && i + count <= ids.size) { "단어 수가 안내표와 다름" }
            var line = 0
            repeat(count) {
                ids[i] = head.getInt()
                require(ids[i] >= chunk.first && (i == 0 || ids[i] > ids[i - 1])) { "번호의 순서가 이상함" }
                orders[i] = head.getInt()
                flags[i] = head.get()
                kanaLengths[i] = head.get()
                positions[i] = head.get()
                topics[i] = head.get()
                lineStarts[i] = line
                lineLengths[i] = head.getInt()
                line += lineLengths[i]
                pictures[i] = head.getInt()
                val corrected = head.get().toInt()
                if (corrected > 0) corrections[ids[i]] = List(corrected) {
                    val correction = head.getInt()
                    val kinds = head.get().toInt()
                    Correction(correction, CorrectionKind.entries.filter { kind -> kinds and (1 shl kind.ordinal) != 0 })
                }
                i++
            }
            chunkStarts[number + 1] = i
            val lengths = IntArray(2) { head.getInt() }
            lazy { readBody(chunk, head.capacity() + 4, line, lengths[0], lengths[1]) }
        }
        require(i == ids.size) { "단어 수가 안내표와 다름" }
        places = IntArray((ids.maxOrNull() ?: 0) + 1) { -1 }
        ids.forEachIndexed { place, id -> places[id] = place }
        groups = open(manifest.of(ChunkKind.GROUPS).single()).use { input ->
            DataInputStream(input.buffered()).run { List(readInt()) { ConfusableGroup(readInt(), List(readInt()) { readInt() }) } }
        }
    }

    /** 조각의 내용. */
    private fun open(chunk: WordChunk): InputStream = WordBundle.unpack(files.open(chunk.file))

    private fun headLength(input: InputStream) = ByteBuffer.wrap(input.readPart(0, 4)).getInt().also { require(it in 0..WordBundle.LARGEST) { "조각의 머리가 이상함" } }

    /** 한 조각의 단어 내용과 찾기용 글. */
    private class Body(val lines: ByteArray, val answers: Lines, val search: Lines)

    private fun readBody(chunk: WordChunk, from: Int, lines: Int, answers: Int, search: Int) =
        open(chunk).use { Body(it.readPart(from, lines), Lines(it.readPart(0, answers)), Lines(it.readPart(0, search))) }

    private fun chunkOf(place: Int): Int = java.util.Arrays.binarySearch(chunkStarts, place).let { if (it >= 0) it else -it - 2 }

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
    val pictureCount: Int get() = pictures.filter { it > 0 }.toSet().size

    /** 풀어 놓은 그림 조각. */
    private class Pictures(content: ByteArray) {
        private val buffer = ByteBuffer.wrap(content)
        private val count = buffer.getInt().also { require(it in 1..content.size / 8) { "그림 조각의 머리가 이상함" } }
        private val owners = IntArray(count)
        private val starts = IntArray(count + 1).also { it[0] = 4 + count * 8 }

        init {
            for (i in 0 until count) { owners[i] = buffer.getInt(); starts[i + 1] = starts[i] + buffer.getInt() }
        }

        fun of(owner: Int): ByteArray {
            val i = java.util.Arrays.binarySearch(owners, owner)
            require(i >= 0) { "없는 그림: $owner" }
            buffer.position(starts[i])
            return ByteArray(starts[i + 1] - starts[i]).also(buffer::get)
        }
    }

    private val pictureChunks = manifest.of(ChunkKind.PICTURES)
    private val recentPictures = object : LinkedHashMap<WordChunk, Pictures>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<WordChunk, Pictures>?) = size > KEPT_PICTURE_CHUNKS
    }

    /** 그림의 내용. 없는 단어면 null. */
    fun pictureBytes(id: Int): ByteArray? = placeOf(id).takeIf { it >= 0 }?.let { pictures[it] }?.takeIf { it > 0 }?.let(::pictureOf)

    private fun pictureOf(owner: Int): ByteArray = synchronized(recentPictures) {
        val chunk = pictureChunks.last { it.first <= owner }
        recentPictures.getOrPut(chunk) { Pictures(open(chunk).use { it.readBytes() }) }.of(owner)
    }

    /** 그림. 없거나 그릴 수 없으면 null이고, 화면은 글자만 보여 준다. */
    fun picture(id: Int): WordArt? = runCatching { pictureBytes(id)?.let(WordArt::read) }.getOrNull()

    /** 모든 그림을 하나씩 읽어 본다. 읽을 수 없는 것이 있으면 예외. */
    internal fun readAllPictures() {
        for (owner in pictures.filter { it > 0 }.toSortedSet()) WordArt.read(pictureOf(owner))
    }

    internal fun forms(id: Int): WordForms? = entry(id).forms

    /** 뜻 쓰기에서 정답인 말(비교용 글자). */
    internal fun answers(id: Int): Set<String> = entry(id).answers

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
            Entry(WordJson.readWord(String(bodies[chunkOf(place)].value.lines, lineStarts[place], lineLengths[place], Charsets.UTF_8)))
        }
    }

    /** 단어마다 순서에서 몇 번째인지. 숨긴 단어는 -1. */
    private val ranks = IntArray(ids.size) { -1 }.also { ranks -> shownIds.forEachIndexed { rank, id -> ranks[places[id]] = rank } }

    /** 모든 조각에서 [part]가 든 단어. 순서 번호대로. */
    private fun find(part: String, lines: (Body) -> Lines): List<Int> =
        bodies.flatMapIndexed { i, body -> lines(body.value).find(part).map { ranks[chunkStarts[i] + it] } }.filter { it >= 0 }.sorted().map { shownIds[it] }

    /** 이 말이 정답인 단어. 순서 번호대로. [text]는 비교용 글자. */
    internal fun idsByAnswer(text: String): List<Int> = find("\t$text\t") { it.answers }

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
        return if (key.isEmpty()) readyIds else find(key) { it.search }.filter { has(places[it], READY) }
    }

    /** 첫 문제와 검색이 기다리지 않도록 미리 읽어 둔다. 그림은 읽지 않는다. */
    fun warmUp() = bodies.forEach { it.value }

    /** 한 줄에 단어 하나씩 번호대로 적은 글. 숨긴 단어의 줄은 비어 있다. */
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
        const val FORMAT = 3

        /** 조각 하나에 넣는 번호의 수. 바꾸면 모든 조각이 달라져 한 번 모두 다시 받지만, 앱은 그대로 읽는다. */
        const val CHUNK_WORDS = 500
        private const val HIDDEN = 1
        private const val READY = 2
        private const val OWN_EXAMPLE = 4
        private const val KEPT_WORDS = 400
        private const val KEPT_PICTURE_CHUNKS = 4

        /**
         * 묶음의 파일 이름과 내용. 조각의 내용은 그 구간의 단어와 그림으로만 정해지므로, 뒤에 단어를 붙여도 앞 조각은 그대로다.
         * [art]는 그림 이름마다의 [WordArt.toBytes]. 단어가 쓰는 그림만 한 번씩 넣는다. 없는 그림을 쓰는 단어는 그림 없는 단어가 된다.
         */
        fun build(file: WordFile, groups: List<ConfusableGroup>, art: Map<String, ByteArray> = emptyMap(), chunkWords: Int = CHUNK_WORDS): Map<String, ByteArray> {
            val words = file.words.sortedBy { it.id }
            val owners = HashMap<String, Int>()
            for (word in words) if (word.image in art) owners.putIfAbsent(word.image!!, word.id)
            val files = LinkedHashMap<String, ByteArray>()
            val chunks = mutableListOf<WordChunk>()
            fun add(kind: ChunkKind, first: Int, write: DataOutputStream.() -> Unit) {
                val content = bytes(write)
                val packed = WordBundle.pack(content)
                chunks += WordChunk(kind, first, packed.size, WordBundle.sha256(content)).also { files[it.file] = packed }
            }
            add(ChunkKind.GROUPS, 1) {
                writeInt(groups.size)
                for (group in groups) {
                    writeInt(group.distance)
                    writeInt(group.ids.size)
                    group.ids.forEach(::writeInt)
                }
            }
            for ((number, part) in words.groupBy { (it.id - 1) / chunkWords }) add(ChunkKind.WORDS, number * chunkWords + 1) { writeWords(part, owners) }
            val drawn = owners.entries.map { (name, owner) -> owner to art.getValue(name) }.sortedBy { it.first }
            for ((number, part) in drawn.groupBy { (it.first - 1) / chunkWords }) add(ChunkKind.PICTURES, number * chunkWords + 1) {
                writeInt(part.size)
                for ((owner, picture) in part) { writeInt(owner); writeInt(picture.size) }
                for ((_, picture) in part) write(picture)
            }
            files[WordManifest.NAME] = WordManifest.write(WordManifest(FORMAT, file.dataVersion, file.edition, words.size, file.date, chunks)).toByteArray()
            return files
        }

        private fun bytes(write: DataOutputStream.() -> Unit) = ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()

        /** 머리의 길이, 머리, 단어 내용, 정답인 말, 찾기용 글. */
        private fun DataOutputStream.writeWords(words: List<Word>, owners: Map<String, Int>) {
            fun text(line: (Word) -> String) = words.joinToString("") { (if (it.hidden) "" else line(it)) + "\n" }.toByteArray()
            val lines = words.map { WordJson.write(it).toByteArray() }
            val answers = text { word -> answersOf(word, FormBuilder.build(word)).joinToString("\t", "\t", "\t") }
            val search = text { word -> (listOf(word.word, word.kana) + word.meanings).joinToString("\t", transform = ::searchKey) }
            val head = bytes {
                writeInt(words.size)
                words.forEachIndexed { i, word ->
                    writeInt(word.id)
                    writeInt(word.order ?: 0)
                    writeByte((if (word.hidden) HIDDEN else 0) + (if (word.isReady) READY else 0) + if (word.example?.source is ExampleSource.Tatoeba) 0 else OWN_EXAMPLE)
                    writeByte(word.kana.length)
                    writeByte(word.pos.ordinal)
                    writeByte(TOPICS.indexOf(word.topic))
                    writeInt(lines[i].size)
                    writeInt(owners[word.image] ?: 0)
                    writeByte(word.corrections.size)
                    for (correction in word.corrections) {
                        writeInt(correction.number)
                        writeByte(correction.kinds.toSet().sumOf { 1 shl it.ordinal })
                    }
                }
                writeInt(answers.size)
                writeInt(search.size)
            }
            writeInt(head.size)
            write(head)
            lines.forEach(::write)
            write(answers)
            write(search)
        }

        /** 파일 없이 바로 만든다. 시험용. */
        fun of(words: List<Word>, groups: List<ConfusableGroup> = emptyList(), edition: Edition = Edition.TRIAL, dataVersion: Int = 1, date: String = "2026-01-01", art: Map<String, ByteArray> = emptyMap()): WordPack =
            WordPack(WordFiles.of(build(WordFile(edition, words, dataVersion, date), groups, art)))

        private fun answersOf(word: Word, forms: WordForms?): Set<String> =
            (word.accepted + forms?.same.orEmpty()).map(MeaningText::normalize).toSet()

        /** 띄어쓰기와 히라가나·가타카나, 대소문자를 가리지 않고 찾기 위한 글자. */
        fun searchKey(text: String): String = buildString {
            for (c in text) if (!c.isWhitespace()) append(if (c in 'ァ'..'ヶ') c - 0x60 else c.lowercaseChar())
        }
    }
}
