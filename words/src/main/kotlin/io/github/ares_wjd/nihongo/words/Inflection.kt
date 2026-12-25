package io.github.ares_wjd.nihongo.words

/** 예문에 쓰인 형태가 그 단어이거나 그 단어의 활용형인지 본다. */
object Inflection {
    private const val MASU = "(ます|ました|ません|ませんでした|ましょう|まして|たい|たく|たかった|なさい|ながら|すぎる|すぎます|すぎた)?"
    private const val NAI = "(ない|ないで|なかった|なく|なくて|なければ|せる|せて|れる|れて)"
    private const val TE = "(て|た|たら|たり|ちゃ|ちゃう|ちゃった|ちゃって|ちゃいました)"
    private const val DE = "(で|だ|だら|だり|じゃ|じゃう|じゃった|じゃって|じゃいました)"
    private const val I_ADJECTIVE =
        "(い|く|くて|くない|くなかった|かった|かったら|ければ|そう|すぎ|すぎる|すぎます|すぎた)"

    /** 사전형 끝 글자 → あ·い·え·お단, 음편과 이어지는 말 */
    private val GODAN = mapOf(
        'う' to Row("わいえお", "っ", TE), 'つ' to Row("たちてと", "っ", TE), 'る' to Row("らりれろ", "っ", TE),
        'む' to Row("まみめも", "ん", DE), 'ぶ' to Row("ばびべぼ", "ん", DE), 'ぬ' to Row("なにねの", "ん", DE),
        'く' to Row("かきけこ", "い", TE), 'ぐ' to Row("がぎげご", "い", DE), 'す' to Row("さしせそ", "し", TE),
    )

    private class Row(val columns: String, val sound: String, val te: String)

    fun matches(text: String, word: Word): Boolean =
        text == word.word || text == word.kana || patterns(word).any { it.matches(text) }

    private fun patterns(word: Word): List<Regex> = listOf(word.word, word.kana).distinct().mapNotNull { base ->
        when (word.pos) {
            PartOfSpeech.VERB_GODAN -> godan(base)?.let { if (Irregular.isHonorific(word.kana)) "$it|${base.dropLast(1)}い($MASU)" else it }
            PartOfSpeech.VERB_ICHIDAN -> base.stem("る")?.let { "$it($MASU|$NAI|$TE|よう|ろ|れば|られる|られて|られません)" }
            PartOfSpeech.VERB_IRREGULAR -> irregular(base)
            // いい, かっこいい는 よくない, かっこよかった처럼 활용한다.
            PartOfSpeech.ADJECTIVE_I -> if (Irregular.isGood(base)) base.dropLast(2) + "よ$I_ADJECTIVE" else base.stem("い")?.let { "$it$I_ADJECTIVE" }
            else -> null
        }?.toRegex()
    }

    private fun godan(base: String): String? {
        val row = GODAN[base.last()] ?: return null
        val (a, i, e, o) = row.columns.toList()
        // 行く만 い가 아니라 っ로 바뀐다.
        val sound = if (Irregular.isGo(base)) "っ" else row.sound
        return "${base.dropLast(1)}($a$NAI|$i$MASU|$e(る|ば|ます|ない|て)?|${o}う|$sound${row.te})"
    }

    private fun irregular(base: String): String? = when {
        base.endsWith("する") -> base.dropLast(2) + "(し($MASU|ない|$TE|よう|ろ)|すれば|させる|される)"
        base.endsWith("来る") -> base.dropLast(1) + "($MASU|ない|なかった|$TE|よう|い|れば|られる)"
        base.endsWith("くる") -> base.dropLast(2) + "(き($MASU|$TE)|こ(ない|なかった|よう|い|られる)|くれば)"
        else -> null
    }

    private fun String.stem(ending: String) = if (endsWith(ending)) dropLast(ending.length) else null
}
