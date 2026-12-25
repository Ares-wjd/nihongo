package io.github.ares_wjd.nihongo.study

import java.time.LocalDate
import java.time.YearMonth

/** 연속 학습. 저장하지 않고 공부한 날에서 볼 때마다 계산한다. */
data class Streak(
    /** 지금 이어지고 있는 날수. 끊겼으면 0 */
    val days: Int,
    /** 이번 달에 남은 유지권 */
    val restsLeft: Int,
    /** 가장 길었던 날수 */
    val best: Int,
    /** 유지권으로 쉰 날 */
    val restedDays: Set<Long>,
) {
    companion object {
        /**
         * 공부한 날마다 하루씩 늘고, 쉰 날에는 그달의 유지권이 저절로 쓰여 이어지기만 한다. 유지권이 없으면 끊긴다.
         * 유지권은 매월 1일에 [StudyConfig.restsPerMonth]개로 채워지고 남아도 쌓이지 않는다. 이어지는 것이 없을 때(처음 공부하기 전, 끊긴 뒤)는 쓰지 않는다.
         * [today]에 아직 공부하지 않았으면 어제까지로 본다. [today]보다 뒤의 날은 휴대폰 날짜가 뒤로 간 것이므로 그날이 올 때까지 세지 않는다.
         */
        fun of(studiedDays: Collection<Long>, today: Long, config: StudyConfig): Streak {
            val studied = studiedDays.filter { it <= today }.toSet()
            var count = 0
            var best = 0
            var month: YearMonth? = null
            var rests = config.restsPerMonth
            val rested = mutableSetOf<Long>()
            fun enter(day: Long) = YearMonth.from(LocalDate.ofEpochDay(day)).let { if (it != month) { month = it; rests = config.restsPerMonth } }

            for (day in (studied.minOrNull() ?: today)..today) {
                enter(day)
                when {
                    day in studied -> best = maxOf(best, ++count)
                    day == today || count == 0 -> Unit
                    rests > 0 -> { rests--; rested += day }
                    else -> count = 0
                }
            }
            return Streak(count, rests, best, rested)
        }
    }
}
