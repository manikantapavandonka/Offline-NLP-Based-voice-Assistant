package com.example.offlinevoiceassistant.ui.theme

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Premium Modern Palette
val PrimaryModern = Color(0xFF6366F1) // Indigo
val SecondaryModern = Color(0xFF06B6D4) // Cyan
val TertiaryModern = Color(0xFFEC4899) // Pink

// Light Theme (Pure White)
val BackgroundLight = Color(0xFFFFFFFF)
val SurfaceLight = Color(0xFFF1F5F9) // Slate 100 for subtle contrast
val OnSurfaceLight = Color(0xFF0F172A) // Slate 900

// Dark Mode (OLED Black)
val BackgroundDark = Color(0xFF000000) // Pure Black
val SurfaceDark = Color(0xFF121212) // Material Dark Surface
val OnSurfaceDark = Color(0xFFE2E8F0) // Slate 200

// System Theme (Premium Navy Blue)
val BackgroundNavy = Color(0xFF001C44) // Deep Navy
val SurfaceNavy = Color(0xFF002966) // Lighter Navy for surfaces
val OnSurfaceNavy = Color(0xFFF8FAFC) // Slate 50
val SurfaceGlass = Color(0x33FFFFFF) // 20% transparent white for glassmorphism
val CardBackgroundNavy = Color(0xFF00112D) // Darker Navy for premium cards

val SuccessGreen = Color(0xFF10B981) // Emerald 500
val WarningOrange = Color(0xFFF59E0B) // Amber 500
val ErrorRed = Color(0xFFEF4444) // Red 500

// Premium Gradients
val PrimaryGradient = Brush.linearGradient(listOf(PrimaryModern, Color(0xFF4F46E5)))
val SecondaryGradient = Brush.linearGradient(listOf(SecondaryModern, Color(0xFF0891B2)))
val TertiaryGradient = Brush.linearGradient(listOf(TertiaryModern, Color(0xFFDB2777)))
val PremiumGlassGradient = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.05f))
)

// Premium Credit Colors
val GoldColors = listOf(
    Color(0xFFFFD700),
    Color(0xFFFFF9C4),
    Color(0xFFFFB300),
    Color(0xFFFFD700)
)

val SilverColors = listOf(
    Color(0xFFC0C0C0),
    Color(0xFFFFFFFF),
    Color(0xFFB0BEC5),
    Color(0xFFC0C0C0)
)



