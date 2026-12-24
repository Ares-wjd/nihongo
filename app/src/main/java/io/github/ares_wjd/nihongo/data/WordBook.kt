package io.github.ares_wjd.nihongo.data

import android.content.Context
import io.github.ares_wjd.nihongo.study.WordCatalog
import io.github.ares_wjd.nihongo.words.ConfusableGroup
import io.github.ares_wjd.nihongo.words.Edition
import io.github.ares_wjd.nihongo.words.Word
import io.github.ares_wjd.nihongo.words.WordFile
import io.github.ares_wjd.nihongo.words.WordJson

/** 앱에 든 단어 파일. */
class WordBook(file: WordFile, val groups: List<ConfusableGroup> = emptyList()) : WordCatalog {
    val edition: Edition = file.edition
    private val byId: Map<Int, Word> = file.words.associateBy { it.id }

    override val orderedIds: List<Int> = file.words.filter { it.isReady }.sortedBy { it.order }.map { it.id }

    /** 숨긴 단어도 찾을 수 있다. */
    operator fun get(wordId: Int): Word? = byId[wordId]
    override fun contains(wordId: Int) = byId[wordId]?.hidden == false
    override fun kanaLength(wordId: Int) = byId.getValue(wordId).kana.length

    companion object {
        /** 파일이 크므로 메인 스레드에서 부르지 않는다. */
        fun load(context: Context): WordBook {
            fun read(name: String) = context.assets.open("words/$name").bufferedReader().use { it.readText() }
            return WordBook(WordJson.readWords(read("words.json")), WordJson.readGroups(read("groups.json")))
        }
    }
}
