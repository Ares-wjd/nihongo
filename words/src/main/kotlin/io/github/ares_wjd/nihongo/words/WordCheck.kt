package io.github.ares_wjd.nihongo.words

/** 단어 파일의 잘못을 모두 찾는다. 비어 있으면 통과. */
object WordCheck {
    private val KANA = "[ぁ-ゖァ-ヺー]+".toRegex()
    private val IMPORTANCE = 0..6

    /** [art]와 [previousArt]는 지금과 이전 배포의 그림(이름 → 내용). 이전 것을 모르면 null. */
    fun check(file: WordFile, groups: List<ConfusableGroup>, previous: WordFile? = null, art: Map<String, ByteArray> = emptyMap(), previousArt: Map<String, ByteArray>? = null): List<String> = buildList {
        val words = file.words
        val shown = words.filter { !it.hidden }

        if (words.map { it.id }.sorted() != (1..words.size).toList()) add("고유 번호가 1부터 빈칸과 중복 없이 이어지지 않음")
        // 고유 번호가 1부터 이어지므로 순서 번호도 이어진다. 단어를 뒤에 붙이거나 숨겨도 다른 단어의 순서는 움직이지 않는다.
        shown.filter { it.order != it.id }.forEach { add("${it.label}: 순서 번호(${it.order})가 고유 번호와 다름") }
        words.filter { it.hidden && it.order != null }.forEach { add("${it.label}: 숨긴 단어에 순서 번호가 있음") }

        if (file.dataVersion < 0 || runCatching { java.time.LocalDate.parse(file.date) }.isFailure) add("단어 자료 번호나 날짜가 이상함(${file.dataVersion}, ${file.date})")
        if (previous != null) addAll(numberNotRaised(previous, file, previousArt?.let { samePictures(previous.pictures(it), file.pictures(art)) } ?: true))

        words.forEach { word -> problemsOf(word).forEach { add("${word.label}: $it") } }
        duplicates(shown) { it.word to it.kana }.forEach { add("단어 중복: ${it.joinToString { w -> w.label }}") }
        duplicates(shown.filter { it.meanings.isNotEmpty() }) { it.meanings.first() }
            .forEach { add("첫째 뜻 중복(${it.first().meanings.first()}): ${it.joinToString { w -> w.label }}") }

        val ids = words.map { it.id }.toSet()
        groups.forEachIndexed { i, group ->
            if (group.distance <= 0 || group.ids.size < 2 || group.ids.toSet().size != group.ids.size) add("묶음 ${i + 1}: 칸 수나 번호가 잘못됨")
            (group.ids - ids).forEach { add("묶음 ${i + 1}: 없는 고유 번호 $it") }
            // 순서대로 세워 이웃끼리만 견주면 나머지는 그보다 멀다.
            shown.filter { it.id in group.ids && it.order != null }.sortedBy { it.order }.zipWithNext { a, b ->
                if (b.order!! - a.order!! < group.distance) add("묶음 ${i + 1}: ${a.label}와 ${b.label}이 ${group.distance}칸보다 가까움(${b.order - a.order}칸)")
            }
        }

        if (previous?.edition == Edition.RELEASE) addAll(changesFrom(previous, file))
        // 시험판에서 정식판으로 바뀔 때는 기록을 비우므로 정정이 필요 없다.
        if (previous != null && previous.edition == file.edition) addAll(missingCorrections(previous, file))
    }

    /** 저장된 다른 형태가 지금 단어 파일로 만든 것과 같은지. */
    fun checkForms(file: WordFile, forms: List<WordForms>): List<String> =
        if (forms == FormBuilder.build(file.words)) emptyList()
        else listOf("다른 형태 자료가 단어 파일과 맞지 않음. ./gradlew :words:buildForms 를 실행할 것")

    /** 단어가 달라졌으면 번호도 커야 설치한 앱이 받는다. 정식판은 새로 센다. */
    private fun numberNotRaised(previous: WordFile, file: WordFile, samePictures: Boolean): List<String> =
        if (previous.edition != file.edition || file.dataVersion > previous.dataVersion || (samePictures && file.copy(date = previous.date, dataVersion = previous.dataVersion) == previous)) emptyList()
        else listOf("단어 자료${if (samePictures) "가" else "의 그림이"} 바뀌었는데 번호(dataVersion ${file.dataVersion})가 이전(${previous.dataVersion})보다 크지 않음")

    /** 단어마다 그림의 내용. */
    private fun WordFile.pictures(art: Map<String, ByteArray>): Map<Int, ByteArray> = words.mapNotNull { word -> art[word.image]?.let { word.id to it } }.toMap()

    private fun samePictures(before: Map<Int, ByteArray>, now: Map<Int, ByteArray>) = before.keys == now.keys && before.all { (id, picture) -> picture.contentEquals(now[id]) }

    /**
     * 이미 내보낸 단어([published], main의 words/dist)와 비교한다. 릴리스 없이 단어만 내보낸 것은 태그에 남지 않으므로 따로 본다.
     * 받은 사람의 기록이 그 번호와 정정에 연결돼 있으므로 시험판이어도 번호와 표기를 바꿀 수 없다. [publishedArt]는 그림이 없던 형식이면 null.
     */
    fun checkAgainstPublished(published: WordFile, file: WordFile, art: Map<String, ByteArray> = emptyMap(), publishedArt: Map<Int, ByteArray>? = null): List<String> =
        if (published.edition != file.edition) emptyList()
        else (numberNotRaised(published, file, publishedArt?.let { samePictures(it, file.pictures(art)) } ?: true) + changesFrom(published, file) + missingCorrections(published, file)).distinct().map { "내보낸 단어(${published.dataVersion}번)와 비교: $it" }

    /** 저장소에 올려 둔 받을 단어(words/dist의 안내표와 조각들)가 온전한지. 번호가 [file]과 같으면 내용도 같아야 한다. */
    fun checkPublished(file: WordFile, groups: List<ConfusableGroup>, manifest: String, art: Map<String, ByteArray> = emptyMap(), read: (String) -> ByteArray?): List<String> = buildList {
        // 형식을 올린 뒤 새 앱을 배포하기 전에는 옛 형식의 것이 그대로 올라가 있다.
        val old = runCatching { OldManifest.read(manifest) }.getOrElse { add("안내표를 읽을 수 없음(${it.message})"); return@buildList }
        if (old.format < WordPack.FORMAT) {
            val bytes = read(old.file)
            if (bytes == null) add("안내표의 단어 파일이 없음(${old.file})")
            else if (old.size != bytes.size || old.sha256 != WordBundle.sha256(bytes)) add("안내표가 단어 파일과 다름")
            // 옛 형식은 시험판만 내보냈고, 정식판은 번호를 새로 매겨 시험판과 견주지 않는다.
            if (old.edition == file.edition) add("같은 판의 단어가 옛 형식(${old.format})으로 올라가 있어 비교할 수 없음")
            return@buildList
        }
        val listed = runCatching { WordManifest.read(manifest) }.getOrElse { add("안내표를 읽을 수 없음(${it.message})"); return@buildList }
        if (manifest.toByteArray().size >= WordManifest.OLD_APP_LIMIT) add("안내표가 너무 커서 0.5.2까지의 앱이 앱 업데이트를 안내하지 못함(${manifest.toByteArray().size}바이트)")
        val before = size
        for (chunk in listed.chunks) {
            val bytes = read(chunk.file)
            if (bytes == null) add("안내표의 조각이 없음(${chunk.file})") else WordBundle.problem(chunk, bytes)?.let { add("안내표가 조각과 다름(${chunk.file}: $it)") }
        }
        if (size > before) return@buildList
        val pack = runCatching { WordPack(WordFiles { name -> if (name == WordManifest.NAME) manifest.byteInputStream() else read(name)!!.inputStream() }).also { WordBundle.problem(it, it) } }
        pack.exceptionOrNull()?.let { add("받을 단어를 열 수 없음(${it.message})"); return@buildList }
        if (listed.dataVersion > file.dataVersion) add("올려 둔 단어 번호(${listed.dataVersion})가 단어 파일(${file.dataVersion})보다 큼")
        // 크기는 압축 프로그램에 따라 다를 수 있으므로 내용만 견준다.
        fun WordManifest.content() = copy(chunks = chunks.map { it.copy(size = 0) })
        if (listed.dataVersion == file.dataVersion && listed.content() != WordPack(WordFiles.of(WordPack.build(file, groups, art))).manifest.content()) {
            add("올려 둔 단어가 같은 번호의 단어 파일과 다름. ./gradlew :words:publishWords 를 실행할 것")
        }
    }

    private fun problemsOf(word: Word): List<String> = buildList {
        if (word.word.isBlank()) add("표기가 없음")
        if (word.kana.isBlank()) add("가나가 없음") else if (!KANA.matches(word.kana)) add("가나 칸에 다른 글자가 있음(${word.kana})")
        if (word.meanings.isEmpty() || word.meanings.any { it.isBlank() }) add("뜻이 없음")
        val accepted = word.accepted.map(MeaningText::normalize)
        if (accepted.any { it.isEmpty() }) add("비교할 글자가 없는 뜻이 있음")
        val meanings = word.meanings.map(MeaningText::normalize)
        word.synonyms.filter { MeaningText.normalize(it) in meanings }.forEach { add("비슷한말이 인정 뜻과 같음($it)") }
        if (word.otherReadings.any { !KANA.matches(it) || it == word.kana } || word.otherReadings.toSet().size != word.otherReadings.size) add("다른 읽기가 잘못됨(${word.otherReadings})")
        word.polite?.let { if (!KANA.matches(it.kana) || it.ko.isEmpty()) add("존댓말 형태가 잘못됨") }
        if (word.corrections.map { it.number } != (1..word.corrections.size).toList()) add("정정 번호가 1부터 이어지지 않음")
        if (word.corrections.any { it.kinds.isEmpty() }) add("정정의 종류가 없음")
        if (word.topic !in TOPICS) add("모르는 주제(${word.topic})")
        if (word.importance !in IMPORTANCE) add("중요도가 0~6이 아님(${word.importance})")

        val example = word.example
        if (example == null || example.ja.isBlank() || example.ko.isBlank()) {
            add("예문이나 번역이 없음")
            return@buildList
        }
        val target = example.target
        if (target == null || !Inflection.matches(target, word)) add("예문 위치에 그 단어가 없음(${example.ja} → $target)")
        when (val source = example.source) {
            null -> add("예문 출처가 없음")
            is ExampleSource.Tatoeba -> if (source.id <= 0 || source.author.isBlank()) add("Tatoeba 번호나 작성자가 없음")
            ExampleSource.Own -> Unit
        }
        addAll(chunkProblems(word, example))
    }

    /** 덩어리와 그 안의 말이 문장을 빈틈과 겹침 없이 덮는지, 읽기와 배우는 단어가 맞는지. */
    private fun chunkProblems(word: Word, example: Example): List<String> = buildList {
        val ja = example.ja
        val parts = example.chunks.flatten()
        if (parts.isEmpty() || example.chunks.any { it.isEmpty() }) {
            add("예문에 덩어리가 없거나 빈 덩어리가 있음")
            return@buildList
        }
        var at = 0
        for (part in parts) {
            if (part.length <= 0 || part.start < at || part.start + part.length > ja.length) {
                add("예문의 말이 겹치거나 차례가 어긋남($ja, ${part.start}번째)")
                return@buildList
            }
            ja.substring(at, part.start).filterNot(::isMark).let { if (it.isNotEmpty()) add("예문의 '$it'이 어느 말에도 없음($ja)") }
            at = part.start + part.length
            val text = example.textOf(part)
            if (text.any(::isMark)) add("예문의 말에 문장 부호가 있음($text)")
            readingProblem(text, part.kana)?.let(::add)
            if (part.ko.isBlank() || part.ko.any { isKanji(it) || it in 'ぁ'..'ヿ' }) add("예문의 말에 뜻이 없거나 일본어가 섞임($text: ${part.ko})")
            part.base?.let { base ->
                readingProblem(base.word, base.kana)?.let(::add)
                if (base.ko.isBlank() || base.ko.any { isKanji(it) || it in 'ぁ'..'ヿ' }) add("사전형에 뜻이 없거나 일본어가 섞임(${base.word}: ${base.ko})")
                if (base.word == text) add("사전형이 예문의 말과 같음($text)")
            }
        }
        ja.substring(at).filterNot(::isMark).let { if (it.isNotEmpty()) add("예문의 '$it'이 어느 말에도 없음($ja)") }

        val target = parts.find { it.start == example.start && it.length == example.length }
        if (target == null) {
            add("배우는 단어의 위치와 똑같은 말이 없음(${example.target})")
        } else if (example.textOf(target) in listOf(word.word, word.kana)) {
            if ((target.kana ?: example.textOf(target)) !in listOf(word.kana) + word.otherReadings) add("배우는 단어의 읽기가 다름(${target.kana})")
        } else if (target.base?.word !in listOf(word.word, word.kana) || target.base!!.run { kana ?: this.word } != word.kana) {
            add("배우는 단어의 사전형이 다름(${example.target} → ${target.base?.word})")
        }
    }

    /** 가나 칸은 한자나 숫자가 있을 때만 적고, 그 말의 가나 부분과 맞아야 한다(食べたい → たべたい). */
    private fun readingProblem(text: String, kana: String?): String? {
        if (text.none(::needsKana)) return if (kana == null) null else "한자가 없는 말에 가나 칸이 있음($text)"
        if (kana == null || !KANA.matches(kana)) return "예문의 가나 칸이 비었거나 다른 글자가 있음($text: $kana)"
        val pattern = buildString { for ((i, c) in text.withIndex()) if (!needsKana(c)) append(Regex.escape("$c")) else if (i == 0 || !needsKana(text[i - 1])) append(".+") }
        return if (pattern.toRegex().matches(kana)) null else "예문의 가나가 표기와 맞지 않음($text: $kana)"
    }

    private fun needsKana(c: Char) = isKanji(c) || c.isDigit()

    private fun isMark(c: Char) = !c.isLetterOrDigit() && c != 'ー'

    /** 정식판은 고유 번호와 그 단어를 바꾸지 않는다. */
    private fun changesFrom(previous: WordFile, file: WordFile): List<String> = buildList {
        if (previous.edition == Edition.RELEASE && file.edition != Edition.RELEASE) add("정식판을 시험판으로 되돌릴 수 없음")
        val now = file.words.associateBy { it.id }
        for (old in previous.words) {
            val word = now[old.id]
            if (word == null) add("이전 배포의 ${old.label}이 없음. 빼려면 숨김으로 표시할 것")
            else if (word.word != old.word) add("이전 배포의 ${old.label}이 ${word.label}으로 바뀜")
        }
    }

    /** 보여 주는 뜻이나 읽기를 바꿨으면 정정이 있어야 이미 배운 단어를 다시 낸다. */
    private fun missingCorrections(previous: WordFile, file: WordFile): List<String> = buildList {
        val now = file.words.associateBy { it.id }
        for (old in previous.words) {
            val word = now[old.id] ?: continue
            if (word.corrections.take(old.corrections.size) != old.corrections) add("${word.label}: 이전 배포의 정정 목록이 바뀜")
            val kinds = word.corrections.drop(old.corrections.size).flatMap { it.kinds }
            if (word.meanings.firstOrNull() != old.meanings.firstOrNull() && CorrectionKind.MEANING !in kinds) {
                add("${word.label}: 보여 주는 뜻이 '${old.meanings.firstOrNull()}'에서 '${word.meanings.firstOrNull()}'로 바뀌었는데 뜻 정정이 없음")
            }
            if (word.kana != old.kana && CorrectionKind.READING !in kinds) add("${word.label}: 읽기가 ${old.kana}에서 바뀌었는데 읽기 정정이 없음")
        }
    }

    private fun <K> duplicates(words: List<Word>, key: (Word) -> K) = words.groupBy(key).values.filter { it.size > 1 }

    private val Word.label get() = "$id $word($kana)"
}
