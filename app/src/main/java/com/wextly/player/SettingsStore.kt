package com.wextly.player

import android.content.Context

/** Оформление и настройки интерфейса. Цвета хранятся как ARGB-числа. */
data class AppSettings(
    val accent: Int = 0xFF8B7BFF.toInt(),
    val bgType: String = "color",          // color | image
    val bgColor: Int = 0xFF0B0B10.toInt(),
    val bgImageUri: String? = null,
    val panelOpacity: Float = 0.9f,
    val buttonOpacity: Float = 0.08f,
    val cornerDp: Int = 16,
    val vizEnabled: Boolean = true,
    val vizStyle: String = "bars",
    val vizColor: Int = 0,                 // 0 = цвет акцента
    val showRemaining: Boolean = false,
    val sortMode: String = "added",
    val scClientId: String = "",         // ключ SoundCloud, введённый вручную
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val waveMood: String = "any",
    val waveNovelty: Float = 0.4f,         // 0 = только знакомое, 1 = только новое
    val dynamicAccent: Boolean = true,     // цвет интерфейса берётся с обложки играющего трека
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val d = AppSettings()
        // Новый вид приложения: один раз сбрасываем фон и акцент на чёрный и белый
        if (prefs.getInt("uiVersion", 0) < 4) {
            prefs.edit()
                .putInt("accent", d.accent)
                .putInt("bgColor", d.bgColor)
                .putString("bgType", "color")
                .putInt("uiVersion", 4)
                .apply()
        }
        return AppSettings(
            accent = prefs.getInt("accent", d.accent),
            bgType = prefs.getString("bgType", d.bgType) ?: d.bgType,
            bgColor = prefs.getInt("bgColor", d.bgColor),
            bgImageUri = prefs.getString("bgImageUri", null),
            panelOpacity = prefs.getFloat("panelOpacity", d.panelOpacity).coerceIn(0.1f, 1f),
            buttonOpacity = prefs.getFloat("buttonOpacity", d.buttonOpacity).coerceIn(0f, 0.6f),
            cornerDp = prefs.getInt("cornerDp", d.cornerDp).coerceIn(0, 36),
            vizEnabled = prefs.getBoolean("vizEnabled", d.vizEnabled),
            vizStyle = prefs.getString("vizStyle", d.vizStyle) ?: d.vizStyle,
            vizColor = prefs.getInt("vizColor", d.vizColor),
            showRemaining = prefs.getBoolean("showRemaining", d.showRemaining),
            sortMode = prefs.getString("sortMode", d.sortMode) ?: d.sortMode,
            scClientId = prefs.getString("scClientId", "") ?: "",
            textColor = prefs.getInt("textColor", d.textColor),
            waveMood = prefs.getString("waveMood", d.waveMood) ?: d.waveMood,
            waveNovelty = prefs.getFloat("waveNovelty", d.waveNovelty).coerceIn(0f, 1f),
            dynamicAccent = prefs.getBoolean("dynamicAccent", d.dynamicAccent),
        )
    }

    fun save(s: AppSettings) {
        prefs.edit()
            .putInt("accent", s.accent)
            .putString("bgType", s.bgType)
            .putInt("bgColor", s.bgColor)
            .putString("bgImageUri", s.bgImageUri)
            .putFloat("panelOpacity", s.panelOpacity)
            .putFloat("buttonOpacity", s.buttonOpacity)
            .putInt("cornerDp", s.cornerDp)
            .putBoolean("vizEnabled", s.vizEnabled)
            .putString("vizStyle", s.vizStyle)
            .putInt("vizColor", s.vizColor)
            .putBoolean("showRemaining", s.showRemaining)
            .putString("sortMode", s.sortMode)
            .putString("scClientId", s.scClientId)
            .putInt("textColor", s.textColor)
            .putString("waveMood", s.waveMood)
            .putFloat("waveNovelty", s.waveNovelty)
            .putBoolean("dynamicAccent", s.dynamicAccent)
            .apply()
    }
}
