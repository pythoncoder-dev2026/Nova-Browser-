package com.python.Nova.ui.theme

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
import com.python.Nova.model.ThemeMode
import java.time.LocalTime

private val NovaLightColorScheme = lightColorScheme(
    primary = NovaCyanDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5F4FC),
    onPrimaryContainer = Color(0xFF003544),
    secondary = NovaViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAE7FF),
    onSecondaryContainer = Color(0xFF231A6B),
    tertiary = NovaCoral,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurfaceContainer,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFDFE3F0),
    outline = LightOutline,
    outlineVariant = Color(0xFFE4E7F2),
    error = NovaDanger,
    onError = Color.White
)

private val NovaDarkColorScheme = darkColorScheme(
    primary = NovaCyan,
    onPrimary = Color(0xFF002D3A),
    primaryContainer = Color(0xFF094158),
    onPrimaryContainer = Color(0xFFB8F0FF),
    secondary = NovaViolet,
    onSecondary = Color(0xFF140D42),
    secondaryContainer = Color(0xFF2A265E),
    onSecondaryContainer = Color(0xFFDBD6FF),
    tertiary = NovaCoral,
    onTertiary = Color(0xFF3E1204),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF080A1A),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF292F5E),
    outline = DarkOutline,
    outlineVariant = Color(0xFF21264B),
    error = NovaDanger,
    onError = Color(0xFF3B000D)
)

private val NovaAmoledColorScheme = darkColorScheme(
    primary = NovaCyan,
    onPrimary = Color(0xFF002D3A),
    primaryContainer = Color(0xFF0A3347),
    onPrimaryContainer = Color(0xFFB8F0FF),
    secondary = NovaViolet,
    onSecondary = Color(0xFF140D42),
    secondaryContainer = Color(0xFF221F4B),
    onSecondaryContainer = Color(0xFFDBD6FF),
    tertiary = NovaCoral,
    onTertiary = Color(0xFF3E1204),
    background = AmoledBackground,
    onBackground = DarkOnBackground,
    surface = AmoledSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = AmoledBackground,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF1E223D),
    outline = AmoledOutline,
    outlineVariant = Color(0xFF181B33),
    error = NovaDanger,
    onError = Color(0xFF3B000D)
)

val NovaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

fun isDarkScheduledNow(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): Boolean {
    val now = LocalTime.now()
    val start = LocalTime.of(startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))
    val end = LocalTime.of(endHour.coerceIn(0, 23), endMinute.coerceIn(0, 59))
    return if (start <= end) {
        now >= start && now < end
    } else {
        now >= start || now < end
    }
}

@Composable
fun NovaBrowserTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    scheduledDarkEnabled: Boolean = false,
    scheduledDarkStartHour: Int = 21,
    scheduledDarkStartMinute: Int = 0,
    scheduledDarkEndHour: Int = 7,
    scheduledDarkEndMinute: Int = 0,
    isIncognito: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val scheduledDark = scheduledDarkEnabled && isDarkScheduledNow(
        scheduledDarkStartHour,
        scheduledDarkStartMinute,
        scheduledDarkEndHour,
        scheduledDarkEndMinute
    )

    val useDark = when {
        isIncognito -> true
        scheduledDark -> true
        themeMode == ThemeMode.LIGHT -> false
        themeMode == ThemeMode.DARK -> true
        themeMode == ThemeMode.AMOLED -> true
        else -> systemDark
    }

    val colorScheme = when {
        isIncognito -> NovaAmoledColorScheme.copy(
            primary = NovaViolet,
            primaryContainer = Color(0xFF282058),
            onPrimaryContainer = Color(0xFFE3DCFF)
        )
        themeMode == ThemeMode.AMOLED && useDark -> NovaAmoledColorScheme
        useDark -> NovaDarkColorScheme
        else -> NovaLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NovaTypography,
        shapes = NovaShapes,
        content = content
    )
}
