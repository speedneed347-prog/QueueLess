package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.common.AppLanguage
import com.example.core.common.LocalAppStrings
import com.example.core.common.ThemePreference
import com.example.core.common.stringsForLanguage

private val QueueLessDarkColorScheme = darkColorScheme(
    primary = QueueBlueDarkPrimary,
    onPrimary = QueueBlueDarkOnPrimary,
    primaryContainer = QueueBlueDarkPrimaryContainer,
    onPrimaryContainer = QueueBlueDarkOnPrimaryContainer,
    secondary = QueueSlateDarkSecondary,
    onSecondary = QueueSlateDarkOnSecondary,
    secondaryContainer = QueueSlateDarkSecondaryContainer,
    onSecondaryContainer = QueueSlateDarkOnSecondaryContainer,
    tertiary = QueueTealDarkTertiary,
    onTertiary = QueueTealDarkOnTertiary,
    tertiaryContainer = QueueTealDarkTertiaryContainer,
    onTertiaryContainer = QueueTealDarkOnTertiaryContainer,
    background = QueueDarkBackground,
    onBackground = QueueDarkOnSurface,
    surface = QueueDarkSurface,
    onSurface = QueueDarkOnSurface,
    surfaceVariant = QueueDarkSurfaceVariant,
    onSurfaceVariant = QueueDarkOnSurfaceVariant,
    outline = QueueDarkOutline
)

private val QueueLessLightColorScheme = lightColorScheme(
    primary = QueueBluePrimary,
    onPrimary = QueueBlueOnPrimary,
    primaryContainer = QueueBluePrimaryContainer,
    onPrimaryContainer = QueueBlueOnPrimaryContainer,
    secondary = QueueSlateSecondary,
    onSecondary = QueueSlateOnSecondary,
    secondaryContainer = QueueSlateSecondaryContainer,
    onSecondaryContainer = QueueSlateOnSecondaryContainer,
    tertiary = QueueTealTertiary,
    onTertiary = QueueTealOnTertiary,
    tertiaryContainer = QueueTealTertiaryContainer,
    onTertiaryContainer = QueueTealOnTertiaryContainer,
    background = QueueLightBackground,
    onBackground = QueueLightOnSurface,
    surface = QueueLightSurface,
    onSurface = QueueLightOnSurface,
    surfaceVariant = QueueLightSurfaceVariant,
    onSurfaceVariant = QueueLightOnSurfaceVariant,
    outline = QueueLightOutline
)

val QueueLessShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun QueueLessTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    dynamicColor: Boolean = false,
    language: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> QueueLessDarkColorScheme
        else -> QueueLessLightColorScheme
    }

    val typography = buildQueueLessTypography(isBengali = language == AppLanguage.BENGALI)
    val appStrings = stringsForLanguage(language)

    CompositionLocalProvider(LocalAppStrings provides appStrings) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = QueueLessShapes,
            content = content
        )
    }
}
