package com.sorto.app.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import com.sorto.app.core.model.ThemePreference

val LocalReduceMotion = staticCompositionLocalOf { false }

private val StaticLightFallback: ColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    background = BackgroundLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceContainerHighLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLow = SurfaceLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorLight,
    onError = OnErrorLight,
)

private val StaticDarkFallback: ColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    background = BackgroundDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceContainerHighDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    onError = OnErrorDark,
)

@Composable
fun SortoTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    useDynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isDark = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val kolorFallback = rememberDynamicColorScheme(
        seedColor = PrimaryLight,
        isDark = isDark,
        style = PaletteStyle.Expressive,
    )

    val colorScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> kolorFallback.copy(
            background = StaticDarkFallback.background,
            surface = StaticDarkFallback.surface,
            surfaceContainer = StaticDarkFallback.surfaceContainer,
            surfaceContainerHigh = StaticDarkFallback.surfaceContainerHigh,
            onSurface = StaticDarkFallback.onSurface,
            onSurfaceVariant = StaticDarkFallback.onSurfaceVariant,
            primary = StaticDarkFallback.primary,
            onPrimary = StaticDarkFallback.onPrimary,
            secondaryContainer = StaticDarkFallback.secondaryContainer,
            onSecondaryContainer = StaticDarkFallback.onSecondaryContainer,
            tertiary = StaticDarkFallback.tertiary,
            onTertiary = StaticDarkFallback.onTertiary,
            tertiaryContainer = StaticDarkFallback.tertiaryContainer,
            onTertiaryContainer = StaticDarkFallback.onTertiaryContainer,
            outline = StaticDarkFallback.outline,
            outlineVariant = StaticDarkFallback.outlineVariant,
        )
        else -> kolorFallback.copy(
            background = StaticLightFallback.background,
            surface = StaticLightFallback.surface,
            surfaceContainer = StaticLightFallback.surfaceContainer,
            surfaceContainerHigh = StaticLightFallback.surfaceContainerHigh,
            onSurface = StaticLightFallback.onSurface,
            onSurfaceVariant = StaticLightFallback.onSurfaceVariant,
            primary = StaticLightFallback.primary,
            onPrimary = StaticLightFallback.onPrimary,
            secondaryContainer = StaticLightFallback.secondaryContainer,
            onSecondaryContainer = StaticLightFallback.onSecondaryContainer,
            tertiary = StaticLightFallback.tertiary,
            onTertiary = StaticLightFallback.onTertiary,
            tertiaryContainer = StaticLightFallback.tertiaryContainer,
            onTertiaryContainer = StaticLightFallback.onTertiaryContainer,
            outline = StaticLightFallback.outline,
            outlineVariant = StaticLightFallback.outlineVariant,
        )
    }

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = SortoShapes,
            typography = SortoTypography,
            content = content,
        )
    }
}
