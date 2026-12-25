package io.github.ares_wjd.nihongo.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import io.github.ares_wjd.nihongo.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 앱 아이콘. [alias]는 매니페스트의 activity-alias 이름이라 바꾸지 않는다. */
enum class AppIcon(val title: String, val alias: String, @DrawableRes val background: Int, @DrawableRes val foreground: Int) {
    SKY("하늘", "MainActivity", R.drawable.ic_launcher_sky_background, R.drawable.ic_launcher_sky_foreground),
    PLAIN("여백", "PlainIcon", R.drawable.ic_launcher_sky_background, R.drawable.ic_launcher_foreground), // 바탕색이 하늘과 같다.
    PAPER("종이", "PaperIcon", R.drawable.ic_launcher_paper_background, R.drawable.ic_launcher_paper_foreground),
    JELLY("젤리", "JellyIcon", R.drawable.ic_launcher_jelly_background, R.drawable.ic_launcher_jelly_foreground),
}

/** 홈 화면의 앱 아이콘을 바꾼다. 아이콘마다 있는 별명(activity-alias) 가운데 하나만 켜 둔다. 테마와는 상관없다. */
class AppIcons(private val context: Context, private val switch: (ComponentName, Boolean) -> Unit = { name, on -> context.packageManager.setEnabled(name, on) }) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val mutableChosen = MutableStateFlow(AppIcon.entries.firstOrNull { it.name == prefs.getString("icon", null) } ?: AppIcon.SKY)
    val chosen = mutableChosen.asStateFlow()

    fun choose(icon: AppIcon) {
        // 바꾸는 순간 앱이 닫힐 수 있으므로 먼저 적어 두고 기다린다.
        prefs.edit().putString("icon", icon.name).commit()
        mutableChosen.value = icon
        settle()
    }

    /** 고른 것만 켜진 상태로 맞춘다. 새것을 먼저 켜야 아이콘이 하나도 없는 순간이 없다. 바꾸다가 꺼졌으면 앱을 열 때 마저 한다. */
    fun settle() {
        val icon = chosen.value
        if (!isOn(icon)) switch(nameOf(icon), true)
        for (other in AppIcon.entries) if (other != icon && isOn(other)) switch(nameOf(other), false)
    }

    private fun isOn(icon: AppIcon) = when (context.packageManager.getComponentEnabledSetting(nameOf(icon))) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == AppIcon.SKY // 매니페스트에 적은 처음 상태
        else -> false
    }

    // 클래스 이름은 앱 ID가 아니라 코드의 패키지를 따른다.
    private fun nameOf(icon: AppIcon) = ComponentName(context, "io.github.ares_wjd.nihongo.${icon.alias}")
}

private fun PackageManager.setEnabled(name: ComponentName, on: Boolean) =
    setComponentEnabledSetting(name, if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
