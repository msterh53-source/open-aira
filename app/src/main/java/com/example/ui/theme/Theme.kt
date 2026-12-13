package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

private val JarvisDarkColorScheme = darkColorScheme(
    primary = TealBright,
    onPrimary = OnTealDark,
    primaryContainer = TealDarkContainer,
    onPrimaryContainer = TealLightContainer,
    secondary = CyanAccent,
    onSecondary = OnTealDark,
    secondaryContainer = CyanContainerDark,
    onSecondaryContainer = CyanContainerLight,
    tertiary = AmberWarm,
    onTertiary = OnTealDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = AmberContainerLight,
    background = CharcoalBg,
    onBackground = TextOnDark,
    surface = CharcoalSurface,
    onSurface = TextOnDark,
    surfaceVariant = CharcoalSurfaceHigh,
    onSurfaceVariant = TextMutedOnDark,
    surfaceContainerLowest = CharcoalBg,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalSurfaceHigh,
    surfaceContainerHigh = CharcoalSurfaceHighest,
    outline = CharcoalOutline,
    error = ErrorDark,
    onError = ErrorContainerDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

private val JarvisLightColorScheme = lightColorScheme(
    primary = TealDeep,
    onPrimary = LightSurface,
    primaryContainer = TealLightContainer,
    onPrimaryContainer = OnTealDark,
    secondary = CyanContainerDark,
    onSecondary = LightSurface,
    secondaryContainer = CyanContainerLight,
    onSecondaryContainer = TextOnLight,
    tertiary = AmberWarm,
    onTertiary = LightSurface,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = TextOnLight,
    background = LightBg,
    onBackground = TextOnLight,
    surface = LightSurface,
    onSurface = TextOnLight,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = TextMutedOnLight,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightSurfaceHigh,
    surfaceContainerHigh = LightSurfaceHighest,
    outline = LightOutline,
    error = ErrorLight,
    onError = LightSurface,
    errorContainer = ErrorContainerLight,
    onErrorContainer = ErrorLight
)

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    isUrdu: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (darkTheme) JarvisDarkColorScheme else JarvisLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = jarvisTypography(isUrdu = isUrdu),
        shapes = JarvisShapes,
        content = content
    )
}
