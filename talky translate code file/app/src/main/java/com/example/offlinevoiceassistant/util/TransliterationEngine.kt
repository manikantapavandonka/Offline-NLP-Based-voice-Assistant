package com.example.offlinevoiceassistant.util

import android.util.Log
import android.icu.text.Transliterator

/**
 * 🧠 Mowa's Professional Transliteration Engine (ICU Edition)
 * Uses standard ICU4J Translators for high-accuracy Indic transliteration.
 * Supports: Telugu, Hindi, Tamil, Kannada, Malayalam, etc.
 */
object TransliterationEngine {
    private const val TAG = "TransliterationEngine"

    // Mapping of language names/codes to ICU Transliterator IDs
    private val transliteratorMap = mapOf(
        "telugu" to "Latin-Telugu",
        "te" to "Latin-Telugu",
        "hindi" to "Latin-Hindi",
        "hi" to "Latin-Hindi",
        "tamil" to "Latin-Tamil",
        "ta" to "Latin-Tamil",
        "kannada" to "Latin-Kannada",
        "kn" to "Latin-Kannada",
        "malayalam" to "Latin-Malayalam",
        "ml" to "Latin-Malayalam",
        "marathi" to "Latin-Marathi",
        "mr" to "Latin-Marathi",
        "bengali" to "Latin-Bengali",
        "bn" to "Latin-Bengali",
        "gujarati" to "Latin-Gujarati",
        "gu" to "Latin-Gujarati",
        "punjabi" to "Latin-Gurmukhi",
        "pa" to "Latin-Gurmukhi"
    )

    // Reverse mapping for Romanization (Script-to-Latin)
    private val romanizerMap = mapOf(
        "telugu" to "Telugu-Latin",
        "te" to "Telugu-Latin",
        "hindi" to "Hindi-Latin",
        "hi" to "Hindi-Latin"
    )
    fun isSupported(language: String): Boolean {
        return transliteratorMap.containsKey(language.lowercase())
    }

    /**
     * 🎹 Transliterate English Text to Target Script (Input Mode)
     * Professional ICU4J approach.
     */
    @android.annotation.SuppressLint("NewApi")
    fun transliterate(input: String, language: String): String {
        if (input.isBlank()) return input
        
        val langKey = language.lowercase()
        val transliteratorId = transliteratorMap[langKey] ?: return input

        return try {
            // ICU Transliterator is powerful but can be heavy to instantiate every time.
            // In a real production app, we would cache these in a Map.
            val transliterator = Transliterator.getInstance(transliteratorId)
            
            // 💡 Pre-processing for "Casual" typing (SMS style)
            // Example: converts some common casual patterns to standard ITRANS/ISO
            val processedInput = input
                .replace("ee", "ī")
                .replace("oo", "ū")
                .replace("aa", "ā")
            
            transliterator.transliterate(processedInput)
        } catch (e: Exception) {
            Log.e(TAG, "Transliteration failed for $language: ${e.message}")
            input
        }
    }

    /**
     * 📖 Romanize Telugu/Indic Script to English (Display Mode)
     * "Namaskaram" instead of "నమస్కారం"
     */
    @android.annotation.SuppressLint("NewApi")
    fun romanize(input: String, language: String): String {
        if (input.isBlank()) return input
        
        val langKey = language.lowercase()
        val romanizerId = romanizerMap[langKey] ?: return input

        return try {
            val transliterator = Transliterator.getInstance(romanizerId)
            val result = transliterator.transliterate(input)
            
            // Standard ICU Romanization often includes diacritics (e.g., mīru)
            // For host readability, we strip them for a cleaner "English" look.
            result.stripDiacritics()
                .replaceFirstChar { it.uppercase() }
        } catch (e: Exception) {
            Log.e(TAG, "Romanization failed for $language: ${e.message}")
            input
        }
    }

    /**
     * Utility to strip diacritics for clean English display
     * mīru -> miru
     */
    private fun String.stripDiacritics(): String {
        return this.replace("ā", "a")
            .replace("ī", "i")
            .replace("ū", "u")
            .replace("ē", "e")
            .replace("ō", "o")
            .replace("ś", "sh")
            .replace("ṣ", "sh")
            .replace("ṃ", "m")
            .replace("ḥ", "h")
            .replace("ṛ", "ri")
            .replace("ḻ", "l")
            .replace("ḷ", "l")
            .replace("ṟ", "r")
            .replace("ṅ", "n")
            .replace("ñ", "n")
    }
}
