package com.example.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Additional semantic theme tokens provided alongside MaterialTheme.colorScheme
 * for gradients, elevated cards, and accent-tinted backdrops across all screens.
 */
@Immutable
data class AppThemeExtras(
    val accentColor: AppThemeColor = AppThemeColor.DEFAULT,
    val isDarkMode: Boolean = false,
    val vividAccent: Color = AppThemeColor.DEFAULT.swatchColor,
    val subtleScreenTint: Color = LightBackground,
    val headerGradientStart: Color = DnhaNavyDark,
    val headerGradientEnd: Color = DnhaNavy,
    val cardBorder: Color = LightOutline,
    val switchCheckedTrack: Color = AppThemeColor.DEFAULT.swatchColor
)

val LocalAppThemeExtras = staticCompositionLocalOf { AppThemeExtras() }

/**
 * Pure deterministic Material 3 ColorScheme generator for any (AppThemeColor, isDarkMode) pair.
 * Guaranteed high contrast and consistent surface hierarchy across every screen, dialog, and menu.
 */
fun buildDnhaColorScheme(
    accentColor: AppThemeColor,
    isDark: Boolean
): ColorScheme {
    val swatch = accentColor.swatchColor
    return if (isDark) {
        val baseBg = lerp(Color(0xFF0E1015), swatch, 0.04f)
        val baseSurface = lerp(Color(0xFF181B22), swatch, 0.05f)
        val baseSurfaceVariant = lerp(Color(0xFF232834), swatch, 0.08f)
        val containerLow = lerp(Color(0xFF14171D), swatch, 0.04f)
        val container = lerp(Color(0xFF1C2029), swatch, 0.06f)
        val containerHigh = lerp(Color(0xFF242936), swatch, 0.08f)
        val containerHighest = lerp(Color(0xFF2D3342), swatch, 0.10f)

        val primary = accentColor.darkPrimary
        val onPrimary = accentColor.darkOnPrimary
        val primaryContainer = lerp(Color(0xFF1B1F2A), swatch, 0.30f)
        val onPrimaryContainer = lerp(Color(0xFFFFFFFF), primary, 0.25f)

        val secondary = lerp(primary, Color(0xFFF8FAFC), 0.18f)
        val onSecondary = Color(0xFF0F172A)
        val secondaryContainer = lerp(Color(0xFF1F2430), swatch, 0.22f)
        val onSecondaryContainer = lerp(Color(0xFFF1F5F9), primary, 0.30f)

        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = swatch,
            onTertiary = accentColor.checkmarkDark,
            background = baseBg,
            onBackground = Color(0xFFF8FAFC),
            surface = baseSurface,
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = baseSurfaceVariant,
            onSurfaceVariant = Color(0xFFCBD5E1),
            surfaceContainerLowest = Color(0xFF0A0C10),
            surfaceContainerLow = containerLow,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            outline = Color(0xFF475569),
            outlineVariant = Color(0xFF334155),
            error = Color(0xFFFF6B6B),
            onError = Color(0xFF3B0712),
            errorContainer = Color(0xFF5C1520),
            onErrorContainer = Color(0xFFFFDAD6)
        )
    } else {
        val baseBg = lerp(Color(0xFFF8FAFC), swatch, 0.045f)
        val baseSurface = Color(0xFFFFFFFF)
        val baseSurfaceVariant = lerp(Color(0xFFF1F5F9), swatch, 0.07f)
        val containerLow = lerp(Color(0xFFFAFBFD), swatch, 0.03f)
        val container = lerp(Color(0xFFF4F6FA), swatch, 0.055f)
        val containerHigh = lerp(Color(0xFFEDF1F7), swatch, 0.08f)
        val containerHighest = lerp(Color(0xFFE5EBF3), swatch, 0.10f)

        val primary = accentColor.lightPrimary
        val onPrimary = accentColor.lightOnPrimary
        val primaryContainer = lerp(Color(0xFFFFFFFF), swatch, 0.16f)
        val onPrimaryContainer = lerp(Color(0xFF0F172A), primary, 0.55f)

        val secondary = if (accentColor == AppThemeColor.DEFAULT) {
            DnhaCrimson
        } else {
            lerp(primary, Color(0xFF0F172A), 0.22f)
        }
        val onSecondary = Color(0xFFFFFFFF)
        val secondaryContainer = lerp(Color(0xFFFFFFFF), secondary, 0.13f)
        val onSecondaryContainer = lerp(Color(0xFF0F172A), secondary, 0.65f)

        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = swatch,
            onTertiary = accentColor.checkmarkLight,
            background = baseBg,
            onBackground = Color(0xFF0F172A),
            surface = baseSurface,
            onSurface = Color(0xFF0F172A),
            surfaceVariant = baseSurfaceVariant,
            onSurfaceVariant = Color(0xFF475569),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = containerLow,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            outline = Color(0xFFCBD5E1),
            outlineVariant = Color(0xFFE2E8F0),
            error = Color(0xFFDC2626),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF7F1D1D)
        )
    }
}

fun buildAppThemeExtras(
    accentColor: AppThemeColor,
    isDark: Boolean
): AppThemeExtras {
    val swatch = accentColor.swatchColor
    return if (isDark) {
        AppThemeExtras(
            accentColor = accentColor,
            isDarkMode = true,
            vividAccent = accentColor.darkPrimary,
            subtleScreenTint = lerp(Color(0xFF0D0F14), swatch, 0.05f),
            headerGradientStart = lerp(Color(0xFF0B0E17), swatch, 0.24f),
            headerGradientEnd = lerp(Color(0xFF141A29), swatch, 0.42f),
            cardBorder = Color(0xFF2D3342),
            switchCheckedTrack = accentColor.darkSwitchTrack
        )
    } else {
        AppThemeExtras(
            accentColor = accentColor,
            isDarkMode = false,
            vividAccent = accentColor.lightPrimary,
            subtleScreenTint = lerp(Color(0xFFF8FAFC), swatch, 0.06f),
            headerGradientStart = lerp(Color(0xFF0F172A), accentColor.lightPrimary, 0.72f),
            headerGradientEnd = accentColor.lightPrimary,
            cardBorder = lerp(Color(0xFFE2E8F0), swatch, 0.14f),
            switchCheckedTrack = accentColor.lightPrimary
        )
    }
}

fun createScaledTypography(fontSize: AppFontSize, fontStyle: AppFontStyle): Typography {
    val factor = fontSize.scaleFactor
    val family = when (fontStyle) {
        AppFontStyle.SERIF -> FontFamily.Serif
        AppFontStyle.MONOSPACE -> FontFamily.Monospace
        AppFontStyle.DEFAULT -> FontFamily.Default
    }

    fun scale(baseSize: Float, baseLineHeight: Float): TextStyle =
        TextStyle(
            fontFamily = family,
            fontSize = (baseSize * factor).sp,
            lineHeight = (baseLineHeight * factor).sp
        )

    val base = Typography()
    return base.copy(
        displayLarge = scale(57f, 64f).copy(fontWeight = base.displayLarge.fontWeight),
        displayMedium = scale(45f, 52f).copy(fontWeight = base.displayMedium.fontWeight),
        displaySmall = scale(36f, 44f).copy(fontWeight = base.displaySmall.fontWeight),
        headlineLarge = scale(32f, 40f).copy(fontWeight = base.headlineLarge.fontWeight),
        headlineMedium = scale(28f, 36f).copy(fontWeight = base.headlineMedium.fontWeight),
        headlineSmall = scale(24f, 32f).copy(fontWeight = base.headlineSmall.fontWeight),
        titleLarge = scale(22f, 28f).copy(fontWeight = base.titleLarge.fontWeight),
        titleMedium = scale(16f, 24f).copy(fontWeight = base.titleMedium.fontWeight),
        titleSmall = scale(14f, 20f).copy(fontWeight = base.titleSmall.fontWeight),
        bodyLarge = scale(16f, 24f).copy(fontWeight = base.bodyLarge.fontWeight),
        bodyMedium = scale(14f, 20f).copy(fontWeight = base.bodyMedium.fontWeight),
        bodySmall = scale(12f, 16f).copy(fontWeight = base.bodySmall.fontWeight),
        labelLarge = scale(14f, 20f).copy(fontWeight = base.labelLarge.fontWeight),
        labelMedium = scale(12f, 16f).copy(fontWeight = base.labelMedium.fontWeight),
        labelSmall = scale(11f, 16f).copy(fontWeight = base.labelSmall.fontWeight)
    )
}

@Composable
private fun animateThemeColor(target: Color): Color {
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 280),
        label = "DnhaThemeColorTransition"
    )
    return animated
}

@Composable
fun DNHATheme(
    darkThemeOverride: Boolean? = null,
    accentColorOverride: AppThemeColor? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val displayPrefs = DisplayPreferencesManager.getInstance(context)
    val themePrefs = ThemePreferencesManager.getInstance(context)

    val currentFontSize by displayPrefs.fontSize.collectAsState()
    val currentUiScale by displayPrefs.uiScale.collectAsState()
    val currentFontStyle by displayPrefs.fontStyle.collectAsState()
    val globalThemeState by themePrefs.themeState.collectAsState()

    val effectiveDark = darkThemeOverride ?: globalThemeState.isDarkMode
    val effectiveAccent = accentColorOverride ?: globalThemeState.accentColor

    val targetScheme = buildDnhaColorScheme(effectiveAccent, effectiveDark)
    val animatedScheme = targetScheme.copy(
        primary = animateThemeColor(targetScheme.primary),
        onPrimary = animateThemeColor(targetScheme.onPrimary),
        primaryContainer = animateThemeColor(targetScheme.primaryContainer),
        onPrimaryContainer = animateThemeColor(targetScheme.onPrimaryContainer),
        secondary = animateThemeColor(targetScheme.secondary),
        onSecondary = animateThemeColor(targetScheme.onSecondary),
        secondaryContainer = animateThemeColor(targetScheme.secondaryContainer),
        onSecondaryContainer = animateThemeColor(targetScheme.onSecondaryContainer),
        background = animateThemeColor(targetScheme.background),
        onBackground = animateThemeColor(targetScheme.onBackground),
        surface = animateThemeColor(targetScheme.surface),
        onSurface = animateThemeColor(targetScheme.onSurface),
        surfaceVariant = animateThemeColor(targetScheme.surfaceVariant),
        onSurfaceVariant = animateThemeColor(targetScheme.onSurfaceVariant),
        outline = animateThemeColor(targetScheme.outline)
    )

    val targetExtras = buildAppThemeExtras(effectiveAccent, effectiveDark)
    val animatedExtras = targetExtras.copy(
        vividAccent = animateThemeColor(targetExtras.vividAccent),
        subtleScreenTint = animateThemeColor(targetExtras.subtleScreenTint),
        headerGradientStart = animateThemeColor(targetExtras.headerGradientStart),
        headerGradientEnd = animateThemeColor(targetExtras.headerGradientEnd),
        cardBorder = animateThemeColor(targetExtras.cardBorder),
        switchCheckedTrack = animateThemeColor(targetExtras.switchCheckedTrack)
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity
            if (activity != null) {
                val window = activity.window
                window.statusBarColor = animatedScheme.surface.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !effectiveDark
                controller.isAppearanceLightNavigationBars = !effectiveDark
            }
        }
    }

    val dynamicTypography = createScaledTypography(currentFontSize, currentFontStyle)
    val baseDensity = LocalDensity.current

    // UI Scale changes layout density (padding, card spacing, button dimensions)
    // while keeping font scaling completely independent via fontScale = 1f
    val dynamicDensity = Density(
        density = baseDensity.density * currentUiScale.densityFactor,
        fontScale = 1.0f
    )

    CompositionLocalProvider(
        LocalDisplayPreferences provides displayPrefs,
        LocalThemePreferences provides themePrefs,
        LocalAppThemeExtras provides animatedExtras,
        LocalDensity provides dynamicDensity
    ) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = dynamicTypography,
            content = content
        )
    }
}
