package com.example.offlinevoiceassistant.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.Dp
import com.example.offlinevoiceassistant.ui.modifiers.animatedBorder

/**
 * ─── Theme Aware Context Specific Modifiers ──────────────────────────────────
 */

/**
 * Applies the rotating animated border with theme-specific adjustments.
 */
fun Modifier.themeAwareBorder(
    width: Dp,
    shape: Shape
): Modifier {
    // Logic could be expanded here to change colors/thickness based on theme
    // For now, it routes to the primary animated border
    return this.animatedBorder(borderWidth = width, shape = shape)
}

/**
 * Bridge to get flag emoji from utility
 */
fun getFlagEmoji(languageName: String): String = LanguageUtils.getFlagEmoji(languageName)
