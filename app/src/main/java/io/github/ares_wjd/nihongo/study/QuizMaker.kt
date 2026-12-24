package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.ConfusableGroup
import io.github.ares_wjd.nihongo.words.MeaningJudge
import io.github.ares_wjd.nihongo.words.PartOfSpeech
import io.github.ares_wjd.nihongo.words.Word
import kotlin.math.ceil
import kotlin.random.Random

/** 화면에 낼 문제의 내용. */
sealed interface Quiz {
    val word: Word
}

/** [options]는 정답을 넣어 섞은 보기. 뜻 고르기와 듣고 고르기는 뜻을, 일본어 고르기는 표기와 가나를 보여 준다. */
data class ChoiceQuiz(override val word: Word, val type: QuestionType, val options: List<Word>) : Quiz

data class TypingQuiz(override val word: Word) : Quiz

/** [tiles]는 정답 글자와 틀린 글자를 섞은 가나. */
data class BuildQuiz(override val word: Word, val tiles: List<Char>) : Quiz

/** 문제의 보기와 타일을 만든다. */
class QuizMaker(
    words: List<Word>,
    groups: List<ConfusableGroup>,
    private val judge: MeaningJudge,
    private val config: StudyConfig = StudyConfig(),
) {
    private val words = words.filter { !it.hidden }
    private val byId = words.associateBy { it.id }
    private val confusable: Map<Int, Set<Int>> = buildMap<Int, MutableSet<Int>> {
        for (group in groups) for (id in group.ids) getOrPut(id) { mutableSetOf() } += group.ids - id
    }

    fun make(question: Question, learned: (Int) -> Boolean, random: Random): Quiz {
        val word = byId.getValue(question.wordId)
        return when (question.type) {
            QuestionType.MEANING_CHOICE, QuestionType.WORD_CHOICE, QuestionType.LISTENING_CHOICE ->
                ChoiceQuiz(word, question.type, (wrongOptions(word, question, learned, random) + word).shuffled(random))
            QuestionType.MEANING_TYPING -> TypingQuiz(word)
            QuestionType.KANA_BUILD -> BuildQuiz(word, tiles(word.kana, question.stage, random))
            QuestionType.KANA_WRITE -> error("가나 쓰기 화면은 아직 없음")
        }
    }

    private fun wrongOptions(word: Word, question: Question, learned: (Int) -> Boolean, random: Random): List<Word> {
        val similarIds = confusable[word.id].orEmpty()
        // 둘 다 정답이 될 수 있는 단어는 어떤 경우에도 넣지 않는다.
        val candidates = words.filter {
            it.id != word.id && !judge.sharesMeaning(it.id, word.id) &&
                (question.type != QuestionType.LISTENING_CHOICE || it.kana != word.kana)
        }.shuffled(random)
        fun samePos(other: Word) = family(other.pos) == family(word.pos)

        val similar = if (question.stage >= config.similarOptionsFrom) {
            candidates.filter { it.id in similarIds || (samePos(it) && it.topic == word.topic) }
                .sortedWith(compareBy({ it.id !in similarIds }, { !learned(it.id) }))
                .take(config.similarOptions)
        } else {
            emptyList()
        }
        // 나머지는 품사가 같고 헷갈리는 묶음이 아닌 단어. 숫자처럼 같은 품사가 모두 한 묶음이면 묶음 안에서 고른다.
        val plain = (candidates - similar.toSet())
            .sortedWith(compareBy({ !samePos(it) }, { it.id in similarIds }, { !learned(it.id) }))
        return similar + plain.take(config.wrongOptions - similar.size)
    }

    /** 활용만 다른 동사끼리는 같은 품사로 본다. */
    private fun family(pos: PartOfSpeech) = when (pos) {
        PartOfSpeech.VERB_GODAN, PartOfSpeech.VERB_ICHIDAN, PartOfSpeech.VERB_IRREGULAR -> PartOfSpeech.VERB_GODAN
        PartOfSpeech.ADJECTIVE_I, PartOfSpeech.ADJECTIVE_NA -> PartOfSpeech.ADJECTIVE_I
        else -> pos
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
