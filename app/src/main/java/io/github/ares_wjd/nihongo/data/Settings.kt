package io.github.ares_wjd.nihongo.data

import android.content.Context
import io.github.ares_wjd.nihongo.study.StudyConfig

/** 기기에만 두는 설정. */
class Settings(context: Context, private val config: StudyConfig = StudyConfig()) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var goalMinutes: Int
        get() = prefs.getInt("goalMinutes", config.defaultGoalMinutes).let { if (it in config.goalMinuteOptions) it else config.defaultGoalMinutes }
        set(value) = prefs.edit().putInt("goalMinutes", value).apply()

    /** 일본어 음성 설치 안내를 보여 줬는지. 한 번만 보여 준다. */
    var voiceNoticeShown: Boolean
        get() = prefs.getBoolean("voiceNoticeShown", false)
        set(value) = prefs.edit().putBoolean("voiceNoticeShown", value).apply()
}
