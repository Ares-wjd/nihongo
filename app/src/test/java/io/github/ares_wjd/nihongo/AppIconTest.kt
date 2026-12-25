package io.github.ares_wjd.nihongo

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.ares_wjd.nihongo.data.AppIcon
import io.github.ares_wjd.nihongo.data.AppIcons
import io.github.ares_wjd.nihongo.data.AppTheme
import io.github.ares_wjd.nihongo.data.RoomStudyStore
import io.github.ares_wjd.nihongo.data.Settings
import io.github.ares_wjd.nihongo.remind.Reminder
import io.github.ares_wjd.nihongo.study.Extra
import io.github.ares_wjd.nihongo.study.Today
import io.github.ares_wjd.nihongo.ui.save
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.ZoneOffset

private val context get() = ApplicationProvider.getApplicationContext<Context>()

/** 홈 화면에 나오는 이 앱의 아이콘들(별명, 실제 화면). 휴대폰의 홈 앱이 찾는 것과 같은 방법으로 찾는다. */
private fun shownIcons() = context.packageManager
    .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0)
    .map { it.activityInfo.name.substringAfterLast('.') to it.activityInfo.targetActivity?.substringAfterLast('.') }

/** 앱 아이콘 켜고 끄기. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppIconTest {
    @Test
    fun `처음에는 하늘이고, 이름은 업데이트 전의 것을 물려받는다`() {
        // 0.4.2까지 홈 화면에 둔 아이콘은 이 이름을 가리킨다. 바꾸면 업데이트할 때 사라진다.
        assertEquals("io.github.ares_wjd.nihongo.MainActivity", context.packageManager.getLaunchIntentForPackage(context.packageName)!!.component!!.className)
        assertEquals(listOf("MainActivity" to "AppActivity"), shownIcons())
        assertEquals(AppIcon.SKY, AppIcons(context).chosen.value)
    }

    @Test
    fun `어느 것에서 어느 것으로 바꿔도 하나만 켜져 있고 다시 열어도 그대로다`() {
        for (from in AppIcon.entries) for (to in AppIcon.entries) {
            AppIcons(context).choose(from)
            AppIcons(context).choose(to)
            assertEquals("$from $to", listOf(to.alias to "AppActivity"), shownIcons())
            val again = AppIcons(context)
            again.settle()
            assertEquals(to, again.chosen.value)
            assertEquals("$from $to", listOf(to.alias to "AppActivity"), shownIcons())
        }
        assertEquals(AppTheme.SKY, Settings(context).look.value) // 테마는 그대로다.
    }

    @Test
    fun `새것을 먼저 켜고, 바꾸다가 꺼졌으면 다음에 마저 바꾼다`() {
        val manager = context.packageManager
        val order = mutableListOf<Pair<String, Boolean>>()
        fun set(name: ComponentName, on: Boolean) {
            order += name.className.substringAfterLast('.') to on
            manager.setComponentEnabledSetting(name, if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        runCatching { AppIcons(context) { name, on -> if (on) set(name, true) else error("꺼짐") }.choose(AppIcon.JELLY) }
        assertEquals(setOf("MainActivity", "JellyIcon"), shownIcons().map { it.first }.toSet())
        AppIcons(context, ::set).settle()
        assertEquals(listOf("JellyIcon" to true, "MainActivity" to false), order)
        assertEquals(listOf("JellyIcon" to "AppActivity"), shownIcons())
        AppIcons(context, ::set).settle()
        assertEquals(2, order.size) // 맞춰져 있으면 건드리지 않는다.
    }

    @Test
    fun `알림은 어느 아이콘에서도 앱의 화면을 바로 연다`() {
        val manager = context.getSystemService(NotificationManager::class.java)
        val reminder = Reminder(context, Settings(context), { Instant.parse("2027-01-04T10:00:00Z") }, { ZoneOffset.UTC })
        reminder.choose(on = true)
        for (icon in AppIcon.entries) {
            AppIcons(context).choose(icon)
            reminder.remind(Today(3, 0, 1, inProgress = false, done = false, listeningLeft = 0, reviewsLeftOver = 0, Extra.TodayNotFinished))
            val shown: Notification = shadowOf(manager).allNotifications.single()
            val intent = shadowOf(shown.contentIntent).savedIntent
            assertEquals(AppActivity::class.java.name, intent.component!!.className)
            assertTrue("$icon", context.packageManager.resolveActivity(intent, 0)!!.activityInfo.run { enabled && targetActivity == null })
            manager.cancelAll()
        }
    }

    @Test
    fun `아이콘마다 제 그림이 있고, 둥근 네모와 원으로 자른 사진을 남긴다`() {
        val size = 216
        val gap = 24
        val shapes = listOf<(RectF) -> Path>({ Path().apply { addRoundRect(it, size * 0.24f, size * 0.24f, Path.Direction.CW) } }, { Path().apply { addOval(it, Path.Direction.CW) } })
        val sheet = Bitmap.createBitmap(AppIcon.entries.size * (size + gap) + gap, 3 * (size + gap) + gap, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(Color.rgb(222, 226, 230)) }
        AppIcon.entries.forEachIndexed { i, icon ->
            val info = context.packageManager.getActivityInfo(ComponentName(context, "io.github.ares_wjd.nihongo.${icon.alias}"), PackageManager.MATCH_DISABLED_COMPONENTS)
            val drawable = context.getDrawable(info.icon) as AdaptiveIconDrawable
            // 설정의 견본도 같은 그림이다.
            assertTrue("$icon", picture(drawable.foreground).sameAs(picture(context.getDrawable(icon.foreground)!!)) && picture(drawable.background).sameAs(picture(context.getDrawable(icon.background)!!)))
            for ((row, shape) in shapes.withIndex()) draw(canvas, i, row, size, gap, shape) { drawable.background.draw(it); drawable.foreground.draw(it) }
            // 단색: 휴대폰이 바탕과 글자를 칠한다.
            draw(canvas, i, 2, size, gap, shapes[1]) { c ->
                c.drawColor(Color.rgb(211, 227, 253))
                val mono = drawable.monochrome!!.mutate() // 여백의 앞면과 같은 그림이라 따로 칠한다.
                mono.setBounds(0, 0, 324, 324)
                mono.setTint(Color.rgb(4, 30, 73))
                mono.draw(c)
            }
        }
        sheet.save(File("build/screens/icons.png"))
    }

    private fun picture(layer: Drawable) = Bitmap.createBitmap(324, 324, Bitmap.Config.ARGB_8888).also { layer.setBounds(0, 0, 324, 324); layer.draw(Canvas(it)) }

    /** 108 가운데 72만 보이게 자른다. */
    private fun draw(sheet: Canvas, column: Int, row: Int, size: Int, gap: Int, shape: (RectF) -> Path, layers: (Canvas) -> Unit) {
        val full = Bitmap.createBitmap(324, 324, Bitmap.Config.ARGB_8888).also { layers(Canvas(it)) }
        val cut = Bitmap.createBitmap(full, 54, 54, size, size)
        val (left, top) = (gap + column * (size + gap)).toFloat() to (gap + row * (size + gap)).toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.BitmapShader(cut, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply { setLocalMatrix(android.graphics.Matrix().apply { setTranslate(left, top) }) } }
        sheet.drawPath(shape(RectF(left, top, left + size, top + size)), paint)
    }
}

/** 설정에서 고르기. 실제 앱 화면을 연다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class AppIconScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<AppActivity>()

    /** 기록은 앱처럼 다른 스레드에서 읽고 쓴다. */
    private fun <T> read(block: (RoomStudyStore) -> T): T {
        val graph = (rule.activity.application as NihongoApp).graph
        return runBlocking(graph.worker) { block(graph.store) }
    }

    private fun openSettings() {
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("시작")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("설정").performClick()
        rule.waitForIdle()
    }

    private fun pick(name: String) { rule.onNodeWithContentDescription("$name 아이콘").performScrollTo().performClick(); rule.waitForIdle() }

    @Test
    fun `묻고 나서 바꾸며, 기록과 설정은 그대로고 다시 열어도 남는다`() {
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("시작")).fetchSemanticsNodes().isNotEmpty() }
        read { it.saveMemo(7, "메모") }
        openSettings()
        rule.onNodeWithContentDescription("하늘 아이콘").performScrollTo().assertIsSelected()
        pick("하늘") // 이미 고른 것은 묻지 않는다.
        assertEquals(0, rule.onAllNodes(hasText("바꾸기")).fetchSemanticsNodes().size)

        pick("젤리")
        rule.onNodeWithText("앱이 닫히거나, 홈 화면에 둔 아이콘을 다시 놓아야 할 수 있어요.").assertExists()
        assertEquals("MainActivity", shownIcons().single().first)
        rule.onNodeWithText("그대로 두기").performClick()
        rule.waitForIdle()
        assertEquals("MainActivity", shownIcons().single().first)

        pick("젤리")
        rule.onNodeWithText("바꾸기").performClick()
        rule.waitForIdle()
        assertEquals("JellyIcon", shownIcons().single().first)
        rule.onNodeWithContentDescription("젤리 아이콘").assertIsSelected()
        rule.onNodeWithContentDescription("하늘 테마").performScrollTo().assertIsSelected()

        // 테마를 바꿔도 아이콘은 그대로다.
        rule.onNodeWithContentDescription("종이 테마").performClick()
        rule.waitForIdle()
        assertEquals("JellyIcon", shownIcons().single().first)

        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        assertEquals("JellyIcon", shownIcons().single().first)
        assertEquals("메모", read { it.memo(7) })
        assertEquals(AppTheme.PAPER, Settings(rule.activity).look.value)
    }
}
