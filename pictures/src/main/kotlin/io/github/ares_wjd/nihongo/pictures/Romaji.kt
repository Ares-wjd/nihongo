package io.github.ares_wjd.nihongo.pictures

/** 가나 → 파일 이름용 로마자 소문자. 긴 소리는 가나대로 쓴다(コーヒー → koohii, びょういん → byouin). */
object Romaji {
    private const val ROWS =
        "あa いi うu えe おo かka きki くku けke こko さsa しshi すsu せse そso たta ちchi つtsu てte とto なna にni ぬnu ねne のno " +
            "はha ひhi ふfu へhe ほho まma みmi むmu めme もmo やya ゆyu よyo らra りri るru れre ろro わwa をo んn " +
            "がga ぎgi ぐgu げge ごgo ざza じji ずzu ぜze ぞzo だda ぢji づzu でde どdo ばba びbi ぶbu べbe ぼbo ぱpa ぴpi ぷpu ぺpe ぽpo ゔvu"
    private val SOUNDS = ROWS.split(" ").associate { it[0] to it.drop(1) }
    private val SMALL_Y = mapOf('ゃ' to "a", 'ゅ' to "u", 'ょ' to "o")
    private val SMALL_VOWEL = mapOf('ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o")

    fun of(kana: String): String {
        val text = kana.map { if (it in 'ァ'..'ヶ') it - 0x60 else it }
        val out = StringBuilder()
        var double = false
        for (c in text) when (c) {
            'っ' -> double = true
            'ー' -> out.append(out.last())
            in SMALL_Y -> {
                val y = if (out.endsWith("shi") || out.endsWith("chi") || out.endsWith("ji")) "" else "y"
                out.deleteCharAt(out.lastIndex).append(y).append(SMALL_Y.getValue(c))
            }
            in SMALL_VOWEL -> out.deleteCharAt(out.lastIndex).append(SMALL_VOWEL.getValue(c))
            else -> {
                val sound = requireNotNull(SOUNDS[c]) { "로마자로 바꿀 수 없음: $kana" }
                if (double) out.append(if (sound.startsWith("ch")) 't' else sound[0])
                double = false
                out.append(sound)
            }
        }
        return out.toString()
    }
}
