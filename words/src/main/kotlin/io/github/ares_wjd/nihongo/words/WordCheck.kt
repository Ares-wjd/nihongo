package io.github.ares_wjd.nihongo.words

/** 단어 파일의 잘못을 모두 찾는다. 비어 있으면 통과. */
object WordCheck {
    private val KANA = "[ぁ-ゖァ-ヺー]+".toRegex()
    private val IMPORTANCE = 0..6

    fun check(file: WordFile, groups: List<ConfusableGroup>, previous: WordFile? = null): List<String> = buildList {
        val words = file.words
        val shown = words.filter { !it.hidden }

        if (words.map { it.id }.sorted() != (1..words.size).toList()) add("고유 번호가 1부터 빈칸과 중복 없이 이어지지 않음")
        if (shown.mapNotNull { it.order }.sorted() != (1..shown.size).toList()) add("순서 번호가 1부터 빈칸과 중복 없이 이어지지 않음")
        words.filter { it.hidden && it.order != null }.forEach { add("${it.label}: 숨긴 단어에 순서 번호가 있음") }
        if (shown.sortedBy { it.order ?: Int.MAX_VALUE }.map { it.id } != WordOrder(groups).arrange(words)) {
            add("저장된 순서가 스크립트 결과와 다름. ./gradlew :words:orderWords 를 실행할 것")
        }

        words.forEach { word -> problemsOf(word).forEach { add("${word.label}: $it") } }
        duplicates(shown) { it.word to it.kana }.forEach { add("단어 중복: ${it.joinToString { w -> w.label }}") }
        duplicates(shown.filter { it.meanings.isNotEmpty() }) { it.meanings.first() }
            .forEach { add("첫째 뜻 중복(${it.first().meanings.first()}): ${it.joinToString { w -> w.label }}") }

        val ids = words.map { it.id }.toSet()
        groups.forEachIndexed { i, group ->
            if (group.distance <= 0 || group.ids.size < 2 || group.ids.toSet().size != group.ids.size) add("묶음 ${i + 1}: 칸 수나 번호가 잘못됨")
            (group.ids - ids).forEach { add("묶음 ${i + 1}: 없는 고유 번호 $it") }
        }

        if (previous?.edition == Edition.RELEASE) addAll(changesFrom(previous, file))
        // 시험판에서 정식판으로 바뀔 때는 기록을 비우므로 정정이 필요 없다.
        if (previous != null && previous.edition == file.edition) addAll(missingCorrections(previous, file))
    }

    /** 저장된 다른 형태가 지금 단어 파일로 만든 것과 같은지. */
    fun checkForms(file: WordFile, forms: List<WordForms>): List<String> =
        if (forms == FormBuilder.build(file.words)) emptyList()
        else listOf("다른 형태 자료가 단어 파일과 맞지 않음. ./gradlew :words:buildForms 를 실행할 것")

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
    }

    /** 정식판은 고유 번호와 그 단어를 바꾸지 않는다. */
    private fun changesFrom(previous: WordFile, file: WordFile): List<String> = buildList {
        if (file.edition != Edition.RELEASE) add("정식판을 시험판으로 되돌릴 수 없음")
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
