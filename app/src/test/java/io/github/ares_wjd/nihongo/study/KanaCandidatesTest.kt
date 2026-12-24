package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.WordJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KanaCandidatesTest {
    private fun hiragana(vararg results: String) = KanaCandidates.pick(results.toList(), katakana = false).joinToString("")
    private fun katakana(vararg results: String) = KanaCandidates.pick(results.toList(), katakana = true).joinToString("")

    @Test
    fun `한자와 기호, 여러 글자, 다른 글자는 뺀다`() {
        assertEquals("ね", hiragana("年", "ね", "!", "A", "7", "ねこ", "", "가"))
        assertEquals("", hiragana("水", "火", "?"))
    }

    @Test
    fun `크기나 점만 다른 글자는 함께 나온다`() {
        assertEquals("つっづ", hiragana("つ"))
        assertEquals("っつづ", hiragana("っ"))
        assertEquals("はばぱ", hiragana("は"))
        assertEquals("とど", hiragana("と"))
        assertEquals("ツッヅ", katakana("ツ"))
        assertEquals("ィイ", katakana("ィ"))
        assertTrue(hiragana("か").startsWith("かが"))
    }

    @Test
    fun `단어의 글자 종류를 앞에 둔다`() {
        assertEquals("しじシジ", hiragana("シ", "し"))
        assertEquals("シジしじ", katakana("し", "シ"))
        // 손으로 쓰면 같은 모양인 글자는 다른 종류도 함께
        assertEquals("へべぺヘベペ", hiragana("ヘ"))
        assertEquals("ヘベペへべぺ", katakana("へ"))
        assertTrue(KanaCandidates.isKatakanaWord("コーヒー"))
        assertTrue(!KanaCandidates.isKatakanaWord("みず"))
    }

    @Test
    fun `모양이 같은 한자는 가나로 바꾸고 한자는 보이지 않는다`() {
        assertEquals("カガ", katakana("力").take(2))
        assertEquals("ニ", katakana("二"))
        assertEquals("ロ", katakana("口"))
        assertEquals("ー", katakana("一"))
        assertEquals("ー", katakana("-", "—", "ー"))
        assertEquals("ガ", katakana("ガ").take(1)) // 점이 따로 붙은 글자도 한 글자로 본다.
    }

    @Test
    fun `최대 6개이고 겹치지 않으며 가나뿐이다`() {
        val many = listOf("ほ", "は", "け", "ほ", "に", "ま", "保", "ボ")
        for (katakana in listOf(true, false)) {
            val picked = KanaCandidates.pick(many, katakana)
            assertEquals(6, picked.size)
            assertEquals(6, picked.toSet().size)
            assertTrue(picked.all(KanaCandidates::isKana))
        }
        assertEquals("ほぼぽはばぱ", hiragana(*many.toTypedArray()))
    }

    @Test
    fun `앱에 든 모든 단어의 글자를 후보에서 고를 수 있다`() {
        for (word in WordJson.readWords(File("../words/data/words.json").readText()).words) for (c in word.kana) {
            assertTrue("${word.kana} $c", c in KanaCandidates.pick(listOf(c.toString()), KanaCandidates.isKatakanaWord(word.kana)))
        }
    }
}
