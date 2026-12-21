package com.example.myrealtimechatapp.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.myrealtimechatapp.util.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = BrandBlue,
    secondary = BrandCyan,
    tertiary = BrandBlueStrong,
    background = BrandDarkBackground,
    surface = BrandDarkSurface,
    surfaceContainer = BrandDarkSurfaceElevated,
    surfaceVariant = BrandDarkSurfaceElevated,
    primaryContainer = BrandBlueStrong,
    secondaryContainer = Color(0xFF243A4A),
    outline = Color(0xFF3A4652),
    outlineVariant = Color(0xFF2A3540),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color(0xFFF5F5F5),
    onSurface = Color(0xFFF5F5F5),
    onSurfaceVariant = Color(0xFFB4BFCA)
)

private val LightColorScheme = lightColorScheme(
    primary = BrandBlue,
    secondary = BrandCyan,
    tertiary = BrandBlueStrong,
    background = BrandSurface,
    surface = BrandSurfaceElevated,
    surfaceContainer = Color(0xFFF1F5F8),
    surfaceVariant = Color(0xFFEAF0F4),
    primaryContainer = BrandBlueSoft,
    secondaryContainer = Color(0xFFE9F7FD),
    outline = Color(0xFFD5DEE6),
    outlineVariant = Color(0xFFE5EBF0),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = BrandInk,
    onSurface = BrandInk,
    onSurfaceVariant = BrandInkSoft
)

@Composable
fun MyRealtimeChatAppTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
