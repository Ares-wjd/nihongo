package io.github.ares_wjd.nihongo.words

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 시험판은 임시 번호, 정식판(v1.0.0부터)은 바뀌지 않는 번호를 쓴다. */
@Serializable
enum class Edition {
    @SerialName("trial") TRIAL,
    @SerialName("release") RELEASE,
}

@Serializable
enum class PartOfSpeech {
    NOUN, PRONOUN, NUMERAL,
    /** 5단 동사 */ VERB_GODAN,
    /** 1단 동사 */ VERB_ICHIDAN,
    /** する, 来る */ VERB_IRREGULAR,
    /** い형용사 */ ADJECTIVE_I,
    /** な형용사 */ ADJECTIVE_NA,
    ADVERB,
    /** この, その처럼 명사 앞에만 오는 말 */ PRENOUN,
    /** 인사말과 굳은 표현 */ EXPRESSION;

    /** 활용만 다른 동사끼리, 형용사끼리는 같은 품사로 본다. */
    val family: PartOfSpeech
        get() = when (this) {
            VERB_GODAN, VERB_ICHIDAN, VERB_IRREGULAR -> VERB_GODAN
            ADJECTIVE_I, ADJECTIVE_NA -> ADJECTIVE_I
            else -> this
        }
}

/** 무엇이 틀려서 고쳤는지. */
@Serializable
enum class CorrectionKind {
    /** 보여 주는 뜻 */
    @SerialName("meaning") MEANING,
    @SerialName("reading") READING,
}

/** 배포한 뒤 틀린 뜻이나 읽기를 고친 기록. [number]는 단어마다 1부터. 이미 배운 단어를 다시 새 단어로 낸다. */
@Serializable
data class Correction(val number: Int, val kinds: List<CorrectionKind>)

val TOPICS = listOf("숫자", "동사", "장소·이동", "지시·질문", "음식", "사람", "인사", "생활", "시간", "부사", "형용사")

@Serializable
data class Word(
    /** 고유 번호. 학습 기록은 이 번호에만 연결한다. */
    val id: Int,
    /** 새 단어로 나오는 순서. 고유 번호와 같고, 숨긴 단어는 없다. */
    val order: Int? = null,
    /** 표기 */
    val word: String,
    val kana: String,
    /** 인정 뜻. 첫째가 화면에 보일 뜻. */
    val meanings: List<String>,
    /** 뜻 쓰기에서 함께 정답으로 치는 비슷한말. 일본어로 옮겨도 이 단어가 되는 말만. */
    val synonyms: List<String> = emptyList(),
    val pos: PartOfSpeech,
    val topic: String,
    /** 0~6. 시험판의 순서를 정할 때 쓴 값. 지금 순서는 [order]만 따른다. */
    val importance: Int,
    val example: Example? = null,
    /** 카드에 보여 줄 다른 읽기 한 줄 */
    val readingNote: String? = null,
    /** 가나로 답할 때 틀린 것으로 치지 않는 다른 읽기(家의 うち). */
    val otherReadings: List<String> = emptyList(),
    /** 인사말처럼 활용하지 않는 단어의 존댓말(ありがとうございます). 동사와 형용사는 코드로 만든다. */
    val polite: WordForm? = null,
    /** 뜻까지 같은 한국어 한자어 */
    val cognate: String? = null,
    /** 그림 파일 이름 */
    val image: String? = null,
    /** 뺀 단어. 번호는 남기고 다시 내지 않는다. */
    val hidden: Boolean = false,
    /** 정정 목록. 보여 주는 뜻이나 읽기가 틀렸을 때만 더한다(docs/words.md). */
    val corrections: List<Correction> = emptyList(),
) {
    /** 뜻 쓰기에서 정답인 말. */
    val accepted: List<String> get() = meanings + synonyms

    /** 새 단어로 낼 수 있는지. */
    val isReady: Boolean get() = !hidden && order != null && meanings.isNotEmpty() && example != null
}

/** [start]와 [length]는 [ja]에서 단어(활용형 포함)가 있는 위치. */
@Serializable
data class Example(
    val ja: String, val ko: String, val start: Int, val length: Int, val source: ExampleSource? = null,
    /** 한국어 띄어쓰기처럼 나눈 덩어리와 그 안의 말. 문장 부호는 넣지 않는다. */
    val chunks: List<List<ExamplePart>> = emptyList(),
) {
    /** 문장 전체의 가나. 덩어리 사이를 띄운다. 한자가 없는 문장은 없다. */
    val reading: String? get() = if (ja.none(::isKanji)) null else chunks.joinToString(" ") { chunk -> chunk.joinToString("") { it.kana ?: textOf(it) } }.ifEmpty { null }

    fun textOf(part: ExamplePart): String = ja.substring(part.start, part.start + part.length)

    val target: String? get() = if (start >= 0 && length > 0 && start + length <= ja.length) ja.substring(start, start + length) else null
}

/** 예문 속의 말 하나. [ko]는 그 문장에서 쓰인 뜻, [kana]는 한자가 있을 때만. */
@Serializable
data class ExamplePart(val start: Int, val length: Int, val kana: String? = null, val ko: String, /** 활용한 말의 사전형 */ val base: BaseForm? = null)

@Serializable
data class BaseForm(val word: String, val kana: String? = null, val ko: String)

fun isKanji(c: Char): Boolean = c == '々' || Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN

/** 예문 출처. Tatoeba 문장은 CC BY 2.0 FR이라 작성자와 번호를 함께 보여 줘야 한다. */
@Serializable
sealed interface ExampleSource {
    @Serializable @SerialName("tatoeba")
    data class Tatoeba(val id: Long, val author: String) : ExampleSource

    /** 직접 쓴 문장 */
    @Serializable @SerialName("own")
    data object Own : ExampleSource
}

@Serializable
data class WordFile(
    val edition: Edition,
    val words: List<Word>,
    /** 단어 자료 번호. 단어 자료가 바뀌면 올리고, 앱 버전의 셋째 숫자와 같다(docs/words.md). */
    val dataVersion: Int = 1,
    /** 이 번호의 자료를 만든 날. */
    val date: String = "2026-01-01",
)

/** 헷갈리는 묶음. 순서에서 서로 [distance]칸 이상 떨어뜨리고, 비슷한 틀린 보기를 고를 때도 쓴다. */
@Serializable
data class ConfusableGroup(val distance: Int, val ids: List<Int>)

@Serializable
data class GroupFile(val groups: List<ConfusableGroup>)

object WordJson {
    private val json = Json { explicitNulls = false }

    fun readWords(text: String): WordFile = json.decodeFromString(text)
    fun readWord(text: String): Word = json.decodeFromString(text)
    fun write(word: Word): String = json.encodeToString(word)
    fun readGroups(text: String): List<ConfusableGroup> = json.decodeFromString<GroupFile>(text).groups

    fun readForms(text: String): List<WordForms> = json.decodeFromString<FormFile>(text).forms

    fun write(forms: List<WordForms>): String =
        forms.joinToString(separator = ",\n", prefix = "{\"forms\":[\n", postfix = "\n]}\n") { json.encodeToString(it) }

    /** 고친 단어만 변경 내역에 보이도록 한 줄에 단어 하나씩 쓴다. */
    fun write(file: WordFile): String = file.words.joinToString(
        separator = ",\n",
        prefix = "{\"edition\":${json.encodeToString(file.edition)},\"dataVersion\":${file.dataVersion},\"date\":${json.encodeToString(file.date)},\"words\":[\n",
        postfix = "\n]}\n",
    ) { write(it) }
}
