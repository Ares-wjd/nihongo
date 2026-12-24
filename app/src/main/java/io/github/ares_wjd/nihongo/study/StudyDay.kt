package io.github.ares_wjd.nihongo.study

import java.time.Instant
import java.time.ZoneId

/** 시각을 학습일로 바꾼다. 하루는 [StudyConfig.dayStartHour]시에 바뀐다. */
fun studyDayOf(at: Instant, zone: ZoneId, config: StudyConfig = StudyConfig()): Long {
    val local = at.atZone(zone)
    val date = local.toLocalDate()
    return (if (local.hour < config.dayStartHour) date.minusDays(1) else date).toEpochDay()
}
