package io.github.ares_wjd.nihongo.remind

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.NihongoApp
import io.github.ares_wjd.nihongo.data.Settings
import io.github.ares_wjd.nihongo.study.Extra
import io.github.ares_wjd.nihongo.study.Today
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** 매일 알림의 시각, 알리는 조건, 다시 맞추기. */
@RunWith(RobolectricTestRunner::class)
class ReminderTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val settings = Settings(context)
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notifications = shadowOf(manager)
    private val seoul = ZoneId.of("Asia/Seoul")
    private var now = Instant.parse("2027-01-04T01:00:00Z") // 서울 10:00
    private var zone = seoul
    private val reminder = Reminder(context, settings, { now }, { zone })

    private fun today(reviews: Int = 0, newWords: Int = 0, done: Boolean = false, listening: Int = 0) =
        Today(reviews, newWords, 5, inProgress = false, done, listening, reviewsLeftOver = 0, Extra.TodayNotFinished)

    /** 두 가지 알람이 늘 같은 때에 하나씩 있어야 한다. */
    private fun ringsAt() = alarms.scheduledAlarms.map { Instant.ofEpochMilli(it.triggerAtMs) }.also { assertTrue("$it", it.size == 0 || (it.size == 2 && it.toSet().size == 1)) }.distinct()
    private fun shown() = notifications.allNotifications.map { it.extras.getString("android.title") }

    @Test
    fun `처음에는 꺼져 있고 시각은 20시다`() {
        assertEquals(false, reminder.state.value.on)
        assertEquals(LocalTime.of(20, 0), reminder.state.value.time)
        reminder.renew()
        assertEquals(emptyList<Instant>(), ringsAt())
    }

    @Test
    fun `켜면 가장 가까운 그 시각에 한 번만 맞추고 끄면 지운다`() {
        reminder.choose(on = true)
        assertEquals(listOf(Instant.parse("2027-01-04T11:00:00Z")), ringsAt())
        assertTrue(alarms.scheduledAlarms.all { it.type == AlarmManager.RTC_WAKEUP })
        repeat(3) { reminder.renew() }
        assertEquals(1, ringsAt().size)

        now = Instant.parse("2027-01-04T11:03:00Z") // 몇 분 늦게 울린 뒤에는 내일
        reminder.renew()
        assertEquals(listOf(Instant.parse("2027-01-05T11:00:00Z")), ringsAt())
        reminder.choose(on = true, LocalTime.of(7, 30))
        assertEquals(listOf(Instant.parse("2027-01-04T22:30:00Z")), ringsAt())
        assertEquals(LocalTime.of(7, 30), Settings(context).reminderTime) // 다시 열어도 남는다.

        reminder.choose(on = false)
        assertEquals(emptyList<Instant>(), ringsAt())
        assertEquals(LocalTime.of(7, 30), reminder.state.value.time)
    }

    @Test
    fun `시간대가 바뀌면 그곳의 그 시각으로 옮긴다`() {
        reminder.choose(on = true)
        zone = ZoneId.of("America/New_York")
        reminder.renew()
        assertEquals(listOf(Instant.parse("2027-01-05T01:00:00Z")), ringsAt())
        // 여름 시간으로 바뀌며 없어지는 시각(2시 30분)도 하루를 건너뛰지 않는다.
        val spring = Reminder.next(Instant.parse("2027-03-14T05:30:00Z"), zone, LocalTime.of(2, 30))
        assertEquals(Instant.parse("2027-03-14T07:30:00Z"), spring)
    }

    @Test
    fun `남은 것이 있을 때만 짧게 알린다`() {
        assertEquals("오늘 복습 12개가 남았어요", Reminder.message(today(reviews = 12, newWords = 5)))
        assertEquals("오늘 새 단어 5개가 남았어요", Reminder.message(today(newWords = 5)))
        assertNull(Reminder.message(today(done = true, listening = 3)))
        assertNull(Reminder.message(today()))
    }

    @Test
    fun `꺼졌거나 앱을 보고 있으면 알리지 않고, 앱을 열면 치운다`() {
        reminder.remind(today(reviews = 12))
        assertEquals(emptyList<String>(), shown())
        reminder.choose(on = true)
        reminder.opened()
        reminder.remind(today(reviews = 12))
        assertEquals(emptyList<String>(), shown())
        reminder.closed()
        reminder.remind(today(done = true))
        assertEquals(emptyList<String>(), shown())
        reminder.remind(today(reviews = 12))
        reminder.remind(today(reviews = 9)) // 안 지운 어제 알림에 쌓이지 않는다.
        assertEquals(listOf("오늘 복습 9개가 남았어요"), shown())
        val open = shadowOf(notifications.allNotifications.single().contentIntent).savedIntent
        assertTrue(open.getBooleanExtra(Reminder.OPEN_TODAY, false))
        // 앱 아이콘의 인텐트와 같아야 나중에 아이콘을 눌러도 화면이 새로 쌓이지 않는다.
        assertTrue(open.filterEquals(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(context, io.github.ares_wjd.nihongo.MainActivity::class.java)))
        reminder.opened()
        assertEquals(emptyList<String>(), shown())
    }

    @Test
    fun `휴대폰에서 알림을 막으면 안다`() {
        assertTrue(reminder.state.value.allowed)
        notifications.setNotificationsEnabled(false)
        reminder.renew()
        assertEquals(false, reminder.state.value.allowed)
    }

    @Test
    fun `정한 시각이 지나면 한 번만 알리고, 꺼져 있었으면 세 시간 안에 켰을 때 알린다`() {
        assertEquals(false, reminder.takeDue()) // 꺼져 있을 때
        reminder.choose(on = true)
        assertEquals(false, reminder.takeDue()) // 20시 전
        now = Instant.parse("2027-01-04T11:00:00Z")
        assertEquals(true, reminder.takeDue())
        assertEquals(false, reminder.takeDue()) // 두 알람이 함께 울려도
        now = Instant.parse("2027-01-05T13:50:00Z") // 다음 날 22:50에 휴대폰을 켬
        assertEquals(true, reminder.takeDue())
        now = Instant.parse("2027-01-06T14:10:00Z") // 23:10이면 너무 늦음
        assertEquals(false, reminder.takeDue())

        // 이미 지난 시각으로 바꾸면 내일부터.
        now = Instant.parse("2027-01-07T01:00:00Z")
        reminder.choose(on = true, LocalTime.of(9, 0))
        assertEquals(false, reminder.takeDue())
        // 알림이 오기 전에 앱을 열어 봤으면 그날은 알리지 않는다.
        now = Instant.parse("2027-01-08T00:01:00Z")
        reminder.opened()
        reminder.closed()
        assertEquals(false, reminder.takeDue())
        assertEquals(listOf(Instant.parse("2027-01-09T00:00:00Z")), ringsAt())
    }

    // 여기부터는 실제 앱의 받는 곳. 앱이 꺼져 있던 때처럼 화면 없이 부른다.

    private val graph get() = (context as NihongoApp).graph

    /** 지금 막 지난 시각으로 켜 둔다. */
    private fun turnOn(minutesAgo: Long = 1) {
        settings.saveReminder(on = true, LocalTime.now().minusMinutes(minutesAgo).withSecond(0).withNano(0))
        settings.reminderHandled = Instant.now().minusSeconds(3_600 * 20)
        graph.reminder.renew()
    }

    private fun send(action: String) {
        val receivers = context.packageManager.queryBroadcastReceivers(Intent(action).setPackage(context.packageName), 0).map { it.activityInfo.name }
        if (action != Reminder.RING) assertTrue("$action $receivers", ReminderReceiver::class.java.name in receivers)
        ReminderReceiver().onReceive(context, Intent(action))
    }

    private fun waitShown() {
        val until = System.currentTimeMillis() + 20_000
        while (shown().isEmpty() && System.currentTimeMillis() < until) { Thread.sleep(20); shadowOf(android.os.Looper.getMainLooper()).idle() }
    }

    /** 받는 곳이 하던 일이 끝날 때까지 기다린다. 같은 줄에 선 일은 차례로 돈다. */
    private fun settle() = kotlinx.coroutines.runBlocking(graph.worker) { }

    @Test
    fun `재부팅, 앱 업데이트, 시각과 시간대 변경 뒤에도 이어진다`() {
        turnOn()
        settings.reminderHandled = Instant.now()
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED)) {
            alarms.scheduledAlarms.toList().forEach { context.getSystemService(AlarmManager::class.java).cancel(it.operation!!) }
            assertEquals(0, ringsAt().size)
            send(action)
            assertEquals(action, listOf(Reminder.next(Instant.now(), ZoneId.systemDefault(), settings.reminderTime)), ringsAt())
        }
        settle()
        assertEquals(emptyList<String>(), shown())
    }

    @Test
    fun `알람이 울리면 앱이 꺼져 있어도 오늘 할 것을 읽어 알리고 내일 알람을 맞춘다`() {
        turnOn()
        send(Reminder.RING)
        waitShown()
        // 처음 깐 앱이라 새 단어만 있다.
        assertTrue("${shown()}", shown().single()!!.matches("오늘 새 단어 \\d+개가 남았어요".toRegex()))
        val rings = ringsAt().single()
        assertTrue("$rings", rings > Instant.now().plusSeconds(3_600 * 20))
        manager.cancelAll()
        send(Reminder.RING) // 두 번째 알람
        settle()
        assertEquals(emptyList<String>(), shown())
    }

    @Test
    fun `오늘 공부를 마쳤거나 알림을 껐으면 울려도 알리지 않는다`() {
        val app = graph
        kotlinx.coroutines.runBlocking(app.worker) {
            val session = app.engine().startSession(app.today(), kotlin.random.Random(1), io.github.ares_wjd.nihongo.study.Capabilities(listening = false))
            while (true) when (session.next() ?: break) {
                is io.github.ares_wjd.nihongo.study.Card -> session.cardSeen(1)
                else -> session.answer(true, 1, app.now())
            }
            assertTrue(app.engine().today(app.today()).done)
        }
        turnOn()
        send(Reminder.RING)
        settle()
        assertEquals(emptyList<String>(), shown())
        settings.saveReminder(on = false, settings.reminderTime)
        settings.reminderHandled = Instant.EPOCH
        send(Reminder.RING)
        settle()
        assertEquals(0, ringsAt().size)
        assertEquals(emptyList<String>(), shown())
    }
}
