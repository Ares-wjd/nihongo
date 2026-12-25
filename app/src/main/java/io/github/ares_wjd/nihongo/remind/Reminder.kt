package io.github.ares_wjd.nihongo.remind

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.ares_wjd.nihongo.MainActivity
import io.github.ares_wjd.nihongo.NihongoApp
import io.github.ares_wjd.nihongo.R
import io.github.ares_wjd.nihongo.data.Settings
import io.github.ares_wjd.nihongo.study.Today
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** [time]은 고른 시각. [allowed]는 휴대폰이 이 앱의 알림을 막지 않았는지. */
data class ReminderState(val on: Boolean, val time: LocalTime, val allowed: Boolean)

/**
 * 매일 알림. 정확한 알람 권한 없이 두 가지 알람을 함께 맞춘다. 먼저 울린 쪽이 알리고 둘 다 다음 날로 옮긴다.
 * - 10분 안에 울리는 알람: 휴대폰이 깊이 잠들면 미뤄진다.
 * - 잠들어도 울리는 알람: 안드로이드가 한 시간까지 늦출 수 있다.
 */
class Reminder(private val context: Context, private val settings: Settings, private val now: () -> Instant, private val zone: () -> ZoneId) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val mutableState = MutableStateFlow(read())
    val state = mutableState.asStateFlow()

    /** 앱을 보고 있는 동안에는 알리지 않는다. */
    var watching = false
        private set

    fun choose(on: Boolean, time: LocalTime = state.value.time) {
        settings.saveReminder(on, time)
        settings.reminderHandled = now()
        renew()
    }

    /** 앱을 열었다. 남은 것을 화면에서 보므로 떠 있던 알림을 치우고, 아직 안 온 오늘 알림도 거둔다. */
    fun opened() {
        watching = true
        manager.cancel(ID)
        settings.reminderHandled = now()
        renew()
    }

    fun closed() {
        watching = false
    }

    /** 다음 알람을 다시 맞춘다. 여러 번 불러도 종류마다 하나뿐이다. */
    fun renew() {
        mutableState.value = read()
        if (!state.value.on) return KINDS.forEach { alarms.cancel(alarm(it)) }
        val at = next(now(), zone(), state.value.time).toEpochMilli()
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW.toMillis(), alarm(KINDS[0]))
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(KINDS[1]))
    }

    /**
     * 정한 시각이 지났는데 아직 알리지 않았으면 true를 돌려주고 알린 것으로 적는다. 두 알람이 함께 울려도 한 번뿐이다.
     * 그 시각에 휴대폰이 꺼져 있었으면 켠 뒤에 알린다. 너무 늦었으면 건너뛴다.
     */
    fun takeDue(): Boolean {
        val last = next(now() - LATEST, zone(), state.value.time)
        if (!state.value.on || last > now() || last <= settings.reminderHandled) return false
        settings.reminderHandled = now()
        return true
    }

    /** 오늘 할 것이 남았으면 알린다. */
    fun remind(today: Today) {
        val text = message(today) ?: return
        if (!state.value.on || watching) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "매일 알림", NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(
            ID,
            Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(context.getColor(R.color.icon_background)).setContentTitle(text)
                .setContentIntent(PendingIntent.getActivity(context, 0, openIntent(), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true).build(),
        )
    }

    /** 앱 아이콘을 누른 것과 같은 인텐트에 표시만 더한다. 모양이 다르면 나중에 아이콘을 누를 때 화면이 새로 쌓인다. */
    private fun openIntent() = Intent.makeMainActivity(ComponentName(context, MainActivity::class.java)).putExtra(OPEN_TODAY, true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    private fun read() = ReminderState(
        settings.reminderOn, settings.reminderTime,
        allowed = manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE,
    )

    private fun alarm(kind: Int) = PendingIntent.getBroadcast(context, kind, Intent(context, ReminderReceiver::class.java).setAction(RING), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    companion object {
        const val RING = "io.github.ares_wjd.nihongo.RING"
        const val OPEN_TODAY = "openToday"
        const val CHANNEL = "daily"
        const val ID = 1
        private val KINDS = listOf(0, 1)
        private val WINDOW = Duration.ofMinutes(10)
        private val LATEST = Duration.ofHours(3)

        /** [time]이 되는 가장 가까운 앞날. */
        fun next(now: Instant, zone: ZoneId, time: LocalTime): Instant {
            val today = now.atZone(zone).toLocalDate()
            return generateSequence(today) { it.plusDays(1) }.map { it.atTime(time).atZone(zone).toInstant() }.first { it > now }
        }

        /** 공부를 마쳤거나 할 것이 없으면 null. */
        fun message(today: Today): String? = when {
            today.done -> null
            today.reviews > 0 -> "오늘 복습 ${today.reviews}개가 남았어요"
            today.newWords > 0 -> "오늘 새 단어 ${today.newWords}개가 남았어요"
            else -> null
        }
    }
}

/** 알람이 울렸을 때와, 알람이 지워지거나 어긋날 수 있을 때(재부팅, 업데이트, 시각과 시간대 변경). */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = (context.applicationContext as NihongoApp).graph
        val due = graph.reminder.takeDue()
        // 알림을 못 띄워도 내일 알람은 이어지도록 먼저 맞춘다.
        graph.reminder.renew()
        if (!due) return
        val pending = goAsync()
        CoroutineScope(graph.worker).launch {
            try {
                runCatching { graph.reminder.remind(graph.engine().today(graph.today())) }
            } finally {
                pending?.finish()
            }
        }
    }
}
