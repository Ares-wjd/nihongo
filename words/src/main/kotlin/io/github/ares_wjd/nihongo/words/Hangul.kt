package io.github.ares_wjd.nihongo.words

/** 한글 음절을 첫소리·가운뎃소리·끝소리로 나누고 합친다. */
object Hangul {
    private const val FIRST = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    private const val MIDDLE = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"
    private const val LAST = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ"

    /** [last]는 받침. 없으면 빈칸. */
    data class Syllable(val first: Char, val middle: Char, val last: Char = ' ') {
        override fun toString() =
            ('가' + (FIRST.indexOf(first) * MIDDLE.length + MIDDLE.indexOf(middle)) * LAST.length + LAST.indexOf(last)).toString()
    }

    fun split(c: Char): Syllable? {
        if (c !in '가'..'힣') return null
        val n = c - '가'
        return Syllable(FIRST[n / (MIDDLE.length * LAST.length)], MIDDLE[n / LAST.length % MIDDLE.length], LAST[n % LAST.length])
    }

    fun endsWithConsonant(text: String): Boolean = text.lastOrNull()?.let(::split)?.let { it.last != ' ' } ?: false

    /** 자음과 모음의 줄. 한글이 아닌 글자는 그대로 둔다. */
    fun letters(text: String): String = buildString {
        for (c in text) {
            val s = Hangul.split(c)
            if (s == null) append(c) else { append(s.first).append(s.middle); if (s.last != ' ') append(s.last) }
        }
    }

    /** 자음이나 모음 하나만 다른지(바뀜, 빠짐, 더해짐). */
    fun differsByOneLetter(a: String, b: String): Boolean {
        val x = letters(a)
        val y = letters(b)
        val (short, long) = if (x.length <= y.length) x to y else y to x
        if (x == y || long.length - short.length > 1) return false
        val at = short.commonPrefixWith(long).length
        // 숫자나 영어 글자의 차이는 오타로 보지 않는다.
        val isHangul = long[at] in 'ㄱ'..'ㅣ' && (short.length != long.length || short[at] in 'ㄱ'..'ㅣ')
        return isHangul && short.substring(if (short.length == long.length) at + 1 else at) == long.substring(at + 1)
    }
}
