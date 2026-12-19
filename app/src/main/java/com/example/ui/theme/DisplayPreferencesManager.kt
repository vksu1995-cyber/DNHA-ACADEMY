package com.example.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DisplayPreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("dnha_display_settings_prefs_v2", Context.MODE_PRIVATE)

    private val _fontSize = MutableStateFlow(
        AppFontSize.fromName(prefs.getString(KEY_FONT_SIZE, AppFontSize.NORMAL.name))
    )
    val fontSize: StateFlow<AppFontSize> = _fontSize.asStateFlow()

    private val _uiScale = MutableStateFlow(
        AppUiScale.fromName(prefs.getString(KEY_UI_SCALE, AppUiScale.NORMAL.name))
    )
    val uiScale: StateFlow<AppUiScale> = _uiScale.asStateFlow()

    private val _fontStyle = MutableStateFlow(
        AppFontStyle.fromName(prefs.getString(KEY_FONT_STYLE, AppFontStyle.DEFAULT.name))
    )
    val fontStyle: StateFlow<AppFontStyle> = _fontStyle.asStateFlow()

    fun setFontSize(size: AppFontSize) {
        _fontSize.value = size
        prefs.edit().putString(KEY_FONT_SIZE, size.name).apply()
    }

    fun setUiScale(scale: AppUiScale) {
        _uiScale.value = scale
        prefs.edit().putString(KEY_UI_SCALE, scale.name).apply()
    }

    fun setFontStyle(style: AppFontStyle) {
        _fontStyle.value = style
        prefs.edit().putString(KEY_FONT_STYLE, style.name).apply()
    }

    /**
     * Resets ONLY the appearance (font style, font size, and UI scale).
     * NEVER touches or resets application data, database records, routes, or permissions.
     */
    fun resetAppearance() {
        setFontSize(AppFontSize.NORMAL)
        setUiScale(AppUiScale.NORMAL)
        setFontStyle(AppFontStyle.DEFAULT)
    }

    companion object {
        private const val KEY_FONT_SIZE = "pref_font_size"
        private const val KEY_UI_SCALE = "pref_ui_scale"
        private const val KEY_FONT_STYLE = "pref_font_style"

        @Volatile
        private var INSTANCE: DisplayPreferencesManager? = null

        fun getInstance(context: Context): DisplayPreferencesManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DisplayPreferencesManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}

val LocalDisplayPreferences = compositionLocalOf<DisplayPreferencesManager> {
    error("LocalDisplayPreferences not provided")
}
