package io.github.ares_wjd.nihongo.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordCheckTest {
    private val good = WordOrder(emptyList()).renumber((1..12).map { word(it, TOPICS[it % TOPICS.size]) })

    private fun check(words: List<Word>, edition: Edition = Edition.TRIAL, previous: WordFile? = null, groups: List<ConfusableGroup> = emptyList()) =
        WordCheck.check(WordFile(edition, words), groups, previous)

    private fun changed(id: Int, change: (Word) -> Word) = good.map { if (it.id == id) change(it) else it }

    private fun assertProblem(text: String, problems: List<String>) = assertTrue("$problems", problems.any { text in it })

    @Test
    fun `바른 파일은 통과한다`() = assertEquals(emptyList<String>(), check(good))

    @Test
    fun `번호의 빈칸과 중복, 다른 순서를 잡는다`() {
        assertProblem("고유 번호가", check(good.dropLast(2) + good.last()))
        assertProblem("고유 번호가", check(good + good.last()))
        assertProblem("순서 번호가", check(changed(3) { it.copy(order = 1) }))
        assertProblem("순서 번호가", check(changed(3) { it.copy(order = null) }))
        val swapped = good.map { when (it.order) { 1 -> it.copy(order = 2); 2 -> it.copy(order = 1); else -> it } }
        assertProblem("스크립트 결과와 다름", check(swapped))
        assertProblem("숨긴 단어에", check(changed(3) { it.copy(hidden = true) }))
    }

    @Test
    fun `빠진 항목을 잡는다`() {
        assertProblem("표기가 없음", check(changed(2) { it.copy(word = "") }))
        assertProblem("가나가 없음", check(changed(2) { it.copy(kana = "") }))
        assertProblem("뜻이 없음", check(changed(2) { it.copy(meanings = emptyList()) }))
        assertProblem("모르는 주제", check(changed(2) { it.copy(topic = "날씨") }))
        assertProblem("예문이나 번역이 없음", check(changed(2) { it.copy(example = null) }))
        assertProblem("예문이나 번역이 없음", check(changed(2) { it.copy(example = it.example!!.copy(ko = "")) }))
        assertProblem("출처가 없음", check(changed(2) { it.copy(example = it.example!!.copy(source = null)) }))
        assertProblem("작성자가 없음", check(changed(2) { it.copy(example = it.example!!.copy(source = ExampleSource.Tatoeba(3, ""))) }))
    }

    @Test
    fun `중복과 가나 칸의 다른 글자, 잘못된 묶음을 잡는다`() {
        assertProblem("단어 중복", check(changed(2) { it.copy(word = good[0].word, kana = good[0].kana) }))
        assertProblem("첫째 뜻 중복", check(changed(2) { it.copy(meanings = good[0].meanings) }))
        listOf("語", "go", "ご ", "ご。").forEach { kana -> assertProblem("다른 글자", check(changed(2) { it.copy(kana = kana) })) }
        assertEquals(emptyList<String>(), check(changed(2) { it.copy(otherReadings = listOf("べつ")) }))
        for (bad in listOf(listOf("別"), listOf(good[1].kana), listOf("べつ", "べつ"))) assertProblem("다른 읽기가", check(changed(2) { it.copy(otherReadings = bad) }))
        assertProblem("없는 고유 번호", check(good, groups = listOf(ConfusableGroup(1, listOf(1, 99)))))
    }

    @Test
    fun `정식판은 이전 배포의 번호와 단어를 지킨다`() {
        val release = WordFile(Edition.RELEASE, good)
        val added = WordOrder(emptyList()).renumber(good + word(13, "음식", 6))
        val removed = WordOrder(emptyList()).renumber(changed(4) { it.copy(hidden = true) })
        assertEquals(emptyList<String>(), check(added, Edition.RELEASE, release))
        assertEquals(emptyList<String>(), check(removed, Edition.RELEASE, release))

        assertProblem("이전 배포의 12", check(good.dropLast(1), Edition.RELEASE, release))
        assertProblem("으로 바뀜", check(changed(4) { it.copy(word = "別語") }, Edition.RELEASE, release))
        assertProblem("되돌릴 수 없음", check(good, Edition.TRIAL, release))
        // 시험판 번호는 바뀌어도 된다.
        assertFalse(check(changed(4) { it.copy(word = "別語") }, Edition.RELEASE, WordFile(Edition.TRIAL, good)).any { "바뀜" in it })
    }

    @Test
    fun `보여 주는 뜻이나 읽기가 바뀌면 정정이 있어야 한다`() {
        fun fix(vararg kinds: CorrectionKind) = listOf(Correction(1, kinds.toList()))
        for (edition in Edition.entries) {
            val before = WordFile(edition, good)
            fun now(change: (Word) -> Word) = check(changed(4, change), edition, before)
            val meaning = { w: Word -> w.copy(meanings = listOf("다른 뜻")) }
            val reading = { w: Word -> w.copy(kana = "べつ", example = w.example!!.copy(ja = "べつ", start = 0, length = 2)) }

            assertProblem("뜻 정정이 없음", now(meaning))
            assertProblem("뜻 정정이 없음", now { meaning(it).copy(corrections = fix(CorrectionKind.READING)) })
            assertProblem("읽기 정정이 없음", now(reading))
            assertEquals(emptyList<String>(), now { meaning(it).copy(corrections = fix(CorrectionKind.MEANING)) })
            assertEquals(emptyList<String>(), now { reading(it).copy(corrections = fix(CorrectionKind.READING)) })
            assertProblem("읽기 정정이 없음", now { reading(meaning(it)).copy(corrections = fix(CorrectionKind.MEANING)) })
            assertEquals(emptyList<String>(), now { reading(meaning(it)).copy(corrections = fix(CorrectionKind.MEANING, CorrectionKind.READING)) })
            // 인정 뜻이나 비슷한말만 더하는 것은 정정이 아니다.
            assertEquals(emptyList<String>(), now { it.copy(meanings = it.meanings + "새로 안 뜻", synonyms = listOf("비슷한 말")) })
        }
        // 앞서 정정한 단어를 또 바꾸면 새 번호가 필요하다.
        val once = changed(4) { it.copy(corrections = fix(CorrectionKind.MEANING)) }
        assertProblem("뜻 정정이 없음", check(once.map { if (it.id == 4) it.copy(meanings = listOf("또 다른 뜻")) else it }, previous = WordFile(Edition.TRIAL, once)))
        assertProblem("정정 목록이 바뀜", check(good, previous = WordFile(Edition.TRIAL, once)))
        assertProblem("정정 번호가", check(changed(4) { it.copy(corrections = listOf(Correction(2, listOf(CorrectionKind.MEANING)))) }))
        assertProblem("정정의 종류", check(changed(4) { it.copy(corrections = listOf(Correction(1, emptyList()))) }))
        // 정식판으로 바뀔 때는 기록을 비우므로 비교하지 않는다.
        assertEquals(emptyList<String>(), check(changed(4) { it.copy(meanings = listOf("다른 뜻")) }, Edition.RELEASE, WordFile(Edition.TRIAL, good)))
    }

    @Test
    fun `예문 위치의 활용형`() {
        fun fits(text: String, dictionary: String, kana: String, pos: PartOfSpeech) =
            Inflection.matches(text, word(1).copy(word = dictionary, kana = kana, pos = pos))

        val right = listOf(
            listOf("食べたい", "食べる", "たべる", PartOfSpeech.VERB_ICHIDAN), listOf("行って", "行く", "いく", PartOfSpeech.VERB_GODAN),
            listOf("待って", "待つ", "まつ", PartOfSpeech.VERB_GODAN), listOf("書いた", "書く", "かく", PartOfSpeech.VERB_GODAN),
            listOf("読んで", "読む", "よむ", PartOfSpeech.VERB_GODAN), listOf("買わない", "買う", "かう", PartOfSpeech.VERB_GODAN),
            listOf("話した", "話す", "はなす", PartOfSpeech.VERB_GODAN), listOf("したい", "する", "する", PartOfSpeech.VERB_IRREGULAR),
            listOf("来ました", "来る", "くる", PartOfSpeech.VERB_IRREGULAR), listOf("よくない", "いい", "いい", PartOfSpeech.ADJECTIVE_I),
            listOf("高すぎる", "高い", "たかい", PartOfSpeech.ADJECTIVE_I), listOf("きれい", "きれい", "きれい", PartOfSpeech.ADJECTIVE_NA),
        )
        val wrong = listOf(
            listOf("食べ物", "食べる", "たべる", PartOfSpeech.VERB_ICHIDAN), listOf("行いて", "行く", "いく", PartOfSpeech.VERB_GODAN),
            listOf("書って", "書く", "かく", PartOfSpeech.VERB_GODAN), listOf("読んて", "読む", "よむ", PartOfSpeech.VERB_GODAN),
            listOf("何か", "何", "なに", PartOfSpeech.PRONOUN), listOf("高", "高い", "たかい", PartOfSpeech.ADJECTIVE_I),
            listOf("飲みます", "食べる", "たべる", PartOfSpeech.VERB_ICHIDAN),
        )
        for ((text, w, k, p) in right) assertTrue("$text", fits(text as String, w as String, k as String, p as PartOfSpeech))
        for ((text, w, k, p) in wrong) assertFalse("$text", fits(text as String, w as String, k as String, p as PartOfSpeech))
    }

    @Test
    fun `쓰고 다시 읽으면 같다`() {
        val file = WordFile(Edition.TRIAL, changed(2) { it.copy(cognate = "일본", image = "a.webp", example = it.example!!.copy(source = ExampleSource.Tatoeba(7, "a"))) })
        val text = WordJson.write(file)
        assertEquals(file, WordJson.readWords(text))
        assertEquals(good.size + 2, text.trimEnd().lines().size)
    }
}
