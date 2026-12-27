package io.github.ares_wjd.nihongo.data

import android.content.Context
import io.github.ares_wjd.nihongo.study.RatioKeeper
import io.github.ares_wjd.nihongo.study.RatioState
import io.github.ares_wjd.nihongo.study.StudyConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalTime

/** 화면 모드. [SYSTEM]은 휴대폰 설정을 따른다. */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** 화면의 색과 모양. 배치와 문구는 모두 같다. 값은 ui/theme/Look.kt. */
enum class AppTheme(val title: String) { PLAIN("여백"), SKY("하늘"), PAPER("종이"), JELLY("젤리") }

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
    fun export(): Map<String, String> = mapOf("goal" to "$chosenGoal", "slowVoice" to "$slowVoice", "effects" to "$effects") + listOfNotNull(prefs.getString("ratios", null)?.let { "ratios" to it })

    fun import(values: Map<String, String>) {
        values["goal"]?.toIntOrNull()?.takeIf { it in config.goalMinuteOptions }?.let {
            prefs.edit().putInt("goal", it).remove("goalNext").remove("goalNextFrom").apply()
        }
        // 비율은 그 기록에 맞춰 조정한 것이라, 없으면 지금 것도 버리고 처음부터 한다.
        prefs.edit().putString("ratios", values["ratios"]).apply()
        values["slowVoice"]?.toBooleanStrictOrNull()?.let { slowVoice = it }
        values["effects"]?.toBooleanStrictOrNull()?.let { effects = it }
    }

    private val mutableTheme = MutableStateFlow(ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM)

    /** 바꾸면 바로 화면에 나타난다. 휴대폰마다 다르게 쓸 수 있으므로 드라이브에는 저장하지 않는다. */
    val theme = mutableTheme.asStateFlow()

    fun chooseTheme(mode: ThemeMode) {
        prefs.edit().putString("theme", mode.name).apply()
        mutableTheme.value = mode
    }

    private val mutableLook = MutableStateFlow(AppTheme.entries.firstOrNull { it.name == prefs.getString("look", null) } ?: AppTheme.SKY)

    /** 테마. 고른 적이 없으면 하늘. 화면 모드와 따로 고른다. */
    val look = mutableLook.asStateFlow()

    fun chooseLook(theme: AppTheme) {
        prefs.edit().putString("look", theme.name).apply()
        mutableLook.value = theme
    }

    var slowVoice: Boolean
        get() = prefs.getBoolean("slowVoice", false)
        set(value) = prefs.edit().putBoolean("slowVoice", value).apply()

    /** 맞음, 틀림, 오늘 완료의 효과음. 처음에는 켜져 있다. */
    var effects: Boolean
        get() = prefs.getBoolean("effects", true)
        set(value) = prefs.edit().putBoolean("effects", value).apply()

    /** 일본어 음성 설치 안내를 보여 줬는지. 한 번만 보여 준다. */
    var voiceNoticeShown: Boolean
        get() = prefs.getBoolean("voiceNoticeShown", false)
        set(value) = prefs.edit().putBoolean("voiceNoticeShown", value).apply()

    /** 예문을 눌러 보라는 안내를 처음 [EXAMPLE_HINTS]번만 보여 준다. 부를 때마다 한 번 센다. */
    fun takeExampleHint(): Boolean {
        val shown = prefs.getInt("exampleHints", 0)
        if (shown < EXAMPLE_HINTS) prefs.edit().putInt("exampleHints", shown + 1).apply()
        return shown < EXAMPLE_HINTS
    }

    /** 한 번이라도 눌러 봤으면 안내를 그만 보여 준다. */
    fun endExampleHint() = prefs.edit().putInt("exampleHints", EXAMPLE_HINTS).apply()

    /** 자동으로 조정한 문제 비율. 읽을 수 없으면 없는 것으로 본다. */
    val ratios: RatioKeeper = object : RatioKeeper {
        override fun load() = prefs.getString("ratios", null)?.let { runCatching { Json.decodeFromString<RatioState>(it) }.getOrNull() }
        override fun save(state: RatioState) = prefs.edit().putString("ratios", Json.encodeToString(state)).apply()
    }

    fun forgetRatios() = prefs.edit().remove("ratios").apply()

    /** 매일 알림. 처음에는 꺼져 있다. */
    val reminderOn: Boolean get() = prefs.getBoolean("reminder", false)
    val reminderTime: LocalTime get() = LocalTime.ofSecondOfDay(prefs.getInt("reminderMinute", 20 * 60) * 60L)
    /** 이때까지의 알림은 처리했다. */
    var reminderHandled: Instant
        get() = Instant.ofEpochMilli(prefs.getLong("reminderHandled", 0))
        set(value) = prefs.edit().putLong("reminderHandled", value.toEpochMilli()).apply()
    fun saveReminder(on: Boolean, time: LocalTime) = prefs.edit().putBoolean("reminder", on).putInt("reminderMinute", time.hour * 60 + time.minute).apply()

    private companion object {
        const val EXAMPLE_HINTS = 5
    }
}
