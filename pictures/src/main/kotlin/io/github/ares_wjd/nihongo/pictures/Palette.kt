package io.github.ares_wjd.nihongo.pictures

/** 그림에 쓰는 색. 이름은 앱의 @color/pic_이름과 같다. */
enum class Palette(val hex: String, val inner: Boolean = false) {
    // 바깥용: 밝은 판과 어두운 판 모두에서 대비 2:1 이상
    BLUE("3F86D1"), DARK_BLUE("2F6DB0"), SKY("6AADD9"), RED("E4553F"), DARK_RED("B93A2A"),
    ORANGE("EE7F2D"), DARK_ORANGE("CB5F16"), YELLOW("E3A21A"), GREEN("3FA173"), DARK_GREEN("2F7D5A"),
    BROWN("A0673A"), OCHER("D19A58"), SKIN("DE9E73"), HAIR("7D523A"), GRAY("8E9CA4"), DARK_GRAY("5C6A73"),

    // 안쪽 전용: 배경에 닿으면 안 된다
    CREAM("F8E7C4", inner = true), GLASS("D3ECFA", inner = true), WHITE("FFFFFF", inner = true),
    INK("2B3338", inner = true), LIGHT_YELLOW("FFD35C", inner = true);

    val rgb: Int = hex.toInt(16)
    val resource: String get() = "pic_" + name.lowercase()

    companion object {
        const val LIGHT_BOARD = 0xF1F4F6
        const val DARK_BOARD = 0x262C31

        fun of(text: String): Palette? = entries.find { text.equals("#${it.hex}", ignoreCase = true) }

        /** WCAG 대비 */
        fun contrast(a: Int, b: Int): Double {
            val (low, high) = listOf(luminance(a), luminance(b)).sorted()
            return (high + 0.05) / (low + 0.05)
        }

        private fun luminance(rgb: Int): Double {
            fun channel(shift: Int): Double {
                val c = (rgb shr shift and 0xFF) / 255.0
                return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
        }
    }
}
