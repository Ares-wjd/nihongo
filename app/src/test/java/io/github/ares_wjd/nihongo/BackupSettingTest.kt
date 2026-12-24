package io.github.ares_wjd.nihongo

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

/** 학습 기록이 폰 밖으로 자동으로 나가지 않는지. */
@RunWith(RobolectricTestRunner::class)
class BackupSettingTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `자동 백업이 꺼져 있다`() {
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun `클라우드 백업과 기기 간 전송에서 모든 폴더를 뺀다`() {
        val excluded = mutableMapOf<String, MutableSet<String>>()
        var section = ""
        val xml = context.resources.getXml(R.xml.data_extraction_rules)
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG) continue
            if (xml.name == "exclude") excluded.getOrPut(section) { mutableSetOf() } += xml.getAttributeValue(null, "domain")
            else section = xml.name
        }
        val base = setOf("root", "file", "database", "sharedpref")
        val all = base + base.map { "device_$it" } + "external"
        assertEquals(mapOf("cloud-backup" to all, "device-transfer" to all), excluded)
    }
}
