package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.Hangul
import io.github.ares_wjd.nihongo.words.MeaningJudge
import io.github.ares_wjd.nihongo.words.MeaningText
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordPack
import kotlin.math.ceil
import kotlin.random.Random

/** 화면에 낼 문제의 내용. */
sealed interface Quiz {
    val word: Word
}

/** [options]는 정답을 넣어 섞은 보기. 뜻 고르기와 듣고 고르기는 뜻을, 일본어 고르기는 표기와 가나를 보여 준다. */
data class ChoiceQuiz(override val word: Word, val type: QuestionType, val options: List<Word>) : Quiz

data class TypingQuiz(override val word: Word) : Quiz

/** 가나로 답하는 문제. */
sealed interface KanaQuiz : Quiz {
    val alternatives: List<Alternative>
}

/** 정답은 아니지만 틀린 것도 아닌 답. [notice]로 알리고 벌점 없이 다시 쓰게 한다. */
data class Alternative(val kana: String, val notice: String)

/** [written]이 다른 읽기이거나 한국어 뜻이 같은 다른 단어인지. 정답이면 null. */
fun KanaQuiz.alternativeOf(written: String): Alternative? = when {
    written == word.kana -> null
    else -> alternatives.firstOrNull { it.kana == written }
        // 정답보다 긴 답은 칸에 다 들어가지 않으므로 칸이 찰 때까지 맞게 썼으면 그 답을 쓰려던 것으로 본다.
        ?: alternatives.firstOrNull { written.length == word.kana.length && it.kana.startsWith(written) }
}

/** 정답보다 짧은 다른 답을 다 써서, 칸이 남았지만 더 쓸 것이 없는지. 정답의 앞부분이기도 하면 이어서 쓰게 둔다. */
fun KanaQuiz.endsEarly(written: String): Boolean =
    written.length < word.kana.length && alternatives.any { it.kana == written } && !word.kana.startsWith(written)

/** [tiles]는 정답 글자와 틀린 글자를 섞은 가나. */
data class BuildQuiz(override val word: Word, val tiles: List<Char>, override val alternatives: List<Alternative> = emptyList()) : KanaQuiz

/** 손가락으로 가나를 쓴다. */
data class WriteQuiz(override val word: Word, override val alternatives: List<Alternative> = emptyList()) : KanaQuiz

/** 문제의 보기와 타일을 만든다. */
class QuizMaker(private val pack: WordPack, private val judge: MeaningJudge, private val config: StudyConfig = StudyConfig()) {
    fun make(question: Question, learned: (Int) -> Boolean, random: Random): Quiz {
        val word = pack[question.wordId]!!
        return when (question.type) {
            QuestionType.MEANING_CHOICE, QuestionType.WORD_CHOICE, QuestionType.LISTENING_CHOICE ->
                ChoiceQuiz(word, question.type, (wrongOptions(word, question, learned, random) + word).shuffled(random))
            QuestionType.MEANING_TYPING -> TypingQuiz(word)
            QuestionType.KANA_BUILD -> BuildQuiz(word, tiles(word.kana, question.stage, random), alternatives(word))
            QuestionType.KANA_WRITE -> WriteQuiz(word, alternatives(word))
        }
    }

    private fun alternatives(word: Word): List<Alternative> {
        // 方(분, 사람)와 分(분, 시간)처럼 한국어 글자만 같은 말도 있어 "같은 뜻"이라고 하지 않고 그 글자를 보여 준다.
        val meaning = MeaningText.withoutNote(word.meanings.first())
        val also = "도 '$meaning'${if (Hangul.endsWithConsonant(meaning)) "이에요" else "예요"}. 이번에는 다른 단어로 써 보세요"
        return word.otherReadings.map { Alternative(it, "${it}도 맞아요. 이번에는 다른 읽기로 써 보세요") } +
            pack.sameMeaning(word.id).map { Alternative(it.kana, (if (it.word == it.kana) it.kana else "${it.word}(${it.kana})") + also) }
    }

    private fun wrongOptions(word: Word, question: Question, learned: (Int) -> Boolean, random: Random): List<Word> {
        val similarIds = pack.groups.filter { word.id in it.ids }.flatMap { it.ids }.toSet()
        val shuffled = pack.shownIds.copyOf().apply { shuffle(random) }
        fun samePos(id: Int) = pack.position(id).family == word.pos.family

        // 둘 다 정답이 될 수 있는 단어는 어떤 경우에도 넣지 않는다.
        fun usable(id: Int) = id != word.id && !judge.sharesMeaning(id, word.id) &&
            (question.type != QuestionType.LISTENING_CHOICE || pack[id]!!.kana != word.kana)

        /** 순위가 낮은 것부터 [count]개. 단어가 많아도 빠르도록 앞에서부터 필요한 만큼만 살핀다. 순위가 -1이면 뺀다. */
        fun pick(count: Int, rank: (Int) -> Int): List<Int> {
            val ranks = IntArray(shuffled.size) { rank(shuffled[it]) }
            return (0..MAX_RANK).asSequence().flatMap { r -> shuffled.indices.asSequence().filter { ranks[it] == r } }
                .map { shuffled[it] }.filter(::usable).take(count).toList()
        }
        fun Boolean.orLater(weight: Int) = if (this) 0 else weight

        val similar = if (question.stage < config.similarOptionsFrom) emptyList() else pick(config.similarOptions) { id ->
            if (id in similarIds || (pack.topic(id) == word.topic && samePos(id))) (id in similarIds).orLater(2) + learned(id).orLater(1) else -1
        }
        // 나머지는 품사가 같고 헷갈리는 묶음이 아닌 단어. 숫자처럼 같은 품사가 모두 한 묶음이면 묶음 안에서 고른다.
        val plain = pick(config.wrongOptions - similar.size) { id ->
            if (id in similar) -1 else samePos(id).orLater(4) + (id !in similarIds).orLater(2) + learned(id).orLater(1)
        }
        return (similar + plain).map { pack[it]!! }
    }

    private fun tiles(kana: String, stage: Stage, random: Random): List<Char> {
        val times = if (stage >= config.moreTilesFrom) config.moreTiles else config.tiles
        val extra = ceil(kana.length * times).toInt() - kana.length
        val confusing = kana.toSet().flatMap { LOOK_ALIKE[it].orEmpty() }.distinct().shuffled(random)
        val others = (if (kana.any { it in 'ァ'..'ヺ' }) KATAKANA else HIRAGANA).shuffled(random)
        val wrong = (confusing + others).distinct().filter { it !in kana }.take(extra)
        return (kana.toList() + wrong).shuffled(random)
    }

    private companion object {
        const val MAX_RANK = 7

        /** 모양이나 소리가 헷갈리는 가나. 히라가나로 적고 가타카나에도 같이 쓴다. */
        val SOUND_ALIKE = "かが きぎ くぐ けげ こご さざ しじ すず せぜ そぞ ただ ちぢ つづっ てで とど はばぱ ひびぴ ふぶぷ へべぺ ほぼぽ やゃ ゆゅ よょ おを いえ".split(" ")
        val HIRAGANA_SHAPE = "ぬめ わねれ さき ちさ るろ はほ まも いり こに あお くへ しつ たに うら".split(" ")
        val KATAKANA_SHAPE = "シツ ソン クワ ウフ コユ チテ ナメ ヌス マム ルレ アマ タク シミ ーニ".split(" ")

        fun String.toKatakana() = map { if (it in 'ぁ'..'ゖ') it + 0x60 else it }.joinToString("")

        val LOOK_ALIKE: Map<Char, Set<Char>> = buildMap<Char, MutableSet<Char>> {
            for (set in SOUND_ALIKE + SOUND_ALIKE.map { it.toKatakana() } + HIRAGANA_SHAPE + KATAKANA_SHAPE) {
                for (c in set) getOrPut(c) { mutableSetOf() } += set.toSet() - c
            }
        }
        val HIRAGANA = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわん".toList()
        val KATAKANA = HIRAGANA.joinToString("").toKatakana().toList()
    }
}
