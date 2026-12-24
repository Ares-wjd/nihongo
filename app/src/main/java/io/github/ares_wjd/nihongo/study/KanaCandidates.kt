package io.github.ares_wjd.nihongo.study

import java.text.Normalizer

/** 손글씨 인식 결과로 보여 줄 후보를 고른다. 정답이 무엇인지는 받지 않으므로 순서로 정답이 드러나지 않는다. */
object KanaCandidates {
    const val MAX = 6

    /** 크기나 점만 다른 글자. 하나가 나오면 함께 보여 준다. 히라가나로 적고 가타카나에도 같이 쓴다. */
    private val FAMILIES = ("かが きぎ くぐ けげ こご さざ しじ すず せぜ そぞ ただ ちぢ つっづ てで とど はばぱ ひびぴ ふぶぷ へべぺ ほぼぽ " +
        "やゃ ゆゅ よょ あぁ いぃ うぅ えぇ おぉ").split(" ")
    private val family: Map<Char, String> = (FAMILIES + FAMILIES.map(::toKatakana)).flatMap { set -> set.map { it to set } }.toMap()

    /** 손으로 쓰면 히라가나와 가타카나가 거의 같은 글자. */
    private const val SAME_SHAPE = "へべぺりかがきぎせぜうやも"

    /** 모양이 가나와 같은 한자와 기호. 한자는 보여 주지 않고 가나로 바꾼다. */
    private val LOOK_ALIKE = mapOf(
        '一' to 'ー', '-' to 'ー', '−' to 'ー', '—' to 'ー', '–' to 'ー', '―' to 'ー', '_' to 'ー', '~' to 'ー', '〜' to 'ー', '丨' to 'ー', '|' to 'ー',
        '力' to 'カ', '二' to 'ニ', '口' to 'ロ', '卜' to 'ト', '夕' to 'タ', '八' to 'ハ', '工' to 'エ', '千' to 'チ', '才' to 'オ', '又' to 'ヌ',
        '了' to 'ア', 'レ' to 'レ', '乙' to 'し', '三' to 'ミ', '∠' to 'レ', '√' to 'レ', '<' to 'く', '〈' to 'く', '丿' to 'ノ', '/' to 'ノ', '亻' to 'イ',
    )

    /** 알아볼 수 있는 글자인지. */
    fun isKana(c: Char) = c in 'ぁ'..'ゖ' || c in 'ァ'..'ヺ' || c == 'ー'

    /** [recognized]는 비슷한 순서. [katakana]면 가타카나를 앞에 둔다. */
    fun pick(recognized: List<String>, katakana: Boolean): List<Char> {
        val all = recognized.map { Normalizer.normalize(it.trim(), Normalizer.Form.NFKC) }.filter { it.length == 1 }
            .map { LOOK_ALIKE[it[0]] ?: it[0] }.filter(::isKana)
            .flatMap { c -> related(c).flatMap { r -> listOf(r) + (family[r].orEmpty().toList() - r) } }.distinct()
        val (first, later) = all.partition { it == 'ー' || isKatakana(it) == katakana }
        return (first + later).take(MAX)
    }

    private fun related(c: Char): List<Char> {
        val hiragana = if (isKatakana(c)) c - 0x60 else c
        return if (hiragana in SAME_SHAPE) listOf(c, if (isKatakana(c)) hiragana else c + 0x60) else listOf(c)
    }

    private fun isKatakana(c: Char) = c in 'ァ'..'ヺ'
    private fun toKatakana(text: String) = text.map { it + 0x60 }.joinToString("")

    /** 가타카나가 하나라도 있으면 가타카나 단어로 본다. */
    fun isKatakanaWord(kana: String) = kana.any(::isKatakana)
}
