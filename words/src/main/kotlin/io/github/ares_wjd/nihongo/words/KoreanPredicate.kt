package io.github.ares_wjd.nihongo.words

import io.github.ares_wjd.nihongo.words.Hangul.Syllable

/** 한국어 동사·형용사의 활용. [text]는 기본형("집에 가다"처럼 여러 낱말이면 마지막 낱말만 바뀐다). */
class KoreanPredicate(val text: String, private val kind: Kind) {
    enum class Kind { VERB, ADJECTIVE, /** 있다, 없다와 그 합성어 */ EXISTENCE }

    private val stem = text.dropLast(1)
    private val end: Syllable
    private val change: Change

    /** 불규칙 활용의 종류. */
    private enum class Change { NONE, B, D, S, H, REU }

    init {
        require(text.endsWith("다") && stem.isNotEmpty()) { "기본형이 아님: $text" }
        end = requireNotNull(Hangul.split(stem.last())) { "한글이 아님: $text" }
        change = when {
            end.last == 'ㅂ' -> choose(Change.B, B_IRREGULAR, B_REGULAR)
            end.last == 'ㄷ' -> choose(Change.D, D_IRREGULAR, D_REGULAR)
            end.last == 'ㅅ' -> choose(Change.S, S_IRREGULAR, S_REGULAR)
            end.last == 'ㅎ' -> choose(Change.H, H_IRREGULAR, H_REGULAR)
            stem.endsWith("르") && REU_REGULAR.none(stem::endsWith) -> Change.REU
            else -> Change.NONE
        }
    }

    /** 받침이 불규칙일 수 있는 말은 목록에 있어야 한다. 모르는 말을 틀리게 만드느니 멈춘다. */
    private fun choose(change: Change, irregular: List<String>, regular: List<String>): Change = when {
        irregular.any(stem::endsWith) -> change
        regular.any(stem::endsWith) -> Change.NONE
        else -> error("활용을 정하지 않은 말: $text")
    }

    /** 먹어, 커, 추워 */
    val casual: String = run {
        val before = stem.dropLast(1)
        fun tail(s: Syllable) = before + s
        fun bright(c: Char?) = c?.let(Hangul::split)?.middle in listOf('ㅏ', 'ㅗ', 'ㅑ')
        fun ending(vowelOf: Char?) = if (bright(vowelOf)) "아" else "어"
        when {
            stem.endsWith("하") -> before + "해"
            change == Change.B -> tail(end.copy(last = ' ')) + if (stem.endsWith("돕") || stem.endsWith("곱")) "와" else "워"
            change == Change.D -> tail(end.copy(last = 'ㄹ')) + ending(stem.last())
            change == Change.S -> tail(end.copy(last = ' ')) + ending(stem.last())
            change == Change.H -> tail(end.copy(middle = if (stem.endsWith("하얗")) 'ㅒ' else 'ㅐ', last = ' '))
            change == Change.REU -> {
                val previous = Hangul.split(before.last())!!
                before.dropLast(1) + previous.copy(last = 'ㄹ') + if (bright(before.last())) "라" else "러"
            }
            end.last != ' ' -> stem + ending(stem.last())
            else -> when (end.middle) {
                'ㅏ', 'ㅐ', 'ㅓ', 'ㅔ', 'ㅕ' -> stem
                'ㅗ' -> tail(end.copy(middle = 'ㅘ'))
                'ㅜ' -> tail(end.copy(middle = 'ㅝ'))
                'ㅣ' -> tail(end.copy(middle = 'ㅕ'))
                'ㅚ' -> tail(end.copy(middle = 'ㅙ'))
                'ㅡ' -> tail(end.copy(middle = if (bright(before.lastOrNull())) 'ㅏ' else 'ㅓ'))
                else -> stem + "어"
            }
        }
    }

    /** 먹는다, 간다. 형용사와 있다·없다는 기본형과 같다. */
    val plain: String = if (kind == Kind.VERB) joinN("는다", 'ㄴ', "다") else text

    /** 먹는, 큰, 있는 */
    val adnominal: String = when (kind) {
        Kind.VERB, Kind.EXISTENCE -> (if (end.last == 'ㄹ') stem.dropLast(1) + end.copy(last = ' ') else stem) + "는"
        Kind.ADJECTIVE -> joinVowel("은", 'ㄴ')
    }

    /** 먹을, 갈 */
    val future: String = joinVowel("을", 'ㄹ')

    /** 먹어요, 먹습니다 */
    val polite: List<String> = listOf(casual + "요", joinN("습니다", 'ㅂ', "니다"))

    /** 먹었다, 먹었어, 먹은 */
    val past: List<String> = run {
        val last = Hangul.split(casual.last())!!
        val pastStem = casual.dropLast(1) + last.copy(last = 'ㅆ')
        listOfNotNull(pastStem + "다", pastStem + "어", if (kind == Kind.VERB && !text.endsWith("알다")) joinVowel("은", 'ㄴ') else null)
    }

    /** 웃긴 영화, 틀린 답처럼 과거 꼴이지만 지금의 뜻으로 쓰는 말. */
    val adnominalInPastShape: String? = if (text in PRESENT_IN_PAST_SHAPE) joinVowel("은", 'ㄴ') else null

    /** 안 먹다, 먹지 않다와 그 활용. 첫째가 설명에 쓸 말. */
    val negative: List<String> by lazy {
        when {
            text.endsWith("재밌다") -> spoken("재미없다", Kind.EXISTENCE) + listOf("안 $text", "${stem}지 않다").flatMap { spoken(it, Kind.ADJECTIVE) }
            kind == Kind.EXISTENCE && text.endsWith("없다") -> emptyList()
            kind == Kind.EXISTENCE && text.endsWith("고 있다") -> listOf("${stem}지 않다", "안 $text").flatMap { spoken(it, Kind.EXISTENCE) }
            kind == Kind.EXISTENCE -> spoken(stem.dropLast(1) + "없다", Kind.EXISTENCE) +
                if (text.endsWith(" 있다") || text == "있다") emptyList() else spoken("${stem}지 않다", Kind.ADJECTIVE)
            text == "알다" || text.endsWith(" 알다") -> spoken(text.dropLast(2) + "모르다", Kind.VERB)
            // だめ(안 되다)의 부정은 한국어로 자연스럽게 옮겨지지 않는다.
            text.startsWith("안 ") -> emptyList()
            else -> {
                val words = text.split(" ")
                val last = words.last()
                val short = when {
                    text in SHORT_NEGATIVE -> SHORT_NEGATIVE.getValue(text)
                    // 갖고 싶다 → 안 갖고 싶다
                    text.endsWith("고 싶다") -> "안 $text"
                    // 일하다 → 일 안 하다, 이해되다 → 이해 안 되다. 좋아하다, 건강하다, 변하다는 앞에 붙인다.
                    kind == Kind.VERB && last !in UNSPLIT && last.length > 2 && (last.endsWith("하다") || last.endsWith("되다")) && !last.endsWith("아하다") && !last.endsWith("어하다") ->
                        (words.dropLast(1) + last.dropLast(2) + "안 ${last.takeLast(2)}").joinToString(" ")
                    text.endsWith(" 주다") -> "안 $text"
                    else -> (words.dropLast(1) + "안" + last).joinToString(" ")
                }
                listOfNotNull(short, "${stem}지 않다").flatMap { spoken(it, kind) }
            }
        }
    }

    private fun spoken(base: String, kind: Kind) = KoreanPredicate(base, kind).run { listOf(text, plain, casual) }.distinct()

    /** 받침이 있으면 [full], 없거나 ㄹ이면 받침 [short]을 넣고 [rest]를 붙인다. */
    private fun joinN(full: String, short: Char, rest: String): String =
        if (end.last == ' ' || end.last == 'ㄹ') stem.dropLast(1) + end.copy(last = short) + rest else stem + full

    /** 은·을처럼 모음으로 시작하는 말을 붙인다. */
    private fun joinVowel(full: String, short: Char): String {
        val before = stem.dropLast(1)
        return when {
            end.last == ' ' || end.last == 'ㄹ' || change == Change.H -> before + end.copy(last = short)
            change == Change.B -> before + end.copy(last = ' ') + Syllable('ㅇ', 'ㅜ', short)
            change == Change.D -> before + end.copy(last = 'ㄹ') + full
            change == Change.S -> before + end.copy(last = ' ') + full
            else -> stem + full
        }
    }

    companion object {
        private val B_IRREGULAR = "춥 덥 어렵 즐겁 고맙 가깝 무겁 가볍 쉽 맵 답 귀엽 반갑 무섭 눕 굽 줍 돕 곱 싱겁 차갑 뜨겁 두껍 어둡 부럽 롭 스럽 밉 두렵".split(" ")
        private val B_REGULAR = "입 잡 뽑 씹 집 접 좁 업 꼽".split(" ")
        private val D_IRREGULAR = "듣 걷 묻 싣 깨닫".split(" ")
        private val D_REGULAR = "받 닫 얻 믿 뜯 쏟".split(" ")
        private val S_IRREGULAR = "낫 짓 붓 잇 긋 젓".split(" ")
        private val S_REGULAR = "웃 씻 벗 빗 앗 솟".split(" ")
        private val H_IRREGULAR = "그렇 이렇 저렇 어떻 빨갛 파랗 노랗 하얗 까맣 다랗 그맣".split(" ")
        private val H_REGULAR = "좋 넣 놓 쌓 낳 닿".split(" ")
        private val REU_REGULAR = "따르 들르 치르 푸르".split(" ")

        /** 동사 단어의 뜻이지만 한국어로는 형용사인 말 */
        private val ADJECTIVES = listOf("다르다", "그렇다", "가능하다")

        /** 형용사 단어의 뜻이지만 한국어로는 동사인 말 */
        private val VERBS = listOf("좋아하다", "싫어하다", "되다", "지내다", "신나다", "웃기다", "원하다")

        /** "하다" 앞을 떼어 쓸 수 없는 말. "변 안 하다"가 아니라 "안 변하다". */
        private val UNSPLIT = listOf("변하다", "원하다")

        /** "안"을 앞에 붙이면 어색한 말과 그 대신 쓰는 말. null이면 "-지 않다"만 쓴다. */
        private val SHORT_NEGATIVE: Map<String, String?> =
            "맛나다 값비싸다 값싸다 굉장하다 엄청나다 어마어마하다 커다랗다 조그맣다 재미나다 흥미롭다 활기차다 씩씩하다".split(" ").associateWith { null } +
                mapOf("알게 되다" to null, "잘 지내다" to "잘 못 지내다", "가능하다" to "불가능하다", "불가능하다" to "가능하다", "잠자다" to "잠 안 자다")

        private val PRESENT_IN_PAST_SHAPE = listOf("웃기다", "틀리다", "신나다")

        /** 줄어든 말이라 다른 형태를 따로 만들지 않는 말(갖다 → 가져, 가진) */
        private val BASE_ONLY = listOf("갖다")

        /** 활용하지 않는 말이면 null. */
        fun of(text: String, pos: PartOfSpeech): KoreanPredicate? {
            if (!text.endsWith("다") || text.length < 2 || text in BASE_ONLY) return null
            val kind = when {
                text.endsWith("있다") || text.endsWith("없다") || text.endsWith("재밌다") -> Kind.EXISTENCE
                pos == PartOfSpeech.ADJECTIVE_I || pos == PartOfSpeech.ADJECTIVE_NA -> if (VERBS.any(text::endsWith)) Kind.VERB else Kind.ADJECTIVE
                else -> if (ADJECTIVES.any(text::endsWith)) Kind.ADJECTIVE else Kind.VERB
            }
            return KoreanPredicate(text, kind)
        }
    }
}
