package io.github.ares_wjd.nihongo.words

import kotlinx.serialization.Serializable

/** 단어의 다른 형태 하나. [ko]는 그 형태가 되는 한국어. */
@Serializable
data class WordForm(val ja: String, val kana: String, val ko: List<String>)

/** 동사와 형용사의 다른 형태. 코드로 만들어 forms.json에 저장한다. */
@Serializable
data class WordForms(
    val id: Int,
    /** 일본어로 옮기면 기본형이 되는 한국어(먹는다, 먹어, 먹는, 먹을). 정답으로 친다. */
    val same: List<String> = emptyList(),
    val polite: WordForm? = null,
    val past: WordForm? = null,
    val negative: WordForm? = null,
)

@Serializable
data class FormFile(val forms: List<WordForms>)

object FormBuilder {
    private val PREDICATES = setOf(
        PartOfSpeech.VERB_GODAN, PartOfSpeech.VERB_ICHIDAN, PartOfSpeech.VERB_IRREGULAR, PartOfSpeech.ADJECTIVE_I, PartOfSpeech.ADJECTIVE_NA,
    )

    fun build(words: List<Word>): List<WordForms> = words.mapNotNull(::build)

    fun build(word: Word): WordForms? {
        if (word.pos !in PREDICATES) return word.polite?.let { WordForms(word.id, polite = it) }
        val accepted = word.accepted.map(MeaningText::normalize).toSet()
        val korean = word.accepted.mapNotNull { KoreanPredicate.of(it, word.pos) }

        // 인정 뜻이나 앞서 넣은 말과 같은 것은 뺀다. 한 말이 두 형태에 들어가지 않게 한다.
        val used = accepted.toMutableSet()
        fun fresh(list: List<String>) = list.filter { used.add(MeaningText.normalize(it)) }

        val same = fresh(korean.flatMap { listOfNotNull(it.plain, it.casual, it.adnominal, it.adnominalInPastShape, it.future) })
        val politeKo = fresh(korean.flatMap { it.polite })
        val pastKo = fresh(korean.flatMap { it.past })
        val negativeKo = fresh(korean.flatMap { it.negative })
        fun form(kind: JapaneseForm, ko: List<String>) = kind.of(word.word, word.kana, word.pos)?.let { (ja, kana) -> WordForm(ja, kana, ko) }?.takeIf { ko.isNotEmpty() }
        return WordForms(word.id, same, form(JapaneseForm.POLITE, politeKo), form(JapaneseForm.PAST, pastKo), form(JapaneseForm.NEGATIVE, negativeKo))
    }
}

/** 일본어의 존댓말·과거·부정. */
enum class JapaneseForm {
    POLITE, PAST, NEGATIVE;

    /** 표기와 가나. 그 형태를 쓰지 않는 말이면 null. */
    fun of(word: String, kana: String, pos: PartOfSpeech): Pair<String, String>? {
        if (word == "ない") return when (this) {
            POLITE -> "ないです" to "ないです"
            PAST -> "なかった" to "なかった"
            NEGATIVE -> null
        }
        if (pos == PartOfSpeech.VERB_GODAN && this == POLITE && Irregular.isHonorific(kana)) return word.dropLast(1) + "います" to kana.dropLast(1) + "います"
        return change(word, pos) to change(kana, pos)
    }

    private fun change(text: String, pos: PartOfSpeech): String {
        val stem = text.dropLast(1)
        return when (pos) {
            PartOfSpeech.VERB_GODAN -> godan(text)
            PartOfSpeech.VERB_ICHIDAN -> stem + pick("ます", "た", "ない")
            // 出てくる처럼 する, くる로 끝나는 말도 같게 활용한다.
            PartOfSpeech.VERB_IRREGULAR -> when {
                text.endsWith("する") -> text.dropLast(2) + pick("します", "した", "しない")
                text.endsWith("来る") -> stem + pick("ます", "た", "ない")
                text.endsWith("くる") -> text.dropLast(2) + pick("きます", "きた", "こない")
                else -> error("활용을 정하지 않은 말: $text")
            }
            PartOfSpeech.ADJECTIVE_I -> if (Irregular.isGood(text)) text.dropLast(2) + pick("いいです", "よかった", "よくない") else stem + pick("いです", "かった", "くない")
            PartOfSpeech.ADJECTIVE_NA -> text + pick("です", "だった", "じゃない")
            else -> error("활용하지 않는 말: $text")
        }
    }

    private fun godan(text: String): String {
        if (text == "ある") return pick("あります", "あった", "ない")
        val stem = text.dropLast(1)
        val (i, past, a) = GODAN.getValue(text.last())
        return stem + pick("${i}ます", if (Irregular.isGo(text)) "った" else past, "${a}ない")
    }

    private fun pick(polite: String, past: String, negative: String) = when (this) {
        POLITE -> polite
        PAST -> past
        NEGATIVE -> negative
    }

    private companion object {
        val GODAN = mapOf(
            'う' to Triple("い", "った", "わ"), 'つ' to Triple("ち", "った", "た"), 'る' to Triple("り", "った", "ら"),
            'む' to Triple("み", "んだ", "ま"), 'ぶ' to Triple("び", "んだ", "ば"), 'ぬ' to Triple("に", "んだ", "な"),
            'く' to Triple("き", "いた", "か"), 'ぐ' to Triple("ぎ", "いだ", "が"), 'す' to Triple("し", "した", "さ"),
        )
    }
}

/** 끝소리는 같지만 다르게 활용하는 일본어. 앞에 다른 말이 붙어도 같다. */
internal object Irregular {
    /** いい, かっこいい → よかった, かっこよかった. かわいい는 かわい에 い가 붙은 말이라 아니다. */
    fun isGood(text: String) = text.endsWith("いい") && !text.endsWith("かわいい")

    /** 行く, 連れていく → 行った, 連れていった */
    fun isGo(text: String) = text.endsWith("行く") || text.endsWith("いく")

    /** いらっしゃる, おっしゃる, くださる, なさる, ござる → いらっしゃいます. 한자로 적은 말(仰る)도 알도록 가나로 본다. */
    fun isHonorific(kana: String) = listOf("しゃる", "くださる", "なさる", "ござる").any(kana::endsWith)
}

object MeaningText {
    private val NOTE = "\\([^)]*\\)".toRegex()
    private val PUNCTUATION = setOf(
        CharCategory.CONNECTOR_PUNCTUATION, CharCategory.DASH_PUNCTUATION, CharCategory.START_PUNCTUATION, CharCategory.END_PUNCTUATION,
        CharCategory.INITIAL_QUOTE_PUNCTUATION, CharCategory.FINAL_QUOTE_PUNCTUATION, CharCategory.OTHER_PUNCTUATION,
    )

    // 빌드할 때와 기기에서 결과가 같아야 하므로 정규식의 글자 종류에 기대지 않는다.
    private fun ignored(c: Char) = c.isWhitespace() || c in '!'..'/' || c in ':'..'@' || c in '['..'`' || c in '{'..'~' || c.category in PUNCTUATION

    /** 비교용: 괄호 설명, 띄어쓰기, 문장부호를 지운다. */
    fun normalize(text: String): String = text.replace(NOTE, "").filterNot(::ignored)

    /** 화면용: 괄호 설명만 뺀다. */
    fun withoutNote(text: String): String = text.replace(NOTE, "").trim()
}
