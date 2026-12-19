package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.UserAccount
import com.example.ui.screens.ThemeCustomizationScreen
import com.example.ui.theme.AppThemeColor
import com.example.ui.theme.DNHATheme
import com.example.ui.theme.ThemePreferencesManager
import com.example.ui.theme.buildDnhaColorScheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeCustomizationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(ThemePreferencesManager.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        ThemePreferencesManager.resetInstanceForTesting()
    }

    @After
    fun tearDown() {
        ThemePreferencesManager.resetInstanceForTesting()
    }

    @Test
    fun selectablePalette_containsAllSevenColors_withDistinctColorSchemes() {
        val expectedOrder = listOf(
            AppThemeColor.YELLOW,
            AppThemeColor.BLUE,
            AppThemeColor.RED,
            AppThemeColor.PURPLE,
            AppThemeColor.TEAL,
            AppThemeColor.ORANGE,
            AppThemeColor.SKY_BLUE
        )
        assertEquals(7, AppThemeColor.selectablePalette.size)
        assertEquals(expectedOrder, AppThemeColor.selectablePalette)

        val lightPrimaries = AppThemeColor.selectablePalette
            .map { buildDnhaColorScheme(it, isDark = false).primary }
            .toSet()
        val darkPrimaries = AppThemeColor.selectablePalette
            .map { buildDnhaColorScheme(it, isDark = true).primary }
            .toSet()

        assertEquals(7, lightPrimaries.size)
        assertEquals(7, darkPrimaries.size)

        AppThemeColor.selectablePalette.forEach { color ->
            val lightScheme = buildDnhaColorScheme(color, isDark = false)
            val darkScheme = buildDnhaColorScheme(color, isDark = true)
            assertNotEquals(lightScheme.background, darkScheme.background)
            assertNotEquals(lightScheme.surface, darkScheme.surface)
        }
    }

    @Test
    fun themePreferences_persistAcrossRestart_andResetToDefault() {
        val manager = ThemePreferencesManager.getInstance(context)
        manager.setActiveUser("Admin")
        manager.setAccentColor(AppThemeColor.TEAL)
        manager.setDarkMode(true)

        assertEquals(AppThemeColor.TEAL, manager.themeState.value.accentColor)
        assertTrue(manager.themeState.value.isDarkMode)

        // Simulate app restart by clearing the singleton instance
        ThemePreferencesManager.resetInstanceForTesting()
        val restartedManager = ThemePreferencesManager.getInstance(context)

        assertEquals(AppThemeColor.TEAL, restartedManager.themeState.value.accentColor)
        assertTrue(restartedManager.themeState.value.isDarkMode)

        // Reset restores DNHA Default + Light Mode
        restartedManager.resetTheme()
        assertEquals(AppThemeColor.DEFAULT, restartedManager.themeState.value.accentColor)
        assertFalse(restartedManager.themeState.value.isDarkMode)

        ThemePreferencesManager.resetInstanceForTesting()
        val afterResetRestart = ThemePreferencesManager.getInstance(context)
        assertEquals(AppThemeColor.DEFAULT, afterResetRestart.themeState.value.accentColor)
        assertFalse(afterResetRestart.themeState.value.isDarkMode)
    }

    @Test
    fun themePreferences_isolatedPerLoggedInUser() {
        val manager = ThemePreferencesManager.getInstance(context)

        // Admin chooses Purple + Dark Mode
        manager.setActiveUser("Admin")
        manager.setAccentColor(AppThemeColor.PURPLE)
        manager.setDarkMode(true)
        assertEquals(AppThemeColor.PURPLE, manager.themeState.value.accentColor)
        assertTrue(manager.themeState.value.isDarkMode)

        // Denso logs in — starts with untouched DNHA Default + Light Mode
        manager.setActiveUser("Denso")
        assertEquals(AppThemeColor.DEFAULT, manager.themeState.value.accentColor)
        assertFalse(manager.themeState.value.isDarkMode)

        // Denso chooses Red + Light Mode
        manager.setAccentColor(AppThemeColor.RED)
        manager.setDarkMode(false)
        assertEquals(AppThemeColor.RED, manager.themeState.value.accentColor)
        assertFalse(manager.themeState.value.isDarkMode)

        // Switch back to Admin — Admin's Purple + Dark Mode must remain intact
        manager.setActiveUser("Admin")
        assertEquals(AppThemeColor.PURPLE, manager.themeState.value.accentColor)
        assertTrue(manager.themeState.value.isDarkMode)

        // Switch back to Denso — Denso's Red + Light Mode must remain intact
        manager.setActiveUser("Denso")
        assertEquals(AppThemeColor.RED, manager.themeState.value.accentColor)
        assertFalse(manager.themeState.value.isDarkMode)
    }

    @Test
    fun themeCustomizationScreen_interactiveSwatchesDarkModeAndReset() {
        val manager = ThemePreferencesManager.getInstance(context)
        manager.setActiveUser("Admin")

        val adminUser = UserAccount(
            userId = "Admin",
            passwordHash = "",
            role = "ADMIN",
            displayName = "Vikas Kumar"
        )

        composeTestRule.setContent {
            DNHATheme {
                ThemeCustomizationScreen(
                    user = adminUser,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Verify all 7 color swatches are rendered
        AppThemeColor.selectablePalette.forEach { color ->
            composeTestRule
                .onNodeWithTag("theme_color_${color.testTagKey}")
                .assertIsDisplayed()
        }

        // Select Purple and enable Dark Mode
        composeTestRule.onNodeWithTag("theme_color_purple").performClick()
        composeTestRule.onNodeWithTag("theme_dark_mode_switch").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AppThemeColor.PURPLE, manager.themeState.value.accentColor)
        assertTrue(manager.themeState.value.isDarkMode)
        composeTestRule
            .onNodeWithTag("active_theme_summary_text")
            .assertTextEquals("Purple • Dark Mode")

        // Click Reset and confirm restoration + snackbar message
        composeTestRule.onNodeWithTag("theme_reset_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AppThemeColor.DEFAULT, manager.themeState.value.accentColor)
        assertFalse(manager.themeState.value.isDarkMode)
        composeTestRule
            .onNodeWithTag("active_theme_summary_text")
            .assertTextEquals("DNHA Default • Light Mode")
        composeTestRule
            .onNodeWithText("Default DNHA Academy theme restored")
            .assertIsDisplayed()
    }
}
