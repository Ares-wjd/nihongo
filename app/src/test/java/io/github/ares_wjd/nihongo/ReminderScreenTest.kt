package io.github.ares_wjd.nihongo

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.Lifecycle
import io.github.ares_wjd.nihongo.remind.Reminder
import io.github.ares_wjd.nihongo.study.Extra
import io.github.ares_wjd.nihongo.study.Today
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import java.time.LocalTime

/** 설정에서 매일 알림을 켜고 끄기. 실제 앱 화면(AppActivity)을 연다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class ReminderScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<AppActivity>()
    private val graph get() = (rule.activity.application as NihongoApp).graph
    private val activity get() = shadowOf(rule.activity)
    private val notifications get() = shadowOf(rule.activity.getSystemService(NotificationManager::class.java))
    private val alarms get() = shadowOf(rule.activity.getSystemService(AlarmManager::class.java)).scheduledAlarms.size
    private val guide = "휴대폰 설정에서 이 앱의 알림을 허용해야 알릴 수 있어요."

    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); rule.waitForIdle() }

    /** 켜기와 끄기는 효과음에도 있다. 매일 알림이 먼저 나온다. */
    private fun choice(text: String) = rule.onAllNodesWithText(text)[0]
    private fun choose(text: String) { choice(text).performScrollTo().performClick(); rule.waitForIdle() }

    private fun openSettings() {
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("설정")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("설정").performClick()
        rule.waitForIdle()
    }

    /** 권한을 묻는 창에 답한다. */
    private fun answer(granted: Boolean) {
        val request = activity.lastRequestedPermission
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), request.requestedPermissions.toList())
        notifications.setNotificationsEnabled(granted)
        rule.runOnUiThread { rule.activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, intArrayOf(if (granted) 0 else -1)) }
        rule.waitForIdle()
    }

    @Test
    fun `켤 때만 권한을 묻고, 거절하면 한 줄로 알리며 켜지 않는다`() {
        notifications.setNotificationsEnabled(false)
        graph.reminder.renew()
        openSettings()
        assertNull(activity.lastRequestedPermission)
        choice("끄기").performScrollTo().assertIsSelected()
        rule.onAllNodesWithText(guide).assertCountEquals(0)

        choose("켜기")
        answer(granted = false)
        choice("끄기").assertIsSelected()
        rule.onNodeWithText(guide).assertExists()
        assertEquals(0, alarms)
        tap("휴대폰 설정 열기")
        assertEquals(ACTION_APP_NOTIFICATION_SETTINGS, activity.nextStartedActivity.action)
        // 휴대폰 설정에서 허용하고 돌아오면 켜려던 대로 켜진다.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        notifications.setNotificationsEnabled(true)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        rule.onAllNodesWithText(guide).assertCountEquals(0)
        choice("켜기").assertIsSelected()
        assertEquals(2, alarms)
    }

    @Test
    fun `허용하면 바로 켜진다`() {
        notifications.setNotificationsEnabled(false)
        graph.reminder.renew()
        openSettings()
        choose("켜기")
        answer(granted = true)
        choice("켜기").assertIsSelected()
        rule.onAllNodesWithText(guide).assertCountEquals(0)
        assertEquals(2, alarms)
    }

    @Test
    fun `안드로이드 12까지는 묻지 않고, 휴대폰에서 꺼 두었으면 안내한다`() {
        notifications.setNotificationsEnabled(false)
        graph.reminder.renew()
        openSettings()
        // 옛 안드로이드의 시험용 이미지는 커서 넣지 않고, 누르는 동안만 버전을 낮춘다.
        val sdk = Build.VERSION.SDK_INT
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", 32)
        try { choice("켜기").performScrollTo().performClick() } finally { ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", sdk) }
        rule.waitForIdle()
        assertNull(activity.lastRequestedPermission)
        rule.onNodeWithText(guide).assertExists()
        choice("끄기").assertIsSelected()
    }

    @Test
    fun `앱을 열면 알림을 치우고 알람을 다시 맞추며, 닫아야 다시 알린다`() {
        val today = Today(3, 0, 1, inProgress = false, done = false, listeningLeft = 0, reviewsLeftOver = 0, Extra.TodayNotFinished)
        graph.reminder.choose(on = true)
        graph.reminder.remind(today)
        assertEquals(0, notifications.size())
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        graph.reminder.remind(today)
        assertEquals(1, notifications.size())
        val manager = rule.activity.getSystemService(AlarmManager::class.java)
        shadowOf(manager).scheduledAlarms.toList().forEach { manager.cancel(it.operation!!) }
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertEquals(0, notifications.size())
        assertEquals(2, alarms)
    }

    @Test
    fun `시각을 고르고, 나중에 막히면 알리고, 끈다`() {
        openSettings()
        choose("켜기")
        assertNull(activity.lastRequestedPermission) // 이미 허용돼 있으면 묻지 않는다.
        tap("오후 8:00")
        for (part in listOf("오전", "7시", "30분")) tap(part)
        rule.onNodeWithText("오전 7:30").assertExists()
        tap("이 시각으로")
        rule.onNodeWithText("오전 7:30").assertExists()
        assertEquals(LocalTime.of(7, 30), graph.settings.reminderTime)
        // 12시는 자정과 정오로 갈린다.
        tap("오전 7:30"); tap("12시"); tap("0분"); tap("이 시각으로")
        assertEquals(LocalTime.MIDNIGHT, graph.settings.reminderTime)
        tap("오전 12:00"); tap("오후"); tap("이 시각으로")
        assertEquals(LocalTime.NOON, graph.settings.reminderTime)

        notifications.setNotificationsEnabled(false)
        rule.runOnUiThread { graph.reminder.renew() }
        rule.waitForIdle()
        rule.onNodeWithText(guide).assertExists()
        choose("끄기")
        assertEquals(0, alarms)
        rule.onAllNodesWithText("오후 12:00").assertCountEquals(0)
    }

    @Test
    fun `알림을 누르면 다른 화면이나 공부 중이어도 오늘 화면이 나온다`() {
        fun open() {
            val intent = Intent(rule.activity, AppActivity::class.java).putExtra(Reminder.OPEN_TODAY, true)
            rule.runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(rule.activity, intent) }
            rule.waitForIdle()
        }
        openSettings()
        open()
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("시작")).fetchSemanticsNodes().isNotEmpty() }
        tap("시작")
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("이미 알아요")).fetchSemanticsNodes().isNotEmpty() }
        open()
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("시작")).fetchSemanticsNodes().isNotEmpty() }
        tap("시작") // 닫힌 공부가 새 공부를 막지 않는다.
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("이미 알아요")).fetchSemanticsNodes().isNotEmpty() }
    }
}
