package io.github.ares_wjd.nihongo.study

import kotlinx.serialization.Serializable

/** 복습 시기별 문제 비율(%). */
typealias Ratios = Map<Stage, Map<QuestionType, Int>>

/** 조정한 비율. */
@Serializable
data class RatioState(
    /** 이 날까지 조정을 마쳤다. */
    val day: Long,
    val ratios: Ratios,
    /** 유형마다 이 날부터의 답만 센다. 한 번 조정에 쓴 답은 다시 쓰지 않는다. */
    val since: Map<QuestionType, Long>,
    /** 조정하기 전의 비율. 앱이 정한 값이 바뀌면 조정한 것을 버리고 새 값에서 다시 시작한다. */
    val base: Ratios,
)

/** 조정한 비율을 두는 곳. 아직 없으면 null. */
interface RatioKeeper {
    fun load(): RatioState?
    fun save(state: RatioState)
}

class MemoryRatios : RatioKeeper {
    private var state: RatioState? = null
    override fun load() = state
    override fun save(state: RatioState) { this.state = state }
}

/** 많이 틀리는 유형의 몫은 쉬운 유형으로, 거의 다 맞히는 유형의 몫은 어려운 유형으로 조금씩 옮긴다. 저장은 하지 않는다. */
class RatioAdjuster(private val config: StudyConfig) {
    private val base = config.reviewRatios

    /** 지금 쓸 비율. */
    fun current(saved: RatioState?): Ratios = usable(saved)?.ratios ?: base

    private fun usable(saved: RatioState?) = saved?.takeIf { state ->
        state.base == base && state.ratios.keys == base.keys && state.ratios.all { (stage, types) -> types.keys == base.getValue(stage).keys && types.values.sum() == base.getValue(stage).values.sum() && types.values.all { it >= 0 } }
    }

    /** 일주일이 지났으면 조정한 결과를, 아니면 null을 돌려준다. [able]은 지금 낼 수 있는 유형, [answers]는 그 날들의 STUDY 기록이고 오늘 것은 쓰지 않는다. */
    fun adjust(saved: RatioState?, day: Long, able: Capabilities = Capabilities(kanaWriting = true), answers: (LongRange) -> List<AnswerLog>): RatioState? {
        val now = usable(saved)
        // 시계를 앞당겼다가 되돌렸으면 앞당긴 날까지 기다리지 않는다.
        if (now != null && day - now.day in 0 until config.ratioAdjustDays) return null
        val oldest = day - config.ratioWindowDays
        // 복습에서 그날 그 단어의 첫 답만. 첫날은 순서가 정해져 있어 뺀다.
        val recent = answers(oldest until day).filter { it.firstOfDay && it.stage != Stage.FIRST_DAY }.groupBy { it.type }
        val since = now?.since.orEmpty().filterValues { it <= day }.toMutableMap()
        val moves = QuestionType.entries.mapNotNull { type ->
            val logs = recent[type].orEmpty().filter { it.studyDay >= (since[type] ?: oldest) }
            if (logs.size < config.ratioMinAnswers) return@mapNotNull null
            since[type] = day
            val rate = logs.count { it.correct }.toDouble() / logs.size
            if (rate < config.ratioLowRate) type to -1 else if (rate > config.ratioHighRate) type to 1 else null
        }
        return RatioState(day, current(saved).mapValues { (_, shares) -> move(shares, moves, able) }, since, base)
    }

    /**
     * 옮기는 몫은 모두 옮기기 전의 비율에서 정한다. 그 시기에 원래 내는 유형 가운데 지금 낼 수 있는 것끼리만 주고받는다.
     * 가나 쓰기를 낼 수 없으면 그 몫은 가나 조립으로 나오므로(QuestionPicker), 조립을 줄일 때 쓰기 몫까지 조립으로 본다.
     */
    private fun move(shares: Map<QuestionType, Int>, moves: List<Pair<QuestionType, Int>>, able: Capabilities): Map<QuestionType, Int> {
        val order = shares.keys.filter { (it != QuestionType.LISTENING_CHOICE || able.listening) && (it != QuestionType.KANA_WRITE || able.kanaWriting) }.sorted()
        val result = shares.toMutableMap()
        for ((type, direction) in moves) {
            val to = order.getOrNull(order.indexOf(type).takeIf { it >= 0 }?.plus(direction) ?: -1) ?: continue
            val floor = if (type == QuestionType.LISTENING_CHOICE) config.ratioListeningFloor else 0
            val hidden = if (type == QuestionType.KANA_BUILD && !able.kanaWriting) shares[QuestionType.KANA_WRITE] ?: 0 else 0
            val amount = minOf(config.ratioStep, shares.getValue(type) + hidden - floor)
            if (amount <= 0) continue
            val own = minOf(amount, shares.getValue(type))
            result[type] = result.getValue(type) - own
            if (amount > own) result[QuestionType.KANA_WRITE] = result.getValue(QuestionType.KANA_WRITE) - (amount - own)
            result[to] = result.getValue(to) + amount
        }
        return result
    }
}
