package com.example.offlinevoiceassistant.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.offlinevoiceassistant.ui.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryModern,
    secondary = SecondaryModern,
    tertiary = TertiaryModern,
    background = BackgroundDark, // OLED Black
    surface = BackgroundDark,    // Keeping surface dark for OLED
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceGlass
)

private val NavyColorScheme = darkColorScheme(
    primary = PrimaryModern,
    secondary = SecondaryModern,
    tertiary = TertiaryModern,
    background = BackgroundNavy, // Navy Slate
    surface = SurfaceNavy,
    onSurface = OnSurfaceNavy,
    surfaceVariant = SurfaceGlass
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryModern,
    secondary = SecondaryModern,
    tertiary = TertiaryModern,
    background = BackgroundLight, // Pure White
    surface = Color.White,         // Standard white for light surfaces
    onSurface = OnSurfaceLight,
    surfaceVariant = Color(0xFFE2E8F0)
)

@Composable
fun OfflineVoiceAssistantTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    // Dynamic color is available on Android 12+
    // dynamicColor param removed as it was unused and caused warnings
    content: @Composable () -> Unit
) {
    // User Request:
    // 1. Light -> White
    // 2. Dark -> Black (OLED)
    // 3. System -> Navy Blue (Always, regardless of phone setting)
    
    val colorScheme = when (themeMode) {
        ThemeMode.LIGHT -> LightColorScheme
        ThemeMode.DARK -> DarkColorScheme   // OLED Black
        ThemeMode.SYSTEM -> NavyColorScheme // Navy Blue (Fixed)
    }

    /* 
       STATUS BAR LOGIC REMOVED BY USER REQUEST
       We are letting the system handle the status bar color/icons naturally.
       Previously we were forcing a specific color.
    */
    
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}



