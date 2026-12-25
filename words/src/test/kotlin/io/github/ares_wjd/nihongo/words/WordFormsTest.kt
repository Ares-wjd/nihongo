package io.github.ares_wjd.nihongo.words

import io.github.ares_wjd.nihongo.words.PartOfSpeech.ADJECTIVE_I
import io.github.ares_wjd.nihongo.words.PartOfSpeech.ADJECTIVE_NA
import io.github.ares_wjd.nihongo.words.PartOfSpeech.VERB_GODAN
import io.github.ares_wjd.nihongo.words.PartOfSpeech.VERB_ICHIDAN
import io.github.ares_wjd.nihongo.words.PartOfSpeech.VERB_IRREGULAR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WordFormsTest {
    @Test
    fun `일본어 존댓말 과거 부정`() {
        val expected = listOf(
            listOf("する", "する", VERB_IRREGULAR, "します", "した", "しない", "します", "した", "しない"),
            listOf("来る", "くる", VERB_IRREGULAR, "来ます", "来た", "来ない", "きます", "きた", "こない"),
            listOf("行く", "いく", VERB_GODAN, "行きます", "行った", "行かない", "いきます", "いった", "いかない"),
            listOf("ある", "ある", VERB_GODAN, "あります", "あった", "ない", "あります", "あった", "ない"),
            listOf("いい", "いい", ADJECTIVE_I, "いいです", "よかった", "よくない", "いいです", "よかった", "よくない"),
            listOf("書く", "かく", VERB_GODAN, "書きます", "書いた", "書かない", "かきます", "かいた", "かかない"),
            listOf("待つ", "まつ", VERB_GODAN, "待ちます", "待った", "待たない", "まちます", "まった", "またない"),
            listOf("飲む", "のむ", VERB_GODAN, "飲みます", "飲んだ", "飲まない", "のみます", "のんだ", "のまない"),
            listOf("話す", "はなす", VERB_GODAN, "話します", "話した", "話さない", "はなします", "はなした", "はなさない"),
            listOf("買う", "かう", VERB_GODAN, "買います", "買った", "買わない", "かいます", "かった", "かわない"),
            listOf("帰る", "かえる", VERB_GODAN, "帰ります", "帰った", "帰らない", "かえります", "かえった", "かえらない"),
            listOf("見る", "みる", VERB_ICHIDAN, "見ます", "見た", "見ない", "みます", "みた", "みない"),
            listOf("寒い", "さむい", ADJECTIVE_I, "寒いです", "寒かった", "寒くない", "さむいです", "さむかった", "さむくない"),
            listOf("元気", "げんき", ADJECTIVE_NA, "元気です", "元気だった", "元気じゃない", "げんきです", "げんきだった", "げんきじゃない"),
        )
        for (row in expected) {
            val made = JapaneseForm.entries.map { it.of(row[0] as String, row[1] as String, row[2] as PartOfSpeech)!! }
            assertEquals(row.drop(3), made.map { it.first } + made.map { it.second })
        }
        assertEquals(null, JapaneseForm.NEGATIVE.of("ない", "ない", ADJECTIVE_I))
    }

    private fun korean(text: String, pos: PartOfSpeech) = KoreanPredicate.of(text, pos)!!

    @Test
    fun `한국어 불규칙 활용`() {
        // 기본형, 반말, 과거, 현재 관형, 미래 관형, 존댓말 둘
        val rows = listOf(
            "먹다 먹어 먹었다 먹는 먹을 먹어요 먹습니다" to VERB_ICHIDAN,
            "듣다 들어 들었다 듣는 들을 들어요 듣습니다" to VERB_GODAN,
            "걷다 걸어 걸었다 걷는 걸을 걸어요 걷습니다" to VERB_GODAN,
            "받다 받아 받았다 받는 받을 받아요 받습니다" to VERB_GODAN,
            "하다 해 했다 하는 할 해요 합니다" to VERB_IRREGULAR,
            "되다 돼 됐다 되는 될 돼요 됩니다" to VERB_GODAN,
            "알다 알아 알았다 아는 알 알아요 압니다" to VERB_GODAN,
            "만들다 만들어 만들었다 만드는 만들 만들어요 만듭니다" to VERB_GODAN,
            "쓰다 써 썼다 쓰는 쓸 써요 씁니다" to VERB_GODAN,
            "오다 와 왔다 오는 올 와요 옵니다" to VERB_IRREGULAR,
            "주다 줘 줬다 주는 줄 줘요 줍니다" to VERB_ICHIDAN,
            "마시다 마셔 마셨다 마시는 마실 마셔요 마십니다" to VERB_GODAN,
            "쉬다 쉬어 쉬었다 쉬는 쉴 쉬어요 쉽니다" to VERB_GODAN,
            "짓다 지어 지었다 짓는 지을 지어요 짓습니다" to VERB_GODAN,
            "춥다 추워 추웠다 추운 추울 추워요 춥습니다" to ADJECTIVE_I,
            "곱다 고와 고왔다 고운 고울 고와요 곱습니다" to ADJECTIVE_NA,
            "크다 커 컸다 큰 클 커요 큽니다" to ADJECTIVE_I,
            "나쁘다 나빠 나빴다 나쁜 나쁠 나빠요 나쁩니다" to ADJECTIVE_I,
            "예쁘다 예뻐 예뻤다 예쁜 예쁠 예뻐요 예쁩니다" to ADJECTIVE_NA,
            "다르다 달라 달랐다 다른 다를 달라요 다릅니다" to VERB_GODAN,
            "커다랗다 커다래 커다랬다 커다란 커다랄 커다래요 커다랗습니다" to ADJECTIVE_I,
            "좋다 좋아 좋았다 좋은 좋을 좋아요 좋습니다" to ADJECTIVE_I,
            "맛있다 맛있어 맛있었다 맛있는 맛있을 맛있어요 맛있습니다" to ADJECTIVE_I,
            "괜찮다 괜찮아 괜찮았다 괜찮은 괜찮을 괜찮아요 괜찮습니다" to ADJECTIVE_NA,
        )
        for ((row, pos) in rows) {
            val cells = row.split(" ")
            val k = korean(cells[0], pos)
            assertEquals(cells.drop(1), listOf(k.casual, k.past[0], k.adnominal, k.future) + k.polite)
        }
        assertEquals("먹는다", korean("먹다", VERB_ICHIDAN).plain)
        assertEquals("안다", korean("알다", VERB_GODAN).plain)
        assertEquals("크다", korean("크다", ADJECTIVE_I).plain)
        assertEquals(listOf("들었다", "들었어", "들은"), korean("듣다", VERB_GODAN).past)
        assertEquals(listOf("추웠다", "추웠어"), korean("춥다", ADJECTIVE_I).past)
    }

    @Test
    fun `한국어 부정`() {
        fun negative(text: String, pos: PartOfSpeech) = korean(text, pos).negative
        assertEquals(listOf("안 먹다", "안 먹는다", "안 먹어", "먹지 않다", "먹지 않는다", "먹지 않아"), negative("먹다", VERB_ICHIDAN))
        assertEquals("일 안 하다", negative("일하다", VERB_GODAN).first())
        assertEquals("이해 안 되다", negative("이해되다", VERB_GODAN).first())
        assertEquals("안 좋아하다", negative("좋아하다", ADJECTIVE_NA).first())
        assertEquals("안 건강하다", negative("건강하다", ADJECTIVE_NA).first())
        assertEquals("집에 안 가다", negative("집에 가다", VERB_GODAN).first())
        assertEquals("안 알려 주다", negative("알려 주다", VERB_ICHIDAN).first())
        assertEquals(listOf("없다", "없어"), negative("있다", VERB_GODAN))
        assertEquals(listOf("할 수 없다", "할 수 없어"), negative("할 수 있다", VERB_ICHIDAN))
        assertEquals("모르다", negative("알다", VERB_GODAN).first())
        assertEquals("맛없다", negative("맛있다", ADJECTIVE_I).first())
        assertEquals(emptyList<String>(), negative("없다", ADJECTIVE_I))
        // "안"을 앞에 붙이면 어색한 말
        assertEquals(listOf("커다랗지 않다", "커다랗지 않아"), negative("커다랗다", ADJECTIVE_I))
        assertEquals("잘 못 지내다", negative("잘 지내다", ADJECTIVE_NA).first())
        assertEquals("불가능하다", negative("가능하다", VERB_ICHIDAN).first())
        assertEquals("가능하다", negative("불가능하다", ADJECTIVE_NA).first())
        assertEquals(listOf("안 변하다", "안 변한다", "안 변해", "변하지 않다", "변하지 않는다", "변하지 않아"), negative("변하다", VERB_GODAN))
        assertEquals("안 원한다", negative("원하다", ADJECTIVE_I)[1])
        assertEquals(listOf("안 갖고 싶다", "안 갖고 싶어", "갖고 싶지 않다", "갖고 싶지 않아"), negative("갖고 싶다", ADJECTIVE_I))
    }

    /** 1~300번 가운데 정식판에서 새로 들어온 동사와 형용사. 기대값은 코드와 따로 만들어 받은 것이라 코드에 맞춰 고치지 않는다. */
    @Test
    fun `새로 들어온 단어의 활용형이 따로 만든 기대값과 같다`() {
        val expected = kotlinx.serialization.json.Json.decodeFromString<List<WordForms>>(java.io.File("src/test/resources/forms-expected.json").readText())
        val words = WordJson.readWords(java.io.File("data/words.json").readText()).words.associateBy { it.id }
        assertEquals(28, expected.size)
        for (forms in expected) assertEquals(forms, FormBuilder.build(words.getValue(forms.id)))
    }

    @Test
    fun `모르는 불규칙 후보는 틀리게 만들지 않고 멈춘다`() {
        assertThrows(IllegalStateException::class.java) { korean("뿝다", VERB_GODAN) }
        assertEquals(null, KoreanPredicate.of("좋아함", ADJECTIVE_NA))
    }

    @Test
    fun `한 말이 두 형태에 들어가지 않고 저장 뒤에도 같다`() {
        val word = word(1).copy(word = "買う", kana = "かう", pos = VERB_GODAN, meanings = listOf("사다"), synonyms = listOf("사"))
        val forms = FormBuilder.build(word)!!
        assertEquals(listOf("산다", "사는", "살"), forms.same)
        val all = forms.same + listOfNotNull(forms.polite, forms.past, forms.negative).flatMap { it.ko }
        assertEquals(all.size, all.map(MeaningText::normalize).toSet().size)
        assertEquals(listOf(forms), WordJson.readForms(WordJson.write(listOf(forms))))

        val file = WordFile(Edition.TRIAL, listOf(word))
        assertEquals(emptyList<String>(), WordCheck.checkForms(file, listOf(forms)))
        assertTrue(WordCheck.checkForms(file, listOf(forms.copy(same = emptyList()))).isNotEmpty())
        assertEquals(null, FormBuilder.build(word(2))) // 활용하지 않는 말
    }
}
