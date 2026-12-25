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
            listOf("出てくる", "でてくる", VERB_IRREGULAR, "出てきます", "出てきた", "出てこない", "でてきます", "でてきた", "でてこない"),
            listOf("持って来る", "もってくる", VERB_IRREGULAR, "持って来ます", "持って来た", "持って来ない", "もってきます", "もってきた", "もってこない"),
            listOf("勉強する", "べんきょうする", VERB_IRREGULAR, "勉強します", "勉強した", "勉強しない", "べんきょうします", "べんきょうした", "べんきょうしない"),
            listOf("作る", "つくる", VERB_GODAN, "作ります", "作った", "作らない", "つくります", "つくった", "つくらない"),
            listOf("連れていく", "つれていく", VERB_GODAN, "連れていきます", "連れていった", "連れていかない", "つれていきます", "つれていった", "つれていかない"),
            listOf("いらっしゃる", "いらっしゃる", VERB_GODAN, "いらっしゃいます", "いらっしゃった", "いらっしゃらない", "いらっしゃいます", "いらっしゃった", "いらっしゃらない"),
            listOf("仰る", "おっしゃる", VERB_GODAN, "仰います", "仰った", "仰らない", "おっしゃいます", "おっしゃった", "おっしゃらない"),
            listOf("下さる", "くださる", VERB_GODAN, "下さいます", "下さった", "下さらない", "くださいます", "くださった", "くださらない"),
            listOf("去る", "さる", VERB_GODAN, "去ります", "去った", "去らない", "さります", "さった", "さらない"),
            listOf("かっこいい", "かっこいい", ADJECTIVE_I, "かっこいいです", "かっこよかった", "かっこよくない", "かっこいいです", "かっこよかった", "かっこよくない"),
            listOf("可愛い", "かわいい", ADJECTIVE_I, "可愛いです", "可愛かった", "可愛くない", "かわいいです", "かわいかった", "かわいくない"),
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
            "푸르다 푸르러 푸르렀다 푸른 푸를 푸르러요 푸릅니다" to ADJECTIVE_I,
            "이르다 일러 일렀다 이른 이를 일러요 이릅니다" to ADJECTIVE_I,
            "이르다 이르러 이르렀다 이르는 이를 이르러요 이릅니다" to VERB_GODAN,
            "따르다 따라 따랐다 따르는 따를 따라요 따릅니다" to VERB_GODAN,
            "비다 비어 비었다 비는 빌 비어요 빕니다" to VERB_GODAN,
            "누비다 누벼 누볐다 누비는 누빌 누벼요 누빕니다" to VERB_GODAN,
            "지다 져 졌다 지는 질 져요 집니다" to VERB_ICHIDAN,
            "그렇다 그래 그랬다 그런 그럴 그래요 그렇습니다" to ADJECTIVE_I,
            "하얗다 하얘 하얬다 하얀 하얄 하얘요 하얗습니다" to ADJECTIVE_I,
            "누렇다 누레 누렜다 누런 누럴 누레요 누렇습니다" to ADJECTIVE_I,
            "눕다 누워 누웠다 눕는 누울 누워요 눕습니다" to VERB_GODAN,
            "좁다 좁아 좁았다 좁은 좁을 좁아요 좁습니다" to ADJECTIVE_I,
            "아깝다 아까워 아까웠다 아까운 아까울 아까워요 아깝습니다" to ADJECTIVE_NA, // 목록에 없어도 형용사는 불규칙이다.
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
        // 일본어의 품사와 한국어의 품사가 다른 말. 끝 글자만 같은 말(시원하다와 원하다, 오래되다와 되다)은 섞이지 않는다.
        for (verb in listOf("원하다", "잘하다", "못하다", "잘 못하다", "큰일 나다", "꽉 끼다", "잘 알다", "대충 하다", "기대되다", "아주 좋아하다", "부러워하다")) assertTrue(verb, korean(verb, ADJECTIVE_NA).plain != verb)
        for (adjective in listOf("시원하다", "오래되다", "고되다", "맛나다")) assertEquals(adjective, korean(adjective, ADJECTIVE_NA).plain)
        for (adjective in listOf("필요하다", "피곤하다", "궁금하다", "따라 다르다")) assertEquals(adjective, korean(adjective, VERB_GODAN).plain)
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
        assertEquals("안 정하다", negative("정하다", VERB_ICHIDAN).first())
        assertEquals("답 안 하다", negative("답하다", VERB_ICHIDAN).first())
        assertEquals("잘 못하다", negative("잘하다", ADJECTIVE_NA).first())
        assertEquals(listOf("못하지 않다", "못하지 않는다", "못하지 않아"), negative("못하다", ADJECTIVE_NA))
        assertEquals("화 안 나다", negative("화나다", VERB_GODAN).first())
        assertEquals("안 끝나다", negative("끝나다", VERB_GODAN).first())
        assertEquals("안 부러워하다", negative("부러워하다", VERB_GODAN).first())
        assertEquals("시험 안 해 보다", negative("시험해 보다", VERB_GODAN).first())
        assertEquals("안 구해 주다", negative("구해 주다", VERB_ICHIDAN).first())
        assertEquals("정말 좋아하지 않다", negative("정말 좋아하다", ADJECTIVE_NA).first())
        assertEquals("오래되지 않다", negative("오래되다", ADJECTIVE_I).first())
        assertEquals(listOf("안 갖고 싶다", "안 갖고 싶어", "갖고 싶지 않다", "갖고 싶지 않아"), negative("갖고 싶다", ADJECTIVE_I))
    }

    /** 정식판에서 새로 들어온 동사와 형용사. 단어를 붙일 때마다 받은 기대값을 뒤에 더한다. 기대값은 코드와 따로 만들어 받은 것이라 코드에 맞춰 고치지 않는다. */
    @Test
    fun `새로 들어온 단어의 활용형이 따로 만든 기대값과 같다`() {
        val expected = kotlinx.serialization.json.Json.decodeFromString<List<WordForms>>(java.io.File("src/test/resources/forms-expected.json").readText())
        val words = WordJson.readWords(java.io.File("data/words.json").readText()).words.associateBy { it.id }
        assertTrue(expected.isNotEmpty() && expected.map { it.id }.toSet().size == expected.size)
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
