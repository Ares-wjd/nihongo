package io.github.ares_wjd.nihongo.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer

/** 앱에 넣은 글꼴에 필요한 글자가 다 있는지. otf는 모든 글자를 맡는 기본 글꼴, ttf는 맡은 글자만 있는 테마 글꼴. 실패하면 tools/build-font.py를 다시 실행한다. */
class FontTest {
    private val files = File("../app/src/main/res/font").listFiles { f -> f.extension == "otf" }!!.sorted()

    private class Font(file: File) {
        private val data = ByteBuffer.wrap(file.readBytes())
        private val tables = (0 until data.getShort(4)).associate { i ->
            val at = 12 + i * 16
            String(ByteArray(4) { data.get(at + it) }) to data.getInt(at + 8)
        }

        private fun unsigned(at: Int) = data.getShort(at).toInt() and 0xFFFF

        /** 글자 목록(cmap 형식 4)에서 그림이 있는 글자를 모은다. */
        val characters: Set<Int> = buildSet {
            val cmap = tables.getValue("cmap")
            val table = (0 until unsigned(cmap + 2)).map { cmap + data.getInt(cmap + 4 + it * 8 + 4) }.first { unsigned(it) == 4 }
            val size = unsigned(table + 6)
            for (i in 0 until size step 2) {
                val end = unsigned(table + 14 + i)
                val start = unsigned(table + 16 + size + i)
                val delta = unsigned(table + 16 + size * 2 + i)
                val rangeAt = table + 16 + size * 3 + i
                val range = unsigned(rangeAt)
                for (c in start..end) {
                    val glyph = if (range == 0) (c + delta) and 0xFFFF else unsigned(rangeAt + range + (c - start) * 2).let { if (it == 0) 0 else (it + delta) and 0xFFFF }
                    if (glyph != 0) add(c)
                }
            }
        }

        /** 이름 번호 → 이름 */
        val names: Map<Int, String> = buildMap {
            val name = tables.getValue("name")
            val texts = name + data.getShort(name + 4)
            for (i in 0 until data.getShort(name + 2)) {
                val at = name + 6 + i * 12
                val bytes = ByteArray(data.getShort(at + 8).toInt()) { data.get(texts + data.getShort(at + 10) + it) }
                put(data.getShort(at + 6).toInt(), String(bytes, Charsets.UTF_16BE))
            }
        }
    }

    private fun missing(font: Font, text: String) = text.codePoints().toArray().filter { it >= 0x20 && it !in font.characters }.map { String(Character.toChars(it)) }.distinct()

    @Test
    fun `단어 파일의 모든 글자가 있다`() {
        assertEquals(3, files.size)
        for (file in files) for (name in listOf("words.json", "forms.json")) {
            assertEquals("${file.name} $name", emptyList<String>(), missing(Font(file), File("data/$name").readText()))
        }
    }

    // ゕ와 ゖ는 원래 글꼴에도 없어 휴대폰 글꼴로 나온다. 단어에는 쓰이지 않는다.
    @Test
    fun `한글 전체와 가나, 영문과 숫자, 제1수준 한자가 있다`() {
        val ranges = listOf('가'..'힣', 'ㄱ'..'ㅣ', 'ぁ'..'ゔ', 'ァ'..'ー', ' '..'~').joinToString("") { it.joinToString("") }
        val kanji = (16..47).flatMap { row -> (1..94).map { cell -> String(byteArrayOf((row + 0xA0).toByte(), (cell + 0xA0).toByte()), charset("EUC-JP")) } }
            .filter { it.length == 1 && it != "\uFFFD" }
        assertEquals(2965, kanji.size)
        for (file in files) assertEquals(file.name, emptyList<String>(), missing(Font(file), ranges + "。、「」・…“”‘’~" + kanji.joinToString("")))
    }

    @Test
    fun `앱 화면에 쓰는 글자가 있다`() {
        val source = File("../app/src/main/java").walk().filter { it.extension == "kt" }.joinToString("") { it.readText() }
        val texts = "\"([^\"\\n]*)\"".toRegex().findAll(source).joinToString("") { it.groupValues[1] }
        // 인식 결과를 가나로 바꾸는 표에만 있고 화면에는 나오지 않는 글자
        val notShown = "丨亻丿∠√".map { "$it" }.toSet()
        for (file in files) assertEquals(file.name, emptySet<String>(), missing(Font(file), texts).toSet() - notShown)
    }

    /** ui/theme/Fonts.kt의 isJapanese와 같다. */
    private fun isJapanese(c: Int) = c in 0x3001..0x30FF || c in 0x31F0..0x31FF || c in 0x3400..0x9FFF || c in 0xFF01..0xFF60

    @Test
    fun `테마 글꼴에 맡은 글자가 있다`() {
        val themed = File("../app/src/main/res/font").listFiles { f -> f.extension == "ttf" }!!.associate { it.nameWithoutExtension to Font(it) }
        assertEquals(setOf("zen_maru_gothic_medium", "zen_maru_gothic_bold", "klee_one_semibold", "gowun_batang_regular", "gowun_batang_bold", "jua_regular"), themed.keys)
        val source = File("../app/src/main/java").walk().filter { it.extension == "kt" }.joinToString("") { it.readText() }
        val shown = "\"([^\"\\n]*)\"".toRegex().findAll(source).joinToString("") { it.groupValues[1] }.filterNot { it in "丨亻丿∠√" }
        val lookMissing = Regex("missing = \"([^\"]+)\"").findAll(source).single().groupValues[1].map { "$it" }.toSet()
        val all = listOf("words.json", "forms.json").joinToString("") { File("data/$it").readText() } + shown
        for ((name, font) in themed) {
            val japanese = name.startsWith("zen") || name.startsWith("klee")
            val mine = all.filter { isJapanese(it.code) == japanese }
            // Jua에 없는 글자는 기본 글꼴로 쓴다. 단어가 늘어 다른 글자가 나오면 ui/theme/Look.kt의 missing에 더한다.
            assertEquals(name, if (name == "jua_regular") lookMissing else emptySet(), missing(font, mine).toSet())
        }
    }

    @Test
    fun `예약된 이름을 쓰지 않는다`() {
        for (file in files) {
            val names = Font(file).names
            assertEquals("Nihongo Sans", names[16])
            for (id in listOf(1, 3, 4, 6, 16, 17)) for (reserved in listOf("Pretendard", "Source", "Inter", "M PLUS")) assertFalse("$id ${names[id]}", names[id]!!.contains(reserved, ignoreCase = true))
            assertTrue(names[13]!!.contains("SIL Open Font License"))
        }
        val notices = File("../THIRD_PARTY_NOTICES.md").readText()
        assertTrue("SIL OPEN FONT LICENSE Version 1.1" in notices && "Reserved Font Name 'Pretendard'" in notices && "TERMINATION" in notices)
    }
}
