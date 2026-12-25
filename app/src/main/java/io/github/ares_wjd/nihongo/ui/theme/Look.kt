package io.github.ares_wjd.nihongo.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ares_wjd.nihongo.data.AppTheme

/** 앱의 색. 기기 배경색을 따르지 않고 고정한다. 밝음과 어두움은 설정의 화면 모드를 따른다. */
@Immutable
data class AppColors(
    val background: Color,
    val text: Color,
    val subText: Color,
    /** 나누는 가는 줄 */
    val line: Color,
    /** 판: 보조 버튼, 보기, 입력칸, 안 고른 칸 */
    val panel: Color,
    /** 주 버튼 */
    val button: Color,
    val onButton: Color,
    /** 고른 칸, 진행 막대, 소리, 예문 속 단어, 오늘 요일 */
    val accent: Color,
    val onAccent: Color,
    /** 단어 그림의 판 */
    val picture: Color,
    val wrong: Color,
    val wrongPanel: Color,
    val right: Color,
    val rightPanel: Color,
    /** 아래 메뉴 */
    val menu: Color = background,
    /** 판과 주 버튼 아래의 턱. 두께는 [Look.ledge] */
    val ledge: Color = Color.Transparent,
    val buttonLedge: Color = Color.Transparent,
    /** 판의 테두리. 두께는 [Look.border] */
    val edge: Color = Color.Transparent,
    /** 원고지 칸의 줄 */
    val grid: Color = Color.Transparent,
    val progress: Color = accent,
    val progressTrack: Color = panel,
    /** 보기 네 개의 테두리와 턱, 이번 주의 체크한 칸. 비어 있으면 다른 판과 같다. */
    val options: List<Color> = emptyList(),
    /** [options] 위의 체크 */
    val onOption: Color = onAccent,
    /** 배경 그림에만 쓰는 색 */
    val scenery: List<Color> = emptyList(),
    val hero: HeroColors? = null,
) {
    /** 위쪽 색 면([hero]) 위에서 쓰는 색. 면이 없는 테마는 그대로다. */
    fun onHero(): AppColors = hero?.let {
        copy(panel = it.panel, text = it.text, subText = it.subText, accent = it.text, right = it.text, line = it.text.copy(alpha = 0.3f), progress = it.progress, progressTrack = it.progressTrack)
    } ?: this
}

/** 화면 위쪽의 색 면. [top]에서 [bottom]으로 이어진다. */
@Immutable
data class HeroColors(
    val top: Color, val bottom: Color, val text: Color, val subText: Color, val progress: Color, val progressTrack: Color,
    /** 면 위에 바로 놓이는 소리 버튼 */
    val panel: Color,
)

/** 맨 뒤에 그리는 배경 그림(ui/common/Scenery.kt). */
enum class Scenery { NONE, SKY, WAVES, JELLY }

/**
 * 테마 하나의 모든 것. 화면은 배치만 정하고, 색과 모양은 여기 값을 쓰는 공통 부품(ui/common)이 그린다.
 * 화면 코드에서 테마 이름을 묻지 않는다. 새 모양이 필요하면 여기에 값을 더하고 공통 부품에서 쓴다.
 */
@Immutable
data class Look(
    val light: AppColors,
    val dark: AppColors,
    val fonts: AppFonts,
    val buttonRadius: Dp,
    val chipRadius: Dp,
    val panelRadius: Dp,
    /** 버튼과 보기 아래의 턱 두께. 버튼 높이 안에 든다. */
    val ledge: Dp = 0.dp,
    val border: Dp = 0.dp,
    val roundSound: Boolean = true,
    /** 단어 표기를 원고지 칸에 한 글자씩 */
    val boxedWords: Boolean = false,
    /** 메뉴와 줄에 아이콘을 두고, 이번 주를 체크 칸으로, 진행 막대를 닫기와 남은 수 사이에 */
    val decorated: Boolean = true,
    val scenery: Scenery = Scenery.NONE,
    /** 이번 주 체크 칸 */
    val checkRadius: Dp = 11.dp,
    /** 굵기가 하나뿐인 글꼴에서는 고른 메뉴와 오늘 요일을 강조색 바탕으로도 알린다. */
    val markChosen: Boolean = false,
) {
    fun colors(dark: Boolean) = if (dark) this.dark else light
}

private val WrongLight = Color(0xFFB0341F)
private val WrongPanelLight = Color(0xFFFCEBE7)
private val RightLight = Color(0xFF1B6B49)
private val RightPanelLight = Color(0xFFE3F3EB)
private val WrongDark = Color(0xFFFFAE9C)
private val WrongPanelDark = Color(0xFF3A211C)
private val RightDark = Color(0xFF8AD9B2)
private val RightPanelDark = Color(0xFF183126)

/** 여백: 흰 바탕에 빈 곳과 가는 줄로만 나눈다. */
private val Plain = Look(
    light = AppColors(
        background = Color(0xFFFFFFFF), text = Color(0xFF121518), subText = Color(0xFF5E666D), line = Color(0xFFE4E7E9), panel = Color(0xFFECEFF2),
        button = Color(0xFF121518), onButton = Color(0xFFFFFFFF), accent = Color(0xFF1F5FBF), onAccent = Color(0xFFFFFFFF), picture = Color(0xFFF1F4F6),
        wrong = WrongLight, wrongPanel = WrongPanelLight, right = RightLight, rightPanel = RightPanelLight,
    ),
    dark = AppColors(
        background = Color(0xFF0F1113), text = Color(0xFFF3F5F6), subText = Color(0xFFA2ABB2), line = Color(0xFF2A2F33), panel = Color(0xFF23282C),
        button = Color(0xFFF3F5F6), onButton = Color(0xFF121518), accent = Color(0xFF8FC1F2), onAccent = Color(0xFF10253A), picture = Color(0xFF262C31),
        wrong = WrongDark, wrongPanel = WrongPanelDark, right = RightDark, rightPanel = RightPanelDark,
    ),
    fonts = AppFonts(NihongoSans), buttonRadius = 16.dp, chipRadius = 12.dp, panelRadius = 20.dp, decorated = false,
)

/** 하늘: 위쪽 파란 면에 해와 구름, 아래에 언덕과 집. 어두울 때는 달과 별, 불 켜진 창. */
private val Sky = Look(
    light = AppColors(
        background = Color(0xFFEAF3FE), text = Color(0xFF14284A), subText = Color(0xFF4C6080), line = Color(0xFFD3E2F5), panel = Color(0xFFFFFFFF),
        button = Color(0xFFFFD35C), onButton = Color(0xFF14284A), accent = Color(0xFF1F5FBF), onAccent = Color(0xFFFFFFFF), picture = Color(0xFFFFFFFF),
        wrong = WrongLight, wrongPanel = WrongPanelLight, right = RightLight, rightPanel = RightPanelLight,
        menu = Color(0xFFFFFFFF), ledge = Color(0xFFC9DCF3), buttonLedge = Color(0xFFE0AE2A), progressTrack = Color(0xFFC9DCF3),
        // 해, 구름, 뒤 언덕, 앞 언덕, 벽, 지붕, 창
        scenery = listOf(0xFFFFD35C, 0xFFFFFFFF, 0xFFA9D6A0, 0xFF7FBF86, 0xFFFFF8E8, 0xFFE07A5F, 0xFF9CC6E8).map(::Color),
        // 받은 색 2A6CCB는 보조 글자와의 대비가 4.45라 조금 어둡게 했다.
        hero = HeroColors(Color(0xFF1D5BBA), Color(0xFF2869C8), Color(0xFFFFFFFF), Color(0xFFE6F0FF), Color(0xFFFFD35C), Color(0xFF4C87DB), Color(0xFFFFFFFF)),
    ),
    dark = AppColors(
        background = Color(0xFF0D1526), text = Color(0xFFEEF4FF), subText = Color(0xFFA3B4D2), line = Color(0xFF25324F), panel = Color(0xFF1A2540),
        button = Color(0xFFFFD35C), onButton = Color(0xFF14284A), accent = Color(0xFF9CC6FF), onAccent = Color(0xFF10253A), picture = Color(0xFF1A2540),
        wrong = WrongDark, wrongPanel = WrongPanelDark, right = RightDark, rightPanel = RightPanelDark,
        menu = Color(0xFF131D34), ledge = Color(0xFF2B3A5E), buttonLedge = Color(0xFFB88A1C), progressTrack = Color(0xFF2B3A5E),
        scenery = listOf(0xFFF6E7B0, 0xFF33456E, 0xFF1F4247, 0xFF17333A, 0xFF2B3A5E, 0xFF45557F, 0xFFFFD35C).map(::Color),
        hero = HeroColors(Color(0xFF121C3A), Color(0xFF1C2B57), Color(0xFFFFFFFF), Color(0xFFC5D3EE), Color(0xFFFFD35C), Color(0xFF33456E), Color(0xFF33456E)),
    ),
    fonts = AppFonts(NihongoSans, japanese = ZenMaru), buttonRadius = 22.dp, chipRadius = 22.dp, panelRadius = 22.dp, ledge = 4.dp, scenery = Scenery.SKY,
)

/** 종이: 테두리와 원고지 칸, 옅은 물결무늬. */
private val Paper = Look(
    light = AppColors(
        background = Color(0xFFFAF3E4), text = Color(0xFF2B211A), subText = Color(0xFF574738), line = Color(0xFFDECDAF), panel = Color(0xFFFFFCF4),
        button = Color(0xFFB0341F), onButton = Color(0xFFFFFFFF), accent = Color(0xFFB0341F), onAccent = Color(0xFFFFFFFF), picture = Color(0xFFF1E6CF),
        wrong = WrongLight, wrongPanel = WrongPanelLight, right = RightLight, rightPanel = RightPanelLight,
        menu = Color(0xFFF5EBD6), edge = Color(0xFFD3BE9A), grid = Color(0xFFD9A79A), progressTrack = Color(0xFFDECDAF), scenery = listOf(Color(0xFFEFE2C6)),
    ),
    dark = AppColors(
        background = Color(0xFF1C1714), text = Color(0xFFF6ECDC), subText = Color(0xFFBBA993), line = Color(0xFF43372D), panel = Color(0xFF28211C),
        button = Color(0xFFD9583F), onButton = Color(0xFF1C0F0A), accent = Color(0xFFF29A80), onAccent = Color(0xFF1C0F0A), picture = Color(0xFF332A23),
        wrong = WrongDark, wrongPanel = WrongPanelDark, right = RightDark, rightPanel = RightPanelDark,
        menu = Color(0xFF231D19), edge = Color(0xFF54463A), grid = Color(0xFF7A4437), progressTrack = Color(0xFF43372D), scenery = listOf(Color(0xFF2A221D)),
    ),
    fonts = AppFonts(GowunBatang, japanese = KleeOne), buttonRadius = 5.dp, chipRadius = 5.dp, panelRadius = 5.dp, border = 1.5.dp, roundSound = false, boxedWords = true, scenery = Scenery.WAVES, checkRadius = 5.dp,
)

/** 젤리: 두꺼운 턱과 네 가지 색 보기, 위쪽 노란 물방울. */
private val Jelly = Look(
    light = AppColors(
        background = Color(0xFFFFF6EC), text = Color(0xFF33234F), subText = Color(0xFF6A5A85), line = Color(0xFFF0DFCB), panel = Color(0xFFFFFFFF),
        button = Color(0xFF6A3FD6), onButton = Color(0xFFFFFFFF), accent = Color(0xFF6A3FD6), onAccent = Color(0xFFFFFFFF), picture = Color(0xFFFFFFFF),
        wrong = WrongLight, wrongPanel = WrongPanelLight, right = RightLight, rightPanel = RightPanelLight,
        menu = Color(0xFFFFFFFF), ledge = Color(0xFFE8D5BE), buttonLedge = Color(0xFF4724A3), progressTrack = Color(0xFFE8D5BE),
        options = listOf(0xFFFF7A5C, 0xFFFFC53D, 0xFF3CC29A, 0xFF4BA3F5).map(::Color), onOption = Color(0xFF33234F), scenery = listOf(Color(0xFFFFD98A)),
    ),
    dark = AppColors(
        background = Color(0xFF1D1530), text = Color(0xFFF7F0FF), subText = Color(0xFFBBAAD8), line = Color(0xFF3A2C5A), panel = Color(0xFF2B2045),
        button = Color(0xFFB796FF), onButton = Color(0xFF23123F), accent = Color(0xFFC4A8FF), onAccent = Color(0xFF23123F), picture = Color(0xFF2B2045),
        wrong = WrongDark, wrongPanel = WrongPanelDark, right = RightDark, rightPanel = RightPanelDark,
        menu = Color(0xFF241A3C), ledge = Color(0xFF443366), buttonLedge = Color(0xFF7D5BD0), progressTrack = Color(0xFF443366),
        options = listOf(0xFFFF8F75, 0xFFFFD061, 0xFF55D0AC, 0xFF6DB6FF).map(::Color), onOption = Color(0xFF1D1530), scenery = listOf(Color(0xFF38285C)),
    ),
    fonts = AppFonts(Jua, japanese = ZenMaru, missing = "·`얬"), buttonRadius = 20.dp, chipRadius = 20.dp, panelRadius = 20.dp, ledge = 6.dp, scenery = Scenery.JELLY, markChosen = true,
)

val AppTheme.look: Look
    get() = when (this) {
        AppTheme.PLAIN -> Plain
        AppTheme.SKY -> Sky
        AppTheme.PAPER -> Paper
        AppTheme.JELLY -> Jelly
    }
