package io.github.ares_wjd.nihongo.ink

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.TimeUnit

/** ML Kit가 자료를 받을 때 쓰는 WorkManager가 이 앱의 Room 버전과 함께 돌아가는지. 앱을 열 때도 켜지므로 어긋나면 앱이 꺼진다. */
@RunWith(RobolectricTestRunner::class)
class WorkManagerTest {
    class Nothing(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork(): Result = Result.success()
    }

    @Test
    fun `WorkManager의 DB가 열리고 일이 저장된다`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManager.initialize(context, Configuration.Builder().build())
        val manager = WorkManager.getInstance(context)
        val work = OneTimeWorkRequest.Builder(Nothing::class.java).setInitialDelay(1, TimeUnit.HOURS).build()
        manager.enqueue(work).result.get(20, TimeUnit.SECONDS)
        assertEquals(work.id, manager.getWorkInfoById(work.id).get(20, TimeUnit.SECONDS)?.id)
    }
}
