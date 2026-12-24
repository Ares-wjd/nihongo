package io.github.ares_wjd.nihongo.data

import android.content.Context
import io.github.ares_wjd.nihongo.study.StudyConfig

/** 기기에만 두는 설정. */
class Settings(context: Context, private val config: StudyConfig = StudyConfig()) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val goalOptions: List<Int> get() = config.goalMinuteOptions

    /** 고른 목표 시간. 아직 적용되지 않았을 수 있다. */
    val chosenGoal: Int get() = valid(prefs.getInt("goalNext", valid(prefs.getInt("goal", config.defaultGoalMinutes))))

    /** [day]에 쓰는 목표 시간. 하루 중에는 바뀌지 않는다. */
    fun goalMinutes(day: Long): Int =
        if (day >= prefs.getLong("goalNextFrom", Long.MAX_VALUE)) chosenGoal else valid(prefs.getInt("goal", config.defaultGoalMinutes))

    /** 다음 날부터 적용한다. */
    fun chooseGoal(minutes: Int, today: Long) {
        require(minutes in config.goalMinuteOptions)
        val now = goalMinutes(today)
        prefs.edit().putInt("goal", now).putInt("goalNext", minutes).putLong("goalNextFrom", today + 1).apply()
    }

    private fun valid(minutes: Int) = if (minutes in config.goalMinuteOptions) minutes else config.defaultGoalMinutes

    /** 드라이브에 함께 저장할 설정. 기기마다 다른 안내 표시는 넣지 않는다. */
    fun export(): Map<String, String> = mapOf("goal" to "$chosenGoal", "slowVoice" to "$slowVoice")

    fun import(values: Map<String, String>) {
        values["goal"]?.toIntOrNull()?.takeIf { it in config.goalMinuteOptions }?.let {
            prefs.edit().putInt("goal", it).remove("goalNext").remove("goalNextFrom").apply()
        }
        values["slowVoice"]?.toBooleanStrictOrNull()?.let { slowVoice = it }
    }

    var slowVoice: Boolean
        get() = prefs.getBoolean("slowVoice", false)
        set(value) = prefs.edit().putBoolean("slowVoice", value).apply()

    /** 일본어 음성 설치 안내를 보여 줬는지. 한 번만 보여 준다. */
    var voiceNoticeShown: Boolean
        get() = prefs.getBoolean("voiceNoticeShown", false)
        set(value) = prefs.edit().putBoolean("voiceNoticeShown", value).apply()
}
