package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.prefs.AnomahTheme

val AnomahShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AnomahTorTheme(
    selectedTheme: AnomahTheme = AnomahTheme.DARK,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkIcons = when (selectedTheme) {
        AnomahTheme.LIGHT -> true
        AnomahTheme.SYSTEM -> !systemDark
        else -> false
    }

    val colorScheme = when (selectedTheme) {
        AnomahTheme.SYSTEM -> if (systemDark) DarkColorScheme else LightColorScheme
        AnomahTheme.LIGHT -> LightColorScheme
        AnomahTheme.DARK -> DarkColorScheme
        AnomahTheme.AMOLED -> AmoledColorScheme
        AnomahTheme.CYBERPUNK -> CyberpunkColorScheme
        AnomahTheme.FOREST -> ForestColorScheme
        AnomahTheme.SUNSET -> SunsetColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = useDarkIcons
            controller.isAppearanceLightNavigationBars = useDarkIcons
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AnomahTypography,
        shapes = AnomahShapes,
        content = content
    )
}
