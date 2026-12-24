package io.github.ares_wjd.nihongo.words

/** 뜻 쓰기 답 하나의 판정. */
sealed interface Verdict {
    data object Correct : Verdict

    /** 존댓말로 써서 말투만 다름 */
    data class Tone(val form: WordForm) : Verdict

    /** 과거나 부정 */
    data class OtherForm(val form: WordForm) : Verdict

    /** 다른 단어의 뜻. 순서 번호가 작은 것부터 */
    data class OtherWord(val ids: List<Int>) : Verdict

    /** 자음이나 모음 하나만 다르고 다른 단어의 뜻도 아님 */
    data object Typo : Verdict

    /** 목록에 없는 말 */
    data object Unlisted : Verdict
}

/** 뜻 쓰기를 판정하고 오답에 덧붙일 한 줄을 만든다. */
class MeaningJudge(words: List<Word>, forms: List<WordForms>) {
    private val words = words.associateBy { it.id }
    private val forms = forms.associateBy { it.id }

    /** 단어별 정답(비교용 글자) */
    private val answers: Map<Int, Set<String>> = words.associate { word ->
        word.id to (word.accepted + this.forms[word.id]?.same.orEmpty()).map(MeaningText::normalize).toSet()
    }

    /** 정답 → 그 뜻을 가진 단어들(순서 번호대로) */
    private val byMeaning: Map<String, List<Int>> = buildMap<String, MutableList<Int>> {
        for (word in words.filter { !it.hidden }.sortedBy { it.order ?: Int.MAX_VALUE }) {
            for (answer in answers.getValue(word.id)) getOrPut(answer) { mutableListOf() } += word.id
        }
    }

    /** 한 단어의 뜻으로 다른 단어도 정답이 되는지. */
    fun sharesMeaning(a: Int, b: Int): Boolean = answers.getValue(a).any { it in answers.getValue(b) }

    /** 쓴 글자가 없으면 null. */
    fun judge(wordId: Int, text: String): Verdict? {
        val typed = MeaningText.normalize(text)
        if (typed.isEmpty()) return null
        val own = answers.getValue(wordId)
        if (typed in own) return Verdict.Correct

        val form = forms[wordId]
        fun WordForm?.has() = this != null && ko.any { MeaningText.normalize(it) == typed }
        if (form?.polite.has()) return Verdict.Tone(form!!.polite!!)
        if (form?.past.has()) return Verdict.OtherForm(form!!.past!!)
        if (form?.negative.has()) return Verdict.OtherForm(form!!.negative!!)

        byMeaning[typed]?.let { return Verdict.OtherWord(it) }
        return if (own.any { Hangul.differsByOneLetter(it, typed) }) Verdict.Typo else Verdict.Unlisted
    }

    /** 오답일 때 정답 아래 보여 줄 한 줄. 없으면 null(정답만). */
    fun explain(wordId: Int, text: String, learned: (Int) -> Boolean): String? {
        val shown = text.trim().trimEnd { !it.isLetterOrDigit() }
        return when (val verdict = judge(wordId, text)) {
            is Verdict.Tone -> sentence(shown, verdict.form.ja, verdict.form.kana)
            is Verdict.OtherForm -> sentence(shown, verdict.form.ja, verdict.form.kana)
            is Verdict.OtherWord -> otherWord(shown, verdict.ids.firstOrNull(learned))
            else -> null
        }
    }

    /** 뜻 고르기, 듣고 고르기에서 다른 단어의 뜻을 골랐을 때. */
    fun explainMeaningChoice(pickedId: Int, learned: (Int) -> Boolean): String =
        otherWord(MeaningText.withoutNote(words.getValue(pickedId).meanings.first()), pickedId.takeIf(learned))

    /** 일본어 고르기에서 다른 단어를 골랐을 때. */
    fun explainJapaneseChoice(pickedId: Int): String {
        val word = words.getValue(pickedId)
        val meaning = MeaningText.withoutNote(word.meanings.first())
        return "${label(word.word, word.kana)}${topic(word.kana)} '$meaning'${if (closed(meaning)) "이라는" else "라는"} 뜻이에요."
    }

    private fun otherWord(shown: String, id: Int?): String {
        val word = id?.let(words::get) ?: return "$shown${topic(shown)} 다른 단어의 뜻이에요."
        return sentence(shown, word.word, word.kana)
    }

    private fun sentence(shown: String, ja: String, kana: String) =
        "$shown${topic(shown)} ${label(ja, kana)}${if (closed(kana)) "이에요" else "예요"}."

    private fun label(ja: String, kana: String) = if (ja == kana) ja else "$ja($kana)"

    private fun topic(text: String) = if (closed(text)) "은" else "는"

    /** 읽었을 때 받침으로 끝나는지. */
    private fun closed(text: String): Boolean = when (val last = text.last()) {
        'ん', 'ン' -> true
        in '0'..'9' -> last in "013678" // 영(십·백·천·만), 일, 삼, 육, 칠, 팔
        else -> Hangul.endsWithConsonant(text)
    }
}
