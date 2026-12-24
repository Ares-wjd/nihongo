package io.github.ares_wjd.nihongo.data

import android.content.Context
import io.github.ares_wjd.nihongo.study.WordCatalog
import io.github.ares_wjd.nihongo.words.CorrectionKind
import io.github.ares_wjd.nihongo.words.Edition
import io.github.ares_wjd.nihongo.words.MeaningJudge
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordPack

/** 앱에 든 단어. */
class WordBook(val pack: WordPack) : WordCatalog {
    val edition: Edition get() = pack.edition
    val words: List<Word> get() = pack.words
    override val orderedIds: List<Int> get() = pack.readyIds

    /** 뜻 쓰기 채점과 오답 설명. */
    val judge = MeaningJudge(pack)

    /** 숨긴 단어도 찾을 수 있다. */
    operator fun get(wordId: Int): Word? = pack[wordId]
    override fun contains(wordId: Int) = wordId in pack
    override fun kanaLength(wordId: Int) = pack.kanaLength(wordId)
    override val correctedIds: Set<Int> get() = pack.correctedIds
    override fun correction(wordId: Int) = pack.corrections(wordId).lastOrNull()?.number ?: 0
    override fun correctedKinds(wordId: Int, after: Int): Set<CorrectionKind> =
        pack.corrections(wordId).filter { it.number > after }.flatMap { it.kinds }.toSet()

    companion object {
        fun load(context: Context) = WordBook(WordPack { name -> context.assets.open("words/$name").use { it.readBytes() } })
    }
}
