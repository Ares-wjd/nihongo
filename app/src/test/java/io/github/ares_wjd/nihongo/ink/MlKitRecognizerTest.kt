package io.github.ares_wjd.nihongo.ink

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** 실제 인식은 기기에서만 되므로, 자료가 없을 때와 받지 못할 때만 본다. */
@RunWith(RobolectricTestRunner::class)
class MlKitRecognizerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val ink = Ink(listOf(listOf(InkPoint(1f, 1f, 0), InkPoint(9f, 9f, 20))), 100f, 100f)

    @Test
    fun `받기를 누르기 전에는 없음이고 인식을 불러도 꺼지지 않는다`() {
        val recognizer = MlKitRecognizer(context)
        assertEquals(InkData.Missing, recognizer.data.value)
        assertEquals(emptyList<String>(), runBlocking { recognizer.recognize(ink, "") })
    }

    @Test
    fun `인터넷이 없으면 바로 실패로 알리고 다음에 열어도 없음이다`() {
        shadowOf(context.getSystemService(ConnectivityManager::class.java)).setActiveNetworkInfo(null)
        val recognizer = MlKitRecognizer(context)
        recognizer.download()
        assertEquals(InkData.Failed(offline = true), recognizer.data.value)
        assertEquals(InkData.Missing, MlKitRecognizer(context).data.value)
    }

    @Test
    fun `앱을 열 때 ML Kit가 저절로 켜지지 않는다`() {
        val providers = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PROVIDERS).providers.orEmpty().map { it.name }
        assertFalse("$providers", providers.any { "mlkit" in it.lowercase() })
    }
}
