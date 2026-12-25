package io.github.ares_wjd.nihongo.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordCheckTest {
    private val good = (1..12).map { word(it, TOPICS[it % TOPICS.size]) }

    private fun check(words: List<Word>, edition: Edition = Edition.TRIAL, previous: WordFile? = null, groups: List<ConfusableGroup> = emptyList()) =
        WordCheck.check(WordFile(edition, words, dataVersion = 2), groups, previous)

    private fun changed(id: Int, change: (Word) -> Word) = good.map { if (it.id == id) change(it) else it }

    private fun assertProblem(text: String, problems: List<String>) = assertTrue("$problems", problems.any { text in it })

    @Test
    fun `바른 파일은 통과한다`() = assertEquals(emptyList<String>(), check(good))

    @Test
    fun `번호의 빈칸과 중복, 다른 순서를 잡는다`() {
        assertProblem("고유 번호가", check(good.dropLast(2) + good.last()))
        assertProblem("고유 번호가", check(good + good.last()))
        assertProblem("순서 번호(1)가 고유 번호와 다름", check(changed(3) { it.copy(order = 1) }))
        assertProblem("순서 번호(null)가 고유 번호와 다름", check(changed(3) { it.copy(order = null) }))
        val swapped = good.map { when (it.order) { 1 -> it.copy(order = 2); 2 -> it.copy(order = 1); else -> it } }
        assertProblem("고유 번호와 다름", check(swapped))
        assertProblem("숨긴 단어에", check(changed(3) { it.copy(hidden = true) }))
    }

    @Test
    fun `중요도나 주제가 어떻든 적힌 순서를 그대로 쓰고, 묶음의 칸 수를 지키는지 본다`() {
        // 중요도가 뒤로 갈수록 높고 주제가 모두 같아도 된다.
        assertEquals(emptyList<String>(), check((1..12).map { word(it, "동사", it % 7) }))
        val group = { distance: Int, ids: List<Int> -> listOf(ConfusableGroup(distance, ids)) }
        assertEquals(emptyList<String>(), check(good, groups = group(4, listOf(9, 1, 5))))
        assertProblem("5 語5(ご)와 8 語8(ご)이 4칸보다 가까움(3칸)", check(good, groups = group(4, listOf(8, 1, 5))))
        // 숨긴 단어는 나오지 않으므로 견주지 않고, 다른 단어의 순서도 그대로다.
        assertEquals(emptyList<String>(), check(changed(5) { it.copy(hidden = true, order = null) }, groups = group(4, listOf(8, 1, 5))))
        // 뒤에 붙인 단어와도 견준다.
        assertProblem("4칸보다 가까움", check(good + word(13), groups = group(4, listOf(12, 13))))
        assertEquals(emptyList<String>(), check(good + word(13), Edition.RELEASE, WordFile(Edition.RELEASE, good), group(4, listOf(2, 13))))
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
        val added = good + word(13, "음식", 6)
        val removed = changed(4) { it.copy(hidden = true, order = null) }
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
            val reading = { w: Word -> w.copy(kana = "べつ", example = Example("べつ", "뜻", 0, 2, ExampleSource.Own, listOf(listOf(ExamplePart(0, 2, ko = "뜻"))))) }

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
    fun `예문의 덩어리가 문장, 읽기, 배우는 단어와 맞아야 한다`() {
        val verb = word(1).copy(word = "食べる", kana = "たべる", meanings = listOf("먹다"), pos = PartOfSpeech.VERB_ICHIDAN)
        val what = ExamplePart(0, 1, "なに", "무엇")
        val ga = ExamplePart(1, 1, ko = "~이, ~가")
        val eat = ExamplePart(2, 4, "たべたい", "먹고 싶다", BaseForm("食べる", "たべる", "먹다"))
        val desuka = ExamplePart(6, 3, ko = "정중하게 묻는 말")
        val example = Example("何が食べたいですか。", "뭐가 먹고 싶어요?", 2, 4, ExampleSource.Own, listOf(listOf(what, ga), listOf(eat, desuka)))
        assertEquals("なにが たべたいですか", example.reading)
        assertEquals(null, example.copy(ja = "これがいいですか。", chunks = listOf(listOf(ExamplePart(0, 2, ko = "이것")))).reading)

        fun problems(vararg chunks: List<ExamplePart>) = check(listOf(verb.copy(example = example.copy(chunks = chunks.toList()))))
        assertEquals(emptyList<String>(), problems(listOf(what, ga), listOf(eat, desuka)))
        assertProblem("덩어리가 없거나", problems())
        assertProblem("덩어리가 없거나", problems(listOf(what, ga), emptyList(), listOf(eat, desuka)))
        assertProblem("'が'이 어느 말에도 없음", problems(listOf(what), listOf(eat, desuka)))
        assertProblem("'ですか'이 어느 말에도 없음", problems(listOf(what, ga), listOf(eat)))
        assertProblem("겹치거나", problems(listOf(what.copy(length = 2, kana = "なにが"), ga), listOf(eat, desuka)))
        assertProblem("겹치거나", problems(listOf(eat, desuka), listOf(what, ga)))
        assertProblem("문장 부호가 있음", problems(listOf(what, ga), listOf(eat, desuka.copy(length = 4))))
        for (bad in listOf(null, "何", "たべた", "のみたい", "たべたい ")) assertProblem("예문의 가나", problems(listOf(what, ga), listOf(eat.copy(kana = bad), desuka)))
        assertProblem("한자가 없는 말에", problems(listOf(what, ga.copy(kana = "が")), listOf(eat, desuka)))
        assertProblem("뜻이 없거나", problems(listOf(what.copy(ko = "")), listOf(eat, desuka)))
        assertProblem("뜻이 없거나", problems(listOf(what.copy(ko = "何")), listOf(eat, desuka)))
        assertProblem("위치와 똑같은 말이 없음", problems(listOf(what, ga), listOf(ExamplePart(2, 7, "たべたいですか", "먹고 싶어요?"))))
        assertProblem("사전형이 다름", problems(listOf(what, ga), listOf(eat.copy(base = null), desuka)))
        for (ko in listOf("", "食う")) assertProblem("사전형에 뜻이 없거나", problems(listOf(what, ga), listOf(eat.copy(base = eat.base!!.copy(ko = ko)), desuka)))
        assertProblem("사전형이 예문의 말과 같음", problems(listOf(what, ga), listOf(eat.copy(base = BaseForm("食べたい", "たべたい", "먹다")), desuka)))

        // 활용하지 않는 말은 읽기가 단어의 가나나 다른 읽기여야 한다.
        fun read(kana: String, others: List<String> = emptyList()) = check(
            listOf(word(1).copy(word = "何", kana = "なに", otherReadings = others, example = example.copy(start = 0, length = 1, chunks = listOf(listOf(what.copy(kana = kana), ga), listOf(eat, desuka))))),
        )
        assertEquals(emptyList<String>(), read("なに"))
        assertProblem("배우는 단어의 읽기가 다름", read("なん"))
        assertEquals(emptyList<String>(), read("なん", listOf("なん")))
        assertProblem("사전형이 다름", problems(listOf(what, ga), listOf(eat.copy(base = BaseForm("食う", "くう", "먹다")), desuka)))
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
            listOf("入れすぎた", "入れる", "いれる", PartOfSpeech.VERB_ICHIDAN), listOf("飲みすぎた", "飲む", "のむ", PartOfSpeech.VERB_GODAN),
            listOf("高すぎる", "高い", "たかい", PartOfSpeech.ADJECTIVE_I), listOf("きれい", "きれい", "きれい", PartOfSpeech.ADJECTIVE_NA),
            listOf("増えちゃった", "増える", "ふえる", PartOfSpeech.VERB_ICHIDAN), listOf("飲んじゃった", "飲む", "のむ", PartOfSpeech.VERB_GODAN),
            listOf("忘れちゃって", "忘れる", "わすれる", PartOfSpeech.VERB_ICHIDAN), listOf("読んじゃいました", "読む", "よむ", PartOfSpeech.VERB_GODAN),
            listOf("出てきた", "出てくる", "でてくる", PartOfSpeech.VERB_IRREGULAR), listOf("かっこよかった", "かっこいい", "かっこいい", PartOfSpeech.ADJECTIVE_I),
            listOf("いらっしゃいます", "いらっしゃる", "いらっしゃる", PartOfSpeech.VERB_GODAN), listOf("連れていって", "連れていく", "つれていく", PartOfSpeech.VERB_GODAN),
        )
        val wrong = listOf(
            listOf("食べ物", "食べる", "たべる", PartOfSpeech.VERB_ICHIDAN), listOf("行いて", "行く", "いく", PartOfSpeech.VERB_GODAN),
            listOf("書って", "書く", "かく", PartOfSpeech.VERB_GODAN), listOf("読んて", "読む", "よむ", PartOfSpeech.VERB_GODAN),
            listOf("何か", "何", "なに", PartOfSpeech.PRONOUN), listOf("高", "高い", "たかい", PartOfSpeech.ADJECTIVE_I),
            listOf("飲みます", "食べる", "たべる", PartOfSpeech.VERB_ICHIDAN),
            listOf("飲んちゃった", "飲む", "のむ", PartOfSpeech.VERB_GODAN), listOf("かっこいかった", "かっこいい", "かっこいい", PartOfSpeech.ADJECTIVE_I),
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
