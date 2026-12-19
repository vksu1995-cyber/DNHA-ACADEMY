package com.example

import com.example.ui.theme.AppThemeColor
import com.example.ui.theme.GlobalThemeState
import com.example.ui.theme.buildAppThemeExtras
import com.example.ui.theme.buildDnhaColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ThemeSystemUnitTest {

    @Test
    fun selectablePalette_matchesSevenReferenceColorsInExactOrder() {
        assertEquals(
            listOf(
                AppThemeColor.YELLOW,
                AppThemeColor.BLUE,
                AppThemeColor.RED,
                AppThemeColor.PURPLE,
                AppThemeColor.TEAL,
                AppThemeColor.ORANGE,
                AppThemeColor.SKY_BLUE
            ),
            AppThemeColor.selectablePalette
        )
    }

    @Test
    fun colorSchemes_produceDistinctAccentsAndHighContrastLightDarkSurfaces() {
        val allColors = listOf(AppThemeColor.DEFAULT) + AppThemeColor.selectablePalette

        val lightPrimaries = AppThemeColor.selectablePalette
            .map { buildDnhaColorScheme(it, isDark = false).primary }
            .toSet()
        val darkPrimaries = AppThemeColor.selectablePalette
            .map { buildDnhaColorScheme(it, isDark = true).primary }
            .toSet()

        assertEquals(7, lightPrimaries.size)
        assertEquals(7, darkPrimaries.size)

        allColors.forEach { color ->
            val light = buildDnhaColorScheme(color, isDark = false)
            val dark = buildDnhaColorScheme(color, isDark = true)

            assertNotEquals(light.background, dark.background)
            assertNotEquals(light.surface, dark.surface)
            assertNotEquals(light.onBackground, dark.onBackground)
            assertNotEquals(light.onSurface, dark.onSurface)

            val lightExtras = buildAppThemeExtras(color, isDark = false)
            val darkExtras = buildAppThemeExtras(color, isDark = true)
            assertNotEquals(lightExtras.subtleScreenTint, darkExtras.subtleScreenTint)
            assertNotEquals(lightExtras.headerGradientStart, darkExtras.headerGradientStart)
        }
    }

    @Test
    fun fromKey_resolvesSavedKeysAndFallsBackToDefault() {
        AppThemeColor.entries.forEach { color ->
            assertEquals(color, AppThemeColor.fromKey(color.name))
            assertEquals(color, AppThemeColor.fromKey(color.name.lowercase()))
        }
        assertEquals(AppThemeColor.DEFAULT, AppThemeColor.fromKey(null))
        assertEquals(AppThemeColor.DEFAULT, AppThemeColor.fromKey(""))
        assertEquals(AppThemeColor.DEFAULT, AppThemeColor.fromKey("UNKNOWN_COLOR"))
    }

    @Test
    fun defaultGlobalThemeState_isDnhaDefaultLightMode() {
        val state = GlobalThemeState()
        assertEquals(AppThemeColor.DEFAULT, state.accentColor)
        assertFalse(state.isDarkMode)
        assertEquals(GlobalThemeState.DEFAULT_GUEST_KEY, state.activeUserKey)
    }
}
