package com.example.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Centralized accent color options for DNHA ACADEMY.
 * Includes the original DNHA Academy default plus the 7 customizable theme colors.
 */
enum class AppThemeColor(
    val displayName: String,
    val testTagKey: String,
    val swatchColor: Color,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkSwitchTrack: Color,
    val checkmarkLight: Color,
    val checkmarkDark: Color
) {
    DEFAULT(
        displayName = "DNHA Default",
        testTagKey = "default",
        swatchColor = Color(0xFF0F2C59),
        lightPrimary = Color(0xFF0F2C59),
        lightOnPrimary = Color(0xFFFFFFFF),
        darkPrimary = Color(0xFF60A5FA),
        darkOnPrimary = Color(0xFF0B192C),
        darkSwitchTrack = Color(0xFF3B82F6),
        checkmarkLight = Color(0xFFFFFFFF),
        checkmarkDark = Color(0xFFFFFFFF)
    ),
    YELLOW(
        displayName = "Yellow",
        testTagKey = "yellow",
        swatchColor = Color(0xFFFFC125),
        lightPrimary = Color(0xFFB45309),
        lightOnPrimary = Color(0xFFFFFFFF),
        darkPrimary = Color(0xFFFFCA28),
        darkOnPrimary = Color(0xFF1F1600),
        darkSwitchTrack = Color(0xFFFFC125),
        checkmarkLight = Color(0xFF111827),
        checkmarkDark = Color(0xFF111827)
    ),
    BLUE(
        displayName = "Blue",
        testTagKey = "blue",
        swatchColor = Color(0xFF2962FF),
        lightPrimary = Color(0xFF2563EB),
        lightOnPrimary = Color(0xFFFFFFFF),
        darkPrimary = Color(0xFF60A5FA),
        darkOnPrimary = Color(0xFF0A192F),
        darkSwitchTrack = Color(0xFF4F83FF),
        checkmarkLight = Color(0xFFFFFFFF),
        checkmarkDark = Color(0xFFFFFFFF)
    ),
    RED(
        displayName = "Red",
        testTagKey = "red",
        swatchColor = Color(0xFFF42F54),
        lightPrimary = Color(0xFFE11D48),
        lightOnPrimary = Color(0xFFFFFFFF),
        darkPrimary = Color(0xFFFF5C7C),
        darkOnPrimary = Color(0xFF2D060E),
        darkSwitchTrack = Color(0xFFFF5C7C),
        checkmarkLight = Color(0xFF111827),
        checkmarkDark = Color(0xFF111827)
    ),
    PURPLE(
        displayName = "Purple",
        testTagKey = "purple",
        swatchColor = Color(0xFF6328E0),
        lightPrimary = Color(0xFF6D28D9),
        lightOnPrimary = Color(0xFFFFFFFF),
        darkPrimary = Color(0xFFA78BFA),
        darkOnPrimary = Color(0xFF1A0B3B),
        darkSwitchTrack = Color(0xFF9E7BFF),
        checkmarkLight = Color(0xFFFFFFFF),
        checkmarkDark = Color(0xFFFFFFFF)
    ),
    TEAL(
        displayName = "Teal",
        testTagKey = "teal",
        swatchColor = Color(0xFF00A8B5),
        lightPrimary = Color(0xFF00838F),
        lightOnPrimary = Color(0xFFFFFFFF),
        darkPrimary = Color(0xFF22D3EE),
        darkOnPrimary = Color(0xFF04262B),
        darkSwitchTrack = Color(0xFF00B8C5),
        checkmarkLight = Color(0xFF111827),
        checkmarkDark = Color(0xFF111827)
    ),
    ORANGE(
        displayName = "Orange",
        testTagKey = "orange",
        swatchColor = Color(0xFFFA6400),
        lightPrimary = Color(0xFFEA580C),
        lightOnPrimary = Color(0xFFFFFFFF),
        darkPrimary = Color(0xFFFF8A3D),
        darkOnPrimary = Color(0xFF2C1000),
        darkSwitchTrack = Color(0xFFFB7B24),
        checkmarkLight = Color(0xFF111827),
        checkmarkDark = Color(0xFF111827)
    ),
    SKY_BLUE(
        displayName = "Sky Blue",
        testTagKey = "sky_blue",
        swatchColor = Color(0xFF00A8FF),
        lightPrimary = Color(0xFF0284C7),
        lightOnPrimary = Color(0xFFFFFFFF),
        darkPrimary = Color(0xFF38BDF8),
        darkOnPrimary = Color(0xFF06253A),
        darkSwitchTrack = Color(0xFF14B5FF),
        checkmarkLight = Color(0xFF111827),
        checkmarkDark = Color(0xFF111827)
    );

    fun uiAccent(isDark: Boolean): Color = if (isDark) darkPrimary else lightPrimary

    companion object {
        /**
         * The 7 selectable colors displayed in the Theme Customization palette in exact order.
         */
        val selectablePalette: List<AppThemeColor> = listOf(
            YELLOW,
            BLUE,
            RED,
            PURPLE,
            TEAL,
            ORANGE,
            SKY_BLUE
        )

        fun fromKey(key: String?): AppThemeColor {
            if (key.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: DEFAULT
        }
    }
}

@Immutable
data class GlobalThemeState(
    val accentColor: AppThemeColor = AppThemeColor.DEFAULT,
    val isDarkMode: Boolean = false,
    val activeUserKey: String = DEFAULT_GUEST_KEY
) {
    companion object {
        const val DEFAULT_GUEST_KEY = "guest"
    }
}

/**
 * Single centralized persistence and reactive state manager for the DNHA ACADEMY Global Theme.
 * Stores accent color and dark/light mode separately per logged-in user so each user retains
 * independent preferences across sessions and app restarts.
 */
class ThemePreferencesManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeState = MutableStateFlow(loadInitialState())
    val themeState: StateFlow<GlobalThemeState> = _themeState.asStateFlow()

    private fun normalizeUserKey(userId: String?): String {
        val cleaned = userId?.trim()?.lowercase()
        return if (cleaned.isNullOrBlank()) {
            GlobalThemeState.DEFAULT_GUEST_KEY
        } else {
            "user_$cleaned"
        }
    }

    private fun loadInitialState(): GlobalThemeState {
        val lastKey = prefs.getString(KEY_LAST_ACTIVE_USER, GlobalThemeState.DEFAULT_GUEST_KEY)
            ?: GlobalThemeState.DEFAULT_GUEST_KEY
        return loadStateForKey(lastKey)
    }

    private fun loadStateForKey(userKey: String): GlobalThemeState {
        val savedColorName = prefs.getString(colorPrefKey(userKey), AppThemeColor.DEFAULT.name)
        val savedDarkMode = prefs.getBoolean(darkModePrefKey(userKey), false)
        return GlobalThemeState(
            accentColor = AppThemeColor.fromKey(savedColorName),
            isDarkMode = savedDarkMode,
            activeUserKey = userKey
        )
    }

    /**
     * Switches the active theme profile to the given logged-in user (or guest when null).
     * Never overwrites another user's saved preferences.
     */
    fun setActiveUser(userId: String?) {
        if (userId.isNullOrBlank()) {
            // Keep displaying the last active profile on Welcome/Login screens after cold start,
            // or if user explicitly logs out, load the guest profile only if not already matching.
            return
        }
        val userKey = normalizeUserKey(userId)
        prefs.edit().putString(KEY_LAST_ACTIVE_USER, userKey).apply()
        val loaded = loadStateForKey(userKey)
        if (_themeState.value != loaded) {
            _themeState.value = loaded
        }
    }

    /**
     * Explicitly switches back to guest profile if needed (e.g., testing isolation).
     */
    fun switchToUserProfile(userId: String?) {
        val userKey = normalizeUserKey(userId)
        prefs.edit().putString(KEY_LAST_ACTIVE_USER, userKey).apply()
        _themeState.value = loadStateForKey(userKey)
    }

    fun setAccentColor(color: AppThemeColor) {
        val current = _themeState.value
        val key = current.activeUserKey
        prefs.edit()
            .putString(colorPrefKey(key), color.name)
            .putString(KEY_LAST_ACTIVE_USER, key)
            .apply()
        _themeState.value = current.copy(accentColor = color)
    }

    fun setDarkMode(enabled: Boolean) {
        val current = _themeState.value
        val key = current.activeUserKey
        prefs.edit()
            .putBoolean(darkModePrefKey(key), enabled)
            .putString(KEY_LAST_ACTIVE_USER, key)
            .apply()
        _themeState.value = current.copy(isDarkMode = enabled)
    }

    /**
     * Restores the original DNHA ACADEMY default accent color and Light Mode for the active user.
     */
    fun resetTheme() {
        val current = _themeState.value
        val key = current.activeUserKey
        prefs.edit()
            .putString(colorPrefKey(key), AppThemeColor.DEFAULT.name)
            .putBoolean(darkModePrefKey(key), false)
            .putString(KEY_LAST_ACTIVE_USER, key)
            .apply()
        _themeState.value = current.copy(
            accentColor = AppThemeColor.DEFAULT,
            isDarkMode = false
        )
    }

    private fun colorPrefKey(userKey: String): String = "theme_color_$userKey"
    private fun darkModePrefKey(userKey: String): String = "theme_dark_mode_$userKey"

    companion object {
        const val PREFS_NAME = "dnha_global_theme_prefs_v1"
        private const val KEY_LAST_ACTIVE_USER = "last_active_user_key"

        @Volatile
        private var INSTANCE: ThemePreferencesManager? = null

        fun getInstance(context: Context): ThemePreferencesManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ThemePreferencesManager(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }

        internal fun resetInstanceForTesting() {
            synchronized(this) {
                INSTANCE = null
            }
        }
    }
}

val LocalThemePreferences = staticCompositionLocalOf<ThemePreferencesManager> {
    error("No ThemePreferencesManager provided")
}
